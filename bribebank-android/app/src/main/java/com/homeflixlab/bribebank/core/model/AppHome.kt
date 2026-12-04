@file:UseSerializers(LocalDateSerializer::class)

package com.homeflixlab.bribebank.core.model

import com.homeflixlab.bribebank.core.network.InstantSerializer
import com.homeflixlab.bribebank.core.network.LocalDateSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.Instant
import java.time.LocalDate

/** Tickets in and out on one day of the family's calendar. */
@Serializable
data class DayTotals(val date: LocalDate, val earned: Int, val spent: Int, val tasksDone: Int = 0)

/** A kid's savings goal: a store item and how far they are from it. */
@Serializable
data class Goal(
    val storeItemId: String,
    val title: String,
    val cost: Int,
    val imageUrl: String?,
    val remaining: Int,
    val reached: Boolean,
) {
    /** 0..1 progress for a balance of [balance]. */
    fun progress(balance: Int): Float = if (cost <= 0) 1f else (balance.toFloat() / cost).coerceIn(0f, 1f)
}

@Serializable
data class StreakSummary(
    val seriesId: String,
    val bountyId: String,
    val title: String,
    val emoji: String,
    val cadence: RecurrenceCadence?,
    val currentStreak: Int,
    val paused: Boolean,
)

/** A parent's view of one kid on the home/kids screens. */
@Serializable
data class KidSummary(
    val id: String,
    val displayName: String,
    val avatarUrl: String?,
    val ticketBalance: Int,
    val today: DayTotals,
    val openTasks: Int,
    val waitingCount: Int,
)

/**
 * `GET /me/home`: everything the Today (kid) or Inbox/Kids (parent) screen needs in one call.
 * Kid fields are empty for parents and vice versa.
 */
@Serializable
data class Home(
    val timezone: String,
    val today: DayTotals,
    val goal: Goal? = null,
    val tasks: List<BountyAssignment> = emptyList(),
    val rewards: List<AssignedReward> = emptyList(),
    val streaks: List<StreakSummary> = emptyList(),
    val unreadCount: Int = 0,
    val inboxCount: Int = 0,
    val kids: List<KidSummary> = emptyList(),
    /** Kid only: all-time totals for Me. */
    val stats: Stats? = null,
)

@Serializable
data class Stats(val tasksDone: Int, val allTimeEarned: Int)

/** `GET /users/:id/week`: the Monday–Sunday recap. */
@Serializable
data class Week(
    val start: LocalDate,
    val end: LocalDate,
    val earned: Int,
    val spent: Int,
    val tasksDone: Int,
    val days: List<DayTotals>,
)

/** A reward waiting for a parent, with what a store purchase cost. */
@Serializable
data class InboxClaim(val reward: AssignedReward, val isStorePurchase: Boolean, val ticketCost: Int?)

/** The send-back before a resubmission: why, by whom, and the photo that was sent back. */
@Serializable
data class PreviousAttempt(
    val reason: DenialReason?,
    val notes: String?,
    @Serializable(with = InstantSerializer::class) val deniedAt: Instant,
    val deniedBy: String,
    val photoUrl: String?,
)

enum class HandledOutcome { APPROVED, SENT_BACK, DECLINED, UNKNOWN }

/** Something a parent dealt with today, for the inbox's "earlier today". */
@Serializable
data class HandledItem(
    val id: String,
    val isTask: Boolean,
    val outcome: HandledOutcome,
    val title: String,
    val emoji: String,
    val userId: String,
    val kidName: String,
    val parentName: String,
    val tickets: Int?,
    @Serializable(with = InstantSerializer::class) val at: Instant,
)

/** `GET /families/:id/inbox`: what's waiting on a parent, oldest first. */
@Serializable
data class Inbox(
    val tasks: List<BountyAssignment>,
    val claims: List<InboxClaim>,
    /** Keyed by assignment id: resubmitted tasks only. */
    val previousAttempts: Map<String, PreviousAttempt> = emptyMap(),
    val handledToday: List<HandledItem> = emptyList(),
) {
    val count: Int get() = tasks.size + claims.size
}

@Serializable
data class Preferences(val theme: AppTheme?, val celebrations: Boolean)

/** What a photo or avatar upload is for (server-side size limits differ). */
enum class MediaKind { TASK_PHOTO, AVATAR, STORE_ITEM }

/** An uploaded image; put [url] in a photo/avatar/image field. */
data class UploadedMedia(val id: String, val url: String, val thumbUrl: String, val width: Int, val height: Int)
