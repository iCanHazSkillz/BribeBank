package com.homeflixlab.bribebank.feature.home

import com.homeflixlab.bribebank.core.model.BountyAssignment
import com.homeflixlab.bribebank.core.model.BountyStatus
import com.homeflixlab.bribebank.core.model.BountyTemplate
import com.homeflixlab.bribebank.core.model.Denial
import com.homeflixlab.bribebank.core.model.DenialReason
import com.homeflixlab.bribebank.core.model.HistoryEvent
import com.homeflixlab.bribebank.core.model.RewardKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class HomeFormatTest {

    private val zone = ZoneOffset.UTC
    private val now = Instant.parse("2026-12-03T15:00:00Z")

    private fun template(
        tickets: String = "5",
        photo: Boolean = false,
        fcfs: Boolean = false,
        kind: RewardKind = RewardKind.TICKETS,
    ) = BountyTemplate("t", "f", "Dishes", "🍽️", kind, tickets, null, fcfs, photo, null, null, null, false, emptyList())

    private fun assignment(
        status: BountyStatus = BountyStatus.IN_PROGRESS,
        expires: Instant? = null,
        denial: Denial? = null,
        bounty: BountyTemplate = template(),
    ) = BountyAssignment(
        "a", "f", "t", "kid", "dad", "Dad", status, now, null, denial, null, expires, null, bounty, null,
        isRecurring = false, streakEnabled = false,
    )

    @Test fun `due text says when and how long`() {
        assertEquals("due 7 PM · 4 h left", HomeFormat.due(Instant.parse("2026-12-03T19:00:00Z"), now, zone).uppercaseAmPm())
        assertEquals("due 3:30 PM · 30 min left", HomeFormat.due(Instant.parse("2026-12-03T15:30:00Z"), now, zone).uppercaseAmPm())
        assertEquals("overdue", HomeFormat.due(Instant.parse("2026-12-03T14:00:00Z"), now, zone))
        assertTrue(HomeFormat.due(Instant.parse("2026-12-05T18:00:00Z"), now, zone).startsWith("due "))
    }

    @Test fun `a denied task reads as a redo with the parent's note`() {
        val (line, highlight) = HomeFormat.taskLine(
            assignment(BountyStatus.DENIED, denial = Denial(DenialReason.NOT_COMPLETED, "Floor still has Lego", null)), now, zone,
        )
        assertEquals("redo · \"Floor still has Lego\"", line)
        assertTrue(highlight)
        val (noNote, _) = HomeFormat.taskLine(assignment(BountyStatus.DENIED, denial = Denial(DenialReason.LOW_EFFORT, null, null)), now, zone)
        assertEquals("redo · needs more effort", noNote)
    }

    @Test fun `task line lists what matters`() {
        val (line, highlight) = HomeFormat.taskLine(assignment(bounty = template(photo = true)), now, zone)
        assertEquals("photo needed", line)
        assertFalse(highlight)
        assertEquals("first to grab it", HomeFormat.taskLine(assignment(BountyStatus.OFFERED, bounty = template(fcfs = true)), now, zone).first)
        assertEquals("reward: Pizza", HomeFormat.taskLine(assignment(bounty = template(tickets = "Pizza", kind = RewardKind.CUSTOM)), now, zone).first)
        assertEquals("sent · waiting for a check", HomeFormat.taskLine(assignment(BountyStatus.COMPLETED), now, zone).first)
        assertEquals("whenever you're ready", HomeFormat.taskLine(assignment(), now, zone).first)
    }

    @Test fun `points only for ticket rewards`() {
        assertEquals("+5", HomeFormat.points(assignment()))
        assertEquals(null, HomeFormat.points(assignment(bounty = template(tickets = "Pizza", kind = RewardKind.CUSTOM))))
    }

    @Test fun `relative times`() {
        assertEquals("just now", HomeFormat.timeAgo(now, now, zone))
        assertEquals("12 min ago", HomeFormat.timeAgo(now.minusSeconds(12 * 60), now, zone))
        assertEquals("3 h ago", HomeFormat.timeAgo(now.minusSeconds(3 * 3600), now, zone))
        assertEquals("yesterday", HomeFormat.timeAgo(now.minusSeconds(24 * 3600), now, zone))
        assertEquals("today", HomeFormat.dayLabel(LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 3)))
        assertEquals(LocalDate.of(2026, 11, 30), HomeFormat.weekStart(LocalDate.of(2026, 12, 3)))
    }

    @Test fun `feed lines speak to the reader`() {
        fun event(action: String) = HistoryEvent("e", "f", "kid", "Ava", "Pick dinner", "🍕", action, "Dad", null, now)
        assertEquals("you asked to use Pick dinner", HomeFormat.feedLine(event("REWARD_CLAIMED"), forParent = false).title)
        assertEquals("Ava · wants to use Pick dinner", HomeFormat.feedLine(event("REWARD_CLAIMED"), forParent = true).title)
        assertEquals(HomeFormat.FeedKind.SENT_BACK, HomeFormat.feedLine(event("DENIED_TASK"), forParent = false).kind)
        assertEquals(HomeFormat.FeedKind.NEUTRAL, HomeFormat.feedLine(event("SOMETHING_NEW"), forParent = false).kind)
    }

    /** AM/PM markers vary by locale ("p.m."); normalize for the assertion. */
    private fun String.uppercaseAmPm() = replace("p.m.", "PM").replace("a.m.", "AM").replace("pm", "PM").replace("am", "AM")
}
