package com.tapetelo.nada.eq

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import com.tapetelo.nada.data.EqState
import com.tapetelo.nada.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.pow
import kotlin.math.roundToInt

/** Info about one equalizer band. */
data class EqBand(
    val index: Short,
    val centerFreqHz: Int,
    val levelMilliBel: Short
)

/**
 * App-level owner of the Android audio effects: Equalizer, BassBoost
 * and Virtualizer. (v1.3.7 briefly replaced BassBoost with a custom
 * DSP low-shelf in the ExoPlayer chain; it silenced playback when
 * enabled, so v1.3.8 restored the device BassBoost effect and drives
 * it with a stronger strength curve instead.)
 *
 * The effects live here — attached by [com.tapetelo.nada.PlaybackService]
 * to the player's audio session — and NOT in the Equalizer screen. The
 * screen only reads/writes [state] through this manager, so closing the
 * screen can never release the effects or turn the EQ off (that was the
 * v1.0.x bug: the sheet owned an EqualizerController and released it in
 * `onDispose`).
 *
 * Every change is persisted to DataStore immediately and re-applied
 * automatically whenever a new audio session id arrives.
 */
object AudioEffectsManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var repository: SettingsRepository? = null
    private var initialized = false
    private var stateLoaded = false

    private val _state = MutableStateFlow(EqState())
    val state: StateFlow<EqState> = _state.asStateFlow()

    private val _available = MutableStateFlow(false)
    val available: StateFlow<Boolean> = _available.asStateFlow()

    private val _bands = MutableStateFlow<List<EqBand>>(emptyList())
    val bands: StateFlow<List<EqBand>> = _bands.asStateFlow()

    private val _presetNames = MutableStateFlow<List<String>>(emptyList())
    val presetNames: StateFlow<List<String>> = _presetNames.asStateFlow()

    private val _bandLevelRange = MutableStateFlow(-1500..1500)
    val bandLevelRange: StateFlow<IntRange> = _bandLevelRange.asStateFlow()

    private val _bassAvailable = MutableStateFlow(false)
    val bassAvailable: StateFlow<Boolean> = _bassAvailable.asStateFlow()

    private val _virtualizerAvailable = MutableStateFlow(false)
    val virtualizerAvailable: StateFlow<Boolean> = _virtualizerAvailable.asStateFlow()

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var attachedSessionId = 0

    /**
     * Start loading the saved EQ state. Call once from the Application.
     * Safe to call repeatedly.
     */
    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val repo = SettingsRepository(context.applicationContext)
        repository = repo
        scope.launch {
            repo.eqState.collect { saved ->
                _state.value = saved
                stateLoaded = true
                applyStateToEffects()
            }
        }
    }

    /**
     * Attach the effects to [audioSessionId] and apply the saved state.
     * Called by PlaybackService when the player is created and whenever
     * the audio session id changes. Session id 0 is ignored (the valid
     * id arrives via the player's session-id callback).
     */
    @Synchronized
    fun attach(audioSessionId: Int) {
        if (audioSessionId == 0) return
        if (audioSessionId == attachedSessionId && equalizer != null) {
            applyStateToEffects()
            return
        }
        releaseEffects()
        attachedSessionId = audioSessionId

        try {
            val eq = Equalizer(0, audioSessionId)
            equalizer = eq
            val range = eq.bandLevelRange
            _bandLevelRange.value = range[0].toInt()..range[1].toInt()
            _presetNames.value =
                (0 until eq.numberOfPresets).map { eq.getPresetName(it.toShort()) }
            _available.value = true
        } catch (_: Exception) {
            equalizer = null
            _available.value = false
        }
        try {
            bassBoost = BassBoost(0, audioSessionId)
            _bassAvailable.value = true
        } catch (_: Exception) {
            bassBoost = null
            _bassAvailable.value = false
        }
        try {
            virtualizer = Virtualizer(0, audioSessionId)
            _virtualizerAvailable.value = true
        } catch (_: Exception) {
            virtualizer = null
            _virtualizerAvailable.value = false
        }

        // First run ever: adopt the device's current preset/levels as the
        // starting state so the UI reflects reality, then persist them.
        val current = _state.value
        if (stateLoaded && current.bandLevels.isEmpty() && current.presetIndex < 0) {
            adoptDeviceDefaults()
        }
        applyStateToEffects()
    }

    /**
     * Release the effects. Only PlaybackService calls this, from its
     * onDestroy — never from the UI.
     */
    @Synchronized
    fun release() {
        releaseEffects()
        attachedSessionId = 0
        _available.value = false
        _bassAvailable.value = false
        _virtualizerAvailable.value = false
        _bands.value = emptyList()
    }

    // -----------------------------------------------------------------------
    // UI-facing setters: update state, apply to effects, persist.
    // -----------------------------------------------------------------------

    fun setEnabled(enabled: Boolean) {
        updateState(_state.value.copy(enabled = enabled))
    }

    fun usePreset(presetIndex: Int) {
        val eq = equalizer
        if (eq != null) {
            try {
                eq.usePreset(presetIndex.toShort())
            } catch (_: Exception) {
                // ignore: effect stack may reject while session changes
            }
        }
        // Store the preset's resulting band levels as well, so the exact
        // sound is restored even if a future session starts flat.
        val levels = readBandLevels()
        updateState(
            _state.value.copy(
                presetIndex = presetIndex,
                bandLevels = if (levels.isNotEmpty()) levels else _state.value.bandLevels
            )
        )
    }

    fun setBandLevel(bandIndex: Int, levelMilliBel: Int) {
        val range = _bandLevelRange.value
        val levels = _state.value.bandLevels.toMutableList()
        val bandCount = _bands.value.size
        while (levels.size < maxOf(bandCount, bandIndex + 1)) {
            levels.add(0)
        }
        levels[bandIndex] = levelMilliBel.coerceIn(range.first, range.last)
        updateState(_state.value.copy(presetIndex = -1, bandLevels = levels))
    }

    fun setBassBoost(enabled: Boolean, strength: Int) {
        updateState(
            _state.value.copy(
                bassEnabled = enabled,
                bassStrength = strength.coerceIn(0, 1000)
            )
        )
    }

    fun setVirtualizer(enabled: Boolean, strength: Int) {
        updateState(
            _state.value.copy(
                virtualizerEnabled = enabled,
                virtualizerStrength = strength.coerceIn(0, 1000)
            )
        )
    }

    // -----------------------------------------------------------------------
    // Internals
    // -----------------------------------------------------------------------

    private fun updateState(newState: EqState) {
        _state.value = newState
        applyStateToEffects()
        val repo = repository ?: return
        scope.launch { repo.saveEqState(newState) }
    }

    @Synchronized
    private fun applyStateToEffects() {
        val state = _state.value
        val range = _bandLevelRange.value
        try {
            equalizer?.let { eq ->
                if (state.presetIndex in 0 until eq.numberOfPresets) {
                    eq.usePreset(state.presetIndex.toShort())
                }
                state.bandLevels.forEachIndexed { index, level ->
                    if (index < eq.numberOfBands) {
                        eq.setBandLevel(
                            index.toShort(),
                            level.coerceIn(range.first, range.last).toShort()
                        )
                    }
                }
                eq.enabled = state.enabled
            }
        } catch (_: Exception) {
            // ignore: effect stack may reject while session changes
        }
        // Device BassBoost, driven harder than the old straight
        // mapping: the slider curve below makes the middle of the
        // slider already kick noticeably. Same saved switch/slider,
        // master Equalizer switch still gates it.
        try {
            bassBoost?.let {
                val on = state.enabled && state.bassEnabled
                it.enabled = on
                if (on) it.setStrength(boostedBassStrength(state.bassStrength).toShort())
            }
        } catch (_: Exception) {
            // ignore
        }
        try {
            virtualizer?.let {
                val on = state.enabled && state.virtualizerEnabled
                it.enabled = on
                if (on) it.setStrength(state.virtualizerStrength.coerceIn(0, 1000).toShort())
            }
        } catch (_: Exception) {
            // ignore
        }
        refreshBands()
    }

    private fun adoptDeviceDefaults() {
        val eq = equalizer ?: return
        try {
            val preset = eq.currentPreset.toInt()
            val levels = readBandLevels()
            val adopted = _state.value.copy(
                presetIndex = preset,
                bandLevels = levels
            )
            _state.value = adopted
            val repo = repository ?: return
            scope.launch { repo.saveEqState(adopted) }
        } catch (_: Exception) {
            // keep defaults
        }
    }

    private fun readBandLevels(): List<Int> {
        val eq = equalizer ?: return emptyList()
        return try {
            (0 until eq.numberOfBands).map { eq.getBandLevel(it.toShort()).toInt() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun refreshBands() {
        val eq = equalizer
        _bands.value = if (eq == null) {
            emptyList()
        } else {
            try {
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
    }

    /**
     * Map the saved slider value (0..1000) to a BassBoost strength
     * with a stronger-than-linear curve: 250 → ~406, 500 → ~637,
     * 750 → ~830, 1000 → 1000. The old straight mapping felt weak
     * through most of the slider's travel.
     */
    private fun boostedBassStrength(slider: Int): Int {
        val fraction = slider.coerceIn(0, 1000) / 1000.0
        return (1000.0 * fraction.pow(0.65)).roundToInt().coerceIn(0, 1000)
    }

    private fun releaseEffects() {
        try { equalizer?.release() } catch (_: Exception) { }
        try { bassBoost?.release() } catch (_: Exception) { }
        try { virtualizer?.release() } catch (_: Exception) { }
        equalizer = null
        bassBoost = null
        virtualizer = null
    }
}
