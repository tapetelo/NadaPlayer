package com.tapetelo.nada.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Theme choices offered in Settings. */
enum class ThemeMode(val label: String, val description: String) {
    DARK("Dark", "Warm retro dark theme"),
    LIGHT("Light", "Warm cream retro theme"),
    SYSTEM("System", "Follow the device theme")
}

/** Default artwork style for the Now Playing screen. */
enum class NowPlayingStyle(val label: String, val description: String) {
    VINYL("Vinyl", "Spinning vinyl record"),
    COVER("Cover", "Square album cover")
}

/** Tab keys shown in the bottom bar before the user customizes them. */
val DefaultBottomBarTabs: List<String> =
    listOf("HOME", "SONGS", "ALBUMS", "ARTISTS", "PLAYLISTS")

/** Persisted user settings (Settings screen). */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val showBottomBar: Boolean = true,
    val nowPlayingStyle: NowPlayingStyle = NowPlayingStyle.VINYL,
    /**
     * Ordered keys (NadaTab names) of the tabs shown in the bottom bar,
     * chosen on the Tab bar settings screen. 2–5 entries.
     */
    val bottomBarTabs: List<String> = DefaultBottomBarTabs,
    /** Blend the end of one song into the next (Audio settings). */
    val crossfadeEnabled: Boolean = false,
    /**
     * Seamless track changes (Audio settings). When off (and crossfade
     * is off too), a short silence is inserted between songs.
     */
    val gaplessEnabled: Boolean = true
)

/**
 * Persisted equalizer state. Owned by the audio-effects manager (not by
 * the Equalizer screen) so closing the screen never turns the EQ off.
 *
 * [presetIndex] is -1 for custom band levels. [bandLevels] holds one
 * milliBel value per band index; empty means "not set yet" (the device
 * defaults are adopted on first attach).
 */
data class EqState(
    val enabled: Boolean = true,
    val presetIndex: Int = -1,
    val bandLevels: List<Int> = emptyList(),
    val bassEnabled: Boolean = false,
    val bassStrength: Int = 500,
    val virtualizerEnabled: Boolean = false,
    val virtualizerStrength: Int = 500
)

/**
 * Last playback state, persisted so the mini player (and the whole
 * queue) comes back when the app is reopened after being closed.
 * [queueSongIds] are MediaStore song ids in queue order;
 * [currentIndex] points into that list; [positionMs] is where the
 * current song left off.
 */
data class PlaybackRestoreState(
    val queueSongIds: List<Long> = emptyList(),
    val currentIndex: Int = -1,
    val positionMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nada_settings"
)

/**
 * Stores [AppSettings] in DataStore Preferences so choices survive
 * restarts and apply immediately through the exposed [Flow].
 */
class SettingsRepository(context: Context) {

    private val dataStore = context.applicationContext.dataStore

    val settings: Flow<AppSettings> = dataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[KEY_THEME_MODE]
                ?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } }
                ?: ThemeMode.DARK,
            showBottomBar = prefs[KEY_SHOW_BOTTOM_BAR] ?: true,
            nowPlayingStyle = prefs[KEY_NOW_PLAYING_STYLE]
                ?.let { name -> NowPlayingStyle.entries.firstOrNull { it.name == name } }
                ?: NowPlayingStyle.VINYL,
            bottomBarTabs = prefs[KEY_BOTTOM_BAR_TABS]
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.takeIf { it.isNotEmpty() }
                ?: DefaultBottomBarTabs,
            crossfadeEnabled = prefs[KEY_CROSSFADE_ENABLED] ?: false,
            gaplessEnabled = prefs[KEY_GAPLESS_ENABLED] ?: true
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setShowBottomBar(show: Boolean) {
        dataStore.edit { it[KEY_SHOW_BOTTOM_BAR] = show }
    }

    suspend fun setNowPlayingStyle(style: NowPlayingStyle) {
        dataStore.edit { it[KEY_NOW_PLAYING_STYLE] = style.name }
    }

    suspend fun setBottomBarTabs(tabKeys: List<String>) {
        dataStore.edit { it[KEY_BOTTOM_BAR_TABS] = tabKeys.joinToString(",") }
    }

    suspend fun setCrossfadeEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_CROSSFADE_ENABLED] = enabled }
    }

    suspend fun setGaplessEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_GAPLESS_ENABLED] = enabled }
    }

    // -----------------------------------------------------------------------
    // Equalizer state (same DataStore as the app settings)
    // -----------------------------------------------------------------------

    val eqState: Flow<EqState> = dataStore.data.map { prefs ->
        EqState(
            enabled = prefs[KEY_EQ_ENABLED] ?: true,
            presetIndex = prefs[KEY_EQ_PRESET] ?: -1,
            bandLevels = prefs[KEY_EQ_BANDS]
                ?.split(",")
                ?.mapNotNull { it.trim().toIntOrNull() }
                ?: emptyList(),
            bassEnabled = prefs[KEY_EQ_BASS_ENABLED] ?: false,
            bassStrength = prefs[KEY_EQ_BASS_STRENGTH] ?: 500,
            virtualizerEnabled = prefs[KEY_EQ_VIRT_ENABLED] ?: false,
            virtualizerStrength = prefs[KEY_EQ_VIRT_STRENGTH] ?: 500
        )
    }

    suspend fun saveEqState(state: EqState) {
        dataStore.edit { prefs ->
            prefs[KEY_EQ_ENABLED] = state.enabled
            prefs[KEY_EQ_PRESET] = state.presetIndex
            prefs[KEY_EQ_BANDS] = state.bandLevels.joinToString(",")
            prefs[KEY_EQ_BASS_ENABLED] = state.bassEnabled
            prefs[KEY_EQ_BASS_STRENGTH] = state.bassStrength
            prefs[KEY_EQ_VIRT_ENABLED] = state.virtualizerEnabled
            prefs[KEY_EQ_VIRT_STRENGTH] = state.virtualizerStrength
        }
    }

    // -----------------------------------------------------------------------
    // Last playback state (mini player restore after reopening the app)
    // -----------------------------------------------------------------------

    val playbackRestoreState: Flow<PlaybackRestoreState> = dataStore.data.map { prefs ->
        PlaybackRestoreState(
            queueSongIds = prefs[KEY_RESTORE_QUEUE_IDS]
                ?.split(",")
                ?.mapNotNull { it.trim().toLongOrNull() }
                ?: emptyList(),
            currentIndex = prefs[KEY_RESTORE_INDEX] ?: -1,
            positionMs = prefs[KEY_RESTORE_POSITION_MS] ?: 0L,
            shuffleEnabled = prefs[KEY_RESTORE_SHUFFLE] ?: false,
            repeatMode = prefs[KEY_RESTORE_REPEAT] ?: 0
        )
    }

    suspend fun savePlaybackRestoreState(state: PlaybackRestoreState) {
        dataStore.edit { prefs ->
            prefs[KEY_RESTORE_QUEUE_IDS] = state.queueSongIds.joinToString(",")
            prefs[KEY_RESTORE_INDEX] = state.currentIndex
            prefs[KEY_RESTORE_POSITION_MS] = state.positionMs
            prefs[KEY_RESTORE_SHUFFLE] = state.shuffleEnabled
            prefs[KEY_RESTORE_REPEAT] = state.repeatMode
        }
    }

    suspend fun clearPlaybackRestoreState() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_RESTORE_QUEUE_IDS)
            prefs.remove(KEY_RESTORE_INDEX)
            prefs.remove(KEY_RESTORE_POSITION_MS)
            prefs.remove(KEY_RESTORE_SHUFFLE)
            prefs.remove(KEY_RESTORE_REPEAT)
        }
    }

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_SHOW_BOTTOM_BAR = booleanPreferencesKey("show_bottom_bar")
        val KEY_NOW_PLAYING_STYLE = stringPreferencesKey("now_playing_style")
        val KEY_BOTTOM_BAR_TABS = stringPreferencesKey("bottom_bar_tabs")
        val KEY_CROSSFADE_ENABLED = booleanPreferencesKey("audio_crossfade_enabled")
        val KEY_GAPLESS_ENABLED = booleanPreferencesKey("audio_gapless_enabled")
        val KEY_EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val KEY_EQ_PRESET = intPreferencesKey("eq_preset")
        val KEY_EQ_BANDS = stringPreferencesKey("eq_band_levels")
        val KEY_EQ_BASS_ENABLED = booleanPreferencesKey("eq_bass_enabled")
        val KEY_EQ_BASS_STRENGTH = intPreferencesKey("eq_bass_strength")
        val KEY_EQ_VIRT_ENABLED = booleanPreferencesKey("eq_virtualizer_enabled")
        val KEY_EQ_VIRT_STRENGTH = intPreferencesKey("eq_virtualizer_strength")
        val KEY_RESTORE_QUEUE_IDS = stringPreferencesKey("restore_queue_song_ids")
        val KEY_RESTORE_INDEX = intPreferencesKey("restore_current_index")
        val KEY_RESTORE_POSITION_MS = longPreferencesKey("restore_position_ms")
        val KEY_RESTORE_SHUFFLE = booleanPreferencesKey("restore_shuffle_enabled")
        val KEY_RESTORE_REPEAT = intPreferencesKey("restore_repeat_mode")
    }
}
