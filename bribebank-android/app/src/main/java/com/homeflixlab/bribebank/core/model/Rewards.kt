@file:UseSerializers(InstantSerializer::class)

package com.homeflixlab.bribebank.core.model

import com.homeflixlab.bribebank.core.network.InstantSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.Instant

@Serializable
enum class PrizeType { FOOD, ACTIVITY, PRIVILEGE, UNKNOWN }

@Serializable
enum class PrizeStatus { AVAILABLE, PENDING_APPROVAL, REDEEMED, UNKNOWN }

@Serializable
data class RewardTemplate(
    val id: String,
    val familyId: String,
    val title: String,
    val emoji: String,
    val description: String,
    val type: PrizeType,
    /** Tailwind theme string, e.g. `bg-red-100 text-red-800 border-red-200`. */
    val themeColor: String?,
)

/** Input for creating/updating a reward template. */
@Serializable
data class RewardTemplateDraft(
    val title: String,
    val emoji: String,
    val description: String?,
    val type: PrizeType,
    val themeColor: String?,
)

/** A reward card in a child's wallet (snapshot of the template at assignment time). */
@Serializable
data class AssignedReward(
    val id: String,
    val familyId: String,
    val templateId: String?,
    val userId: String,
    /** Display name of the parent who assigned it (or e.g. the store for purchases). */
    val assignedBy: String,
    val status: PrizeStatus,
    val assignedAt: Instant,
    val claimedAt: Instant?,
    val redeemedAt: Instant?,
    val title: String,
    val emoji: String,
    val description: String?,
    val type: PrizeType,
    val themeColor: String?,
) {
    /** The server marks store purchases with a "STORE: " title prefix. */
    val isStorePurchase: Boolean get() = title.startsWith(STORE_PREFIX)

    /** Won on the prize wheel (the wheel itself shows what it was). */
    val isWheelPrize: Boolean get() = themeColor == WHEEL_THEME || assignedBy == WHEEL_ASSIGNER

    /** The title to show: store purchases without the marker. */
    val displayTitle: String get() = title.removePrefix(STORE_PREFIX).trim()

    private companion object {
        const val STORE_PREFIX = "STORE:"
        const val WHEEL_THEME = "prize-wheel-gradient"
        const val WHEEL_ASSIGNER = "Prize Wheel"
    }
}
