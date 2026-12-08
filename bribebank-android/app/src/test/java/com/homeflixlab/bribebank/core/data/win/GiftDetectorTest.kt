package com.homeflixlab.bribebank.core.data.win

import com.homeflixlab.bribebank.core.model.AssignedReward
import com.homeflixlab.bribebank.core.model.PrizeStatus
import com.homeflixlab.bribebank.core.model.PrizeType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class GiftDetectorTest {

    private fun reward(
        id: String,
        at: Long,
        assignedBy: String = "Dad",
        title: String = "Movie night",
        themeColor: String? = null,
        status: PrizeStatus = PrizeStatus.AVAILABLE,
    ) = AssignedReward(
        id = id, familyId = "f", templateId = null, userId = "kid", assignedBy = assignedBy, status = status,
        assignedAt = Instant.ofEpochSecond(at), claimedAt = null, redeemedAt = null, title = title, emoji = "🎁",
        description = null, type = PrizeType.PRIVILEGE, themeColor = themeColor,
    )

    @Test
    fun `everything given since last look comes back together, oldest first`() {
        val rewards = (1..30).map { reward("r$it", at = 100L - it) }
        val unopened = GiftDetector.unopened(emptySet(), rewards)
        assertEquals(30, unopened.size)
        assertEquals("r30", unopened.first().id)
    }

    @Test
    fun `wheel prizes and store purchases are not presents`() {
        val rewards = listOf(
            reward("gift", 1),
            reward("wheel", 2, assignedBy = "Prize Wheel", themeColor = "prize-wheel-gradient"),
            reward("store", 3, title = "STORE: Candy"),
            reward("used", 4, status = PrizeStatus.REDEEMED),
        )
        assertEquals(listOf("gift"), GiftDetector.unopened(emptySet(), rewards).map { it.id })
    }

    @Test
    fun `opening a bundle remembers all of it`() {
        val rewards = listOf(reward("a", 1), reward("b", 2), reward("c", 3))
        val seen = GiftDetector.remember(setOf("gone"), rewards, listOf("a", "b", "c"))
        assertEquals(setOf("a", "b", "c"), seen)
        assertEquals(emptyList<AssignedReward>(), GiftDetector.unopened(seen, rewards))
    }
}
