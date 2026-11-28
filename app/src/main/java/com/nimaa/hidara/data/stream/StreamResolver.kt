package com.nimaa.hidara.data.stream

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo

/** NewPipeExtractor's network access, done with the app's OkHttp client. */
class NewPipeDownloader(private val client: OkHttpClient) : Downloader() {
    override fun execute(request: Request): Response {
        val body = request.dataToSend()?.toRequestBody()
            ?: if (request.httpMethod() == "POST") ByteArray(0).toRequestBody() else null
        val builder = okhttp3.Request.Builder()
            .url(request.url())
            .method(request.httpMethod(), body)
            .header("User-Agent", USER_AGENT)
        for ((name, values) in request.headers()) {
            builder.removeHeader(name)
            values.forEach { builder.addHeader(name, it) }
        }
        client.newCall(builder.build()).execute().use { response ->
            if (response.code == 429) throw ReCaptchaException("reCaptcha challenge requested", request.url())
            return Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                response.body.string(),
                response.request.url.toString(),
            )
        }
    }

    companion object {
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
    }
}

/** A playable audio URL for one song, and when YouTube stops honouring it. */
data class ResolvedStream(
    val videoId: String,
    val url: String,
    val mimeType: String,
    val bitrate: Int,
    val expiresAt: Long,
    val durationMs: Long,
)

enum class StreamQuality { High, Normal, DataSaver }

class StreamUnavailableException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Turns a YouTube video id into an audio stream URL with NewPipeExtractor,
 * which handles YouTube's signature and throttling ciphers. URLs are cached
 * until shortly before they expire.
 */
class StreamResolver(
    client: OkHttpClient,
    private val quality: () -> StreamQuality = { StreamQuality.High },
    private val downloadQuality: () -> StreamQuality = { StreamQuality.High },
) {
    private val cache = ConcurrentHashMap<String, ResolvedStream>()

    init {
        initNewPipe(client)
    }

    fun cached(videoId: String): ResolvedStream? =
        cache[videoId]?.takeIf { it.expiresAt - System.currentTimeMillis() > MARGIN_MS }

    fun forget(videoId: String) {
        cache.remove(videoId)
    }

    /** Blocking; call off the main thread (ExoPlayer's loader threads are fine). */
    fun resolveBlocking(videoId: String): ResolvedStream {
        cached(videoId)?.let { return it }
        return extract(videoId, quality()).also { cache[videoId] = it }
    }

    /** A fresh URL at the download quality; not cached, downloads ask once. */
    fun resolveForDownload(videoId: String): ResolvedStream = extract(videoId, downloadQuality())

    private fun extract(videoId: String, quality: StreamQuality): ResolvedStream {
        val info = try {
            StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
        } catch (e: Exception) {
            throw StreamUnavailableException("Couldn't get this song from YouTube: ${e.message}", e)
        }
        val stream = pick(info.audioStreams.filter { it.isUrl && it.content.isNotBlank() }, quality)
            ?: throw StreamUnavailableException("YouTube offered no audio for this song")
        val url = stream.content
        val expire = EXPIRE.find(url)?.groupValues?.get(1)?.toLongOrNull()?.times(1000)
            ?: (System.currentTimeMillis() + 5 * 3600_000L)
        return ResolvedStream(
            videoId = videoId,
            url = url,
            mimeType = stream.format?.mimeType ?: "audio/webm",
            bitrate = kbps(stream),
            expiresAt = expire,
            durationMs = info.duration * 1000,
        )
    }

    suspend fun resolve(videoId: String): ResolvedStream = withContext(Dispatchers.IO) { resolveBlocking(videoId) }

    private fun pick(streams: List<AudioStream>, quality: StreamQuality): AudioStream? {
        // Prefer the original-language track over dubbed ones, then sort by bitrate
        val original = streams.filter { it.audioTrackType == null || it.audioTrackType?.name == "ORIGINAL" }.ifEmpty { streams }
        val byRate = original.sortedBy { kbps(it) }
        return when (quality) {
            StreamQuality.High -> byRate.lastOrNull()
            StreamQuality.Normal -> byRate.lastOrNull { kbps(it) <= 140 } ?: byRate.firstOrNull()
            StreamQuality.DataSaver -> byRate.firstOrNull()
        }
    }

    /** NewPipe gives the average in kbit/s and the nominal rate in bit/s. */
    private fun kbps(stream: AudioStream): Int =
        if (stream.averageBitrate > 0) stream.averageBitrate else stream.bitrate / 1000

    companion object {
        private const val MARGIN_MS = 10 * 60_000L
        private val EXPIRE = Regex("""[?&]expire=(\d+)""")
        @Volatile private var initialised = false

        fun initNewPipe(client: OkHttpClient) {
            if (initialised) return
            synchronized(this) {
                if (initialised) return
                NewPipe.init(NewPipeDownloader(client), Localization("en", "US"))
                initialised = true
            }
        }
    }
}
