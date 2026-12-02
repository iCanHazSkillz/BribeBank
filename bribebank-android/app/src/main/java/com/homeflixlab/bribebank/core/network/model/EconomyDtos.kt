@file:UseSerializers(InstantSerializer::class)

package com.homeflixlab.bribebank.core.network.model

import com.homeflixlab.bribebank.core.network.InstantSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.Instant

// ---- Tickets ------------------------------------------------------------------------------

@Serializable
data class GiveTicketsRequest(val amount: Int)

/** `GET /users/:id/tickets` returns `userId`; `POST` returns `success`. */
@Serializable
data class TicketBalanceDto(
    val ticketBalance: Int,
    val userId: String? = null,
    val success: Boolean? = null,
)

// ---- Store --------------------------------------------------------------------------------

@Serializable
data class StoreItemDto(
    val id: String,
    val familyId: String,
    val title: String,
    val cost: Int,
    /** External URL or base64 data URL. */
    val imageUrl: String? = null,
    val productUrl: String? = null,
    val description: String? = null,
    val createdAt: Instant? = null,
)

/** Create/update body. `notifyUserIds` is only used on create (children to notify). */
@Serializable
data class StoreItemRequest(
    val title: String,
    val cost: Int,
    val imageUrl: String?,
    val productUrl: String?,
    val description: String?,
    val notifyUserIds: List<String>? = null,
)

@Serializable
data class PurchaseRequest(val userId: String)

@Serializable
data class PurchaseResultDto(
    val success: Boolean = false,
    val ticketBalance: Int,
    val assignmentId: String? = null,
)

// ---- Wheel & family settings --------------------------------------------------------------

@Serializable
data class WheelSegmentDto(
    val id: String,
    val familyId: String? = null,
    val label: String,
    /** Hex colour, e.g. `#60A5FA`. */
    val color: String,
    val prob: Double,
)

@Serializable
data class WheelConfigDto(
    val spinCost: Int = 1,
    val ticketConversionRate: Int = 10,
    val timezone: String? = null,
    /** `FAMILY` or `CONTAINER_DEFAULT`. */
    val timezoneSource: String? = null,
)

@Serializable
data class WheelSegmentInput(val label: String, val color: String, val prob: Double)

@Serializable
data class UpdateWheelRequest(val segments: List<WheelSegmentInput>, val spinCost: Int)

@Serializable
data class UpdateWheelResponse(val segments: List<WheelSegmentDto>, val spinCost: Int? = null)

@Serializable
data class SpinRequest(val userId: String)

@Serializable
data class SpinResultDto(
    val won: Boolean,
    val prize: String,
    val emoji: String,
    val newBalance: Int,
    val segmentIndex: Int,
)

@Serializable
data class ConversionRateDto(val conversionRate: Int)

@Serializable
data class TimezoneRequest(val timezone: String)

@Serializable
data class TimezoneDto(val timezone: String? = null, val timezoneSource: String? = null)
