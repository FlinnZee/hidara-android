package com.nimaa.hidara.player

import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import com.nimaa.hidara.data.Prefs

/**
 * The two effects that come from Android itself, on the player's audio
 * session: stereo widening, and the loudness boost volume levelling uses for
 * quiet songs. Equalizer, bass, drive and reverb are hidara's own
 * ([FxProcessor]), so they sound the same on every phone and as on desktop.
 * Phones differ in what they offer, so a failure only switches that effect off.
 */
class AudioEffects(sessionId: Int) {
    private val widen = runCatching { Virtualizer(0, sessionId) }.getOrNull()
    private val loudness = runCatching { LoudnessEnhancer(sessionId) }.getOrNull()

    fun apply(prefs: Prefs) {
        widen?.let { v ->
            runCatching {
                v.enabled = prefs.widen > 0
                if (v.strengthSupported && prefs.widen > 0) v.setStrength((prefs.widen * 10).toShort())
            }
        }
    }

    /** Boost for volume levelling, in millibels; 0 switches it off. */
    fun boost(millibels: Int) {
        loudness?.let { l ->
            runCatching {
                l.setTargetGain(millibels.coerceAtLeast(0))
                l.enabled = millibels > 0
            }
        }
    }

    fun release() {
        listOf(widen, loudness).forEach { runCatching { it?.release() } }
    }
}
