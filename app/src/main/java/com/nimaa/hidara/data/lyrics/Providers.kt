package com.nimaa.hidara.data.lyrics

/*
 * The lyric providers beyond LRCLIB and YouTube Music. Which hosts to ask, and
 * how each answers, follows BitChord (github.com/kushagrasinghx/BitChord,
 * GPL-3.0), which leans on the same community services:
 *
 *  - BetterLyrics: Apple Music's own TTML, word by word, keyed on name and length.
 *  - LyricsPlus: the YouLy+ backend (Apple, QQ, Musixmatch), syllable timed, on
 *    volunteer mirrors that come and go, so every mirror is asked at once.
 *  - KuGou: line timed, a big catalogue with many tracks the others lack.
 *  - Unison: contributed by listeners; thin, but sometimes the only one.
 *  - SimpMusic: matched on the YouTube video id, so never the wrong edit.
 *
 * Every answer is turned into LRC text (with <mm:ss.xx> word stamps when the
 * source has word timing), so the cache and Lrc.parse work the same whichever
 * source it came from.
 */

import java.io.StringReader
import java.util.Base64
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource

/** What a song is called, cleaned for a lyrics search. */
data class LyricsQuery(val title: String, val artist: String, val album: String?, val durationMs: Long?, val videoId: String?)

/** A provider's answer: LRC text when it was timed, plain text when not. */
data class Found(val text: String, val synced: Boolean)

/** Shared plumbing: a short deadline, since a lyric that arrives after the chorus is no use. */
class LyricsHttp(base: OkHttpClient, private val agent: String) {
    private val client = base.newBuilder()
        .callTimeout(7, TimeUnit.SECONDS)
        .connectTimeout(4, TimeUnit.SECONDS)
        .build()

    fun get(url: String): String? = runCatching {
        val request = Request.Builder().url(url).header("User-Agent", agent).header("Accept", "application/json").build()
        client.newCall(request).execute().use { if (it.isSuccessful) it.body.string() else null }
    }.getOrNull()
}

private val json = Json { ignoreUnknownKeys = true; isLenient = true }

private fun parseJson(body: String?): JsonElement? = body?.let { runCatching { json.parseToJsonElement(it) }.getOrNull() }

private operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)
private val JsonElement?.string: String? get() = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
private val JsonElement?.long: Long? get() = (this as? JsonPrimitive)?.longOrNull ?: (this as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.toLong()

/** A timed word, before it's written out as LRC. */
data class TimedWord(val text: String, val start: Long, val end: Long)

/** A timed line: its words when the source had them, or just its text. */
data class TimedLine(val start: Long, val text: String, val words: List<TimedWord> = emptyList())

object LrcWriter {
    fun stamp(ms: Long): String {
        val t = ms.coerceAtLeast(0)
        return "%02d:%02d.%02d".format(t / 60_000, (t / 1000) % 60, (t % 1000) / 10)
    }

    /** Lines as LRC: "[mm:ss.xx]<mm:ss.xx>word <mm:ss.xx>word", or plain line stamps when untimed. */
    fun write(lines: List<TimedLine>): String = lines.sortedBy { it.start }.joinToString("\n") { line ->
        if (line.words.isEmpty()) "[${stamp(line.start)}]${line.text}"
        else "[${stamp(line.start)}]" + line.words.joinToString(" ") { "<${stamp(it.start)}>${it.text}" }
    }
}

/** Apple Music's word-timed TTML, as LRC lines. Background vocals and translations are left out. */
object Ttml {
    fun parse(ttml: String): List<TimedLine> = runCatching {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            // From a third-party host: resolve nothing the document asks for. Each is optional per parser.
            listOf(
                "http://apache.org/xml/features/disallow-doctype-decl" to true,
                "http://xml.org/sax/features/external-general-entities" to false,
                "http://xml.org/sax/features/external-parameter-entities" to false,
                XMLConstants.FEATURE_SECURE_PROCESSING to true,
            ).forEach { (feature, value) -> runCatching { setFeature(feature, value) } }
            runCatching { isExpandEntityReferences = false }
        }
        val document = factory.newDocumentBuilder().parse(InputSource(StringReader(ttml)))
        val paragraphs = document.getElementsByTagName("p")
        (0 until paragraphs.length).mapNotNull { i -> line(paragraphs.item(i) as? Element ?: return@mapNotNull null) }
            .sortedBy { it.start }
    }.getOrDefault(emptyList())

    private fun Element.attr(name: String): String {
        getAttribute(name).takeIf { it.isNotEmpty() }?.let { return it }
        val local = name.substringAfter(':')
        val all = attributes ?: return ""
        for (i in 0 until all.length) {
            val a = all.item(i) ?: continue
            if (a.nodeName == name || a.nodeName == local || a.localName == local) return a.nodeValue.orEmpty()
        }
        return ""
    }

    private sealed interface Piece {
        data class Text(val text: String) : Piece
        data class Timed(val text: String, val start: Long, val end: Long) : Piece
    }

    private fun line(p: Element): TimedLine? {
        val pieces = mutableListOf<Piece>()
        collect(p, pieces)
        val words = words(pieces)
        val begin = time(p.getAttribute("begin"))
        if (words.isEmpty()) {
            val text = p.textContent?.trim().orEmpty()
            if (text.isEmpty() || begin == null) return null
            return TimedLine(begin, text)
        }
        return TimedLine(minOf(begin ?: words.first().start, words.first().start), words.joinToString(" ") { it.text }, words)
    }

    private fun collect(node: Node, out: MutableList<Piece>) {
        val children = node.childNodes
        for (i in 0 until children.length) {
            when (val child = children.item(i)) {
                is Element -> {
                    val role = child.attr("ttm:role")
                    // Translations, romanisation and the answering voice aren't this line's words
                    if (role == "x-translation" || role == "x-roman" || role == "x-bg") continue
                    val begin = time(child.getAttribute("begin"))
                    val end = time(child.getAttribute("end"))
                    if (begin != null && end != null && !timedChild(child)) out += Piece.Timed(child.textContent.orEmpty(), begin, end)
                    else collect(child, out)
                }
                else -> if (child.nodeType == Node.TEXT_NODE) child.textContent?.takeIf { it.isNotEmpty() }?.let { out += Piece.Text(it) }
            }
        }
    }

    private fun timedChild(e: Element): Boolean {
        val children = e.childNodes
        for (i in 0 until children.length) {
            val c = children.item(i) as? Element ?: continue
            if (c.getAttribute("begin").isNotEmpty() || timedChild(c)) return true
        }
        return false
    }

    /** Syllables glued into words: whitespace, not the span edge, ends a word ("e" + "nough"). */
    private fun words(pieces: List<Piece>): List<TimedWord> {
        val out = mutableListOf<TimedWord>()
        val current = StringBuilder()
        var start = 0L
        var end = 0L
        var timed = false
        fun flush() {
            val text = current.toString().trim()
            current.setLength(0)
            if (text.isNotEmpty() && timed) out += TimedWord(text, start, end)
            timed = false
        }
        for (piece in pieces) when (piece) {
            is Piece.Text -> if (piece.text.isBlank()) flush() else if (timed) current.append(piece.text.trim())
            is Piece.Timed -> {
                if (piece.text.isBlank()) continue
                if (piece.text.first().isWhitespace()) flush()
                if (current.isEmpty()) start = piece.start
                current.append(piece.text.trim())
                end = piece.end
                timed = true
                if (piece.text.last().isWhitespace()) flush()
            }
        }
        flush()
        return out
    }

    /** 27.395, 1:05.20, 1:02:03.4, 500ms or 2.5s, in milliseconds. */
    fun time(value: String?): Long? {
        val raw = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (raw.endsWith("ms")) return raw.dropLast(2).toDoubleOrNull()?.toLong()
        val parts = raw.removeSuffix("s").split(':').map { it.toDoubleOrNull() ?: return null }
        val seconds = when (parts.size) {
            1 -> parts[0]
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> return null
        }
        return (seconds * 1000).toLong()
    }
}

/** Glues timed syllables into words, the source's own spaces marking where words end. */
private fun syllablesToWords(syllables: List<TimedWord>): List<TimedWord> {
    val out = mutableListOf<TimedWord>()
    val current = StringBuilder()
    var start = 0L
    var end = 0L
    fun flush() {
        val text = current.toString().trim()
        if (text.isNotEmpty()) out += TimedWord(text, start, end)
        current.setLength(0)
    }
    for (s in syllables) {
        if (s.text.isBlank()) { flush(); continue }
        if (s.text.first().isWhitespace()) flush()
        if (current.isEmpty()) start = s.start
        current.append(s.text.trim())
        end = s.end
        if (s.text.last().isWhitespace()) flush()
    }
    flush()
    return out
}

/** What a body of text turned out to be: TTML, LRC (word stamped or not), or plain words. */
internal fun classify(text: String): Found? {
    val content = text.replace("﻿", "").trim().let {
        if (it.contains("&lt;tt", ignoreCase = true)) it.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&") else it
    }
    if (content.isBlank()) return null
    if (Regex("""<tt[\s>]""", RegexOption.IGNORE_CASE).containsMatchIn(content)) {
        val lines = Ttml.parse(content)
        return if (lines.isEmpty()) null else Found(LrcWriter.write(lines), true)
    }
    if (Regex("""^\[\d{1,3}:\d{1,2}""", RegexOption.MULTILINE).containsMatchIn(content)) {
        return Found(decodeEntities(content), true)
    }
    if (content.trimStart().startsWith("<")) return null
    return Found(content, false)
}

internal fun decodeEntities(text: String): String = text
    .replace(Regex("&#x([0-9a-fA-F]+);")) { String(Character.toChars(it.groupValues[1].toInt(16))) }
    .replace(Regex("&#(\\d+);")) { String(Character.toChars(it.groupValues[1].toInt())) }
    .replace("&quot;", "\"").replace("&apos;", "'").replace("&#39;", "'")
    .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")

/** BetterLyrics: Apple Music TTML for a name and length, no key or login. */
class BetterLyrics(private val http: LyricsHttp) {
    suspend fun find(q: LyricsQuery): Found? = withContext(Dispatchers.IO) {
        val url = "https://lyrics-api.boidu.dev/getLyrics".toHttpUrl().newBuilder()
            .addQueryParameter("s", q.title)
            .addQueryParameter("a", q.artist)
            .apply {
                q.durationMs?.div(1000)?.takeIf { it > 0 }?.let { addQueryParameter("d", it.toString()) }
                q.album?.takeIf { it.isNotBlank() }?.let { addQueryParameter("al", it) }
            }.build()
        val body = http.get(url.toString()) ?: return@withContext null
        val root = parseJson(body)
        val ttml = root["ttml"].string ?: root["lyrics"].string ?: if (root == null) body else null
        ttml?.let { classify(it) }?.takeIf { it.synced }
    }
}

/** LyricsPlus: every mirror at once, the first real answer wins, and the winner is asked first next time. */
class LyricsPlus(private val http: LyricsHttp) {
    private val mirrors = listOf(
        "https://lyricsplus.prjktla.my.id",
        "https://lyricsplus.atomix.one",
        "https://lyricsplus.binimum.org",
        "https://lyricsplus.prjktla.workers.dev",
        "https://lyricsplus-seven.vercel.app",
        "https://lyrics-plus-backend.vercel.app",
    )
    private val lastGood = AtomicReference<String?>(null)

    suspend fun find(q: LyricsQuery): Found? = coroutineScope {
        val hosts = lastGood.get()?.let { good -> listOf(good) + mirrors.filter { it != good } } ?: mirrors
        val pending = hosts.map { host -> host to async(Dispatchers.IO) { fetch(host, q) } }.toMutableList()
        try {
            while (pending.isNotEmpty()) {
                val (host, found) = select { pending.forEach { (host, job) -> job.onAwait { host to it } } }
                pending.removeAll { it.first == host }
                if (found != null) {
                    lastGood.set(host)
                    return@coroutineScope found
                }
            }
            null
        } finally {
            pending.forEach { it.second.cancel() }
        }
    }

    private fun fetch(host: String, q: LyricsQuery): Found? {
        val url = "$host/v2/lyrics/get".toHttpUrl().newBuilder()
            .addQueryParameter("title", q.title)
            .addQueryParameter("artist", q.artist)
            .apply {
                q.durationMs?.div(1000)?.takeIf { it > 0 }?.let { addQueryParameter("duration", it.toString()) }
                q.album?.takeIf { it.isNotBlank() }?.let { addQueryParameter("album", it) }
            }.build()
        val root = parseJson(http.get(url.toString())) ?: return null
        val lines = (root["lyrics"] as? JsonArray).orEmpty().mapNotNull { line ->
            val start = line["time"].long ?: return@mapNotNull null
            val syllables = (line["syllabus"] as? JsonArray).orEmpty().mapNotNull { s ->
                val text = s["text"].string ?: return@mapNotNull null
                val t = s["time"].long ?: return@mapNotNull null
                TimedWord(text, t, t + (s["duration"].long ?: 0))
            }
            val words = syllablesToWords(syllables)
            when {
                words.isNotEmpty() -> TimedLine(minOf(start, words.first().start), words.joinToString(" ") { it.text }, words)
                !line["text"].string.isNullOrBlank() -> TimedLine(start, line["text"].string!!.trim())
                else -> null
            }
        }
        if (lines.none { it.text.isNotBlank() }) return null
        // Line-synced answers come back stamped zero when the source has no timing at all
        if (lines.all { it.start == 0L }) return Found(lines.joinToString("\n") { it.text }, false)
        return Found(LrcWriter.write(lines), true)
    }
}

/** KuGou: find the recording's hash, find lyrics for it, download them (base64 LRC). */
class KuGou(private val http: LyricsHttp) {
    suspend fun find(q: LyricsQuery): Found? = withContext(Dispatchers.IO) {
        val keyword = "${q.title.stripBrackets()} - ${q.artist.stripBrackets()}"
        val seconds = ((q.durationMs ?: 0) / 1000).toInt()
        val candidate = songHashes(keyword, seconds).firstNotNullOfOrNull { candidates(hash = it).firstOrNull() }
            ?: candidates(keyword = keyword, seconds = seconds).firstOrNull()
            ?: return@withContext null
        download(candidate.first, candidate.second)?.let { Found(it, true) }
    }

    private fun songHashes(keyword: String, seconds: Int): List<String> {
        val url = "https://mobileservice.kugou.com/api/v3/search/song".toHttpUrl().newBuilder()
            .addQueryParameter("version", "9108").addQueryParameter("plat", "0")
            .addQueryParameter("pagesize", "8").addQueryParameter("showtype", "0")
            .addQueryParameter("keyword", keyword).build()
        val info = (parseJson(http.get(url.toString()))["data"]["info"] as? JsonArray).orEmpty()
        return info.mapNotNull { item ->
            val hash = item["hash"].string ?: return@mapNotNull null
            val duration = (item["duration"] as? JsonPrimitive)?.intOrNull ?: -1
            if (seconds > 0 && abs(duration - seconds) > 8) null else hash to abs(duration - seconds)
        }.sortedBy { it.second }.map { it.first }
    }

    private fun candidates(hash: String? = null, keyword: String? = null, seconds: Int = 0): List<Pair<String, String>> {
        val builder = "https://lyrics.kugou.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("ver", "1").addQueryParameter("man", "yes").addQueryParameter("client", "pc")
        if (hash != null) builder.addQueryParameter("hash", hash)
        else if (keyword != null) {
            builder.addQueryParameter("keyword", keyword)
            if (seconds > 0) builder.addQueryParameter("duration", (seconds * 1000).toString())
        } else return emptyList()
        return (parseJson(http.get(builder.build().toString()))["candidates"] as? JsonArray).orEmpty().mapNotNull {
            val id = it["id"].string ?: return@mapNotNull null
            val key = it["accesskey"].string ?: return@mapNotNull null
            id to key
        }
    }

    private fun download(id: String, key: String): String? {
        val url = "https://lyrics.kugou.com/download".toHttpUrl().newBuilder()
            .addQueryParameter("fmt", "lrc").addQueryParameter("charset", "utf8").addQueryParameter("client", "pc")
            .addQueryParameter("ver", "1").addQueryParameter("id", id).addQueryParameter("accesskey", key).build()
        val content = parseJson(http.get(url.toString()))["content"].string ?: return null
        val lrc = runCatching { Base64.getDecoder().decode(content).toString(Charsets.UTF_8) }.getOrNull() ?: return null
        return stripCredits(lrc).takeIf { it.isNotBlank() && !isInstrumentalNotice(it) }
    }

    private fun String.stripBrackets() = replace(Regex("""[(（].*?[)）]"""), "").trim().ifBlank { this }

    companion object {
        private val STAMPED = Regex("""\[\d{2}:\d{2}\.\d{2,3}].*""")
        private val CREDIT = Regex(""".+][^\[]+[:：].+""")
        private val STAMP = Regex("""\[\d{2}:\d{2}\.\d{2,3}]""")

        /** Songwriter, composer and arranger lines at either end aren't sung; cut them (within 30 lines of each end). */
        fun stripCredits(lrc: String): String {
            val lines = lrc.lineSequence().filter { STAMPED.matches(it) }.toList()
            if (lines.isEmpty()) return ""
            // Never more than the first or last third, so a short file can't lose its words
            val head = (minOf(30, lines.size / 3) downTo 0).firstOrNull { CREDIT.matches(lines[it]) }?.plus(1) ?: 0
            val body = lines.drop(head)
            if (body.isEmpty()) return ""
            val tail = (0..minOf(30, body.size / 3)).firstOrNull { CREDIT.matches(body[body.lastIndex - it]) }?.plus(1) ?: 0
            return body.dropLast(tail).joinToString("\n")
        }

        /** KuGou answers "纯音乐，请欣赏" (instrumental, enjoy) for songs it has no words for. */
        fun isInstrumentalNotice(lrc: String): Boolean {
            val sung = lrc.lineSequence().map { it.replace(STAMP, "").trim() }.filter { it.isNotEmpty() }.toList()
            return sung.isNotEmpty() && sung.all { Regex("纯音乐.*欣赏").containsMatchIn(it) }
        }
    }
}

/** Unison: listener-contributed lyrics, as TTML, LRC or plain text. */
class Unison(private val http: LyricsHttp) {
    suspend fun find(q: LyricsQuery): Found? = withContext(Dispatchers.IO) {
        val url = "https://unison.boidu.dev/lyrics".toHttpUrl().newBuilder()
            .addQueryParameter("song", q.title)
            .addQueryParameter("artist", q.artist)
            .apply {
                q.album?.takeIf { it.isNotBlank() }?.let { addQueryParameter("album", it) }
                q.durationMs?.div(1000)?.takeIf { it > 0 }?.let { addQueryParameter("duration", it.toString()) }
            }.build()
        val root = parseJson(http.get(url.toString())) ?: return@withContext null
        if (root["success"].string != "true") return@withContext null
        val data = root["data"]
        val text = data["lyrics"].string?.takeIf { it.isNotBlank() } ?: return@withContext null
        if (data["syncType"].string.equals("plain", ignoreCase = true)) Found(text, false) else classify(text)
    }
}

/** SimpMusic: keyed on the YouTube video, so it can't hand back another edit's words. */
class SimpMusic(private val http: LyricsHttp) {
    suspend fun find(q: LyricsQuery): Found? = withContext(Dispatchers.IO) {
        val video = q.videoId?.takeIf { it.isNotBlank() } ?: return@withContext null
        val root = parseJson(http.get("https://api-lyrics.simpmusic.org/v1/$video")) ?: return@withContext null
        if (root["success"].string != "true") return@withContext null
        val seconds = ((q.durationMs ?: 0) / 1000).toInt()
        val track = (root["data"] as? JsonArray).orEmpty()
            .filter { seconds <= 0 || abs(((it["duration"] as? JsonPrimitive)?.intOrNull ?: 0) - seconds) <= 10 }
            .minByOrNull { abs(((it["duration"] as? JsonPrimitive)?.intOrNull ?: 0) - seconds) }
            ?: return@withContext null
        track["richSyncLyrics"].string?.takeIf { it.isNotBlank() }?.let { classify(it) }?.takeIf { it.synced }
            ?: track["syncedLyrics"].string?.takeIf { it.isNotBlank() }?.let { Found(decodeEntities(it), true) }
            ?: track["plainLyrics"].string?.takeIf { it.isNotBlank() }?.let { Found(it, false) }
    }
}
