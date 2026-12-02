package com.homeflixlab.bribebank.core.model

import com.homeflixlab.bribebank.core.network.mapper.toRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BountyTemplateDraftTest {

    private val weekly = Recurrence(RecurrenceCadence.WEEKLY, RecurrencePattern.DAY_OF_WEEK, 1, null, null, null)
    private val base = BountyTemplateDraft(title = "Chore", emoji = "🧹", rewardType = RewardKind.CUSTOM, rewardValue = "$1")

    @Test fun `valid one-off draft`() = assertEquals(emptyList<String>(), base.validate())

    @Test fun `valid recurring draft with streak`() = assertEquals(
        emptyList<String>(),
        base.copy(
            recurrence = weekly,
            streakEnabled = true,
            streakMilestones = listOf(StreakMilestone(null, 3, RewardKind.TICKETS, "5")),
        ).validate(),
    )

    @Test fun `mirrors server rules`() {
        assertEquals(listOf("RECURRING_NOT_ALLOWED_WITH_DEADLINE"), base.copy(recurrence = weekly, deadlineHours = 2).validate())
        assertEquals(listOf("RECURRING_NOT_ALLOWED_WITH_FCFS"), base.copy(recurrence = weekly, isFcfs = true).validate())
        assertEquals(listOf("STREAK_REQUIRES_RECURRING"), base.copy(streakEnabled = true).validate())
        assertEquals(listOf("INVALID_DEADLINE_HOURS"), base.copy(deadlineHours = 0).validate())
        assertEquals(listOf("INVALID_TICKET_AMOUNT"), base.copy(rewardType = RewardKind.TICKETS, rewardValue = "lots").validate())
        assertEquals(listOf("MISSING_FIELDS"), base.copy(title = " ").validate())
        val dupes = listOf(StreakMilestone(null, 3, RewardKind.TICKETS, "5"), StreakMilestone(null, 3, RewardKind.CUSTOM, "x"))
        assertEquals(
            listOf("DUPLICATE_STREAK_THRESHOLD"),
            base.copy(recurrence = weekly, streakEnabled = true, streakMilestones = dupes).validate(),
        )
    }

    @Test fun `request drops streak data for non-recurring tasks`() {
        val request = base.copy(streakEnabled = true, streakMilestones = listOf(StreakMilestone(null, 3, RewardKind.TICKETS, "5"))).toRequest()
        assertFalse(request.recurrenceEnabled)
        assertFalse(request.streakEnabled)
        assertTrue(request.streakMilestones.isEmpty())
    }
}
