package com.homeflixlab.bribebank.feature.teen

import com.homeflixlab.bribebank.core.model.BountyAssignment
import com.homeflixlab.bribebank.core.model.BountyStatus
import com.homeflixlab.bribebank.core.model.BountyTemplate
import com.homeflixlab.bribebank.core.model.RewardKind
import com.homeflixlab.bribebank.core.model.SeriesInfo
import com.homeflixlab.bribebank.core.network.ApiError
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.time.Instant

class TeenLogicTest {

    private fun template(fcfs: Boolean = false, photo: Boolean = false, deadlineHours: Int? = null) =
        BountyTemplate("t", "f", "Dishes", "🍽️", RewardKind.TICKETS, "5", null, fcfs, photo, null, deadlineHours, null, false, emptyList())

    private fun task(status: BountyStatus, bounty: BountyTemplate = template(), paused: Boolean = false) = BountyAssignment(
        "a", "f", "t", "kid", "dad", "Dad", status, Instant.EPOCH, null, null, null, null, null, bounty,
        series = if (paused) SeriesInfo("s", true, true, Instant.EPOCH, null, 0, null, true) else null,
        isRecurring = paused, streakEnabled = false,
    )

    @Test fun `the main action follows the task's state`() {
        assertEquals(TaskAction.WAITING, taskAction(task(BountyStatus.COMPLETED)))
        assertEquals(TaskAction.PAUSED, taskAction(task(BountyStatus.OFFERED, paused = true)))
        assertEquals(TaskAction.GRAB, taskAction(task(BountyStatus.OFFERED, template(fcfs = true))))
        assertEquals(TaskAction.START, taskAction(task(BountyStatus.OFFERED, template(deadlineHours = 4))))
        // Plain offered chores are one tap: accepted and sent together.
        assertEquals(TaskAction.DONE, taskAction(task(BountyStatus.OFFERED)))
        assertEquals(TaskAction.DONE, taskAction(task(BountyStatus.IN_PROGRESS, template(deadlineHours = 4))))
        assertEquals(TaskAction.PHOTO, taskAction(task(BountyStatus.DENIED, template(photo = true))))
        assertEquals(TaskAction.PHOTO, taskAction(task(BountyStatus.OFFERED, template(photo = true))))
    }

    @Test fun `errors read like the rest of the app`() {
        assertEquals("this one's paused for now", TeenViewModel.errorText(ApiError.Http(409, "SERIES_PAUSED")))
        assertEquals("that's gone. someone else may have grabbed it", TeenViewModel.errorText(ApiError.Http(404, "NOT_FOUND")))
        assertEquals("too slow. someone else grabbed it", TeenViewModel.errorText(ApiError.Http(409, "TASK_TAKEN")))
        assertEquals("you're offline. try again when you're back", TeenViewModel.errorText(ApiError.Network(IOException())))
        assertEquals("something went wrong. try again", TeenViewModel.errorText(ApiError.Http(500, null)))
        assertEquals("too late. a parent already checked it", TeenViewModel.errorText(ApiError.Http(409, "ALREADY_CHECKED")))
    }
}
