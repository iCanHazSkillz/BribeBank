package com.homeflixlab.bribebank.core.push

import com.homeflixlab.bribebank.core.network.ApiError
import com.homeflixlab.bribebank.core.network.ApiResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

class PushMessageTest {

    private fun push(type: String, actions: String = "", targetId: String? = "a1", tag: String? = null) =
        PushMessage.parse(buildMap {
            put("type", type)
            put("title", "Title")
            put("body", "Body")
            put("actions", actions)
            targetId?.let { put("targetId", it) }
            tag?.let { put("tag", it) }
        })!!

    @Test fun `a server push becomes a message, anything else is ignored`() {
        val message = push("TASK_COMPLETED", "APPROVE,SEND_BACK")
        assertEquals(listOf("APPROVE", "SEND_BACK"), message.serverActions)
        assertEquals("a1", message.targetId)
        assertNull(PushMessage.parse(mapOf("type" to "TASK_COMPLETED")))
        assertNull(PushMessage.parse(emptyMap()))
        assertEquals("GENERAL", PushMessage.parse(mapOf("title" to "Hi"))!!.type)
    }

    @Test fun `parents get approve and review, never send back from the shade`() {
        assertEquals(listOf(PushAction.APPROVE, PushAction.REVIEW), push("TASK_COMPLETED", "APPROVE,SEND_BACK").buttons)
        assertEquals(listOf(PushAction.APPROVE, PushAction.REVIEW), push("STORE_PURCHASE", "APPROVE,REJECT").buttons)
        // An older server without actions: the parent can still open it.
        assertEquals(listOf(PushAction.REVIEW), push("REWARD_CLAIMED").buttons)
    }

    @Test fun `kids get the buttons the server says can work`() {
        assertEquals(listOf(PushAction.GET_IT, PushAction.DONE, PushAction.REMIND), push("TASK_ASSIGNED", "GET_IT,DONE").buttons)
        assertEquals(listOf(PushAction.GET_IT, PushAction.REMIND), push("TASK_ASSIGNED", "GET_IT").buttons)
        assertEquals(listOf(PushAction.DONE), push("DEADLINE_WARNING", "DONE").buttons)
        assertEquals(emptyList<PushAction>(), push("TASK_VERIFIED").buttons)
        // Nothing to act on without a target.
        assertEquals(emptyList<PushAction>(), push("TASK_ASSIGNED", "GET_IT", targetId = null).buttons)
    }

    @Test fun `each kind lands in its own channel and opens the right place`() {
        assertEquals(PushChannel.APPROVALS, push("TASK_COMPLETED").channel)
        assertEquals(PushChannel.DEADLINES, push("DEADLINE_WARNING").channel)
        assertEquals(PushChannel.WINS, push("REWARD_ASSIGNED").channel)
        assertEquals(PushChannel.TICKETS, push("TICKETS_GIVEN").channel)
        assertEquals(PushChannel.UPDATES, push("SOMETHING_NEW").channel)
        assertEquals(PushDestination.Review("a1"), push("TASK_COMPLETED").destination)
        assertEquals(PushDestination.Inbox, push("STORE_PURCHASE").destination)
        assertEquals(PushDestination.Shop, push("GOAL_REACHED").destination)
        assertEquals(PushDestination.Home, push("TASK_ASSIGNED").destination)
    }

    @Test fun `one notification per thing`() {
        assertEquals(push("TASK_COMPLETED", tag = "task-completed").notificationId, push("TASK_COMPLETED", tag = "task-completed").notificationId)
        assertNotEquals(
            push("TASK_COMPLETED", tag = "task-completed").notificationId,
            push("TASK_COMPLETED", tag = "task-completed", targetId = "a2").notificationId,
        )
        // A message survives the trip through an intent or a worker.
        val message = push("TASK_ASSIGNED", "GET_IT,DONE", tag = "task-assigned")
        assertEquals(message, PushMessage.parse(message.toMap()))
    }

    @Test fun `open links go both ways and refuse odd ids`() {
        listOf(
            PushDestination.Home, PushDestination.Inbox, PushDestination.Review("abc-123"),
            PushDestination.Shop, PushDestination.Activity, PushDestination.Give,
        ).forEach { assertEquals(it, PushDestination.parse(it.toUri())) }
        assertEquals(PushDestination.Inbox, PushDestination.parse("bribebank://open?to=review&id=../../x"))
        assertNull(PushDestination.parse("bribebank://join?code=K7MX2Q"))
        assertNull(PushDestination.parse("bribebank://opener"))
        assertNull(PushDestination.parse(null))
        assertEquals(PushDestination.Home, PushDestination.parse("bribebank://open?to=somewhere"))
    }

    @Test fun `a button's result decides what the notification says`() {
        assertEquals(PushOutcome.DONE, PushOutcomes.of(ApiResult.Success(Unit)))
        assertEquals(PushOutcome.RETRY, PushOutcomes.of(ApiResult.Failure(ApiError.Network(IOException()))))
        assertEquals(PushOutcome.RETRY, PushOutcomes.of(ApiResult.Failure(ApiError.Http(503, null))))
        assertEquals(PushOutcome.ALREADY_HANDLED, PushOutcomes.of(ApiResult.Failure(ApiError.Http(400, "INVALID_STATUS"))))
        assertEquals(PushOutcome.NEEDS_APP, PushOutcomes.of(ApiResult.Failure(ApiError.Http(400, "PHOTO_REQUIRED"))))
        assertEquals(PushOutcome.SIGNED_OUT, PushOutcomes.of(ApiResult.Failure(ApiError.Unauthorized(null))))
        assertEquals("This one needs a photo. Tap to add it.", PushOutcomes.failedText(PushAction.DONE, PushOutcome.NEEDS_APP))
        assertEquals("This one's already taken.", PushOutcomes.failedText(PushAction.GET_IT, PushOutcome.ALREADY_HANDLED))
        assertEquals("Already taken care of.", PushOutcomes.failedText(PushAction.APPROVE, PushOutcome.ALREADY_HANDLED))
    }
}
