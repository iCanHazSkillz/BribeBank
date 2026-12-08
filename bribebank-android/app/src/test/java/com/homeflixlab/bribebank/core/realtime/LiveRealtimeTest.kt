package com.homeflixlab.bribebank.core.realtime

import com.homeflixlab.bribebank.core.data.remote.AuthRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.EconomyRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.UserRemoteDataSource
import com.homeflixlab.bribebank.core.model.Role
import com.homeflixlab.bribebank.core.network.ApiResult
import com.homeflixlab.bribebank.core.network.ServerUrl
import com.homeflixlab.bribebank.testing.TestNetwork
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.UUID

/**
 * Realtime against a real BribeBank API (skipped unless BRIBEBANK_LIVE_API is set): a child's
 * event stream receives TICKETS_GIVEN when a parent grants tickets.
 */
class LiveRealtimeTest {

    private fun <T> ApiResult<T>.ok(step: String): T = when (this) {
        is ApiResult.Success -> data
        is ApiResult.Failure -> throw AssertionError("$step failed: $error")
    }

    @Test fun `child stream receives tickets granted by a parent`() = runBlocking {
        val base = System.getenv("BRIBEBANK_LIVE_API")
        assumeTrue("Set BRIBEBANK_LIVE_API to run", !base.isNullOrBlank())
        val url = (ServerUrl.parse(base!!) as ServerUrl.ParseResult.Valid).url
        val parentNet = TestNetwork({ url })
        val childNet = TestNetwork({ url })
        val suffix = System.currentTimeMillis().toString().takeLast(7)
        val parentPass = "p-" + UUID.randomUUID()
        val childPass = "c-" + UUID.randomUUID()

        val parentAuth = AuthRemoteDataSource(parentNet.api(), parentNet.caller)
        parentNet.tokens.token = parentAuth.registerParent("RT Test", "Pat", "rtparent$suffix", parentPass, "UTC").ok("register").value
        val familyId = parentAuth.me().ok("me").user.familyId
        val childId = UserRemoteDataSource(parentNet.api(), parentNet.caller)
            .createUser(familyId, "rtchild$suffix", childPass, "Kit", Role.CHILD).ok("createUser")
        val childToken = AuthRemoteDataSource(childNet.api(), childNet.caller).login("rtchild$suffix", childPass).ok("child login").value

        val realtime = RealtimeClient({ childNet.client }, childNet.json, childNet.sessionEvents)
        try {
            withTimeout(15_000) {
                val connected = kotlinx.coroutines.CompletableDeferred<Unit>()
                val received = async {
                    realtime.events(childToken)
                        .onEach { if (it == RealtimeEvent.Connected) connected.complete(Unit) }
                        .filterIsInstance<RealtimeEvent.TicketsGiven>()
                        .first()
                }
                connected.await()
                EconomyRemoteDataSource(parentNet.api(), parentNet.caller).giveTickets(childId, 7).ok("giveTickets")

                val event = received.await()
                assertEquals(RealtimeEvent.TicketsGiven(childId, 7, 7), event)
                assertEquals(
                    setOf(
                        SyncTarget.PROFILE, SyncTarget.MEMBERS, SyncTarget.HISTORY, SyncTarget.NOTIFICATIONS,
                        SyncTarget.HOME, SyncTarget.WEEK, SyncTarget.INBOX,
                    ),
                    SyncTarget.forEvent(event),
                )
            }
        } finally {
            parentAuth.deleteFamily()
        }
    }
}
