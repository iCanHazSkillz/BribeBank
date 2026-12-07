package com.homeflixlab.bribebank.core.data.auth

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.homeflixlab.bribebank.core.data.remote.AuthRemoteDataSource
import com.homeflixlab.bribebank.core.data.settings.AppSettings
import com.homeflixlab.bribebank.core.network.ApiResult
import com.homeflixlab.bribebank.core.network.NetworkFactory
import com.homeflixlab.bribebank.testing.FakeSecretCipher
import com.homeflixlab.bribebank.testing.FakeSettingsRepository
import com.homeflixlab.bribebank.testing.Fixtures
import com.homeflixlab.bribebank.testing.TestNetwork
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.UUID
import javax.crypto.Cipher

/** Fingerprint sign-in against MockWebServer, with a stand-in for the Keystore vault. */
class QuickLoginRepositoryTest {

    @get:Rule val tmp = TemporaryFolder()

    /** "Wraps" by prefixing; the real one needs the Keystore and a fingerprint. */
    private class FakeVault : QuickLoginVault {
        var forgotten = false
        var keyGone = false
        override fun canUseBiometrics() = true
        override fun wrap(token: String) = "wrapped:$token".encodeToByteArray()
        override fun unlockCipher(): Cipher? = if (keyGone) null else Cipher.getInstance("AES/GCM/NoPadding")
        override fun unwrap(cipher: Cipher, wrapped: ByteArray) = wrapped.decodeToString().removePrefix("wrapped:")
        override fun forget() { forgotten = true }
    }

    private lateinit var server: MockWebServer
    private lateinit var scope: CoroutineScope
    private val settings = FakeSettingsRepository()
    private val vault = FakeVault()
    private val password = "t-" + UUID.randomUUID()
    private val deviceToken = "dt-" + UUID.randomUUID()
    private val json = NetworkFactory.createJson()
    private lateinit var sessions: SessionRepository
    private lateinit var quick: QuickLoginRepository

    @Before fun setUp(): Unit = runBlocking {
        server = MockWebServer().apply { start() }
        settings.state.value = AppSettings(serverUrl = server.url("/").toString().removeSuffix("/"))
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val sessionStore = SessionStore(
            PreferenceDataStoreFactory.create(scope = scope, produceFile = { File(tmp.root, "session.preferences_pb") }),
            FakeSecretCipher(), json, Dispatchers.IO,
        )
        val net = TestNetwork({ server.url("/") }, provider = sessionStore)
        val auth = AuthRemoteDataSource(net.api(), net.caller)
        sessions = SessionRepository(auth, sessionStore, settings, net.sessionEvents, scope)
        val quickStore = PreferenceDataStoreFactory.create(scope = scope, produceFile = { File(tmp.root, "quick.preferences_pb") })
        quick = QuickLoginRepository(vault, auth, sessions, settings, quickStore, json)
        withTimeout(5_000) { sessions.state.first { it is SessionState.SignedOut } }
    }

    @After fun tearDown() {
        scope.cancel()
        server.close()
    }

    private fun respond(body: String, code: Int = 200) =
        server.enqueue(MockResponse.Builder().code(code).body(body).addHeader("Content-Type", "application/json").build())

    private suspend fun signInWithPasswordAndTurnOn() {
        respond(Fixtures.read("auth_login"))
        respond(Fixtures.read("auth_me_parent"))
        assertTrue(sessions.login("fixparent", password) is ApiResult.Success)
        server.takeRequest(); server.takeRequest()
        respond("""{"token":"$deviceToken","deviceKeyId":"key-1"}""", 201)
        assertTrue(quick.enable() is ApiResult.Success)
        assertTrue(server.takeRequest().body!!.utf8().contains("deviceKeyId"))
    }

    @Test fun `turning it on keeps only the wrapped token, for this person and server`() = runBlocking {
        signInWithPasswordAndTurnOn()
        val account = quick.account.first()!!
        val me = (sessions.state.value as SessionState.SignedIn).currentUser.user
        assertEquals(me.id, account.userId)
        assertEquals("key-1", account.deviceKeyId)
        assertTrue(quick.isOnFor(me.id))
        assertTrue(!java.util.Base64.getDecoder().decode(account.wrappedToken).decodeToString().startsWith(deviceToken))
        // Another server: not offered there.
        settings.state.value = settings.state.value.copy(serverUrl = "http://elsewhere.example:3040")
        assertNull(quick.account.first())
    }

    @Test fun `a fingerprint trades the token for a session`() = runBlocking {
        signInWithPasswordAndTurnOn()
        sessions.logout()
        respond(Fixtures.read("auth_login"))
        respond(Fixtures.read("auth_me_parent"))

        val result = quick.signIn(quick.unlockCipher()!!)

        assertEquals(QuickLoginRepository.SignInResult.Success, result)
        assertTrue(sessions.state.value is SessionState.SignedIn)
        assertTrue(server.takeRequest().body!!.utf8().contains("\"token\":\"$deviceToken\""))
        assertNotNull(quick.account.first())
    }

    @Test fun `a revoked token is forgotten and the password is asked for`() = runBlocking {
        signInWithPasswordAndTurnOn()
        sessions.logout()
        respond("""{"error":"INVALID_DEVICE_TOKEN"}""", 401)

        val result = quick.signIn(quick.unlockCipher()!!)

        assertEquals(QuickLoginRepository.SignInResult.Revoked, result)
        assertNull(quick.account.first())
        assertTrue(vault.forgotten)
        assertTrue(sessions.state.value is SessionState.SignedOut)
    }

    @Test fun `a new fingerprint on the phone switches it off`() = runBlocking {
        signInWithPasswordAndTurnOn()
        vault.keyGone = true
        assertNull(quick.unlockCipher())
        assertNull(quick.account.first())
    }

    @Test fun `turning it off tells the server and forgets it here`() = runBlocking {
        signInWithPasswordAndTurnOn()
        server.enqueue(MockResponse.Builder().code(204).build())
        quick.disable()
        val revoke = server.takeRequest()
        assertEquals("DELETE", revoke.method)
        assertEquals("key-1", revoke.headers["x-device-key-id"])
        assertNull(quick.account.first())
    }

    @Test fun `after your own password change it renews quietly`() = runBlocking {
        signInWithPasswordAndTurnOn()
        respond("""{"token":"dt-${UUID.randomUUID()}","deviceKeyId":"key-1"}""", 201)
        quick.renewAfterPasswordChange()
        assertTrue(server.takeRequest().url.encodedPath.endsWith("device-token/create"))
        assertEquals("key-1", quick.account.first()!!.deviceKeyId)
    }
}
