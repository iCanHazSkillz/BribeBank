package com.homeflixlab.bribebank.feature.parent

import com.homeflixlab.bribebank.core.model.Role
import com.homeflixlab.bribebank.core.model.User
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PendingGivesTest {

    private val foreground = MutableStateFlow(true)

    private fun TestScope.gives() = PendingGives(backgroundScope, foreground, fallbackMillis = 10_000)

    @Test fun `nothing is sent while the Undo is up`() = runTest {
        val gives = gives()
        var sent = 0
        gives.hold { sent++ }
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(0, sent)
        assertFalse(gives.isEmpty)
    }

    @Test fun `undo drops it, and nothing goes later`() = runTest {
        val gives = gives()
        var sent = 0
        val id = gives.hold { sent++ }
        assertTrue(gives.cancel(id))
        advanceTimeBy(20_000)
        runCurrent()
        assertEquals(0, sent)
        assertTrue(gives.isEmpty)
    }

    @Test fun `once the snackbar goes it's sent, once`() = runTest {
        val gives = gives()
        var sent = 0
        val id = gives.hold { sent++ }
        gives.release(id)
        gives.release(id)
        runCurrent()
        advanceTimeBy(20_000)
        runCurrent()
        assertEquals(1, sent)
        assertFalse("too late to undo after it went", gives.cancel(id))
    }

    @Test fun `the safety timer sends it if the snackbar never reports back`() = runTest {
        val gives = gives()
        var sent = 0
        val id = gives.hold { sent++ }
        advanceTimeBy(10_001)
        runCurrent()
        assertEquals(1, sent)
        assertFalse(gives.cancel(id))
        gives.release(id)
        runCurrent()
        assertEquals(1, sent)
    }

    @Test fun `leaving the app sends everything still held`() = runTest {
        val gives = gives()
        runCurrent()
        var sent = 0
        gives.hold { sent++ }
        gives.hold { sent++ }
        foreground.value = false
        runCurrent()
        assertEquals(2, sent)
        assertTrue(gives.isEmpty)
    }

    @Test fun `a new give sends the one before it`() = runTest {
        val gives = gives()
        val order = mutableListOf<String>()
        gives.hold { order += "first" }
        gives.releaseAll()
        val second = gives.hold { order += "second" }
        runCurrent()
        assertEquals(listOf("first"), order)
        assertTrue(gives.cancel(second))
    }

    @Test fun `a card style counts as saved only if the server sends it back`() {
        val kid = User("k", "f", "kit", "Kit", Role.CHILD, "bg-blue-500", null, 0)
        assertTrue(ParentViewModel.cardStyleSaved("stars_lilac", kid.copy(cardStyle = "stars_lilac")))
        assertTrue(ParentViewModel.cardStyleSaved(null, kid))
        // An old server ignores the field and answers with the kid as they were.
        assertFalse(ParentViewModel.cardStyleSaved("stars_lilac", kid))
        assertFalse(ParentViewModel.cardStyleSaved(null, kid.copy(cardStyle = "waves_sky")))
    }
}
