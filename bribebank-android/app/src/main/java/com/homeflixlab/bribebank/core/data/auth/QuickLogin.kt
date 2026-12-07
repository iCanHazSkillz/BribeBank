package com.homeflixlab.bribebank.core.data.auth

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.homeflixlab.bribebank.core.data.remote.AuthRemoteDataSource
import com.homeflixlab.bribebank.core.data.settings.AppSettingsRepository
import com.homeflixlab.bribebank.core.network.ApiError
import com.homeflixlab.bribebank.core.network.ApiResult
import com.homeflixlab.bribebank.di.SessionPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.inject.Inject
import javax.inject.Singleton

/** Who can sign in on this phone with a fingerprint, and the wrapped token that lets them. */
@Serializable
data class QuickLoginAccount(
    val serverUrl: String,
    val userId: String,
    val username: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val deviceKeyId: String,
    val wrappedToken: String,
)

/**
 * Fingerprint sign-in (one account per phone). The server's device token is wrapped by
 * [QuickLoginVault]; signing in unwraps it after a biometric check and trades it for a session.
 * A password change or reset revokes it on the server, so it's renewed here after your own change
 * and forgotten when the server says it's gone.
 */
@Singleton
class QuickLoginRepository @Inject constructor(
    private val vault: QuickLoginVault,
    private val auth: AuthRemoteDataSource,
    private val sessions: SessionRepository,
    private val settings: AppSettingsRepository,
    @SessionPreferences private val store: DataStore<Preferences>,
    private val json: Json,
) {
    sealed interface SignInResult {
        data object Success : SignInResult
        /** The server no longer accepts it (password changed, turned off elsewhere): use the password. */
        data object Revoked : SignInResult
        data class Failed(val error: ApiError) : SignInResult
    }

    /** The account set up for fingerprint sign-in on the current server, if any. */
    val account: Flow<QuickLoginAccount?> = combine(store.data, settings.settings) { prefs, s ->
        prefs[KEY]?.let { runCatching { json.decodeFromString(QuickLoginAccount.serializer(), it) }.getOrNull() }
            ?.takeIf { it.serverUrl == s.serverUrl }
    }

    fun biometricsAvailable(): Boolean = vault.canUseBiometrics()

    suspend fun isOnFor(userId: String): Boolean = account.first()?.userId == userId

    /** Turns fingerprint sign-in on for whoever is signed in (replacing anyone else on this phone). */
    suspend fun enable(): ApiResult<Unit> {
        val user = (sessions.state.value as? SessionState.SignedIn)?.currentUser?.user
            ?: return ApiResult.Failure(ApiError.Unauthorized(null))
        val serverUrl = settings.settings.first().serverUrl ?: return ApiResult.Failure(ApiError.NoServer)
        val previous = account.first()
        val deviceKeyId = previous?.takeIf { it.userId == user.id }?.deviceKeyId ?: UUID.randomUUID().toString()
        return when (val created = auth.createDeviceToken(deviceKeyId)) {
            is ApiResult.Failure -> created
            is ApiResult.Success -> {
                val wrapped = runCatching { vault.wrap(created.data.token) }.getOrElse {
                    return ApiResult.Failure(ApiError.Unexpected(it))
                }
                save(
                    QuickLoginAccount(
                        serverUrl = serverUrl,
                        userId = user.id,
                        username = user.username,
                        displayName = user.displayName,
                        avatarUrl = user.avatarUrl,
                        deviceKeyId = created.data.deviceKeyId,
                        wrappedToken = Base64.getEncoder().encodeToString(wrapped),
                    ),
                )
                ApiResult.Success(Unit)
            }
        }
    }

    /** Turns it off: the server forgets the token (when it's ours to revoke) and so does the phone. */
    suspend fun disable() {
        val current = account.first()
        val me = (sessions.state.value as? SessionState.SignedIn)?.currentUser?.user?.id
        if (current != null && current.userId == me) auth.revokeDeviceToken(current.deviceKeyId)
        forget()
    }

    /** After changing your own password the server revoked the old token: get a new one quietly. */
    suspend fun renewAfterPasswordChange() {
        val me = (sessions.state.value as? SessionState.SignedIn)?.currentUser?.user?.id ?: return
        if (isOnFor(me)) enable()
    }

    /** For the BiometricPrompt. Null means the key is gone (a fingerprint was added): set it up again. */
    suspend fun unlockCipher(): Cipher? = vault.unlockCipher().also { if (it == null) forget() }

    suspend fun signIn(cipher: Cipher): SignInResult {
        val saved = account.first() ?: return SignInResult.Revoked
        val token = runCatching { vault.unwrap(cipher, Base64.getDecoder().decode(saved.wrappedToken)) }
            .getOrElse { forget(); return SignInResult.Revoked }
        return when (val result = sessions.loginWithDeviceToken(token, saved.username)) {
            is ApiResult.Success -> SignInResult.Success
            is ApiResult.Failure -> if (result.error.isRevoked()) {
                forget()
                SignInResult.Revoked
            } else {
                SignInResult.Failed(result.error)
            }
        }
    }

    suspend fun forget() {
        store.edit { it.remove(KEY) }
        vault.forget()
    }

    private suspend fun save(account: QuickLoginAccount) {
        store.edit { it[KEY] = json.encodeToString(QuickLoginAccount.serializer(), account) }
    }

    private companion object {
        val KEY = stringPreferencesKey("quick_login_account")

        fun ApiError.isRevoked() = this is ApiError.Unauthorized || (this is ApiError.Http && this.status == 401)
    }
}
