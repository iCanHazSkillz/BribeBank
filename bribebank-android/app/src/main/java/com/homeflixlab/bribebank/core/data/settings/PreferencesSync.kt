package com.homeflixlab.bribebank.core.data.settings

import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.auth.SessionState
import com.homeflixlab.bribebank.core.data.remote.AppRemoteDataSource
import com.homeflixlab.bribebank.core.model.AppTheme
import com.homeflixlab.bribebank.core.network.ApiResult
import com.homeflixlab.bribebank.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Theme and win-animation settings follow the account (API 2.0 `PATCH /me/preferences`).
 * The local [AppSettingsRepository] stays the value screens read, so a change applies
 * instantly and the last look still shows before sign-in; this class keeps it in step
 * with the server in both directions.
 */
@Singleton
class PreferencesSync @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val settings: AppSettingsRepository,
    private val remote: AppRemoteDataSource,
    @ApplicationScope private val scope: CoroutineScope,
) {
    /** Server → device: whenever the signed-in user's saved preferences change. */
    fun start() {
        // Signing out hands the phone back to the defaults, so the next person to sign in
        // doesn't inherit someone else's look.
        // One stream, so signing out also forgets the last applied preferences: signing back in
        // as the same person applies theirs again instead of looking unchanged.
        scope.launch {
            var wasSignedIn = false
            sessionRepository.state
                .filter { it !is SessionState.Loading }
                .map { state -> (state as? SessionState.SignedIn)?.currentUser?.user?.let { Prefs(it.id, it.theme, it.celebrations) } }
                .distinctUntilChanged()
                .collect { prefs ->
                    if (prefs == null) {
                        if (wasSignedIn) {
                            settings.setTheme(null)
                            settings.setCelebrations(true)
                        }
                    } else {
                        // A null server theme means "role default", which also covers a user who
                        // never picked one: keep whatever this device shows until they do.
                        if (prefs.theme != null) settings.setTheme(prefs.theme)
                        settings.setCelebrations(prefs.celebrations)
                    }
                    wasSignedIn = prefs != null
                }
        }
    }

    private data class Prefs(val userId: String, val theme: AppTheme?, val celebrations: Boolean)

    /** Device → server. Applies locally first; then saves to the account and refreshes the profile. */
    suspend fun setTheme(theme: AppTheme): ApiResult<Unit> {
        settings.setTheme(theme)
        return save { remote.updatePreferences(theme = theme) }
    }

    suspend fun setCelebrations(enabled: Boolean): ApiResult<Unit> {
        settings.setCelebrations(enabled)
        return save { remote.updatePreferences(celebrations = enabled) }
    }

    private suspend fun save(block: suspend () -> ApiResult<*>): ApiResult<Unit> {
        if (sessionRepository.state.value !is SessionState.SignedIn) return ApiResult.Success(Unit)
        return when (val result = block()) {
            is ApiResult.Success -> {
                sessionRepository.refresh()
                ApiResult.Success(Unit)
            }
            is ApiResult.Failure -> result
        }
    }
}
