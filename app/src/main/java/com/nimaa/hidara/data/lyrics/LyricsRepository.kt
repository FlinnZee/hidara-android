package com.nimaa.hidara.data.lyrics

import com.nimaa.hidara.BuildConfig
import com.nimaa.hidara.data.LyricsSource
import com.nimaa.hidara.data.db.LyricsDao
import com.nimaa.hidara.data.db.LyricsEntity
import com.nimaa.hidara.data.innertube.YouTubeMusic
import com.nimaa.hidara.data.model.Song
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Lyrics from LRCLIB (timed, free, no key) and from YouTube Music (plain,
 * from LyricFind), cached in the database so they work offline. A miss is
 * remembered for a week so a song without lyrics isn't asked about each time.
 */
class LyricsRepository(
    private val http: OkHttpClient,
    private val music: YouTubeMusic,
    private val dao: LyricsDao,
) {
    data class Result(val lyrics: Lyrics, val offsetMs: Long)

    suspend fun get(song: Song, preference: LyricsSource, refresh: Boolean = false): Result {
        val cached = dao.get(song.id)
        if (!refresh && cached != null && (cached.source != "none" || System.currentTimeMillis() - cached.fetchedAt < WEEK)) {
            return Result(toLyrics(cached, song), cached.offsetMs)
        }
        val found = fetch(song, preference)
        store(song.id, found, cached?.offsetMs ?: 0)
        return Result(found, cached?.offsetMs ?: 0)
    }

    /** Fetch from one named source, for the source picker; kept only when it found something. */
    suspend fun from(song: Song, source: LyricsSource): Lyrics = when (source) {
        LyricsSource.Lrclib -> lrclib(song)
        LyricsSource.YouTube -> youtube(song)
        LyricsSource.Auto -> fetch(song, source)
    }.also { found ->
        if (found !is Lyrics.None) store(song.id, found, dao.get(song.id)?.offsetMs ?: 0)
    }

    private suspend fun store(songId: String, found: Lyrics, offsetMs: Long) = dao.put(
        LyricsEntity(
            songId = songId,
            source = found.source,
            text = when (found) {
                is Lyrics.Synced -> found.raw
                is Lyrics.Plain -> found.text
                is Lyrics.None -> null
            },
            synced = found is Lyrics.Synced,
            fetchedAt = System.currentTimeMillis(),
            offsetMs = offsetMs,
        ),
    )

    suspend fun setOffset(songId: String, offsetMs: Long) = dao.setOffset(songId, offsetMs)

    private suspend fun fetch(song: Song, preference: LyricsSource): Lyrics = when (preference) {
        LyricsSource.YouTube -> youtube(song).takeIf { it !is Lyrics.None } ?: lrclib(song)
        else -> lrclib(song).let { found ->
            if (found is Lyrics.Synced) found
            else youtube(song).takeIf { it !is Lyrics.None } ?: found
        }
    }

    private fun toLyrics(entity: LyricsEntity, song: Song): Lyrics {
        val text = entity.text ?: return Lyrics.None()
        return if (entity.synced) {
            val (lines, wordLevel) = Lrc.parse(text, song.durationMs)
            Lyrics.Synced(lines, wordLevel, entity.source, text)
        } else {
            Lyrics.Plain(text, entity.source)
        }
    }

    private suspend fun lrclib(song: Song): Lyrics = withContext(Dispatchers.IO) {
        val title = Lrc.cleanTitle(song.title)
        val artist = song.artists.firstOrNull()?.name ?: return@withContext Lyrics.None()
        val seconds = song.durationMs?.div(1000)
        val exact = "$LRCLIB/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", title)
            .addQueryParameter("artist_name", artist)
            .apply {
                song.album?.title?.let { addQueryParameter("album_name", it) }
                seconds?.let { addQueryParameter("duration", it.toString()) }
            }.build()
        getJson(exact.toString())?.let { record ->
            record(song, record as? JsonObject)?.let { return@withContext it }
        }
        val search = "$LRCLIB/search".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", title)
            .addQueryParameter("artist_name", artist)
            .build()
        val results = (getJson(search.toString()) as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val ranked = results
            .filter { r ->
                val d = r["duration"]?.jsonPrimitive?.doubleOrNull
                seconds == null || d == null || abs(d - seconds) <= 5
            }
            .sortedByDescending { it["syncedLyrics"]?.jsonPrimitive?.contentOrNull != null }
        ranked.firstNotNullOfOrNull { record(song, it) } ?: Lyrics.None()
    }

    private fun record(song: Song, record: JsonObject?): Lyrics? {
        record ?: return null
        if (record["instrumental"]?.jsonPrimitive?.contentOrNull == "true") return null
        val synced = record["syncedLyrics"]?.jsonPrimitive?.contentOrNull
        if (!synced.isNullOrBlank()) {
            val (lines, wordLevel) = Lrc.parse(synced, song.durationMs)
            if (lines.isNotEmpty()) return Lyrics.Synced(lines, wordLevel, "lrclib", synced)
        }
        val plain = record["plainLyrics"]?.jsonPrimitive?.contentOrNull
        return if (plain.isNullOrBlank()) null else Lyrics.Plain(plain, "lrclib")
    }

    private suspend fun youtube(song: Song): Lyrics {
        if (song.isLocalFile) return Lyrics.None()
        return runCatching {
            val id = music.next(song.id).lyricsBrowseId ?: return Lyrics.None()
            val (text, _) = music.lyrics(id) ?: return Lyrics.None()
            Lyrics.Plain(text, "youtube")
        }.getOrElse { Lyrics.None() }
    }

    private fun getJson(url: String): JsonElement? = runCatching {
        val request = Request.Builder().url(url)
            .header("User-Agent", "hidara/${BuildConfig.VERSION_NAME} (Android; https://hidara.pages.dev)")
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) null else Json.parseToJsonElement(response.body.string())
        }
    }.getOrNull()

    companion object {
        private const val LRCLIB = "https://lrclib.net/api"
        private const val WEEK = 7 * 24 * 3600_000L
    }
}
