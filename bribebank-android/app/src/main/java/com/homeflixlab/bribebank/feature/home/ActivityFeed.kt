package com.homeflixlab.bribebank.feature.home

import com.homeflixlab.bribebank.core.model.AppNotification
import com.homeflixlab.bribebank.core.model.HistoryEvent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Duration
import java.time.Instant

/** One row of the activity feed: what happened, how many tickets moved, and whether it's new. */
data class FeedItem(
    val event: HistoryEvent,
    val line: HomeFormat.FeedLine,
    /** + earned, - spent; null when no tickets moved. */
    val amount: Int?,
    val unread: Boolean,
)

/**
 * Builds the feed from history. A task approval is logged twice by the server (the approval and
 * the tickets it paid), so the two become one row: "Dishes · approved  +5". Unread rows are
 * the ones since the oldest unread notification.
 */
object ActivityFeed {

    private val json = Json { ignoreUnknownKeys = true }

    fun build(
        history: List<HistoryEvent>,
        notifications: List<AppNotification>,
        forParent: Boolean,
    ): List<FeedItem> {
        val unreadSince = notifications.filter { !it.isRead }.minOfOrNull { it.timestamp }?.minus(UNREAD_SLACK)
        val approvals = history.filter { it.action == "VERIFIED_TASK" }.mapNotNull { assignmentId(it) }.toSet()
        // Ticket payouts that belong to an approval in the list, by assignment.
        val payouts = history
            .filter { it.action == "EARNED_TICKETS" }
            .mapNotNull { e -> assignmentId(e)?.takeIf { it in approvals }?.let { it to e } }
            .toMap()
        val merged = payouts.values.map { it.id }.toSet()

        return history
            .filter { it.id !in merged }
            .map { event ->
                val amount = when (event.action) {
                    "VERIFIED_TASK" -> assignmentId(event)?.let(payouts::get)?.let(::amount)
                    else -> amount(event)
                }
                FeedItem(
                    event = event,
                    line = HomeFormat.feedLine(event, forParent),
                    amount = amount,
                    unread = unreadSince != null && !event.timestamp.isBefore(unreadSince),
                )
            }
    }

    /** Tickets moved by one event, from its title ("10 Tickets") or metadata (`ticketCost`). */
    fun amount(event: HistoryEvent): Int? = when (event.action) {
        "EARNED_TICKETS", "RECEIVED_TICKETS", "EARNED_STREAK_TICKETS" -> ticketsInTitle(event.title)
        "STORE_PURCHASE_REQUESTED", "WHEEL_SPIN_WON", "WHEEL_SPIN_LOST" ->
            metadata(event)?.get("ticketCost")?.jsonPrimitive?.intOrNull?.takeIf { it > 0 }?.let { -it }
        else -> null
    }

    fun ticketsInTitle(title: String): Int? =
        Regex("""(\d+)\s+tickets?""", RegexOption.IGNORE_CASE).find(title)?.groupValues?.get(1)?.toIntOrNull()

    /** "+10", "−25" (a real minus sign, for TalkBack and typography). */
    fun formatAmount(amount: Int): String = if (amount >= 0) "+$amount" else "−${-amount}"

    private fun assignmentId(event: HistoryEvent): String? =
        metadata(event)?.get("bountyAssignmentId")?.jsonPrimitive?.contentOrNull

    private fun metadata(event: HistoryEvent): JsonObject? =
        event.metadata?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() }

    /** Notifications and history are written moments apart; don't miss the event behind one. */
    private val UNREAD_SLACK: Duration = Duration.ofSeconds(5)
}
