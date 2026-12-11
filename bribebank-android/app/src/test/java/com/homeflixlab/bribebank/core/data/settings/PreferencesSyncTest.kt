package com.homeflixlab.bribebank.core.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.auth.SessionState
import com.homeflixlab.bribebank.core.data.auth.SessionStore
import com.homeflixlab.bribebank.core.data.remote.AppRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.AuthRemoteDataSource
import com.homeflixlab.bribebank.core.model.AppTheme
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
import kotlinx.serialization.json.Json
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

class PreferencesSyncTest {

    @get:Rule val tmp = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var scope: CoroutineScope
    private lateinit var settings: FakeSettingsRepository
    private lateinit var session: SessionRepository
    private lateinit var sync: PreferencesSync
    private val requests = CopyOnWriteArrayList<RecordedRequest>()

    /** `/auth/me` answer; by default the account has DEEP_SEA and win animations off saved. */
    @Volatile private var meFixture = "auth_me_child_v2"

    @Before fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                val body = when (request.url.encodedPath) {
                    "/auth/login" -> Fixtures.read("auth_login").replace("<token>", "jwt-kid")
                    "/auth/me" -> Fixtures.read(meFixture)
                    "/me/preferences" -> Fixtures.read("preferences")
                    else -> return MockResponse.Builder().code(404).body("{}").build()
                }
                return MockResponse.Builder().addHeader("Content-Type", "application/json").body(body).build()
            }
        }
        server.start()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        settings = FakeSettingsRepository(
            AppSettings(serverUrl = server.url("/").toString().removeSuffix("/"), theme = AppTheme.SORBET),
        )
        val store = SessionStore(
            PreferenceDataStoreFactory.create(scope = scope, produceFile = { File(tmp.root, "s.preferences_pb") }),
            FakeSecretCipher(), NetworkFactory.createJson(), Dispatchers.IO,
        )
        val net = TestNetwork({ server.url("/") }, provider = store)
        session = SessionRepository(AuthRemoteDataSource(net.api(), net.caller), store, settings, net.sessionEvents, scope)
        sync = PreferencesSync(session, settings, AppRemoteDataSource(net.api(), net.caller), scope)
        sync.start()
    }

    @After fun tearDown() {
        scope.cancel()
        server.close()
    }

    private suspend fun awaitSettings(predicate: (AppSettings) -> Boolean) =
        withTimeout(5_000) { settings.settings.first(predicate) }

    private suspend fun signIn() {
        session.login("kid", "t-" + UUID.randomUUID())
        withTimeout(5_000) { session.state.first { it is SessionState.SignedIn } }
    }

    @Test fun `signing in applies the account's saved look on this phone`() = runBlocking {
        signIn()
        val applied = awaitSettings { it.theme == AppTheme.DEEP_SEA }
        assertEquals(false, applied.celebrations)
    }

    @Test fun `changing the theme applies at once and saves it to the account`() = runBlocking {
        signIn()
        awaitSettings { it.theme == AppTheme.DEEP_SEA }

        sync.setTheme(AppTheme.LEMONADE)

        assertEquals(AppTheme.LEMONADE, settings.settings.value.theme)
        val patch = requests.last { it.url.encodedPath == "/me/preferences" }
        assertEquals("PATCH", patch.method)
        assertEquals(Json.parseToJsonElement("""{"theme":"LEMONADE"}"""), Json.parseToJsonElement(patch.body!!.utf8()))
    }

    @Test fun `an account without a saved theme keeps the phone's look`() = runBlocking {
        meFixture = "auth_me_child" // theme null, celebrations on
        settings.setCelebrations(false)
        signIn()
        // The sync has seen the profile once celebrations follow the account again.
        awaitSettings { it.celebrations }
        assertEquals(AppTheme.SORBET, settings.settings.value.theme)
    }

    @Test fun `signing out hands the phone back to the defaults`() = runBlocking {
        signIn()
        awaitSettings { it.theme == AppTheme.DEEP_SEA }

        session.logout()

        // The theme and win animations reset as two writes: wait for both.
        val reset = awaitSettings { it.theme == null && it.celebrations }
        assertNull(reset.theme)
        assertEquals(true, reset.celebrations)
    }

    @Test fun `signing back in as the same person brings their look back`() = runBlocking {
        signIn()
        awaitSettings { it.theme == AppTheme.DEEP_SEA }
        session.logout()
        awaitSettings { it.theme == null }

        signIn()

        val applied = awaitSettings { it.theme == AppTheme.DEEP_SEA }
        assertEquals(false, applied.celebrations)
    }
}
