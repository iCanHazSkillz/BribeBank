package com.homeflixlab.bribebank.feature.home

import com.homeflixlab.bribebank.core.model.AppNotification
import com.homeflixlab.bribebank.core.model.HistoryEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class ActivityFeedTest {

    private var seq = 0
    private fun event(action: String, title: String, at: String, metadata: String? = null) =
        HistoryEvent("e${seq++}", "f", "kid", "Kiddo", title, "", action, "Dad", metadata, Instant.parse(at))

    private fun task(id: String) = """{"version":1,"lifecycleType":"TASK","bountyAssignmentId":"$id"}"""

    @Test fun `an approval and its payout become one row with the amount`() {
        val history = listOf(
            event("EARNED_TICKETS", "10 Tickets", "2026-12-03T10:00:01Z", task("a1")),
            event("VERIFIED_TASK", "Dishes", "2026-12-03T10:00:00Z", task("a1")),
            event("RECEIVED_TICKETS", "5 Tickets", "2026-12-03T09:00:00Z"),
        )
        val feed = ActivityFeed.build(history, emptyList(), forParent = false)
        assertEquals(listOf("VERIFIED_TASK", "RECEIVED_TICKETS"), feed.map { it.event.action })
        assertEquals(listOf(10, 5), feed.map { it.amount })
        assertEquals("Dishes · approved", feed[0].line.title)
        assertEquals("Dad sent tickets", feed[1].line.title)
    }

    @Test fun `spending shows as a minus from the metadata`() {
        val buy = event("STORE_PURCHASE_REQUESTED", "STORE: Lego", "2026-12-03T10:00:00Z", """{"ticketCost":25}""")
        val spin = event("WHEEL_SPIN_LOST", "Try again", "2026-12-03T10:00:00Z", """{"ticketCost":2}""")
        assertEquals(-25, ActivityFeed.amount(buy))
        assertEquals(-2, ActivityFeed.amount(spin))
        assertEquals("bought Lego", HomeFormat.feedLine(buy, forParent = false).title)
        assertNull(ActivityFeed.amount(event("TASK_ASSIGNED", "Dishes", "2026-12-03T10:00:00Z")))
        assertEquals("−25", ActivityFeed.formatAmount(-25))
        assertEquals("+10", ActivityFeed.formatAmount(10))
    }

    @Test fun `rows since the oldest unread notification are new`() {
        val history = listOf(
            event("TASK_ASSIGNED", "Walk dog", "2026-12-03T12:00:00Z"),
            event("TASK_ASSIGNED", "Dishes", "2026-12-03T10:00:00Z"),
        )
        val unread = listOf(AppNotification("n", "kid", "New task: Walk dog", isRead = false, timestamp = Instant.parse("2026-12-03T12:00:01Z")))
        assertEquals(listOf(true, false), ActivityFeed.build(history, unread, false).map { it.unread })
        val read = unread.map { it.copy(isRead = true) }
        assertEquals(listOf(false, false), ActivityFeed.build(history, read, false).map { it.unread })
    }
}
