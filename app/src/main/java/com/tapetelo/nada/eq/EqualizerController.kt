package com.tapetelo.nada.eq

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer

/** Info about one equalizer band. */
data class EqBand(
    val index: Short,
    val centerFreqHz: Int,
    val levelMilliBel: Short
)

/**
 * Wraps the Android audio effects ([Equalizer], [BassBoost], [Virtualizer])
 * attached to the player's audio session.
 *
 * Every call is guarded: devices without a working audio-effects stack
 * simply report [isAvailable] = false and the UI shows a friendly message.
 */
class EqualizerController {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null

    var isAvailable: Boolean = false
        private set

    var bandLevelRange: IntRange = -1500..1500
        private set

    var presetNames: List<String> = emptyList()
        private set

    var currentPreset: Short = 0
        private set

    /** Attach effects to [audioSessionId]. Safe to call repeatedly. */
    fun attach(audioSessionId: Int) {
        if (audioSessionId == 0) {
            isAvailable = false
            return
        }
        release()
        try {
            val eq = Equalizer(0, audioSessionId)
            eq.enabled = true
            equalizer = eq
            val range = eq.bandLevelRange
            bandLevelRange = range[0].toInt()..range[1].toInt()
            presetNames = (0 until eq.numberOfPresets).map { eq.getPresetName(it.toShort()) }
            currentPreset = eq.currentPreset
            isAvailable = true
        } catch (_: Exception) {
            equalizer = null
            isAvailable = false
        }
        try {
            bassBoost = BassBoost(0, audioSessionId).apply { enabled = true }
        } catch (_: Exception) {
            bassBoost = null
        }
        try {
            virtualizer = Virtualizer(0, audioSessionId).apply { enabled = true }
        } catch (_: Exception) {
            virtualizer = null
        }
    }

    /** Current bands with center frequencies and levels. */
    fun bands(): List<EqBand> {
        val eq = equalizer ?: return emptyList()
        return try {
            (0 until eq.numberOfBands).map { i ->
                val band = i.toShort()
                EqBand(
                    index = band,
                    centerFreqHz = eq.getCenterFreq(band) / 1000,
                    levelMilliBel = eq.getBandLevel(band)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun setBandLevel(band: Short, levelMilliBel: Short) {
        try {
            equalizer?.setBandLevel(
                band,
                levelMilliBel.coerceIn(
                    bandLevelRange.first.toShort(),
                    bandLevelRange.last.toShort()
                )
            )
        } catch (_: Exception) {
            // ignore: effect stack may reject while session changes
        }
    }

    fun usePreset(preset: Short) {
        try {
            equalizer?.usePreset(preset)
            currentPreset = preset
        } catch (_: Exception) {
            // ignore
        }
    }

    val bassBoostAvailable: Boolean get() = bassBoost != null

    fun setBassBoost(enabled: Boolean, strength: Short) {
        try {
            bassBoost?.let {
                it.enabled = enabled
                if (enabled) it.setStrength(strength.coerceIn(0, 1000))
            }
        } catch (_: Exception) {
            // ignore
        }
    }

    val virtualizerAvailable: Boolean get() = virtualizer != null

    fun setVirtualizer(enabled: Boolean, strength: Short) {
        try {
            virtualizer?.let {
                it.enabled = enabled
                if (enabled) it.setStrength(strength.coerceIn(0, 1000))
            }
        } catch (_: Exception) {
            // ignore
        }
    }

    fun release() {
        try { equalizer?.release() } catch (_: Exception) { }
        try { bassBoost?.release() } catch (_: Exception) { }
        try { virtualizer?.release() } catch (_: Exception) { }
        equalizer = null
        bassBoost = null
        virtualizer = null
        isAvailable = false
    }
}
