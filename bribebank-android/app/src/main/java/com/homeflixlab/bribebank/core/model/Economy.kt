package com.homeflixlab.bribebank.core.model

import kotlinx.serialization.Serializable

@Serializable
data class StoreItem(
    val id: String,
    val familyId: String,
    val title: String,
    val cost: Int,
    val imageUrl: String?,
    val productUrl: String?,
    val description: String?,
)

@Serializable
data class StoreItemDraft(
    val title: String,
    val cost: Int,
    val imageUrl: String?,
    val productUrl: String?,
    val description: String?,
)

@Serializable
data class PurchaseResult(val newBalance: Int, val assignmentId: String?)

@Serializable
data class WheelSegment(
    val id: String,
    val label: String,
    /** Hex colour, e.g. `#60A5FA`. */
    val color: String,
    /** Relative weight (server-normalized probability). */
    val probability: Double,
)

@Serializable
data class WheelSegmentDraft(val label: String, val color: String, val probability: Double)

@Serializable
enum class TimezoneSource { FAMILY, CONTAINER_DEFAULT, UNKNOWN }

@Serializable
data class WheelConfig(
    val spinCost: Int,
    /** Tickets per $1. */
    val ticketConversionRate: Int,
    val timezone: String?,
    val timezoneSource: TimezoneSource,
)

@Serializable
data class SpinResult(
    val won: Boolean,
    val prize: String,
    val emoji: String,
    val newBalance: Int,
    /** Index into the segment list that the wheel should land on. */
    val segmentIndex: Int,
)
