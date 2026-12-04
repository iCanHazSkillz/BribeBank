package com.homeflixlab.bribebank.feature.home

import com.homeflixlab.bribebank.core.model.BountyAssignment
import com.homeflixlab.bribebank.core.model.BountyStatus
import com.homeflixlab.bribebank.core.model.DenialReason
import com.homeflixlab.bribebank.core.model.HistoryEvent
import com.homeflixlab.bribebank.core.model.RecurrenceCadence
import com.homeflixlab.bribebank.core.model.Week
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Copy for the home screens, in the v2 voice: short, lowercase-friendly, no jargon. */
object HomeFormat {

    private val hourOnly = DateTimeFormatter.ofPattern("h a", Locale.getDefault())
    private val hourMinute = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    private val weekday = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())
    private val dayMonth = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())

    fun clock(time: Instant, zone: ZoneId): String {
        val local = time.atZone(zone)
        return (if (local.minute == 0) hourOnly else hourMinute).format(local)
    }

    fun timeAgo(time: Instant, now: Instant, zone: ZoneId): String {
        val minutes = Duration.between(time, now).toMinutes()
        val days = LocalDate.ofInstant(now, zone).toEpochDay() - LocalDate.ofInstant(time, zone).toEpochDay()
        return when {
            minutes < 1 -> "just now"
            minutes < 60 -> "$minutes min ago"
            days == 0L -> "${minutes / 60} h ago"
            days == 1L -> "yesterday"
            days < 7 -> weekday.format(time.atZone(zone))
            else -> dayMonth.format(time.atZone(zone))
        }
    }

    fun dayLabel(date: LocalDate, today: LocalDate): String = when (today.toEpochDay() - date.toEpochDay()) {
        0L -> "today"
        1L -> "yesterday"
        else -> dayMonth.format(date).lowercase(Locale.getDefault())
    }

    /** "due 7 PM · 3 h left", "due Tue 6 PM", "overdue". */
    fun due(expires: Instant, now: Instant, zone: ZoneId): String {
        val left = Duration.between(now, expires)
        if (left.isNegative) return "overdue"
        val sameDay = LocalDate.ofInstant(expires, zone) == LocalDate.ofInstant(now, zone)
        val at = if (sameDay) clock(expires, zone) else "${weekday.format(expires.atZone(zone))} ${clock(expires, zone)}"
        val remaining = when {
            left.toMinutes() < 60 -> "${left.toMinutes()} min left"
            left.toHours() < 24 -> "${left.toHours()} h left"
            else -> null
        }
        return listOfNotNull("due $at", remaining).joinToString(" · ")
    }

    fun points(assignment: BountyAssignment): String? = assignment.bounty?.ticketReward?.let { "+$it" }

    fun cadence(cadence: RecurrenceCadence?): String = when (cadence) {
        RecurrenceCadence.DAILY -> "daily"
        RecurrenceCadence.WEEKLY -> "weekly"
        RecurrenceCadence.MONTHLY -> "monthly"
        RecurrenceCadence.YEARLY -> "yearly"
        null -> "repeats"
    }

    fun denialReason(reason: DenialReason): String = when (reason) {
        DenialReason.NOT_COMPLETED_ADEQUATELY -> "not quite done"
        DenialReason.TOO_OLD_NO_LONGER_REQUIRED -> "not needed anymore"
        DenialReason.NOT_COMPLETED -> "not finished"
        DenialReason.INSTRUCTIONS_NOT_FOLLOWED -> "not what was asked"
        DenialReason.LOW_EFFORT -> "needs more effort"
        DenialReason.COMPLETED_AFTER_DEADLINE -> "done after the deadline"
        DenialReason.UNKNOWN -> "try again"
    }

    /** Supporting line for a task row, and whether it should be highlighted (a redo). */
    fun taskLine(assignment: BountyAssignment, now: Instant, zone: ZoneId): Pair<String, Boolean> {
        val bounty = assignment.bounty
        val denial = assignment.denial
        if (assignment.status == BountyStatus.DENIED && denial != null) {
            val why = denial.notes?.takeIf { it.isNotBlank() }?.let { "\"$it\"" } ?: denialReason(denial.reason)
            return "redo · $why" to true
        }
        if (assignment.status == BountyStatus.COMPLETED) return "sent · waiting for a check" to false
        val parts = buildList {
            assignment.deadlineExpiresAt?.let { add(due(it, now, zone)) }
            if (assignment.isRecurring) {
                val streak = assignment.series?.currentStreak ?: 0
                add(cadence(bounty?.recurrence?.cadence) + if (assignment.streakEnabled && streak > 0) " · $streak-day streak" else "")
            }
            if (assignment.status == BountyStatus.OFFERED && bounty?.isFcfs == true) add("first to grab it")
            if (bounty?.requiresPhoto == true) add("photo needed")
            if (bounty != null && bounty.ticketReward == null && bounty.rewardValue.isNotBlank()) add("reward: ${bounty.rewardValue}")
        }
        return (parts.joinToString(" · ").ifEmpty { "whenever you're ready" }) to false
    }

    /** One line of the activity feed. */
    data class FeedLine(val title: String, val kind: FeedKind)

    enum class FeedKind { EARNED, GOOD, SPENT, SENT_BACK, NEUTRAL }

    fun feedLine(event: HistoryEvent, forParent: Boolean): FeedLine {
        val who = if (forParent) "${event.userName} · " else ""
        // Store purchases carry a "STORE: " marker in their title.
        val t = event.title.removePrefix("STORE:").trim()
        return when (event.action) {
            "RECEIVED_TICKETS" -> if (t.startsWith("Refunded")) FeedLine("${who}refund", FeedKind.EARNED)
            else FeedLine("$who${event.actorName} sent tickets", FeedKind.EARNED)
            "EARNED_TICKETS" -> FeedLine("${who}earned tickets", FeedKind.EARNED)
            "WHEEL_SPIN_LOST" -> FeedLine("${who}wheel: no luck this time", FeedKind.SPENT)
            "EARNED_STREAK_TICKETS", "STREAK_REWARD_GRANTED" -> FeedLine("${who}streak bonus: $t", FeedKind.EARNED)
            "VERIFIED_TASK", "TASK_REWARD_GRANTED" -> FeedLine("$who$t · approved", FeedKind.GOOD)
            "REWARD_APPROVED" -> FeedLine("$who$t is yours", FeedKind.GOOD)
            "WHEEL_SPIN_WON" -> FeedLine("${who}wheel: $t", FeedKind.GOOD)
            "ASSIGNED_REWARD" -> FeedLine("${who}new reward: $t", FeedKind.GOOD)
            "STORE_PURCHASE_REQUESTED" -> FeedLine("${who}bought $t", FeedKind.SPENT)
            "REWARD_CLAIMED" -> FeedLine(if (forParent) "${who}wants to use $t" else "you asked to use $t", FeedKind.NEUTRAL)
            "DENIED_TASK", "REWARD_REJECTED" -> FeedLine("$who$t came back", FeedKind.SENT_BACK)
            "TASK_ASSIGNED" -> FeedLine("${who}new task: $t", FeedKind.NEUTRAL)
            "TASK_COMPLETED" -> FeedLine("$who$t · sent for a check", FeedKind.NEUTRAL)
            "TASK_ACCEPTED" -> FeedLine("$who$t · on it", FeedKind.NEUTRAL)
            "TASK_EXPIRED_RECURRING", "TASK_MISSED_FCFS" -> FeedLine("$who$t · missed", FeedKind.SENT_BACK)
            else -> FeedLine("$who$t", FeedKind.NEUTRAL)
        }
    }

    /** "3 tasks done · spent 25" under the weekly total. */
    fun weekLine(week: Week): String {
        val tasks = if (week.tasksDone == 1) "1 task done" else "${week.tasksDone} tasks done"
        return if (week.spent > 0) "$tasks · spent ${week.spent}" else tasks
    }

    /** Monday of the week containing [today]. */
    fun weekStart(today: LocalDate): LocalDate = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
}
