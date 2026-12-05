package com.homeflixlab.bribebank.feature.parent

import com.homeflixlab.bribebank.core.model.BountyAssignment
import com.homeflixlab.bribebank.core.model.BountyStatus
import com.homeflixlab.bribebank.core.model.SeriesInfo
import com.homeflixlab.bribebank.feature.parent.KidTaskActions.Action
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class KidTaskActionsTest {
    private fun task(series: SeriesInfo?) = BountyAssignment(
        "a", "f", "t", "kid", "dad", "Dad", BountyStatus.IN_PROGRESS, Instant.EPOCH, null, null, null, null, null, null,
        series = series, isRecurring = series != null, streakEnabled = false,
    )

    private fun series(active: Boolean = true, paused: Boolean = false) = SeriesInfo("s", active, paused, null, null, 0, null, true)

    @Test fun `a repeating task pauses or resumes, and can stop`() {
        assertEquals(listOf(Action.PAUSE, Action.STOP), KidTaskActions.of(task(series())))
        assertEquals(listOf(Action.RESUME, Action.STOP), KidTaskActions.of(task(series(paused = true))))
    }

    @Test fun `a one-off, or a stopped series, can only be taken off the list`() {
        assertEquals(listOf(Action.REMOVE), KidTaskActions.of(task(null)))
        assertEquals(listOf(Action.REMOVE), KidTaskActions.of(task(series(active = false))))
    }
}
