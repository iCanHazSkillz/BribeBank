@file:UseSerializers(InstantSerializer::class)

package com.homeflixlab.bribebank.core.network.model

import com.homeflixlab.bribebank.core.network.InstantSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.Instant

/*
 * API 2.0 mobile-shaped endpoints: /me/home, /me/preferences, /families/:id/inbox,
 * /users/:id/week, /users/:id/goal, /media and the push/fcm routes. See docs/agent/contracts-rest.md.
 */

@Serializable
data class DayTotalsDto(val date: String, val earned: Int = 0, val spent: Int = 0, val tasksDone: Int = 0)

@Serializable
data class GoalItemDto(
    val id: String,
    val title: String,
    val cost: Int,
    val imageUrl: String? = null,
    val thumbUrl: String? = null,
)

@Serializable
data class GoalDto(val storeItem: GoalItemDto, val cost: Int, val remaining: Int, val reached: Boolean = false)

@Serializable
data class StreakDto(
    val seriesId: String,
    val bountyId: String,
    val title: String,
    val emoji: String = "",
    val cadence: String? = null,
    val currentStreak: Int = 0,
    val paused: Boolean = false,
)

@Serializable
data class KidSummaryDto(
    val id: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val ticketBalance: Int = 0,
    val createdAt: Instant? = null,
    val today: DayTotalsDto,
    val openTasks: Int = 0,
    val waitingCount: Int = 0,
)

@Serializable
data class HomeFamilyDto(val id: String, val name: String, val timezone: String? = null)

@Serializable
data class HomeDto(
    val user: UserDto,
    val family: HomeFamilyDto,
    val unreadCount: Int = 0,
    val today: DayTotalsDto,
    val goal: GoalDto? = null,
    val tasks: List<BountyAssignmentDto> = emptyList(),
    val rewards: List<AssignedPrizeDto> = emptyList(),
    val streaks: List<StreakDto> = emptyList(),
    val inboxCount: Int = 0,
    val kids: List<KidSummaryDto> = emptyList(),
    val stats: StatsDto? = null,
)

@Serializable
data class StatsDto(val tasksDone: Int = 0, val allTimeEarned: Int = 0)

@Serializable
data class PreferencesDto(val theme: String? = null, val celebrations: Boolean = true)

@Serializable
data class PreviousAttemptDto(
    val reason: String? = null,
    val notes: String? = null,
    val deniedAt: Instant,
    val deniedBy: String = "",
    val photoUrl: String? = null,
)

@Serializable
data class HandledItemDto(
    val id: String,
    val kind: String,
    val outcome: String,
    val title: String,
    val emoji: String = "",
    val userId: String,
    val kidName: String = "",
    val parentName: String = "",
    val tickets: Int? = null,
    val at: Instant,
)

@Serializable
data class InboxDto(
    val count: Int = 0,
    val tasks: List<BountyAssignmentDto> = emptyList(),
    val rewards: List<AssignedPrizeDto> = emptyList(),
    val handledToday: List<HandledItemDto> = emptyList(),
)

@Serializable
data class WeekDto(
    val userId: String,
    val timezone: String = "UTC",
    val start: String,
    val end: String,
    val earned: Int = 0,
    val spent: Int = 0,
    val tasksDone: Int = 0,
    val days: List<DayTotalsDto> = emptyList(),
)

/** `storeItemId: null` clears the goal, so the key is always sent. */
@Serializable
data class SetGoalRequest(val storeItemId: String?)

@Serializable
data class GoalResponseDto(val goalStoreItemId: String? = null, val goal: GoalDto? = null)

@Serializable
data class MediaUploadDto(
    val id: String,
    val url: String,
    val thumbUrl: String,
    val width: Int = 0,
    val height: Int = 0,
    val bytes: Int = 0,
)

@Serializable
data class FcmRegisterRequest(val token: String, val deviceName: String?)

@Serializable
data class FcmUnregisterRequest(val token: String)
