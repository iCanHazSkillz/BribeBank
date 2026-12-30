package com.homeflixlab.bribebank.core.data.auth

import com.homeflixlab.bribebank.core.data.remote.AuthRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.SessionToken
import com.homeflixlab.bribebank.core.data.settings.AppSettingsRepository
import com.homeflixlab.bribebank.core.model.CurrentUser
import com.homeflixlab.bribebank.core.model.RecoveryKey
import com.homeflixlab.bribebank.core.network.ApiError
import com.homeflixlab.bribebank.core.network.ApiResult
import com.homeflixlab.bribebank.core.network.SessionEvent
import com.homeflixlab.bribebank.core.network.SessionEventBus
import com.homeflixlab.bribebank.core.network.mapper.toDomain
import com.homeflixlab.bribebank.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SessionState {
    /** Reading the saved session from disk (splash stays up). */
    data object Loading : SessionState

    data class SignedOut(val reason: SignOutReason? = null) : SessionState

    /** [offline] = the server could not be reached; [currentUser] is the last saved profile. */
    data class SignedIn(val currentUser: CurrentUser, val offline: Boolean = false) : SessionState
}

/** Runs while the token still works, when someone signs out on purpose (push unregisters here). */
fun interface BeforeLogout {
    suspend fun run()
}

enum class SignOutReason {
    /** Token rejected (expired/invalid). */
    SESSION_EXPIRED,

    /** Password changed elsewhere (`SESSION_STALE`): the server invalidated every old token. */
    PASSWORD_CHANGED,

    /** The server address changed; the old token belongs to another server. */
    SERVER_CHANGED,
}

/**
 * Single source of truth for who is signed in.
 *
 * Unlike the web app, startup does not sign the user out when the server is unreachable: the
 * saved profile is shown ([SessionState.SignedIn.offline]) and only a 401 ends the session.
 */
@Singleton
class SessionRepository @Inject constructor(
    private val authRemote: AuthRemoteDataSource,
    private val sessionStore: SessionStore,
    private val settingsRepository: AppSettingsRepository,
    sessionEvents: SessionEventBus,
    @ApplicationScope private val scope: CoroutineScope,
    private val beforeLogout: BeforeLogout = BeforeLogout {},
) {
    private val _state = MutableStateFlow<SessionState>(SessionState.Loading)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val mutex = Mutex()
    private var session: StoredSession? = null

    init {
        scope.launch { restore() }
        scope.launch {
            sessionEvents.events.collect { event ->
                if (event is SessionEvent.Expired) {
                    signOut(if (event.stale) SignOutReason.PASSWORD_CHANGED else SignOutReason.SESSION_EXPIRED)
                }
            }
        }
        scope.launch {
            settingsRepository.settings.map { it.serverUrl }.distinctUntilChanged().collect { serverUrl ->
                val current = mutex.withLock { session }
                if (current != null && current.serverUrl != serverUrl) signOut(SignOutReason.SERVER_CHANGED)
            }
        }
    }

    private suspend fun restore() {
        val serverUrl = settingsRepository.settings.first().serverUrl
        val stored = sessionStore.load()
        mutex.withLock {
            if (stored == null || serverUrl == null || stored.serverUrl != serverUrl) {
                if (stored != null) sessionStore.clear()
                _state.value = SessionState.SignedOut()
                return
            }
            session = stored
            _state.value = SessionState.SignedIn(stored.profile.toDomain(), offline = false)
        }
        refresh()
    }

    /**
     * Re-fetches the profile (ticket balance, name, avatar...). A 401 signs out via the
     * session event; network problems keep the saved profile and flag [SessionState.SignedIn.offline].
     */
    suspend fun refresh(): ApiResult<CurrentUser> {
        if (mutex.withLock { session } == null) return ApiResult.Failure(ApiError.Unauthorized(null))
        val result = authRemote.profile()
        mutex.withLock {
            val current = session ?: return ApiResult.Failure(ApiError.Unauthorized(null))
            when (result) {
                is ApiResult.Success -> {
                    val updated = current.copy(profile = result.data)
                    session = updated
                    sessionStore.save(updated)
                    _state.value = SessionState.SignedIn(result.data.toDomain(), offline = false)
                    return ApiResult.Success(result.data.toDomain())
                }
                is ApiResult.Failure -> {
                    if (result.error !is ApiError.Unauthorized) {
                        _state.value = SessionState.SignedIn(current.profile.toDomain(), offline = true)
                    }
                    return result
                }
            }
        }
    }

    suspend fun login(username: String, password: String): ApiResult<CurrentUser> {
        val normalized = username.trim().lowercase()
        return when (val token = authRemote.login(normalized, password)) {
            is ApiResult.Failure -> token
            is ApiResult.Success -> completeSignIn(token.data, normalized)
        }
    }

    /** Creates a family and its first parent, then signs in. Timezone defaults to the device's. */
    suspend fun registerParent(
        familyName: String,
        displayName: String,
        username: String,
        password: String,
        timezone: String? = ZoneId.systemDefault().id,
        inviteCode: String? = null,
    ): ApiResult<CurrentUser> {
        val normalized = username.trim().lowercase()
        val token = authRemote.registerParent(familyName.trim(), displayName.trim(), normalized, password, timezone, inviteCode)
        return when (token) {
            is ApiResult.Failure -> token
            is ApiResult.Success -> completeSignIn(token.data, normalized, newAccount = true)
        }
    }

    /** Fingerprint sign-in: the server's device token, unwrapped after a biometric check. */
    suspend fun loginWithDeviceToken(deviceToken: String, username: String): ApiResult<CurrentUser> =
        when (val token = authRemote.loginWithDeviceToken(deviceToken)) {
            is ApiResult.Failure -> token
            is ApiResult.Success -> completeSignIn(token.data, username)
        }

    /** Child self-signup with a parent's 6-character join code. */
    suspend fun joinFamily(joinCode: String, displayName: String, username: String, password: String): ApiResult<CurrentUser> {
        val normalized = username.trim().lowercase()
        val token = authRemote.joinFamily(joinCode.trim().uppercase(), normalized, password, displayName.trim())
        return when (token) {
            is ApiResult.Failure -> token
            is ApiResult.Success -> completeSignIn(token.data, normalized, newAccount = true)
        }
    }

    /** Parent password reset with the family recovery key. Does not sign in; returns the rotated key. */
    suspend fun resetForgottenPassword(username: String, recoveryKey: String, newPassword: String): ApiResult<RecoveryKey> =
        authRemote.resetForgottenPassword(username, recoveryKey, newPassword)

    /**
     * True after someone tapped Sign out in this run of the app: the sign-in screen then waits
     * for them instead of asking for a fingerprint straight away.
     */
    @Volatile
    var signedOutOnPurpose: Boolean = false
        private set

    suspend fun logout() = scope.async {
        signedOutOnPurpose = true
        // While the token still works: this phone stops getting the family's pushes.
        beforeLogout.run()
        signOut(reason = null)
    }.await()

    /** Swaps in a fresh token after changing your own password, so this phone stays signed in. */
    suspend fun replaceToken(token: String) {
        mutex.withLock {
            val current = session ?: return
            val updated = current.copy(token = token)
            sessionStore.save(updated)
            session = updated
        }
    }

    /**
     * Runs in the application scope: publishing SignedIn swaps the UI to the home flow, which
     * cancels the sign-in screen's coroutine, so nothing here may depend on the caller's scope.
     * Everything is persisted before the state is published. A [newAccount] gets the first-time
     * setup and tour.
     */
    private suspend fun completeSignIn(token: SessionToken, username: String, newAccount: Boolean = false): ApiResult<CurrentUser> =
        scope.async {
            val serverUrl = settingsRepository.settings.first().serverUrl
                ?: return@async ApiResult.Failure(ApiError.NoServer)
            sessionStore.setActiveToken(token.value)
            when (val profile = authRemote.profile()) {
                is ApiResult.Failure -> {
                    sessionStore.setActiveToken(null)
                    profile
                }
                is ApiResult.Success -> {
                    val stored = StoredSession(token.value, serverUrl, profile.data)
                    settingsRepository.setLastUsername(username)
                    if (newAccount) settingsRepository.setWelcomeUserId(profile.data.id)
                    signedOutOnPurpose = false
                    mutex.withLock {
                        sessionStore.save(stored)
                        session = stored
                        _state.value = SessionState.SignedIn(profile.data.toDomain())
                    }
                    ApiResult.Success(profile.data.toDomain())
                }
            }
        }.await()

    private suspend fun signOut(reason: SignOutReason?) {
        mutex.withLock {
            if (session == null && _state.value is SessionState.SignedOut) return
            session = null
            sessionStore.clear()
            _state.value = SessionState.SignedOut(reason)
        }
    }
}
