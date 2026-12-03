package com.homeflixlab.bribebank.core.realtime

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Family-scoped events from `GET /events` (SSE). Mirrors bribebank-api/src/types/sseEvents.ts.
 * The server also emits types missing from that union, so parsing is tolerant: anything
 * unrecognised becomes [Unknown], which triggers a full refresh.
 */
sealed interface RealtimeEvent {
    data object Connected : RealtimeEvent

    /** A child claimed a reward or completed a task. */
    data class ChildAction(val subtype: String?, val assignmentId: String?, val userId: String?) : RealtimeEvent

    data class TemplateUpdate(val target: String?, val action: String?) : RealtimeEvent

    /** Catch-all lifecycle change; [reason] e.g. `TASK_VERIFIED`, `WHEEL_SPIN`, `FAMILY_MEMBERS_UPDATED`. */
    data class WalletUpdate(val reason: String?) : RealtimeEvent

    data class TicketsGiven(val userId: String?, val amount: Int?, val newBalance: Int?) : RealtimeEvent

    /** `STORE_ITEM_ADDED` / `STORE_ITEM_UPDATED` / `STORE_ITEM_DELETED`. */
    data class StoreItemChanged(val type: String, val itemId: String?) : RealtimeEvent

    data class StorePurchase(val userId: String?, val itemId: String?, val assignmentId: String?, val newBalance: Int?) : RealtimeEvent

    /** A kid's balance reached their savings goal (API 2.0). */
    data class GoalReached(val userId: String?, val storeItemId: String?) : RealtimeEvent

    data class Unknown(val type: String?) : RealtimeEvent

    companion object {
        /** Parses one SSE `data:` payload; returns null for malformed JSON. */
        fun parse(data: String, json: Json = Json): RealtimeEvent? {
            val obj = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return null
            fun str(key: String) = obj[key]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
            fun int(key: String) = obj[key]?.let { runCatching { it.jsonPrimitive.intOrNull }.getOrNull() }
            return when (val type = str("type")) {
                "CONNECTED" -> Connected
                "CHILD_ACTION" -> ChildAction(str("subtype"), str("id"), str("userId"))
                "TEMPLATE_UPDATE" -> TemplateUpdate(str("target"), str("action"))
                "WALLET_UPDATE" -> WalletUpdate(str("reason"))
                "TICKETS_GIVEN" -> TicketsGiven(str("userId"), int("amount"), int("newBalance"))
                "STORE_ITEM_ADDED", "STORE_ITEM_UPDATED", "STORE_ITEM_DELETED" -> StoreItemChanged(type, str("itemId"))
                "STORE_PURCHASE" -> StorePurchase(str("userId"), str("itemId"), str("assignmentId"), int("newBalance"))
                "GOAL_REACHED" -> GoalReached(str("userId"), str("storeItemId"))
                else -> Unknown(type)
            }
        }
    }
}
