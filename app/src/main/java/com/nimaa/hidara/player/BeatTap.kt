package com.nimaa.hidara.player

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.sqrt

/**
 * Listens to the decoded audio on its way to the speaker and finds the bass
 * hits: low frequencies (one-pole low-pass at ~150 Hz) whose energy jumps well
 * above their recent average. A hit is queued with the time it was decoded;
 * the player fires it once the audio has actually reached the speaker, which
 * drives the beat haptics and the cover's pulse.
 */
@UnstableApi
class BeatTap : TeeAudioProcessor.AudioBufferSink {
    @Volatile private var sampleRate = 44_100
    @Volatile private var channels = 2
    @Volatile private var encoding = C.ENCODING_PCM_16BIT
    private var low = 0.0
    private var average = 0.0
    private var lastHitAt = 0L

    /** Bass level 0..1, smoothed, as last decoded. */
    @Volatile var level = 0f
        private set

    /** Wall-clock times (ms) of decoded hits, waiting to be heard. */
    val hits = ConcurrentLinkedQueue<Long>()

    /** When the first buffer after the last flush was decoded; for measuring output latency. */
    @Volatile var firstBufferAt = 0L
        private set

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        sampleRate = sampleRateHz
        channels = channelCount
        this.encoding = encoding
        hits.clear()
        firstBufferAt = 0L
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        val now = SystemClock.elapsedRealtime()
        if (firstBufferAt == 0L) firstBufferAt = now
        val data = buffer.duplicate().order(ByteOrder.nativeOrder())
        val alpha = 2 * PI * CUTOFF_HZ / sampleRate
        var sum = 0.0
        var frames = 0
        when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                val shorts = data.asShortBuffer()
                while (shorts.remaining() >= channels) {
                    var mono = 0.0
                    repeat(channels) { mono += shorts.get() / 32768.0 }
                    low += alpha * (mono / channels - low)
                    sum += low * low
                    frames++
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                val floats = data.asFloatBuffer()
                while (floats.remaining() >= channels) {
                    var mono = 0.0
                    repeat(channels) { mono += floats.get() }
                    low += alpha * (mono / channels - low)
                    sum += low * low
                    frames++
                }
            }
            else -> return
        }
        if (frames == 0) return
        val energy = sqrt(sum / frames)
        average = average * 0.96 + energy * 0.04
        level = (level * 0.6f + (energy * 6).toFloat().coerceIn(0f, 1f) * 0.4f)
        if (energy > average * HIT_RATIO && energy > MIN_ENERGY && now - lastHitAt > MIN_GAP_MS) {
            lastHitAt = now
            hits += now
            while (hits.size > 32) hits.poll()
        }
    }

    companion object {
        private const val CUTOFF_HZ = 150.0
        private const val HIT_RATIO = 1.55
        private const val MIN_ENERGY = 0.035
        private const val MIN_GAP_MS = 260L
    }
}
