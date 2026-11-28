package com.nimaa.hidara.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import com.nimaa.hidara.data.Prefs

/**
 * Android's built-in effects on the player's audio session: equalizer, bass
 * boost, stereo widening, and a loudness boost used by volume levelling for
 * quiet songs. Phones differ in what they offer, so each effect is optional
 * and a failure only switches that effect off.
 */
class AudioEffects(sessionId: Int) {
    private val equalizer = runCatching { Equalizer(0, sessionId) }.getOrNull()
    private val bass = runCatching { BassBoost(0, sessionId) }.getOrNull()
    private val widen = runCatching { Virtualizer(0, sessionId) }.getOrNull()
    private val loudness = runCatching { LoudnessEnhancer(sessionId) }.getOrNull()

    val info: EqualizerInfo? = equalizer?.let { eq ->
        runCatching {
            val range = eq.bandLevelRange
            EqualizerInfo(
                bandsHz = (0 until eq.numberOfBands).map { eq.getCenterFreq(it.toShort()) / 1000 },
                minMb = range[0].toInt(),
                maxMb = range[1].toInt(),
                presets = listOf("Flat") + (0 until eq.numberOfPresets).map { eq.getPresetName(it.toShort()) } + "Custom",
            )
        }.getOrNull()
    }

    fun apply(prefs: Prefs) {
        equalizer?.let { eq ->
            runCatching {
                eq.enabled = prefs.eqEnabled
                if (prefs.eqEnabled) {
                    val presetIndex = info?.presets?.indexOf(prefs.eqPreset) ?: -1
                    when {
                        prefs.eqPreset == "Custom" || presetIndex <= 0 -> {
                            val levels = prefs.eqBands.split(',').mapNotNull { it.trim().toIntOrNull() }
                            for (band in 0 until eq.numberOfBands) {
                                val level = if (prefs.eqPreset == "Flat") 0 else levels.getOrElse(band) { 0 }
                                eq.setBandLevel(band.toShort(), level.toShort())
                            }
                        }
                        else -> eq.usePreset((presetIndex - 1).toShort())
                    }
                }
            }
        }
        bass?.let { b ->
            runCatching {
                b.enabled = prefs.bassBoost > 0
                if (b.strengthSupported && prefs.bassBoost > 0) b.setStrength((prefs.bassBoost * 10).toShort())
            }
        }
        widen?.let { v ->
            runCatching {
                v.enabled = prefs.widen > 0
                if (v.strengthSupported && prefs.widen > 0) v.setStrength((prefs.widen * 10).toShort())
            }
        }
    }

    /** Current band levels (millibels), e.g. after a preset was chosen. */
    fun bandLevels(): List<Int> = equalizer?.let { eq ->
        runCatching { (0 until eq.numberOfBands).map { eq.getBandLevel(it.toShort()).toInt() } }.getOrNull()
    }.orEmpty()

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
        listOf(equalizer, bass, widen, loudness).forEach { runCatching { it?.release() } }
    }
}
