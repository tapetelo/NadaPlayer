package com.tapetelo.nada.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Theme choices offered in Settings. */
enum class ThemeMode(val label: String, val description: String) {
    DARK("Dark", "Warm retro dark theme"),
    LIGHT("Light", "Clean white theme"),
    SYSTEM("System", "Follow the device theme")
}

/** Default artwork style for the Now Playing screen. */
enum class NowPlayingStyle(val label: String, val description: String) {
    VINYL("Vinyl", "Spinning vinyl record"),
    COVER("Cover", "Square album cover")
}

/** Persisted user settings (Settings screen). */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val showBottomBar: Boolean = true,
    val nowPlayingStyle: NowPlayingStyle = NowPlayingStyle.VINYL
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
                ?: NowPlayingStyle.VINYL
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

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_SHOW_BOTTOM_BAR = booleanPreferencesKey("show_bottom_bar")
        val KEY_NOW_PLAYING_STYLE = stringPreferencesKey("now_playing_style")
    }
}
