package com.homeflixlab.bribebank.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.homeflixlab.bribebank.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Device-local app preferences (not tied to a signed-in user). */
data class AppSettings(
    /** Normalized API base URL, e.g. `https://bribebank.example.com` or `http://192.168.1.20:3040`. */
    val serverUrl: String? = null,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = false,
    /** Last username that signed in on this device, to prefill the sign-in form. */
    val lastUsername: String? = null,
)

interface AppSettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun setServerUrl(url: String?)
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setDynamicColor(enabled: Boolean)
    suspend fun setLastUsername(username: String?)
}

@Singleton
class DataStoreAppSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : AppSettingsRepository {

    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val LAST_USERNAME = stringPreferencesKey("last_username")
    }

    override val settings: Flow<AppSettings> = dataStore.data.map { prefs ->
        AppSettings(
            serverUrl = prefs[Keys.SERVER_URL],
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.DARK,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            lastUsername = prefs[Keys.LAST_USERNAME],
        )
    }

    override suspend fun setServerUrl(url: String?) {
        dataStore.edit { prefs ->
            if (url == null) prefs.remove(Keys.SERVER_URL) else prefs[Keys.SERVER_URL] = url
        }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    override suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    override suspend fun setLastUsername(username: String?) {
        dataStore.edit { prefs ->
            if (username == null) prefs.remove(Keys.LAST_USERNAME) else prefs[Keys.LAST_USERNAME] = username
        }
    }
}
