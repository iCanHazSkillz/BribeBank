package com.homeflixlab.bribebank.core.model

import java.time.Instant

enum class PrizeType { FOOD, ACTIVITY, PRIVILEGE, UNKNOWN }

enum class PrizeStatus { AVAILABLE, PENDING_APPROVAL, REDEEMED, UNKNOWN }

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
data class RewardTemplateDraft(
    val title: String,
    val emoji: String,
    val description: String?,
    val type: PrizeType,
    val themeColor: String?,
)

/** A reward card in a child's wallet (snapshot of the template at assignment time). */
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
)
