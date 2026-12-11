package com.homeflixlab.bribebank.core.data.remote

import com.homeflixlab.bribebank.core.model.AppTheme
import com.homeflixlab.bribebank.core.model.AvatarChange
import com.homeflixlab.bribebank.core.model.CardStyleChange
import com.homeflixlab.bribebank.core.model.MediaKind
import com.homeflixlab.bribebank.core.model.BountyTemplateDraft
import com.homeflixlab.bribebank.core.model.DenialReason
import com.homeflixlab.bribebank.core.model.Recurrence
import com.homeflixlab.bribebank.core.model.RecurrenceCadence
import com.homeflixlab.bribebank.core.model.RecurrencePattern
import com.homeflixlab.bribebank.core.model.RewardKind
import com.homeflixlab.bribebank.core.model.StreakMilestone
import com.homeflixlab.bribebank.core.model.UserUpdate
import com.homeflixlab.bribebank.core.network.ApiResult
import com.homeflixlab.bribebank.testing.Fixtures
import com.homeflixlab.bribebank.testing.TestNetwork
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.jsonObject
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

/** Verifies method, path, headers and JSON body of representative calls. */
class RemoteDataSourceRequestTest {

    private lateinit var server: MockWebServer
    private lateinit var net: TestNetwork

    /** Random per run: no credential-like literals in the repo. */
    private val testPassword = "t-" + UUID.randomUUID()

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
        net = TestNetwork({ server.url("/") })
    }

    @After fun tearDown() = server.close()

    private fun respond(body: String = "{}", code: Int = 200) =
        server.enqueue(MockResponse.Builder().code(code).body(body).addHeader("Content-Type", "application/json").build())

    private fun RecordedRequest.bodyJson(): JsonElement = Json.parseToJsonElement(body!!.utf8())
    private fun json(text: String): JsonElement = Json.parseToJsonElement(text)

    private val auth get() = AuthRemoteDataSource(net.api(), net.caller)
    private val users get() = UserRemoteDataSource(net.api(), net.caller)
    private val bounties get() = BountyRemoteDataSource(net.api(), net.caller)
    private val activity get() = ActivityRemoteDataSource(net.api(), net.caller)
    private val app get() = AppRemoteDataSource(net.api(), net.caller)

    @Test fun `login posts credentials without auth header`() = runTest {
        respond(Fixtures.read("auth_login"))
        val result = auth.login("pat", testPassword)

        assertEquals(ApiResult.Success(SessionToken("<token>")), result)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/auth/login", request.url.encodedPath)
        assertNull(request.headers["Authorization"])
        assertEquals(
            buildJsonObject {
                put("username", "pat")
                put("password", testPassword)
            },
            request.bodyJson(),
        )
    }

    @Test fun `authenticated calls carry the bearer token`() = runTest {
        net.tokens.token = "jwt-123"
        respond(Fixtures.read("auth_me_parent"))
        auth.me()
        assertEquals("Bearer jwt-123", server.takeRequest().headers["Authorization"])
    }

    @Test fun `forgot password normalizes username and key like the web app`() = runTest {
        respond("""{"message":"PASSWORD_RESET_SUCCESS","newRecoveryKey":"ABCD-EFGH","rotatedAt":"2026-12-02T03:14:41.450Z"}""")
        val result = auth.resetForgottenPassword("  Pat ", " abcd-1234 ", testPassword)
        assertTrue(result is ApiResult.Success)
        assertEquals(
            buildJsonObject {
                put("username", "pat")
                put("recoveryKey", "ABCD-1234")
                put("newPassword", testPassword)
            },
            server.takeRequest().bodyJson(),
        )
    }

    @Test fun `device token status sends key id header`() = runTest {
        respond("""{"hasActiveToken":true}""")
        assertEquals(ApiResult.Success(true), auth.hasActiveDeviceToken("device-1"))
        val request = server.takeRequest()
        assertEquals("/auth/device-token/current/status", request.url.encodedPath)
        assertEquals("device-1", request.headers["x-device-key-id"])
    }

    @Test fun `bounty draft sends explicit nulls so updates can clear fields`() = runTest {
        respond()
        val draft = BountyTemplateDraft(title = "Dishes", emoji = "🍽️", rewardType = RewardKind.CUSTOM, rewardValue = "$1")
        bounties.updateTemplate("b1", draft)

        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/bounties/b1", request.url.encodedPath)
        assertEquals(
            json(
                """{"title":"Dishes","emoji":"🍽️","rewardType":"CUSTOM","rewardValue":"$1","isFCFS":false,
                "requiresPhoto":false,"themeColor":null,"deadlineHours":null,"recurrenceEnabled":false,
                "recurrenceCadence":null,"recurrencePattern":null,"recurrenceDayOfWeek":null,
                "recurrenceDayOfMonth":null,"recurrenceWeekOfMonth":null,"recurrenceMonthOfYear":null,
                "streakEnabled":false,"streakMilestones":[]}""",
            ),
            request.bodyJson(),
        )
    }

    @Test fun `recurring bounty draft encodes schedule and milestones`() = runTest {
        respond(Fixtures.read("bounty_created"))
        val draft = BountyTemplateDraft(
            title = "Make your bed", emoji = "🛏️", rewardType = RewardKind.TICKETS, rewardValue = "5",
            recurrence = Recurrence(RecurrenceCadence.WEEKLY, RecurrencePattern.DAY_OF_WEEK, 1, null, null, null),
            streakEnabled = true,
            streakMilestones = listOf(StreakMilestone(null, 3, RewardKind.TICKETS, "10")),
        )
        val result = bounties.createTemplate("fam1", draft)
        assertTrue(result is ApiResult.Success)

        val body = server.takeRequest().bodyJson().jsonObject
        assertEquals(json("true"), body["recurrenceEnabled"])
        assertEquals(json("\"WEEKLY\""), body["recurrenceCadence"])
        assertEquals(json("\"DAY_OF_WEEK\""), body["recurrencePattern"])
        assertEquals(json("1"), body["recurrenceDayOfWeek"])
        assertEquals(json("true"), body["streakEnabled"])
        // New milestones have no id; the server rebuilds milestones from threshold/rewardType/rewardValue.
        assertEquals(json("""[{"threshold":3,"rewardType":"TICKETS","rewardValue":"10"}]"""), body["streakMilestones"])
    }

    @Test fun `complete without photo sends empty object`() = runTest {
        respond()
        bounties.complete("a1")
        val request = server.takeRequest()
        assertEquals("/bounty-assignments/a1/complete", request.url.encodedPath)
        assertEquals(json("{}"), request.bodyJson())
    }

    @Test fun `deny sends reason, notes and resubmit flag`() = runTest {
        respond(Fixtures.read("bounty_assignment_denied"))
        bounties.deny("a1", DenialReason.LOW_EFFORT, null)
        assertEquals(
            json("""{"denialReason":"LOW_EFFORT","denialNotes":"","allowResubmit":true}"""),
            server.takeRequest().bodyJson(),
        )
    }

    @Test fun `pause series defaults to auto-resume skip`() = runTest {
        respond()
        bounties.pauseSeries("s1")
        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/bounty-series/s1/pause", request.url.encodedPath)
        assertEquals(json("""{"autoResumeSkipNext":true}"""), request.bodyJson())
    }

    @Test fun `complete with a photo sends the uploaded media url`() = runTest {
        respond()
        bounties.complete("a1", photoUrl = "/media/0123456789abcdef0123456789abcdef")
        assertEquals(json("""{"photoUrl":"/media/0123456789abcdef0123456789abcdef"}"""), server.takeRequest().bodyJson())
    }

    @Test fun `image upload posts raw bytes with the kind`() = runTest {
        respond(Fixtures.read("media_upload"), code = 201)
        val bytes = byteArrayOf(1, 2, 3, 4)
        val result = app.uploadImage(MediaKind.TASK_PHOTO, bytes, "image/png")
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/media", request.url.encodedPath)
        assertEquals("TASK_PHOTO", request.url.queryParameter("kind"))
        assertEquals("image/png", request.headers["Content-Type"])
        assertTrue(request.body!!.toByteArray().contentEquals(bytes))
        assertTrue((result as ApiResult.Success).data.url.startsWith("/media/"))
    }

    @Test fun `preferences send only what changed, and null to reset the theme`() = runTest {
        respond(Fixtures.read("preferences"))
        app.updatePreferences(theme = AppTheme.LEMONADE)
        assertEquals(json("""{"theme":"LEMONADE"}"""), server.takeRequest().bodyJson())

        respond(Fixtures.read("preferences"))
        app.updatePreferences(celebrations = false)
        assertEquals(json("""{"celebrations":false}"""), server.takeRequest().bodyJson())

        respond(Fixtures.read("preferences"))
        app.updatePreferences(clearTheme = true)
        assertEquals(json("""{"theme":null}"""), server.takeRequest().bodyJson())
    }

    @Test fun `clearing a goal sends an explicit null`() = runTest {
        respond("""{"goalStoreItemId":null,"goal":null}""")
        val result = app.setGoal("kid", null)
        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/users/kid/goal", request.url.encodedPath)
        assertEquals(json("""{"storeItemId":null}"""), request.bodyJson())
        assertEquals(ApiResult.Success(null), result)
    }

    @Test fun `week asks for the given day`() = runTest {
        respond(Fixtures.read("week"))
        app.week("kid", java.time.LocalDate.parse("2026-11-25"))
        assertEquals("2026-11-25", server.takeRequest().url.queryParameter("start"))
    }

    @Test fun `user update sends only changed keys and null to remove avatar`() = runTest {
        respond(Fixtures.read("user_updated"))
        users.updateUser("u1", UserUpdate(displayName = "Casey", avatar = AvatarChange.Remove))
        val request = server.takeRequest()
        assertEquals("PATCH", request.method)
        assertEquals(json("""{"displayName":"Casey","avatarUrl":null}"""), request.bodyJson())
    }

    @Test fun `card style is set by id, cleared with null, and read back`() = runTest {
        respond(Fixtures.read("user_updated").replaceFirst("{", "{\"cardStyle\":\"stars_lilac\","))
        val updated = users.updateUser("kid1", UserUpdate(cardStyle = CardStyleChange.Set("stars_lilac")))
        assertEquals(json("""{"cardStyle":"stars_lilac"}"""), server.takeRequest().bodyJson())
        assertEquals("stars_lilac", (updated as ApiResult.Success).data.cardStyle)

        respond(Fixtures.read("user_updated"))
        val cleared = users.updateUser("kid1", UserUpdate(cardStyle = CardStyleChange.Clear))
        assertEquals(json("""{"cardStyle":null}"""), server.takeRequest().bodyJson())
        assertEquals(null, (cleared as ApiResult.Success).data.cardStyle)
    }

    @Test fun `child history uses userId query`() = runTest {
        respond(Fixtures.read("history"))
        val result = activity.history("fam1", userId = "kid 1")
        assertTrue(result is ApiResult.Success)
        val request = server.takeRequest()
        assertEquals("/families/fam1/history", request.url.encodedPath)
        assertEquals("kid 1", request.url.queryParameter("userId"))
    }

    @Test fun `family history omits userId query`() = runTest {
        respond("[]")
        activity.history("fam1")
        assertNull(server.takeRequest().url.queryParameter("userId"))
    }
}
