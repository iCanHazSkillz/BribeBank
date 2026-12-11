package com.homeflixlab.bribebank.core.data.remote

import com.homeflixlab.bribebank.core.model.AppTheme
import com.homeflixlab.bribebank.core.model.AvatarChange
import com.homeflixlab.bribebank.core.model.BountyStatus
import com.homeflixlab.bribebank.core.model.BountyTemplateDraft
import com.homeflixlab.bribebank.core.model.PrizeStatus
import com.homeflixlab.bribebank.core.model.PrizeType
import com.homeflixlab.bribebank.core.model.Recurrence
import com.homeflixlab.bribebank.core.model.RecurrenceCadence
import com.homeflixlab.bribebank.core.model.RewardKind
import com.homeflixlab.bribebank.core.model.RewardTemplateDraft
import com.homeflixlab.bribebank.core.model.Role
import com.homeflixlab.bribebank.core.model.StoreItemDraft
import com.homeflixlab.bribebank.core.model.StreakMilestone
import com.homeflixlab.bribebank.core.model.UserUpdate
import com.homeflixlab.bribebank.core.model.MediaKind
import com.homeflixlab.bribebank.core.network.ApiError
import com.homeflixlab.bribebank.core.network.ApiResult
import com.homeflixlab.bribebank.core.network.ServerUrl
import com.homeflixlab.bribebank.testing.TestNetwork
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

/**
 * End-to-end contract check against a real BribeBank API. Skipped unless BRIBEBANK_LIVE_API is set:
 *
 *     docker compose -f dev/docker-compose.yml up -d --build
 *     BRIBEBANK_LIVE_API=http://localhost:3040 ./gradlew testDebugUnitTest --tests '*LiveApiContractTest'
 *
 * Creates a throwaway family and deletes it at the end. Development servers only.
 */
class LiveApiContractTest {

    private companion object {
        /** A 2x2 PNG; the server re-encodes it as JPEG. */
        val TINY_PNG: ByteArray = java.util.HexFormat.of().parseHex(
            "89504e470d0a1a0a0000000d4948445200000002000000020802000000fdd49a73" +
                "0000001549444154789c63f8cfc0f09f8181e13f03c3ff0c0c00002e0605fe31b4f8a5" +
                "0000000049454e44ae426082",
        )
    }

    private val baseUrl = System.getenv("BRIBEBANK_LIVE_API")

    private fun <T> ApiResult<T>.ok(step: String): T = when (this) {
        is ApiResult.Success -> data
        is ApiResult.Failure -> throw AssertionError("$step failed: $error")
    }

    @Test fun `full family scenario`() = runTest(timeout = 60.seconds) {
        assumeTrue("Set BRIBEBANK_LIVE_API to run", !baseUrl.isNullOrBlank())
        val url = (ServerUrl.parse(baseUrl!!) as ServerUrl.ParseResult.Valid).url
        val net = TestNetwork({ url })
        val auth = AuthRemoteDataSource(net.api(), net.caller)
        val users = UserRemoteDataSource(net.api(), net.caller)
        val rewards = RewardRemoteDataSource(net.api(), net.caller)
        val bounties = BountyRemoteDataSource(net.api(), net.caller)
        val economy = EconomyRemoteDataSource(net.api(), net.caller)
        val activity = ActivityRemoteDataSource(net.api(), net.caller)
        val app = AppRemoteDataSource(net.api(), net.caller)
        val suffix = System.currentTimeMillis().toString().takeLast(7)
        // Throwaway, random per run.
        val parentPass = "p-" + UUID.randomUUID()
        val newParentPass = "p-" + UUID.randomUUID()
        val childPass = "c-" + UUID.randomUUID()

        // Parent signs up.
        val parentToken = auth.registerParent("Live Test", "Lee Parent", "liveparent$suffix", parentPass, "UTC").ok("register")
        net.tokens.token = parentToken.value
        val me = auth.me().ok("me")
        assertEquals(Role.PARENT, me.user.role)
        val familyId = me.user.familyId

        // Parent adds a child, rewards and a recurring task.
        val childId = users.createUser(familyId, "livechild$suffix", childPass, "Kit Child", Role.CHILD).ok("createUser")
        val reward = rewards.createTemplate(familyId, RewardTemplateDraft("Movie night", "🎬", "Pick the movie", PrizeType.ACTIVITY, null)).ok("createReward")
        val prize = rewards.assign(familyId, reward.id, childId).ok("assignPrize")
        val task = bounties.createTemplate(
            familyId,
            BountyTemplateDraft(
                title = "Feed the cat", emoji = "🐱", rewardType = RewardKind.TICKETS, rewardValue = "4",
                recurrence = Recurrence(RecurrenceCadence.DAILY, null, null, null, null, null),
                streakEnabled = true, streakMilestones = listOf(StreakMilestone(null, 2, RewardKind.TICKETS, "6")),
            ),
        ).ok("createBounty")
        bounties.assign(familyId, task.id, childId).ok("assignBounty")
        economy.giveTickets(childId, 10).ok("giveTickets")
        val item = economy.createStoreItem(familyId, StoreItemDraft("Stickers", 5, null, null, "Sticker pack"), listOf(childId)).ok("createStoreItem")
        val goalItem = economy.createStoreItem(familyId, StoreItemDraft("Skates", 200, null, null, null)).ok("goal item")

        // Child signs in and plays.
        net.tokens.token = auth.login("livechild$suffix", childPass).ok("child login").value
        rewards.claim(prize.id).ok("claim")
        val assignment = bounties.assignments(familyId).ok("assignments").single { it.userId == childId }
        assertTrue(assignment.isRecurring && assignment.series?.isCurrentOccurrence == true)
        bounties.accept(assignment.id).ok("accept")
        bounties.complete(assignment.id).ok("complete")
        val purchase = economy.purchase(item.id, childId).ok("purchase")
        assertEquals(5, purchase.newBalance)
        val spin = economy.spin(familyId, childId).ok("spin")
        assertTrue(spin.segmentIndex >= 0)
        activity.markAllRead(childId).ok("markAllRead")
        assertTrue(activity.notifications(childId).ok("notifications").all { it.isRead })

        // API 2.0: preferences, avatar upload, goal, home and week.
        assertEquals(AppTheme.LEMONADE, app.updatePreferences(theme = AppTheme.LEMONADE).ok("preferences").theme)
        val avatar = app.uploadImage(MediaKind.AVATAR, TINY_PNG, "image/png").ok("upload avatar")
        users.updateUser(childId, UserUpdate(avatar = AvatarChange.Set(avatar.url))).ok("set avatar")
        app.setGoal(childId, goalItem.id).ok("set goal")
        val childMe = auth.me().ok("child me").user
        assertEquals(AppTheme.LEMONADE, childMe.theme)
        assertEquals(avatar.url, childMe.avatarUrl)
        assertEquals(goalItem.id, childMe.goalStoreItemId)
        val kidHome = app.home().ok("kid home")
        assertEquals(10, kidHome.today.earned)
        assertTrue(kidHome.today.spent >= 5) // the purchase, plus the spin if it cost anything
        assertEquals(goalItem.id, kidHome.goal?.storeItemId)
        assertTrue(kidHome.tasks.any { it.id == assignment.id && it.status == BountyStatus.COMPLETED })
        val week = app.week(childId).ok("week")
        assertEquals(kidHome.today.earned, week.days.single { it.date == kidHome.today.date }.earned)

        // Parent sees it all in the inbox, then approves and verifies.
        net.tokens.token = parentToken.value
        val inbox = app.inbox(familyId).ok("inbox")
        assertTrue(inbox.tasks.any { it.id == assignment.id })
        assertTrue(inbox.claims.any { it.reward.id == prize.id })
        assertTrue(inbox.claims.any { it.isStorePurchase && it.ticketCost == 5 })
        rewards.approve(prize.id).ok("approve")
        rewards.approve(prize.id).ok("approve again (idempotent)")
        bounties.verify(assignment.id).ok("verify")
        val balanceAfterVerify = app.home().ok("parent home").kids.single { it.id == childId }.ticketBalance
        bounties.verify(assignment.id).ok("verify again (idempotent)")
        assertEquals(balanceAfterVerify, app.home().ok("parent home again").kids.single { it.id == childId }.ticketBalance)
        assertEquals(PrizeStatus.REDEEMED, rewards.assigned(familyId).ok("assigned").single { it.id == prize.id }.status)
        val verified = bounties.assignments(familyId).ok("assignments after verify").single { it.id == assignment.id }
        assertEquals(BountyStatus.VERIFIED, verified.status)
        val history = activity.history(familyId, childId).ok("history")
        assertTrue(history.any { it.action == "TASK_COMPLETED" })

        // Recovery key reset bumps sessionVersion: the old parent token must become stale.
        val key = auth.regenerateRecoveryKey().ok("regenerateRecoveryKey")
        auth.resetForgottenPassword("liveparent$suffix", key.key, newParentPass).ok("reset password")
        val stale = auth.me()
        assertTrue("expected SESSION_STALE, got $stale", (stale as ApiResult.Failure).error.let { it is ApiError.Unauthorized && it.isSessionStale })

        // Clean up.
        net.tokens.token = auth.login("liveparent$suffix", newParentPass).ok("login with new password").value
        auth.deleteFamily().ok("deleteFamily")
    }
}
