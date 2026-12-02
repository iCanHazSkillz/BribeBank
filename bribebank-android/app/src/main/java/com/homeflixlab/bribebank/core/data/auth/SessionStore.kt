package com.homeflixlab.bribebank.core.data.auth

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.homeflixlab.bribebank.core.network.AuthTokenProvider
import com.homeflixlab.bribebank.core.network.model.MeResponse
import com.homeflixlab.bribebank.di.IoDispatcher
import com.homeflixlab.bribebank.di.SessionPreferences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** What survives an app restart: the JWT, the server it belongs to, and the last known profile (for offline start). */
@Serializable
data class StoredSession(
    val token: String,
    val serverUrl: String,
    val profile: MeResponse,
)

/**
 * Persists the session encrypted ([SecretCipher]) in its own DataStore file, which is
 * excluded from backups (see data_extraction_rules.xml). Also serves the in-memory token to
 * the network layer.
 */
@Singleton
class SessionStore @Inject constructor(
    @SessionPreferences private val dataStore: DataStore<Preferences>,
    private val cipher: SecretCipher,
    private val json: Json,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : AuthTokenProvider {

    @Volatile
    private var activeToken: String? = null

    override fun currentToken(): String? = activeToken

    /** Makes [token] the one sent on requests (used mid-sign-in, before the session is saved). */
    fun setActiveToken(token: String?) {
        activeToken = token
    }

    /** Loads and decrypts the saved session; an unreadable session is wiped and treated as signed out. */
    suspend fun load(): StoredSession? = withContext(ioDispatcher) {
        val encoded = dataStore.data.first()[KEY] ?: return@withContext null
        val session = runCatching {
            val plaintext = cipher.decrypt(decodeBase64(encoded))
            json.decodeFromString<StoredSession>(plaintext.decodeToString())
        }.getOrNull()
        if (session == null) clear()
        activeToken = session?.token
        session
    }

    suspend fun save(session: StoredSession) = withContext(ioDispatcher) {
        val encrypted = cipher.encrypt(json.encodeToString(StoredSession.serializer(), session).encodeToByteArray())
        dataStore.edit { it[KEY] = encodeBase64(encrypted) }
        activeToken = session.token
    }

    suspend fun clear() = withContext(ioDispatcher) {
        activeToken = null
        dataStore.edit { it.remove(KEY) }
    }

    private companion object {
        val KEY = stringPreferencesKey("session_v1")

        // java.util.Base64 is available on all supported API levels and in JVM unit tests.
        fun encodeBase64(bytes: ByteArray): String = java.util.Base64.getEncoder().encodeToString(bytes)
        fun decodeBase64(value: String): ByteArray = java.util.Base64.getDecoder().decode(value)
    }
}
