package com.homeflixlab.bribebank.core.realtime

import app.cash.turbine.test
import com.homeflixlab.bribebank.core.network.SessionEvent
import com.homeflixlab.bribebank.core.realtime.SyncTarget.ASSIGNED_REWARDS
import com.homeflixlab.bribebank.core.realtime.SyncTarget.BOUNTY_ASSIGNMENTS
import com.homeflixlab.bribebank.core.realtime.SyncTarget.BOUNTY_TEMPLATES
import com.homeflixlab.bribebank.core.realtime.SyncTarget.HISTORY
import com.homeflixlab.bribebank.core.realtime.SyncTarget.HOME
import com.homeflixlab.bribebank.core.realtime.SyncTarget.INBOX
import com.homeflixlab.bribebank.core.realtime.SyncTarget.WEEK
import com.homeflixlab.bribebank.core.realtime.SyncTarget.MEMBERS
import com.homeflixlab.bribebank.core.realtime.SyncTarget.NOTIFICATIONS
import com.homeflixlab.bribebank.core.realtime.SyncTarget.PROFILE
import com.homeflixlab.bribebank.core.realtime.SyncTarget.REWARD_TEMPLATES
import com.homeflixlab.bribebank.core.realtime.SyncTarget.STORE_ITEMS
import com.homeflixlab.bribebank.core.realtime.SyncTarget.WHEEL
import com.homeflixlab.bribebank.testing.TestNetwork
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RealtimeEventTest {

    @Test fun `parses every documented event type`() {
        assertEquals(RealtimeEvent.Connected, RealtimeEvent.parse("""{"type":"CONNECTED"}"""))
        assertEquals(
            RealtimeEvent.ChildAction("REWARD_CLAIMED", "a1", "u1"),
            RealtimeEvent.parse("""{"type":"CHILD_ACTION","familyId":"f","subtype":"REWARD_CLAIMED","id":"a1","userId":"u1","timestamp":1}"""),
        )
        assertEquals(
            RealtimeEvent.TemplateUpdate("BOUNTY_TEMPLATE", "UPDATED"),
            RealtimeEvent.parse("""{"type":"TEMPLATE_UPDATE","target":"BOUNTY_TEMPLATE","action":"UPDATED"}"""),
        )
        assertEquals(RealtimeEvent.WalletUpdate("TASK_VERIFIED"), RealtimeEvent.parse("""{"type":"WALLET_UPDATE","reason":"TASK_VERIFIED"}"""))
        assertEquals(
            RealtimeEvent.TicketsGiven("u1", 5, 30),
            RealtimeEvent.parse("""{"type":"TICKETS_GIVEN","userId":"u1","amount":5,"newBalance":30}"""),
        )
        assertEquals(
            RealtimeEvent.StoreItemChanged("STORE_ITEM_DELETED", "i1"),
            RealtimeEvent.parse("""{"type":"STORE_ITEM_DELETED","itemId":"i1"}"""),
        )
        assertEquals(
            RealtimeEvent.StorePurchase("u1", "i1", "a1", 12),
            RealtimeEvent.parse("""{"type":"STORE_PURCHASE","userId":"u1","itemId":"i1","assignmentId":"a1","newBalance":12}"""),
        )
        assertEquals(
            RealtimeEvent.GoalReached("u1", "i1"),
            RealtimeEvent.parse("""{"type":"GOAL_REACHED","familyId":"f","userId":"u1","storeItemId":"i1","timestamp":1}"""),
        )
    }

    @Test fun `unknown types and odd payloads are tolerated`() {
        assertEquals(RealtimeEvent.Unknown("DEADLINE_WARNING"), RealtimeEvent.parse("""{"type":"DEADLINE_WARNING","x":[1]}"""))
        assertEquals(RealtimeEvent.Unknown(null), RealtimeEvent.parse("""{"nope":true}"""))
        assertEquals(RealtimeEvent.WalletUpdate(null), RealtimeEvent.parse("""{"type":"WALLET_UPDATE","reason":{"weird":1}}"""))
        assertNull(RealtimeEvent.parse("not json"))
        assertNull(RealtimeEvent.parse("[1,2]"))
    }
}

class SyncTargetTest {

    private fun targets(json: String) = SyncTarget.forEvent(RealtimeEvent.parse(json)!!)

    @Test fun `child actions refresh the matching assignments and feeds`() {
        assertEquals(setOf(ASSIGNED_REWARDS, HISTORY, NOTIFICATIONS, HOME, WEEK, INBOX), targets("""{"type":"CHILD_ACTION","subtype":"REWARD_CLAIMED"}"""))
        assertEquals(setOf(BOUNTY_ASSIGNMENTS, HISTORY, NOTIFICATIONS, HOME, WEEK, INBOX), targets("""{"type":"CHILD_ACTION","subtype":"TASK_COMPLETED"}"""))
    }

    @Test fun `template updates refresh templates (and task assignments for bounties)`() {
        assertEquals(setOf(REWARD_TEMPLATES), targets("""{"type":"TEMPLATE_UPDATE","target":"REWARD_TEMPLATE"}"""))
        assertEquals(setOf(BOUNTY_TEMPLATES, BOUNTY_ASSIGNMENTS, HOME, WEEK, INBOX), targets("""{"type":"TEMPLATE_UPDATE","target":"BOUNTY_TEMPLATE"}"""))
    }

    @Test fun `wallet reasons`() {
        assertTrue(PROFILE in targets("""{"type":"WALLET_UPDATE","reason":"TASK_VERIFIED"}"""))
        assertTrue(ASSIGNED_REWARDS in targets("""{"type":"WALLET_UPDATE","reason":"TASK_VERIFIED"}"""))
        assertEquals(setOf(WHEEL), targets("""{"type":"WALLET_UPDATE","reason":"WHEEL_UPDATED"}"""))
        assertEquals(setOf(WHEEL), targets("""{"type":"WALLET_UPDATE","reason":"CONVERSION_RATE_UPDATED"}"""))
        assertEquals(setOf(MEMBERS, PROFILE, HOME, WEEK, INBOX), targets("""{"type":"WALLET_UPDATE","reason":"FAMILY_MEMBERS_UPDATED"}"""))
        assertTrue(HOME in targets("""{"type":"WALLET_UPDATE","reason":"GOAL_UPDATED"}"""))
        assertTrue(PROFILE in targets("""{"type":"WALLET_UPDATE","reason":"WHEEL_SPIN"}"""))
        assertEquals(SyncTarget.ALL, targets("""{"type":"WALLET_UPDATE","reason":"SOMETHING_NEW"}"""))
        assertEquals(SyncTarget.ALL, targets("""{"type":"WALLET_UPDATE"}"""))
    }

    @Test fun `tickets, store and unknown`() {
        assertEquals(setOf(PROFILE, MEMBERS, HISTORY, NOTIFICATIONS, HOME, WEEK, INBOX), targets("""{"type":"TICKETS_GIVEN"}"""))
        // A store item may be someone's goal.
        assertEquals(setOf(STORE_ITEMS, HOME), targets("""{"type":"STORE_ITEM_ADDED"}"""))
        assertEquals(setOf(HOME), targets("""{"type":"GOAL_REACHED","userId":"u1"}"""))
        assertTrue(ASSIGNED_REWARDS in targets("""{"type":"STORE_PURCHASE"}"""))
        assertEquals(SyncTarget.ALL, targets("""{"type":"CONNECTED"}"""))
        assertEquals(SyncTarget.ALL, targets("""{"type":"BRAND_NEW"}"""))
    }

    @Test fun `backoff grows, caps and jitters`() {
        val backoff = Backoff(baseMillis = 1_000, maxMillis = 30_000, random = kotlin.random.Random(1))
        val delays = (0..8).map(backoff::delayMillis)
        assertTrue(delays[0] in 800..1_200)
        assertTrue(delays[3] in 6_400..9_600)
        assertTrue(delays.drop(5).all { it in 24_000..36_000 })
    }
}

class RealtimeClientTest {

    private lateinit var server: MockWebServer
    private lateinit var net: TestNetwork

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
        net = TestNetwork({ server.url("/") })
    }

    @After fun tearDown() = server.close()

    private fun client() = RealtimeClient({ net.client }, net.json, net.sessionEvents, Backoff(baseMillis = 1, maxMillis = 1))

    private fun sse(vararg payloads: String) = MockResponse.Builder()
        .addHeader("Content-Type", "text/event-stream")
        .body(payloads.joinToString("") { "data: $it\n\n" } + ":keepalive\n\n")
        .build()

    @Test fun `streams events and reconnects when the stream ends`() = runBlocking {
        server.enqueue(sse("""{"type":"CONNECTED"}""", """{"type":"TICKETS_GIVEN","userId":"u1","amount":3,"newBalance":9}"""))
        server.enqueue(sse("""{"type":"CONNECTED"}""", """{"type":"STORE_ITEM_ADDED","itemId":"i9"}"""))
        val realtime = client()

        val events = withTimeout(5_000) { realtime.events("jwt-1").take(4).toList() }

        assertEquals(
            listOf(
                RealtimeEvent.Connected,
                RealtimeEvent.TicketsGiven("u1", 3, 9),
                RealtimeEvent.Connected,
                RealtimeEvent.StoreItemChanged("STORE_ITEM_ADDED", "i9"),
            ),
            events,
        )
        val first = server.takeRequest()
        assertEquals("/events", first.url.encodedPath)
        assertEquals("jwt-1", first.url.queryParameter("token"))
        assertEquals(RealtimeStatus.DISCONNECTED, realtime.status.value) // collection ended
    }

    @Test fun `stale token stops reconnecting and signals session expiry`() = runBlocking {
        server.enqueue(MockResponse.Builder().code(401).body("""{"error":"SESSION_STALE"}""").build())
        val realtime = client()

        net.sessionEvents.events.test {
            val events = withTimeout(5_000) { realtime.events("old").toList() } // completes instead of retrying
            assertTrue(events.isEmpty())
            assertEquals(SessionEvent.Expired(stale = true), awaitItem())
        }
        assertEquals(1, server.requestCount)
    }

    @Test fun `server errors are retried`() = runBlocking {
        server.enqueue(MockResponse.Builder().code(502).body("bad gateway").build())
        server.enqueue(sse("""{"type":"CONNECTED"}"""))
        val events = withTimeout(5_000) { client().events("jwt").take(1).toList() }
        assertEquals(listOf(RealtimeEvent.Connected), events)
        assertEquals(2, server.requestCount)
    }
}
