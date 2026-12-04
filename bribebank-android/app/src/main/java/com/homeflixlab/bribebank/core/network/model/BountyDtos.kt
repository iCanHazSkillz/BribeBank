@file:UseSerializers(InstantSerializer::class)

package com.homeflixlab.bribebank.core.network.model

import com.homeflixlab.bribebank.core.network.InstantSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.Instant

@Serializable
data class StreakMilestoneDto(
    val id: String? = null,
    val threshold: Int,
    /** `TICKETS` or `CUSTOM`. */
    val rewardType: String,
    val rewardValue: String,
)

/** Bounty (task) template. */
@Serializable
data class BountyDto(
    val id: String,
    val familyId: String,
    val title: String,
    val emoji: String,
    /** `CUSTOM` or `TICKETS`; older rows may be null (treated as CUSTOM). */
    val rewardType: String? = null,
    /** Free text for CUSTOM ("$5", "Ice cream"), a ticket count for TICKETS. */
    val rewardValue: String,
    val rewardTemplateId: String? = null,
    val themeColor: String? = null,
    val isFCFS: Boolean = false,
    val deadlineHours: Int? = null,
    val requiresPhoto: Boolean = false,
    val recurrenceEnabled: Boolean = false,
    /** `DAILY`, `WEEKLY`, `MONTHLY`, `YEARLY`. */
    val recurrenceCadence: String? = null,
    /** `DAY_OF_WEEK` or `DAY_OF_MONTH`. */
    val recurrencePattern: String? = null,
    /** 0 = Sunday … 6 = Saturday. */
    val recurrenceDayOfWeek: Int? = null,
    val recurrenceDayOfMonth: Int? = null,
    /** 1–4, 5 = last. */
    val recurrenceWeekOfMonth: Int? = null,
    /** 1 = January … 12. */
    val recurrenceMonthOfYear: Int? = null,
    val streakEnabled: Boolean = false,
    val createdAt: Instant? = null,
    /** Present on `GET /families/:id/bounties`; absent on the copy nested in assignments. */
    val streakMilestones: List<StreakMilestoneDto> = emptyList(),
)

/**
 * Create (`POST`) / update (`PUT`) body. Every nullable field is sent explicitly: on update,
 * `null` clears the value (e.g. removes a deadline), matching the web client.
 * Server rule: a recurring task cannot also have `deadlineHours` (`RECURRING_NOT_ALLOWED_WITH_DEADLINE`).
 */
@Serializable
data class BountyRequest(
    val title: String,
    val emoji: String,
    val rewardType: String,
    val rewardValue: String,
    val isFCFS: Boolean,
    val requiresPhoto: Boolean,
    val themeColor: String?,
    val deadlineHours: Int?,
    val recurrenceEnabled: Boolean,
    val recurrenceCadence: String?,
    val recurrencePattern: String?,
    val recurrenceDayOfWeek: Int?,
    val recurrenceDayOfMonth: Int?,
    val recurrenceWeekOfMonth: Int?,
    val recurrenceMonthOfYear: Int?,
    val streakEnabled: Boolean,
    val streakMilestones: List<StreakMilestoneDto>,
)

@Serializable
data class AssignmentUserDto(val id: String, val displayName: String, val role: String? = null)

/** Bounty assignment with the recurring-series snapshot added by `GET /families/:id/bounty-assignments`. */
@Serializable
data class BountyAssignmentDto(
    val id: String,
    val familyId: String,
    val bountyId: String,
    val userId: String,
    /** User id of the parent who assigned it (unlike reward assignments, which store a name). */
    val assignedBy: String,
    /** `OFFERED`, `IN_PROGRESS`, `COMPLETED`, `VERIFIED`, `DENIED`. */
    val status: String,
    val assignedAt: Instant,
    val completedAt: Instant? = null,
    val denialReason: String? = null,
    val denialNotes: String? = null,
    val deniedAt: Instant? = null,
    val recurrenceSeriesId: String? = null,
    val occurrenceStartAt: Instant? = null,
    val deadlineStartedAt: Instant? = null,
    val deadlineExpiresAt: Instant? = null,
    val deadlineWarningNotified: Boolean = false,
    val photoUrl: String? = null,
    val bounty: BountyDto? = null,
    val user: AssignmentUserDto? = null,
    // Enriched fields (list endpoint only).
    val assignerName: String? = null,
    val seriesActive: Boolean = false,
    val seriesPaused: Boolean = false,
    val seriesPausedAt: Instant? = null,
    val seriesAutoResumeSkipAt: Instant? = null,
    val currentStreak: Int = 0,
    val streakEnabled: Boolean = false,
    val isRecurring: Boolean = false,
    val nextOccurrenceAt: Instant? = null,
    val isCurrentOccurrence: Boolean = false,
    /** Inbox only: thumbnail of [photoUrl]. */
    val photoThumbUrl: String? = null,
    /** Inbox only: the last send-back of a resubmitted task. */
    val previousAttempt: PreviousAttemptDto? = null,
)

@Serializable
data class AssignBountyRequest(val bountyId: String, val userId: String)

/** `photoUrl` is a base64 data URL; omitted entirely when no photo is attached. */
@Serializable
data class CompleteBountyRequest(val photoUrl: String? = null)

@Serializable
data class DenyBountyRequest(
    val denialReason: String,
    val denialNotes: String,
    val allowResubmit: Boolean,
)

@Serializable
data class PauseSeriesRequest(val autoResumeSkipNext: Boolean)
