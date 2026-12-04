#!/usr/bin/env node
/*
 * Publishes the website APK so installed copies update themselves (see the app's
 * data/update/Updater.kt). The app reads android.json from hidara's update server
 * (R2 bucket hidara-updates, served by cloudflare/updates-worker.js) and falls back
 * to GitHub (FlinnZee/hidara-android releases).
 *
 *   node android/tools/release.cjs              checks the build and writes android/build/release/
 *   node android/tools/release.cjs --publish    ...then uploads: the APK first, android.json last,
 *                                               so no phone ever sees a version whose APK isn't there
 *
 * Build first: cd android && ./gradlew :app:assembleWebRelease
 * The APK must be signed with the release key (android/keystore.properties): Android only
 * installs an update signed with the same key as the installed app, so a debug-signed
 * APK is refused here.
 */
const { execFileSync } = require('child_process')
const crypto = require('crypto')
const fs = require('fs')
const path = require('path')

const ANDROID = path.resolve(__dirname, '..')
const ROOT = path.resolve(ANDROID, '..')
const SERVER = 'https://hidara-updates.drv0id.workers.dev'
const GITHUB = 'FlinnZee/hidara-android'
const publish = process.argv.includes('--publish')

function fail(message) {
  console.error(`FAIL  ${message}`)
  process.exit(1)
}

// ------------------------------------------------------------ the version being released
const gradle = fs.readFileSync(path.join(ANDROID, 'app', 'build.gradle.kts'), 'utf8')
const versionCode = Number(gradle.match(/versionCode\s*=\s*(\d+)/)?.[1])
const versionName = gradle.match(/versionName\s*=\s*"([^"]+)"/)?.[1]
if (!versionCode || !versionName) fail('no versionCode / versionName in app/build.gradle.kts')
// Labelled beta (website, app, GitHub) while the build says so
const beta = /buildConfigField\("boolean",\s*"BETA",\s*"true"\)/.test(gradle)

const changelog = JSON.parse(
  fs.readFileSync(path.join(ANDROID, 'app', 'src', 'main', 'assets', 'changelog.json'), 'utf8')
)
const notes = changelog.find((r) => r.version === versionName)
if (!notes || notes.items.length === 0) {
  fail(`no notes for ${versionName} in app/src/main/assets/changelog.json; write them first`)
}

// ------------------------------------------------------------ the APK
const built = path.join(
  ANDROID,
  'app',
  'build',
  'outputs',
  'apk',
  'web',
  'release',
  'app-web-release.apk'
)
if (!fs.existsSync(built)) fail('no web release APK; run ./gradlew :app:assembleWebRelease')

const sdk = fs
  .readFileSync(path.join(ANDROID, 'local.properties'), 'utf8')
  .match(/^sdk\.dir=(.*)$/m)?.[1]
  ?.trim()
  .replace(/\\:/g, ':')
  .replace(/\\\\/g, '\\')
if (!sdk) fail('no sdk.dir in android/local.properties')
const tools = path.join(sdk, 'build-tools')
const newest = fs
  .readdirSync(tools)
  .sort((a, b) => a.localeCompare(b, undefined, { numeric: true }))
  .pop()
const tool = (name) => {
  const base = path.join(tools, newest, name)
  return ['.bat', '.exe', ''].map((ext) => base + ext).find((p) => fs.existsSync(p))
}
const run = (file, args) =>
  execFileSync(file, args, { encoding: 'utf8', shell: file.endsWith('.bat') }).trim()

const badging = run(tool('aapt2'), ['dump', 'badging', built])
const pkg = badging.match(/package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'/)
if (!pkg) fail('could not read the APK')
if (pkg[1] !== 'com.nimaa.hidara') fail(`APK is ${pkg[1]}`)
if (Number(pkg[2]) !== versionCode || pkg[3] !== versionName) {
  fail(
    `APK is ${pkg[3]} (${pkg[2]}), build.gradle.kts says ${versionName} (${versionCode}); rebuild`
  )
}
const minSdk = Number(badging.match(/sdkVersion:'(\d+)'/)?.[1] ?? 26)

const certs = run(tool('apksigner'), ['verify', '--print-certs', built])
if (/CN=Android Debug/.test(certs)) {
  fail('the APK is signed with the debug key; set up android/keystore.properties and rebuild')
}
console.log(`PASS  hidara ${versionName} (${versionCode}), minSdk ${minSdk}`)
console.log(`PASS  signed: ${certs.match(/certificate DN: (.*)/)?.[1] ?? 'unknown'}`)
const signer = certs.match(/certificate SHA-256 digest: ([0-9a-f]+)/)?.[1]
if (signer) console.log(`      key SHA-256 ${signer}`)

// ------------------------------------------------------------ the feed
const out = path.join(ANDROID, 'build', 'release')
fs.mkdirSync(out, { recursive: true })
const apkName = `hidara-android-${versionName}.apk`
const apk = path.join(out, apkName)
fs.copyFileSync(built, apk)
const bytes = fs.readFileSync(apk)
const feed = {
  versionCode,
  versionName,
  date: notes.date,
  apk: apkName,
  size: bytes.length,
  sha256: crypto.createHash('sha256').update(bytes).digest('hex'),
  minSdk,
  beta,
  notes: notes.items
}
const feedFile = path.join(out, 'android.json')
fs.writeFileSync(feedFile, JSON.stringify(feed, null, 2) + '\n')
console.log(`PASS  wrote ${path.relative(ROOT, apk)} (${(bytes.length / 1048576).toFixed(2)} MB)`)
console.log(`PASS  wrote ${path.relative(ROOT, feedFile)}`)

if (!publish) {
  console.log(
    '\nNothing uploaded. Add --publish to upload to the update server (and GitHub, if the repo exists).'
  )
  process.exit(0)
}

// ------------------------------------------------------------ upload
// The published source must match the APK, so everything in android/ has to be committed first
if (
  execFileSync('git', ['status', '--porcelain', '--', '.'], {
    cwd: ANDROID,
    encoding: 'utf8'
  }).trim()
) {
  fail('android/ has uncommitted changes; commit them so the published source matches this APK')
}
const sh = (cmd, args) => {
  console.log(`> ${cmd} ${args.join(' ')}`)
  return execFileSync(cmd, args, { cwd: ROOT, stdio: ['ignore', 'pipe', 'inherit'], shell: true })
    .toString()
    .trim()
}
// The wrangler this computer is logged in with (as scripts/publish.cjs)
const WRANGLER = process.env.HIDARA_WRANGLER || 'wrangler@4.166.0'
const put = (file, name, type) =>
  sh('npx', [
    '--no-install',
    WRANGLER,
    'r2',
    'object',
    'put',
    `hidara-updates/${name}`,
    '--file',
    `"${file}"`,
    '--content-type',
    type,
    '--remote'
  ])
put(apk, apkName, 'application/vnd.android.package-archive')
put(feedFile, 'android.json', 'application/json')

let github = false
try {
  sh('gh', ['repo', 'view', GITHUB, '--json', 'name'])
  github = true
} catch {
  console.log(`SKIP  GitHub: ${GITHUB} doesn't exist yet, so the fallback feed isn't there`)
}
if (github) {
  // The source of exactly this build, as GPL-3.0 asks: the android/ folder's history, pushed as main
  sh('git', ['subtree', 'split', '--prefix=android', '-b', 'public-android'])
  sh('git', ['push', `https://github.com/${GITHUB}.git`, 'public-android:refs/heads/main'])
  const body = notes.items.map((i) => `- **${i.title}**: ${i.text}`).join('\n')
  const bodyFile = path.join(out, 'notes.md')
  fs.writeFileSync(bodyFile, body + '\n')
  sh('gh', [
    'release',
    'create',
    `v${versionName}`,
    '--repo',
    GITHUB,
    '--title',
    `"hidara ${versionName}${beta ? ' beta' : ''}"`,
    '--notes-file',
    `"${bodyFile}"`,
    `"${apk}"`,
    `"${feedFile}"`
  ])
}

// ------------------------------------------------------------ check
;(async () => {
  const feeds = { cloudflare: `${SERVER}/android.json` }
  if (github) feeds.github = `https://github.com/${GITHUB}/releases/latest/download/android.json`
  let ok = true
  for (const [name, url] of Object.entries(feeds)) {
    const shown = await fetch(url, { cache: 'no-store' })
      .then((r) => r.json())
      .then(
        (j) => j.versionName,
        () => 'nothing'
      )
    console.log(`${shown === versionName ? 'PASS' : 'FAIL'}  ${name} feed says ${shown}`)
    ok &&= shown === versionName
  }
  const head = await fetch(`${SERVER}/${apkName}`, { method: 'HEAD' }).catch(() => null)
  const size = Number(head?.headers.get('content-length') ?? 0)
  console.log(
    `${size === bytes.length ? 'PASS' : 'FAIL'}  update server APK is ${size} bytes (built: ${bytes.length})`
  )
  process.exit(ok && size === bytes.length ? 0 : 1)
})()
