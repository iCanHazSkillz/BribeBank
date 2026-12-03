@file:UseSerializers(InstantSerializer::class)

package com.homeflixlab.bribebank.core.model

import com.homeflixlab.bribebank.core.network.InstantSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.Instant

/** What completing a task (or reaching a streak milestone) earns. */
@Serializable
enum class RewardKind { CUSTOM, TICKETS }

@Serializable
enum class BountyStatus { OFFERED, IN_PROGRESS, COMPLETED, VERIFIED, DENIED, UNKNOWN }

@Serializable
enum class DenialReason {
    NOT_COMPLETED_ADEQUATELY,
    TOO_OLD_NO_LONGER_REQUIRED,
    NOT_COMPLETED,
    INSTRUCTIONS_NOT_FOLLOWED,
    LOW_EFFORT,
    COMPLETED_AFTER_DEADLINE,
    UNKNOWN,
}

@Serializable
enum class RecurrenceCadence { DAILY, WEEKLY, MONTHLY, YEARLY }

@Serializable
enum class RecurrencePattern { DAY_OF_WEEK, DAY_OF_MONTH }

/** Recurring schedule of a task template. Field meaning follows the API (see BountyDto). */
@Serializable
data class Recurrence(
    val cadence: RecurrenceCadence,
    val pattern: RecurrencePattern?,
    /** 0 = Sunday … 6 = Saturday. */
    val dayOfWeek: Int?,
    val dayOfMonth: Int?,
    /** 1–4, 5 = last. */
    val weekOfMonth: Int?,
    /** 1 = January … 12. */
    val monthOfYear: Int?,
)

@Serializable
data class StreakMilestone(
    val id: String?,
    val threshold: Int,
    val rewardType: RewardKind,
    val rewardValue: String,
)

@Serializable
data class BountyTemplate(
    val id: String,
    val familyId: String,
    val title: String,
    val emoji: String,
    val rewardType: RewardKind,
    /** Free text for CUSTOM, ticket count for TICKETS. */
    val rewardValue: String,
    val rewardTemplateId: String?,
    /** First come, first served: the first child to accept gets it. */
    val isFcfs: Boolean,
    val requiresPhoto: Boolean,
    val themeColor: String?,
    val deadlineHours: Int?,
    /** Null when the task is not recurring. */
    val recurrence: Recurrence?,
    val streakEnabled: Boolean,
    val streakMilestones: List<StreakMilestone>,
) {
    /** Ticket amount when [rewardType] is TICKETS. */
    val ticketReward: Int? get() = if (rewardType == RewardKind.TICKETS) rewardValue.toIntOrNull() else null
}

/** Input for creating/updating a task template. Recurring tasks cannot have a deadline (server rule). */
@Serializable
data class BountyTemplateDraft(
    val title: String,
    val emoji: String,
    val rewardType: RewardKind,
    val rewardValue: String,
    val isFcfs: Boolean = false,
    val requiresPhoto: Boolean = false,
    val themeColor: String? = null,
    val deadlineHours: Int? = null,
    val recurrence: Recurrence? = null,
    val streakEnabled: Boolean = false,
    val streakMilestones: List<StreakMilestone> = emptyList(),
) {
    /**
     * Client-side copy of the server's template rules, so editors can block invalid
     * combinations before saving. Returns the server error code for each violation.
     */
    fun validate(): List<String> = buildList {
        if (title.isBlank() || emoji.isBlank() || rewardValue.isBlank()) add("MISSING_FIELDS")
        if (deadlineHours != null && deadlineHours < 1) add("INVALID_DEADLINE_HOURS")
        if (recurrence != null && deadlineHours != null) add("RECURRING_NOT_ALLOWED_WITH_DEADLINE")
        if (recurrence != null && isFcfs) add("RECURRING_NOT_ALLOWED_WITH_FCFS")
        if (streakEnabled && recurrence == null) add("STREAK_REQUIRES_RECURRING")
        val thresholds = streakMilestones.map { it.threshold }
        if (thresholds.size != thresholds.toSet().size) add("DUPLICATE_STREAK_THRESHOLD")
        if (rewardType == RewardKind.TICKETS && (rewardValue.toIntOrNull() ?: 0) <= 0) add("INVALID_TICKET_AMOUNT")
    }
}

@Serializable
data class Denial(val reason: DenialReason, val notes: String?, val deniedAt: Instant?)

/** Recurring-series state attached to an assignment. */
@Serializable
data class SeriesInfo(
    val id: String,
    val active: Boolean,
    val paused: Boolean,
    val pausedAt: Instant?,
    val autoResumeSkipAt: Instant?,
    val currentStreak: Int,
    val nextOccurrenceAt: Instant?,
    /** True for the series' live occurrence; older occurrences are history. */
    val isCurrentOccurrence: Boolean,
)

@Serializable
data class BountyAssignment(
    val id: String,
    val familyId: String,
    val bountyTemplateId: String,
    val userId: String,
    /** User id of the assigning parent. */
    val assignedBy: String,
    val assignerName: String?,
    val status: BountyStatus,
    val assignedAt: Instant,
    val completedAt: Instant?,
    val denial: Denial?,
    val deadlineStartedAt: Instant?,
    val deadlineExpiresAt: Instant?,
    /** `/media/<id>` of the photo proof (load through MediaUrls). */
    val photoUrl: String?,
    /** Template as it is now (null if the template was not included). */
    val bounty: BountyTemplate?,
    val series: SeriesInfo?,
    val isRecurring: Boolean,
    val streakEnabled: Boolean,
    /** Thumbnail of [photoUrl] (inbox only). */
    val photoThumbUrl: String? = null,
)
