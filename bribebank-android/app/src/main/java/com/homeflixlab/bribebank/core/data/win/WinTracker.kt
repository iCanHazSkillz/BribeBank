package com.homeflixlab.bribebank.core.data.win

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.homeflixlab.bribebank.core.model.AssignedReward
import com.homeflixlab.bribebank.core.model.Goal
import com.homeflixlab.bribebank.core.model.HistoryEvent
import com.homeflixlab.bribebank.core.model.PrizeStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Remembers, per user, the last ticket balance the kid has seen celebrated. */
interface SeenBalanceStore {
    fun seenBalance(userId: String): Flow<Int?>
    suspend fun setSeenBalance(userId: String, balance: Int)
}

@Singleton
class DataStoreSeenBalanceStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SeenBalanceStore {
    private fun key(userId: String) = intPreferencesKey("seen_balance_$userId")

    override fun seenBalance(userId: String): Flow<Int?> = dataStore.data.map { it[key(userId)] }

    override suspend fun setSeenBalance(userId: String, balance: Int) {
        dataStore.edit { it[key(userId)] = balance }
    }
}

/** A moment to celebrate: tickets came in since the kid last looked. */
data class Win(
    val amount: Int,
    val newBalance: Int,
    /** What happened, e.g. "Dishes approved" or "Dad sent you tickets". */
    val headline: String,
    /** Set when this win made the savings goal affordable. */
    val goalUnlocked: Goal?,
)

object WinDetector {

    /**
     * Compares the balance with the last one the kid saw. A first sighting (no [seen]) is never
     * a win: it just becomes the baseline. Spending is never a win either.
     */
    fun detect(seen: Int?, balance: Int, goal: Goal?, history: List<HistoryEvent>): Win? {
        if (seen == null || balance <= seen) return null
        val unlocked = goal?.takeIf { seen < it.cost && balance >= it.cost }
        return Win(balance - seen, balance, headline(history), unlocked)
    }

    /** The newest event that explains incoming tickets. [history] is newest first. */
    fun headline(history: List<HistoryEvent>): String {
        val event = history.firstOrNull { it.action in EARNING_ACTIONS } ?: return "tickets in"
        return when (event.action) {
            "VERIFIED_TASK" -> "${event.title} approved"
            "RECEIVED_TICKETS" -> if (event.title.startsWith("Refunded")) "refund back" else "${event.actorName} sent you tickets"
            "EARNED_STREAK_TICKETS", "STREAK_REWARD_GRANTED" -> "streak bonus"
            else -> "tickets in"
        }
    }

    private val EARNING_ACTIONS = setOf("VERIFIED_TASK", "RECEIVED_TICKETS", "EARNED_STREAK_TICKETS", "STREAK_REWARD_GRANTED")
}

/** Remembers, per user, which given rewards the kid has already unwrapped. */
interface SeenRewardsStore {
    /** Null until the first sighting: everything already there then counts as seen. */
    fun seenRewards(userId: String): Flow<Set<String>?>
    suspend fun setSeenRewards(userId: String, ids: Set<String>)
}

@Singleton
class DataStoreSeenRewardsStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SeenRewardsStore {
    private fun key(userId: String) = stringSetPreferencesKey("seen_rewards_$userId")

    override fun seenRewards(userId: String): Flow<Set<String>?> = dataStore.data.map { it[key(userId)] }

    override suspend fun setSeenRewards(userId: String, ids: Set<String>) {
        dataStore.edit { it[key(userId)] = ids }
    }
}

/** Rewards a parent gave that the kid hasn't unwrapped yet: they arrive as presents. */
object GiftDetector {

    /**
     * Oldest first, so they're listed in the order they were given. Store purchases and wheel
     * prizes aren't gifts: the kid already watched those happen.
     */
    fun unopened(seen: Set<String>?, rewards: List<AssignedReward>): List<AssignedReward> {
        if (seen == null) return emptyList()
        return rewards.filter { it.isGift() && it.id !in seen }.sortedBy { it.assignedAt }
    }

    /** What to remember after unwrapping [opened]: only ids still around, so the set can't grow forever. */
    fun remember(seen: Set<String>?, rewards: List<AssignedReward>, opened: Collection<String>): Set<String> {
        val current = rewards.mapTo(mutableSetOf()) { it.id }
        return (seen.orEmpty() intersect current) + opened
    }

    /** First sighting, or animations off: everything there now is simply seen. */
    fun baseline(rewards: List<AssignedReward>): Set<String> = rewards.filter { it.isGift() }.mapTo(mutableSetOf()) { it.id }

    private fun AssignedReward.isGift() = status == PrizeStatus.AVAILABLE && !isStorePurchase && !isWheelPrize
}
