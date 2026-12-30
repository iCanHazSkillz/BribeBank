package com.homeflixlab.bribebank.core.data.auth

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.homeflixlab.bribebank.core.data.remote.AuthRemoteDataSource
import com.homeflixlab.bribebank.core.data.settings.AppSettings
import com.homeflixlab.bribebank.core.model.Role
import com.homeflixlab.bribebank.core.network.ApiError
import com.homeflixlab.bribebank.core.network.ApiResult
import com.homeflixlab.bribebank.core.network.NetworkFactory
import com.homeflixlab.bribebank.testing.FakeSecretCipher
import com.homeflixlab.bribebank.testing.FakeSettingsRepository
import com.homeflixlab.bribebank.testing.Fixtures
import com.homeflixlab.bribebank.testing.TestNetwork
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.UUID

/**
 * SessionRepository against MockWebServer and a real (file-backed) DataStore. Uses runBlocking
 * because DataStore and OkHttp do real I/O on their own threads.
 */
class SessionRepositoryTest {

    @get:Rule val tmp = TemporaryFolder()

    private lateinit var server: MockWebServer
    /** Scope of the current "app process"; replaced on each simulated restart. */
    private var scope: CoroutineScope? = null
    private lateinit var storeFile: File
    private val cipher = FakeSecretCipher()
    private val settings = FakeSettingsRepository()
    private val password = "t-" + UUID.randomUUID()
    private val json = NetworkFactory.createJson()

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
        storeFile = File(tmp.root, "session.preferences_pb")
        settings.state.value = AppSettings(serverUrl = serverUrl())
    }

    @After fun tearDown() {
        scope?.cancel()
        server.close()
    }

    private fun serverUrl() = server.url("/").toString().removeSuffix("/")

    private fun respond(body: String, code: Int = 200) =
        server.enqueue(MockResponse.Builder().code(code).body(body).addHeader("Content-Type", "application/json").build())

    /**
     * Builds a fresh repository over the same files, as after an app restart. The previous
     * instance is shut down first: DataStore allows only one active instance per file.
     */
    private suspend fun newRepository(): Pair<SessionRepository, SessionStore> {
        scope?.let { it.cancel(); it.coroutineContext[Job]!!.join() }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { this.scope = it }
        val store = SessionStore(
            PreferenceDataStoreFactory.create(scope = scope, produceFile = { storeFile }),
            cipher, json, Dispatchers.IO,
        )
        val net = TestNetwork({ server.url("/") }, provider = store)
        val repo = SessionRepository(AuthRemoteDataSource(net.api(), net.caller), store, settings, net.sessionEvents, scope)
        return repo to store
    }

    private suspend fun SessionRepository.awaitState(predicate: (SessionState) -> Boolean): SessionState =
        withTimeout(5_000) { state.first(predicate) }

    @Test fun `no saved session starts signed out`() = runBlocking {
        val (repo, _) = newRepository()
        assertEquals(SessionState.SignedOut(), repo.awaitState { it !is SessionState.Loading })
    }

    @Test fun `login fetches profile, persists session and remembers username`() = runBlocking {
        val (repo, store) = newRepository()
        repo.awaitState { it is SessionState.SignedOut }
        respond(Fixtures.read("auth_login"))
        respond(Fixtures.read("auth_me_parent"))

        val result = repo.login("  FixParent ", password)

        assertTrue(result is ApiResult.Success)
        val signedIn = repo.state.value as SessionState.SignedIn
        assertEquals(Role.PARENT, signedIn.currentUser.user.role)
        assertEquals("fixparent", settings.state.value.lastUsername)
        assertEquals("signing in isn't a new account", null, settings.state.value.welcomeUserId)
        assertEquals("<token>", store.currentToken())
        // Username normalized like the web app; profile requested with the new token.
        assertTrue(server.takeRequest().body!!.utf8().contains("\"username\":\"fixparent\""))
        assertEquals("Bearer <token>", server.takeRequest().headers["Authorization"])

        // Restart: the session comes back from disk, then is refreshed from the server.
        respond(Fixtures.read("auth_me_parent"))
        val (restarted, restartedStore) = newRepository()
        val restored = restarted.awaitState { it is SessionState.SignedIn } as SessionState.SignedIn
        assertEquals("Pat Parent", restored.currentUser.user.displayName)
        assertEquals("<token>", restartedStore.currentToken())
    }

    @Test fun `everything is persisted before SignedIn is published`() = runBlocking {
        // Publishing SignedIn swaps the UI and cancels the sign-in screen, so the username must
        // already be saved by then (regression: it used to be saved afterwards and got lost).
        val (repo, _) = newRepository()
        repo.awaitState { it is SessionState.SignedOut }
        respond(Fixtures.read("auth_login"))
        respond(Fixtures.read("auth_me_parent"))
        val usernameWhenSignedIn = async {
            repo.awaitState { it is SessionState.SignedIn }
            settings.state.value.lastUsername
        }

        repo.login("fixparent", password)

        assertEquals("fixparent", usernameWhenSignedIn.await())
    }

    @Test fun `sign-in completes even if the caller is cancelled`() = runBlocking {
        val (repo, store) = newRepository()
        repo.awaitState { it is SessionState.SignedOut }
        respond(Fixtures.read("auth_login"))
        server.enqueue(
            MockResponse.Builder().body(Fixtures.read("auth_me_parent")).headersDelay(300, java.util.concurrent.TimeUnit.MILLISECONDS).build(),
        )
        val caller = launch(Dispatchers.IO) { repo.login("fixparent", password) }
        // Cancel once /auth/me has actually reached the server (its reply is held back 300 ms).
        // A fixed delay raced on a busy machine: still in /auth/login, the cancel rightly
        // abandoned the sign-in and the test then waited for one that never came.
        withContext(Dispatchers.IO) {
            assertEquals("/auth/login", server.takeRequest().url.encodedPath)
            assertEquals("/auth/me", server.takeRequest().url.encodedPath)
        }
        caller.cancel()

        assertTrue(repo.awaitState { it is SessionState.SignedIn } is SessionState.SignedIn)
        assertEquals("fixparent", settings.state.value.lastUsername)
        assertEquals("<token>", store.load()?.token)
    }

    @Test fun `wrong password keeps signed out and surfaces the error`() = runBlocking {
        val (repo, store) = newRepository()
        repo.awaitState { it is SessionState.SignedOut }
        respond("""{"error":"Invalid credentials"}""", code = 400)

        val result = repo.login("pat", password)

        assertEquals(ApiResult.Failure(ApiError.Http(400, "Invalid credentials")), result)
        assertTrue(repo.state.value is SessionState.SignedOut)
        assertNull(store.currentToken())
    }

    @Test fun `stale session on restart signs out with password-changed reason`() = runBlocking {
        signInOnce()
        server.enqueue(MockResponse.Builder().code(401).body("""{"error":"SESSION_STALE"}""").build())

        val (repo, store) = newRepository()
        val state = repo.awaitState { it is SessionState.SignedOut }

        assertEquals(SessionState.SignedOut(SignOutReason.PASSWORD_CHANGED), state)
        assertNull(store.currentToken())
        assertNull(store.load())
    }

    @Test fun `unreachable server on restart keeps the saved profile offline`() = runBlocking {
        signInOnce()
        server.close()

        val (repo, _) = newRepository()
        val state = repo.awaitState { it is SessionState.SignedIn && it.offline } as SessionState.SignedIn

        assertEquals("Pat Parent", state.currentUser.user.displayName)
    }

    @Test fun `401 on any authenticated call signs out`() = runBlocking {
        val (repo, _) = signInOnce()
        server.enqueue(MockResponse.Builder().code(401).body("""{"error":"Invalid token"}""").build())

        repo.refresh()

        assertEquals(SessionState.SignedOut(SignOutReason.SESSION_EXPIRED), repo.awaitState { it is SessionState.SignedOut })
    }

    @Test fun `changing server signs out`() = runBlocking {
        val (repo, store) = signInOnce()
        settings.setServerUrl("https://other.example.com")

        assertEquals(SessionState.SignedOut(SignOutReason.SERVER_CHANGED), repo.awaitState { it is SessionState.SignedOut })
        assertNull(store.load())
    }

    @Test fun `unreadable saved session is discarded`() = runBlocking {
        signInOnce()
        cipher.failDecrypt = true

        val (repo, _) = newRepository()

        assertEquals(SessionState.SignedOut(), repo.awaitState { it !is SessionState.Loading })
    }

    @Test fun `logout clears the session`() = runBlocking {
        val (repo, store) = signInOnce()
        repo.logout()
        assertEquals(SessionState.SignedOut(), repo.state.value)
        assertNull(store.load())
        assertNull(store.currentToken())
    }

    @Test fun `register uses device timezone and signs in`() = runBlocking {
        val (repo, _) = newRepository()
        repo.awaitState { it is SessionState.SignedOut }
        respond(Fixtures.read("auth_register_parent"))
        respond(Fixtures.read("auth_me_parent"))

        val result = repo.registerParent(" The Smiths ", " Dad ", "Dad1", password, timezone = "America/Edmonton", inviteCode = "K7MX2QAB")

        val profileId = (repo.state.value as SessionState.SignedIn).currentUser.user.id
        assertEquals("a new account gets the welcome", profileId, settings.state.value.welcomeUserId)
        assertTrue(result is ApiResult.Success)
        val body = server.takeRequest().body!!.utf8()
        assertTrue(body.contains("\"familyName\":\"The Smiths\""))
        assertTrue(body.contains("\"username\":\"dad1\""))
        assertTrue(body.contains("\"timezone\":\"America/Edmonton\""))
    }

    /** Signs in through a fresh repository and returns it once SignedIn. */
    private suspend fun signInOnce(): Pair<SessionRepository, SessionStore> {
        val pair = newRepository()
        pair.first.awaitState { it is SessionState.SignedOut }
        respond(Fixtures.read("auth_login"))
        respond(Fixtures.read("auth_me_parent"))
        check(pair.first.login("fixparent", password) is ApiResult.Success)
        return pair
    }
}
