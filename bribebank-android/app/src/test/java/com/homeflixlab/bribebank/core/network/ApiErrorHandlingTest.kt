package com.homeflixlab.bribebank.core.network

import app.cash.turbine.test
import com.homeflixlab.bribebank.core.data.remote.AuthRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.BountyRemoteDataSource
import com.homeflixlab.bribebank.core.model.BountyTemplateDraft
import com.homeflixlab.bribebank.core.model.RewardKind
import com.homeflixlab.bribebank.testing.Fixtures
import com.homeflixlab.bribebank.testing.TestNetwork
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ApiErrorHandlingTest {

    private lateinit var server: MockWebServer
    private var serverConfigured = true
    private lateinit var net: TestNetwork

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
        net = TestNetwork({ if (serverConfigured) server.url("/") else null })
    }

    @After fun tearDown() = server.close()

    /** Replays a recorded `{status, body}` error fixture. */
    private fun respondWithErrorFixture(name: String) {
        val recorded = Json.parseToJsonElement(Fixtures.read(name)).jsonObject
        server.enqueue(
            MockResponse.Builder()
                .code(recorded["status"].toString().toInt())
                .body(recorded["body"].toString())
                .build(),
        )
    }

    private val auth get() = AuthRemoteDataSource(net.api(), net.caller)
    private val bounties get() = BountyRemoteDataSource(net.api(), net.caller)

    @Test fun `server error code is surfaced`() = runTest {
        respondWithErrorFixture("error_invalid_credentials")
        assertEquals(ApiResult.Failure(ApiError.Http(400, "Invalid credentials")), auth.login("x", "y"))
    }

    @Test fun `validation error from recorded server rule`() = runTest {
        respondWithErrorFixture("error_recurring_with_deadline")
        val result = bounties.createTemplate("f", BountyTemplateDraft("t", "e", RewardKind.CUSTOM, "v"))
        assertEquals(ApiResult.Failure(ApiError.Http(400, "RECURRING_NOT_ALLOWED_WITH_DEADLINE")), result)
    }

    @Test fun `401 becomes Unauthorized and signals session expiry`() = runTest {
        net.tokens.token = "old-jwt"
        net.sessionEvents.events.test {
            respondWithErrorFixture("error_invalid_token")
            val result = auth.me()
            assertEquals(ApiResult.Failure(ApiError.Unauthorized("Invalid token")), result)
            assertEquals(SessionEvent.Expired(stale = false), awaitItem())
        }
    }

    @Test fun `stale session is recognised`() = runTest {
        net.tokens.token = "old-jwt"
        net.sessionEvents.events.test {
            server.enqueue(MockResponse.Builder().code(401).body("""{"error":"SESSION_STALE"}""").build())
            val error = (auth.me() as ApiResult.Failure).error as ApiError.Unauthorized
            assertTrue(error.isSessionStale)
            assertEquals(SessionEvent.Expired(stale = true), awaitItem())
        }
    }

    @Test fun `401 on a public call without token does not signal expiry`() = runTest {
        net.sessionEvents.events.test {
            server.enqueue(MockResponse.Builder().code(401).body("""{"error":"PASSKEY_AUTH_FAILED"}""").build())
            auth.login("x", "y")
            expectNoEvents()
        }
    }

    @Test fun `non-json error body still yields status`() = runTest {
        server.enqueue(MockResponse.Builder().code(502).body("<html>Bad Gateway</html>").build())
        assertEquals(ApiResult.Failure(ApiError.Http(502, null)), auth.me())
    }

    @Test fun `malformed success body is Unexpected`() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body("""{"nope":true}""").build())
        val result = auth.me()
        assertTrue(result is ApiResult.Failure && result.error is ApiError.Unexpected)
    }

    @Test fun `unreachable server is Network`() = runTest {
        server.close()
        val result = auth.me()
        assertTrue(result is ApiResult.Failure && result.error is ApiError.Network)
    }

    @Test fun `missing server address is NoServer`() = runTest {
        serverConfigured = false
        assertEquals(ApiResult.Failure(ApiError.NoServer), auth.me())
    }
}
