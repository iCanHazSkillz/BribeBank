package com.homeflixlab.bribebank.widget

import com.homeflixlab.bribebank.core.data.win.GiftDetector
import com.homeflixlab.bribebank.core.model.AssignedReward
import com.homeflixlab.bribebank.core.model.BountyAssignment
import com.homeflixlab.bribebank.core.model.BountyStatus
import com.homeflixlab.bribebank.core.model.BountyTemplate
import com.homeflixlab.bribebank.core.model.CurrentUser
import com.homeflixlab.bribebank.core.model.DayTotals
import com.homeflixlab.bribebank.core.model.Goal
import com.homeflixlab.bribebank.core.model.Home
import com.homeflixlab.bribebank.core.model.KidSummary
import com.homeflixlab.bribebank.core.model.PrizeStatus
import com.homeflixlab.bribebank.core.model.PrizeType
import com.homeflixlab.bribebank.core.model.RewardKind
import com.homeflixlab.bribebank.core.model.Role
import com.homeflixlab.bribebank.core.model.StreakSummary
import com.homeflixlab.bribebank.core.model.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class WidgetSnapshotTest {
    private val now = Instant.parse("2026-12-06T15:00:00Z")
    private val today = DayTotals(LocalDate.of(2026, 12, 6), earned = 12, spent = 0)

    private fun user(role: Role, balance: Int = 60) =
        CurrentUser(User("u", "f", "maya", "Maya", role, "blue", null, balance), null)

    private fun task(id: String, status: BountyStatus, title: String = id) = BountyAssignment(
        id, "f", "t", "u", "dad", "Dad", status, now, null, null, null, null, null,
        BountyTemplate("t", "f", title, "🧹", RewardKind.TICKETS, "5", null, false, false, null, null, null, false, emptyList()),
        null, isRecurring = false, streakEnabled = false,
    )

    @Test fun `signed out shows the sign-in nudge`() {
        assertFalse(WidgetSnapshot.from(null, null).signedIn)
    }

    @Test fun `a kid sees balance, goal, best streak and redos first`() {
        val home = Home(
            timezone = "America/Edmonton",
            today = today,
            goal = Goal("g", "AirPods", 100, null, remaining = 40, reached = false),
            tasks = listOf(
                task("a", BountyStatus.IN_PROGRESS), task("b", BountyStatus.OFFERED), task("c", BountyStatus.DENIED),
                task("d", BountyStatus.COMPLETED), task("e", BountyStatus.IN_PROGRESS), task("f", BountyStatus.IN_PROGRESS),
            ),
            streaks = listOf(
                StreakSummary("s1", "b1", "Make bed", "🛏️", null, 3, paused = false),
                StreakSummary("s2", "b2", "Read", "📚", null, 9, paused = true),
            ),
        )
        val s = WidgetSnapshot.from(user(Role.CHILD), home)
        assertEquals(60, s.balance)
        assertEquals(12, s.earnedToday)
        assertEquals(0.6f, s.goal!!.progress, 0.001f)
        // A paused streak isn't the one to show.
        assertEquals(WidgetStreak(3, "Make bed", "🛏️"), s.streak)
        assertEquals(listOf("c", "b", "a", "e"), s.tasks.map { it.title })
        assertEquals(listOf("redo", "new", null, null), s.tasks.map { it.note })
        // The sent one (waiting for a check) isn't to do; one more doesn't fit.
        assertEquals(1, s.moreTasks)
    }

    @Test fun `a parent sees what's waiting and from whom`() {
        val home = Home(
            timezone = "UTC",
            today = today,
            inboxCount = 3,
            kids = listOf(
                KidSummary("k1", "Maya", null, 10, today, openTasks = 1, waitingCount = 2),
                KidSummary("k2", "Leo", null, 5, today, openTasks = 0, waitingCount = 0),
                KidSummary("k3", "Ava", null, 5, today, openTasks = 0, waitingCount = 1),
            ),
        )
        val s = WidgetSnapshot.from(user(Role.PARENT), home)
        assertTrue(s.isParent)
        assertEquals(3, s.waiting)
        assertEquals(listOf("Maya 2", "Ava 1"), s.waitingKids)
        assertNull(s.goal)
    }

    private fun reward(id: String, status: PrizeStatus = PrizeStatus.AVAILABLE, title: String = "Pizza night", at: Long = 0) = AssignedReward(
        id, "f", "r", "u", "Dad", status, now.plusSeconds(at), null, null, title, "🍕", null, PrizeType.PRIVILEGE, null,
    )

    @Test fun `new rewards arrive as presents, oldest first, once`() {
        val rewards = listOf(
            reward("new2", at = 20), reward("new1", at = 10), reward("old"),
            reward("used", PrizeStatus.REDEEMED), reward("bought", title = "STORE: Phone case"),
        )
        // First sighting: nothing is a present yet.
        assertEquals(emptyList<AssignedReward>(), GiftDetector.unopened(null, rewards))
        assertEquals(setOf("new2", "new1", "old"), GiftDetector.baseline(rewards))
        val seen = setOf("old", "gone")
        assertEquals(listOf("new1", "new2"), GiftDetector.unopened(seen, rewards).map { it.id })
        // Opening one remembers it and forgets rewards that no longer exist.
        assertEquals(setOf("old", "new1"), GiftDetector.remember(seen, rewards, listOf("new1")))
    }
}
