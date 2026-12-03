@file:UseSerializers(InstantSerializer::class)

package com.homeflixlab.bribebank.core.network.model

import com.homeflixlab.bribebank.core.network.InstantSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.Instant

/** Reward template (`Reward` table). */
@Serializable
data class RewardDto(
    val id: String,
    val familyId: String,
    val title: String,
    val emoji: String,
    val description: String? = null,
    /** `FOOD`, `ACTIVITY` or `PRIVILEGE`. */
    val type: String = "FOOD",
    val themeColor: String? = null,
    val createdAt: Instant? = null,
)

@Serializable
data class RewardRequest(
    val title: String,
    val emoji: String,
    val description: String?,
    val type: String,
    val themeColor: String?,
)

/** A reward card in a child's wallet; title/emoji/etc. are a snapshot of the template. */
@Serializable
data class AssignedPrizeDto(
    val id: String,
    val familyId: String,
    val templateId: String? = null,
    val userId: String,
    /** Note: for reward assignments the server stores the assigning parent's *display name* here. */
    val assignedBy: String,
    /** `AVAILABLE`, `PENDING_APPROVAL` or `REDEEMED`. */
    val status: String,
    val assignedAt: Instant,
    val claimedAt: Instant? = null,
    val redeemedAt: Instant? = null,
    val title: String,
    val emoji: String,
    val description: String? = null,
    val type: String = "FOOD",
    val themeColor: String? = null,
    /** Inbox only: whether this claim is a store purchase, and what it cost (when the ledger knows). */
    val isStorePurchase: Boolean = false,
    val ticketCost: Int? = null,
)

@Serializable
data class AssignPrizeRequest(val templateId: String, val userId: String)
