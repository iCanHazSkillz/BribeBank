package com.homeflixlab.bribebank.feature.parent

import com.homeflixlab.bribebank.core.model.AssignedReward
import com.homeflixlab.bribebank.core.model.BountyAssignment
import com.homeflixlab.bribebank.core.model.BountyStatus
import com.homeflixlab.bribebank.core.model.DenialReason
import com.homeflixlab.bribebank.core.model.Inbox
import com.homeflixlab.bribebank.core.model.InboxClaim
import com.homeflixlab.bribebank.core.model.PrizeStatus
import com.homeflixlab.bribebank.core.model.PrizeType
import com.homeflixlab.bribebank.core.network.ApiError
import com.homeflixlab.bribebank.feature.home.HomeData
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.time.Instant

class ParentLogicTest {

    private fun task(id: String, kid: String, doneAt: String?) = BountyAssignment(
        id, "f", "t", kid, "dad", "Dad", BountyStatus.COMPLETED, Instant.EPOCH,
        doneAt?.let(Instant::parse), null, null, null, null, null, null, isRecurring = false, streakEnabled = false,
    )

    private fun claim(id: String, kid: String, at: String) = AssignedReward(
        id, "f", null, kid, "Dad", PrizeStatus.PENDING_APPROVAL, Instant.EPOCH, Instant.parse(at), null,
        "STORE: Headphones", "🎧", null, PrizeType.PRIVILEGE, null,
    )

    private val inbox = Inbox(
        tasks = listOf(task("t1", "ana", "2026-12-03T10:00:00Z"), task("t2", "leo", "2026-12-03T08:00:00Z")),
        claims = listOf(InboxClaim(claim("c1", "ana", "2026-12-03T09:00:00Z"), isStorePurchase = true, ticketCost = 40)),
    )

    @Test fun `the inbox mixes tasks and claims, oldest first, without handled ones`() {
        val data = HomeData(inbox = inbox)
        assertEquals(listOf("t2", "c1", "t1"), InboxFilter.entries(data, hidden = emptySet()).map { it.id })
        assertEquals(listOf("t2", "t1"), InboxFilter.entries(data, hidden = setOf("c1")).map { it.id })
        assertEquals(40, (InboxFilter.entries(data, emptySet())[1] as InboxEntry.Claim).ticketCost)
    }

    @Test fun `before the server inbox loads, the lists stand in`() {
        val data = HomeData(toVerify = listOf(task("t9", "ana", null)))
        assertEquals(listOf("t9"), InboxFilter.entries(data, emptySet()).map { it.id })
    }

    @Test fun `filters by kind or kid`() {
        val all = InboxFilter.entries(HomeData(inbox = inbox), emptySet())
        assertEquals(listOf("t2", "t1"), InboxFilter.apply(all, InboxFilter.TASKS).map { it.id })
        assertEquals(listOf("c1"), InboxFilter.apply(all, InboxFilter.REWARDS).map { it.id })
        assertEquals(listOf("c1", "t1"), InboxFilter.apply(all, "ana").map { it.id })
        assertEquals(3, InboxFilter.apply(all, InboxFilter.ALL).size)
    }

    @Test fun `copy names kids and gifts naturally`() {
        assertEquals("Ana", ParentCopy.names(listOf("Ana")))
        assertEquals("Ana and Leo", ParentCopy.names(listOf("Ana", "Leo")))
        assertEquals("Ana, Leo and Mia", ParentCopy.names(listOf("Ana", "Leo", "Mia")))
        assertEquals("1 ticket for Ana", ParentCopy.gave(Gift.Tickets(1), listOf("Ana")))
        assertEquals("5 tickets for Ana and Leo", ParentCopy.gave(Gift.Tickets(5), listOf("Ana", "Leo")))
    }

    @Test fun `every real send-back reason has a chip`() {
        val real = DenialReason.entries - DenialReason.UNKNOWN
        assertEquals(real.toSet(), ParentCopy.REASONS.toSet())
        assertEquals(real.size, ParentCopy.REASONS.map(ParentCopy::reason).toSet().size)
    }

    @Test fun `errors say what happened`() {
        assertEquals("That was already handled. Here's the latest.", ParentViewModel.errorText(ApiError.Http(400, "INVALID_STATUS")))
        assertEquals("You're offline. Try again when you're back.", ParentViewModel.errorText(ApiError.Network(IOException())))
        assertEquals("Something went wrong. Try again.", ParentViewModel.errorText(ApiError.Http(500, null)))
    }
}
