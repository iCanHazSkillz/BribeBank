package com.homeflixlab.bribebank.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.homeflixlab.bribebank.core.model.AppTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Device-local app preferences (not tied to a signed-in user). */
data class AppSettings(
    /** Normalized API base URL, e.g. `https://bribebank.example.com` or `http://192.168.1.20:3040`. */
    val serverUrl: String? = null,
    /** Chosen look; null = the default for the signed-in role ([AppTheme.defaultFor]). */
    val theme: AppTheme? = null,
    /** Full-screen win animations (the user can turn them off under Me). */
    val celebrations: Boolean = true,
    /** Last username that signed in on this device, to prefill the sign-in form. */
    val lastUsername: String? = null,
    /** The account just made on this phone, until its first-time setup and tour have started. */
    val welcomeUserId: String? = null,
)

interface AppSettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun setServerUrl(url: String?)
    suspend fun setTheme(theme: AppTheme?)
    suspend fun setCelebrations(enabled: Boolean)
    suspend fun setLastUsername(username: String?)
    suspend fun setWelcomeUserId(userId: String?)
}

@Singleton
class DataStoreAppSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : AppSettingsRepository {

    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val THEME = stringPreferencesKey("app_theme")
        val CELEBRATIONS = booleanPreferencesKey("celebrations")
        val LAST_USERNAME = stringPreferencesKey("last_username")
        val WELCOME_USER_ID = stringPreferencesKey("welcome_user_id")
    }

    override val settings: Flow<AppSettings> = dataStore.data.map { prefs ->
        AppSettings(
            serverUrl = prefs[Keys.SERVER_URL],
            theme = AppTheme.fromName(prefs[Keys.THEME]),
            celebrations = prefs[Keys.CELEBRATIONS] ?: true,
            lastUsername = prefs[Keys.LAST_USERNAME],
            welcomeUserId = prefs[Keys.WELCOME_USER_ID],
        )
    }

    override suspend fun setServerUrl(url: String?) {
        dataStore.edit { prefs ->
            if (url == null) prefs.remove(Keys.SERVER_URL) else prefs[Keys.SERVER_URL] = url
        }
    }

    override suspend fun setTheme(theme: AppTheme?) {
        dataStore.edit { prefs ->
            if (theme == null) prefs.remove(Keys.THEME) else prefs[Keys.THEME] = theme.name
        }
    }

    override suspend fun setCelebrations(enabled: Boolean) {
        dataStore.edit { it[Keys.CELEBRATIONS] = enabled }
    }

    override suspend fun setLastUsername(username: String?) {
        dataStore.edit { prefs ->
            if (username == null) prefs.remove(Keys.LAST_USERNAME) else prefs[Keys.LAST_USERNAME] = username
        }
    }

    override suspend fun setWelcomeUserId(userId: String?) {
        dataStore.edit { prefs ->
            if (userId == null) prefs.remove(Keys.WELCOME_USER_ID) else prefs[Keys.WELCOME_USER_ID] = userId
        }
    }
}
