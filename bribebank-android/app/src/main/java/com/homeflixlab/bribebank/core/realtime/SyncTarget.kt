package com.homeflixlab.bribebank.core.realtime

/** A slice of family data that can be refreshed independently. */
enum class SyncTarget {
    /** Signed-in user's profile (ticket balance, name, avatar, family). */
    PROFILE,
    MEMBERS,
    REWARD_TEMPLATES,
    ASSIGNED_REWARDS,
    BOUNTY_TEMPLATES,
    BOUNTY_ASSIGNMENTS,
    STORE_ITEMS,

    /** Wheel segments plus family settings carried by wheel-config (spin cost, conversion rate, timezone). */
    WHEEL,
    HISTORY,
    NOTIFICATIONS,
    ;

    companion object {
        val ALL: Set<SyncTarget> = entries.toSet()

        /**
         * Which data an event invalidates. The web app reloads everything on every event; the
         * native app refreshes only what changed. Unknown events fall back to everything.
         */
        fun forEvent(event: RealtimeEvent): Set<SyncTarget> = when (event) {
            RealtimeEvent.Connected -> ALL // (re)connected: anything may have been missed

            is RealtimeEvent.ChildAction -> when (event.subtype) {
                "REWARD_CLAIMED" -> setOf(ASSIGNED_REWARDS, HISTORY, NOTIFICATIONS)
                "TASK_COMPLETED" -> setOf(BOUNTY_ASSIGNMENTS, HISTORY, NOTIFICATIONS)
                else -> setOf(ASSIGNED_REWARDS, BOUNTY_ASSIGNMENTS, HISTORY, NOTIFICATIONS)
            }

            is RealtimeEvent.TemplateUpdate -> when (event.target) {
                "REWARD_TEMPLATE" -> setOf(REWARD_TEMPLATES)
                // Assignments embed their template, so they go stale too.
                "BOUNTY_TEMPLATE" -> setOf(BOUNTY_TEMPLATES, BOUNTY_ASSIGNMENTS)
                else -> setOf(REWARD_TEMPLATES, BOUNTY_TEMPLATES, BOUNTY_ASSIGNMENTS)
            }

            is RealtimeEvent.WalletUpdate -> forWalletReason(event.reason)

            is RealtimeEvent.TicketsGiven -> setOf(PROFILE, MEMBERS, HISTORY, NOTIFICATIONS)

            is RealtimeEvent.StoreItemChanged -> setOf(STORE_ITEMS)

            // Deducts tickets and creates a pending reward for the child.
            is RealtimeEvent.StorePurchase -> setOf(PROFILE, MEMBERS, ASSIGNED_REWARDS, HISTORY, NOTIFICATIONS)

            is RealtimeEvent.Unknown -> ALL
        }

        private fun forWalletReason(reason: String?): Set<SyncTarget> = when {
            reason == null -> ALL
            reason.startsWith("REWARD_") ->
                // Rejecting a store-purchase reward refunds tickets.
                setOf(ASSIGNED_REWARDS, PROFILE, MEMBERS, HISTORY, NOTIFICATIONS)
            reason.startsWith("TASK_") ->
                // Verifying can pay tickets or grant a reward (incl. streak milestones).
                setOf(BOUNTY_ASSIGNMENTS, ASSIGNED_REWARDS, PROFILE, MEMBERS, HISTORY, NOTIFICATIONS)
            reason == "EARNED_TICKETS" || reason == "RECEIVED_TICKETS" ->
                setOf(PROFILE, MEMBERS, HISTORY, NOTIFICATIONS)
            reason == "WHEEL_SPIN" -> setOf(WHEEL, PROFILE, MEMBERS, ASSIGNED_REWARDS, HISTORY, NOTIFICATIONS)
            reason.startsWith("WHEEL_") || reason == "CONVERSION_RATE_UPDATED" -> setOf(WHEEL)
            reason == "FAMILY_SETTINGS_UPDATED" -> setOf(WHEEL, PROFILE)
            reason == "FAMILY_MEMBERS_UPDATED" -> setOf(MEMBERS, PROFILE)
            else -> ALL
        }
    }
}
