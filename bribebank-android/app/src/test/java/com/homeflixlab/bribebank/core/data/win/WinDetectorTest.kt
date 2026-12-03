package com.homeflixlab.bribebank.core.data.win

import com.homeflixlab.bribebank.core.model.Goal
import com.homeflixlab.bribebank.core.model.HistoryEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class WinDetectorTest {

    private fun event(action: String, title: String, actor: String = "Dad") =
        HistoryEvent("e", "f", "kid", "Kiddo", title, "", action, actor, null, Instant.EPOCH)

    private val goal = Goal("item", "Headphones", 100, null, remaining = 10, reached = false)

    @Test fun `no win the first time, or when tickets went down`() {
        assertNull(WinDetector.detect(seen = null, balance = 50, goal = null, history = emptyList()))
        assertNull(WinDetector.detect(seen = 50, balance = 50, goal = null, history = emptyList()))
        assertNull(WinDetector.detect(seen = 50, balance = 20, goal = null, history = emptyList()))
    }

    @Test fun `tickets in since last look are a win, explained by the newest event`() {
        val history = listOf(event("VERIFIED_TASK", "Dishes"), event("RECEIVED_TICKETS", "5 Tickets"))
        assertEquals(Win(10, 60, "Dishes approved", null), WinDetector.detect(50, 60, null, history))
        assertEquals("Dad sent you tickets", WinDetector.headline(listOf(event("TASK_ASSIGNED", "x"), event("RECEIVED_TICKETS", "5 Tickets"))))
        assertEquals("refund back", WinDetector.headline(listOf(event("RECEIVED_TICKETS", "Refunded 25 tickets"))))
        assertEquals("streak bonus", WinDetector.headline(listOf(event("EARNED_STREAK_TICKETS", "10 Tickets"))))
        assertEquals("tickets in", WinDetector.headline(emptyList()))
    }

    @Test fun `crossing the goal's cost unlocks it, once`() {
        assertEquals(goal, WinDetector.detect(90, 105, goal, emptyList())!!.goalUnlocked)
        assertNull(WinDetector.detect(100, 110, goal, emptyList())!!.goalUnlocked) // already there
        assertNull(WinDetector.detect(80, 95, goal, emptyList())!!.goalUnlocked) // not yet
    }
}
