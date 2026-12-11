package com.homeflixlab.bribebank.core.data.family

import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.remote.ActivityRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.AppRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.BountyRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.EconomyRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.RewardRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.UserRemoteDataSource
import com.homeflixlab.bribebank.core.model.AppNotification
import com.homeflixlab.bribebank.core.model.AssignedReward
import com.homeflixlab.bribebank.core.model.BountyAssignment
import com.homeflixlab.bribebank.core.model.BountyTemplate
import com.homeflixlab.bribebank.core.model.HistoryEvent
import com.homeflixlab.bribebank.core.model.Home
import com.homeflixlab.bribebank.core.model.Inbox
import com.homeflixlab.bribebank.core.model.Week
import com.homeflixlab.bribebank.core.model.RewardTemplate
import com.homeflixlab.bribebank.core.model.StoreItem
import com.homeflixlab.bribebank.core.model.User
import com.homeflixlab.bribebank.core.model.WheelConfig
import com.homeflixlab.bribebank.core.model.WheelSegment
import com.homeflixlab.bribebank.core.network.ApiError
import com.homeflixlab.bribebank.core.network.ApiResult
import com.homeflixlab.bribebank.core.realtime.SyncTarget
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One cached slice of family data. [data] stays available (possibly stale) while refreshing or
 * after an error, so screens can keep showing the last known state.
 */
data class Slice<out T>(
    val data: T? = null,
    val refreshing: Boolean = false,
    val error: ApiError? = null,
    val updatedAt: Instant? = null,
    /** True while [data] is the saved offline snapshot and the network hasn't answered yet. */
    val restored: Boolean = false,
)

@Serializable
data class WheelState(val segments: List<WheelSegment>, val config: WheelConfig)

/** Who the cached data belongs to; history and notifications are scoped by role/user. */
data class FamilyContext(val familyId: String, val userId: String, val isParent: Boolean)

/**
 * In-memory source of truth for the signed-in family's data, one StateFlow per [SyncTarget].
 * [FamilySync] keeps it fresh from realtime events; screens observe the flows and call
 * [mutate] for changes (API call, then refetch of what changed, like the web client).
 */
@Singleton
class FamilyDataRepository @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val users: UserRemoteDataSource,
    private val rewards: RewardRemoteDataSource,
    private val bounties: BountyRemoteDataSource,
    private val economy: EconomyRemoteDataSource,
    private val activity: ActivityRemoteDataSource,
    private val app: AppRemoteDataSource,
    private val clock: Clock,
) {
    private val _members = MutableStateFlow(Slice<List<User>>())
    val members: StateFlow<Slice<List<User>>> = _members.asStateFlow()

    private val _rewardTemplates = MutableStateFlow(Slice<List<RewardTemplate>>())
    val rewardTemplates: StateFlow<Slice<List<RewardTemplate>>> = _rewardTemplates.asStateFlow()

    private val _assignedRewards = MutableStateFlow(Slice<List<AssignedReward>>())
    val assignedRewards: StateFlow<Slice<List<AssignedReward>>> = _assignedRewards.asStateFlow()

    private val _bountyTemplates = MutableStateFlow(Slice<List<BountyTemplate>>())
    val bountyTemplates: StateFlow<Slice<List<BountyTemplate>>> = _bountyTemplates.asStateFlow()

    private val _bountyAssignments = MutableStateFlow(Slice<List<BountyAssignment>>())
    val bountyAssignments: StateFlow<Slice<List<BountyAssignment>>> = _bountyAssignments.asStateFlow()

    private val _storeItems = MutableStateFlow(Slice<List<StoreItem>>())
    val storeItems: StateFlow<Slice<List<StoreItem>>> = _storeItems.asStateFlow()

    private val _wheel = MutableStateFlow(Slice<WheelState>())
    val wheel: StateFlow<Slice<WheelState>> = _wheel.asStateFlow()

    private val _history = MutableStateFlow(Slice<List<HistoryEvent>>())
    val history: StateFlow<Slice<List<HistoryEvent>>> = _history.asStateFlow()

    private val _notifications = MutableStateFlow(Slice<List<AppNotification>>())
    val notifications: StateFlow<Slice<List<AppNotification>>> = _notifications.asStateFlow()

    private val _home = MutableStateFlow(Slice<Home>())
    val home: StateFlow<Slice<Home>> = _home.asStateFlow()

    /** Kids only: this week's recap. */
    private val _week = MutableStateFlow(Slice<Week>())
    val week: StateFlow<Slice<Week>> = _week.asStateFlow()

    /** Parents only: tasks to check and claims to approve. */
    private val _inbox = MutableStateFlow(Slice<Inbox>())
    val inbox: StateFlow<Slice<Inbox>> = _inbox.asStateFlow()

    @Volatile
    var context: FamilyContext? = null
        private set

    /** Points the cache at a (new) signed-in user, dropping anything that belonged to someone else. */
    fun bind(newContext: FamilyContext) {
        if (context != newContext) {
            clear()
            context = newContext
        }
    }

    fun clear() {
        context = null
        _members.value = Slice()
        _rewardTemplates.value = Slice()
        _assignedRewards.value = Slice()
        _bountyTemplates.value = Slice()
        _bountyAssignments.value = Slice()
        _storeItems.value = Slice()
        _wheel.value = Slice()
        _history.value = Slice()
        _notifications.value = Slice()
        _home.value = Slice()
        _week.value = Slice()
        _inbox.value = Slice()
    }

    /** Refreshes [targets] in parallel. Failures are recorded per slice; cached data is kept. */
    suspend fun refresh(targets: Set<SyncTarget> = SyncTarget.ALL) {
        val ctx = context ?: return
        coroutineScope {
            targets.map { target -> async { refreshTarget(ctx, target) } }.awaitAll()
        }
    }

    /**
     * Runs a change against the API, then refetches [affected] on success. Example (M4):
     * `mutate(setOf(ASSIGNED_REWARDS, HISTORY)) { rewards.claim(id) }`.
     */
    suspend fun <T> mutate(affected: Set<SyncTarget>, block: suspend () -> ApiResult<T>): ApiResult<T> {
        val result = block()
        if (result is ApiResult.Success) refresh(affected)
        return result
    }

    private suspend fun refreshTarget(ctx: FamilyContext, target: SyncTarget) {
        when (target) {
            SyncTarget.PROFILE -> sessionRepository.refresh()
            SyncTarget.MEMBERS -> load(_members) { users.familyUsers(ctx.familyId) }
            SyncTarget.REWARD_TEMPLATES -> load(_rewardTemplates) { rewards.templates(ctx.familyId) }
            SyncTarget.ASSIGNED_REWARDS -> load(_assignedRewards) { rewards.assigned(ctx.familyId) }
            SyncTarget.BOUNTY_TEMPLATES -> load(_bountyTemplates) { bounties.templates(ctx.familyId) }
            SyncTarget.BOUNTY_ASSIGNMENTS -> load(_bountyAssignments) { bounties.assignments(ctx.familyId) }
            SyncTarget.STORE_ITEMS -> load(_storeItems) { economy.storeItems(ctx.familyId) }
            SyncTarget.WHEEL -> load(_wheel) {
                coroutineScope {
                    val segments = async { economy.wheelSegments(ctx.familyId) }
                    val config = async { economy.wheelConfig(ctx.familyId) }
                    val s = segments.await()
                    val c = config.await()
                    when {
                        s is ApiResult.Failure -> s
                        c is ApiResult.Failure -> c
                        else -> ApiResult.Success(
                            WheelState((s as ApiResult.Success).data, (c as ApiResult.Success).data),
                        )
                    }
                }
            }
            // Children see their own history (as in the web wallet); parents see the whole family.
            SyncTarget.HISTORY -> load(_history) {
                activity.history(ctx.familyId, userId = if (ctx.isParent) null else ctx.userId)
            }
            // Read and unread; the server keeps a 7-day window.
            SyncTarget.NOTIFICATIONS -> load(_notifications) { activity.notifications(ctx.userId) }
            SyncTarget.HOME -> load(_home) { app.home() }
            SyncTarget.WEEK -> if (!ctx.isParent) load(_week) { app.week(ctx.userId) }
            SyncTarget.INBOX -> if (ctx.isParent) load(_inbox) { app.inbox(ctx.familyId) }
        }
    }

    private suspend fun <T> load(state: MutableStateFlow<Slice<T>>, fetch: suspend () -> ApiResult<T>) {
        val ctxAtStart = context
        state.update { it.copy(refreshing = true) }
        val result = fetch()
        // Signed out / switched user while loading: drop the result.
        if (context == null || context != ctxAtStart) return
        state.update { current ->
            when (result) {
                is ApiResult.Success -> Slice(result.data, refreshing = false, error = null, updatedAt = clock.instant())
                is ApiResult.Failure -> current.copy(refreshing = false, error = result.error)
            }
        }
    }

    // ---- Offline snapshot ------------------------------------------------------------------

    /** Current cached data, for persisting. Images are `/media/` paths, cached by the image loader. */
    fun snapshot(): FamilySnapshot? {
        val ctx = context ?: return null
        return FamilySnapshot(
            familyId = ctx.familyId,
            userId = ctx.userId,
            members = _members.value.data,
            rewardTemplates = _rewardTemplates.value.data,
            assignedRewards = _assignedRewards.value.data,
            bountyTemplates = _bountyTemplates.value.data,
            bountyAssignments = _bountyAssignments.value.data,
            storeItems = _storeItems.value.data,
            wheel = _wheel.value.data,
            history = _history.value.data,
            notifications = _notifications.value.data,
            home = _home.value.data,
            week = _week.value.data,
            inbox = _inbox.value.data,
            savedAt = clock.instant(),
        )
    }

    /** Fills empty slices from a saved snapshot of the same user, so screens render before the network answers. */
    fun restore(snapshot: FamilySnapshot) {
        val ctx = context ?: return
        if (snapshot.familyId != ctx.familyId || snapshot.userId != ctx.userId) return
        fun <T> MutableStateFlow<Slice<T>>.seed(data: T?) {
            if (data != null && value.data == null) update { it.copy(data = data, updatedAt = snapshot.savedAt, restored = true) }
        }
        _members.seed(snapshot.members)
        _rewardTemplates.seed(snapshot.rewardTemplates)
        _assignedRewards.seed(snapshot.assignedRewards)
        _bountyTemplates.seed(snapshot.bountyTemplates)
        _bountyAssignments.seed(snapshot.bountyAssignments)
        _storeItems.seed(snapshot.storeItems)
        _wheel.seed(snapshot.wheel)
        _history.seed(snapshot.history)
        _notifications.seed(snapshot.notifications)
        _home.seed(snapshot.home)
        _week.seed(snapshot.week)
        _inbox.seed(snapshot.inbox)
    }

}

@Serializable
data class FamilySnapshot(
    val familyId: String,
    val userId: String,
    val members: List<User>? = null,
    val rewardTemplates: List<RewardTemplate>? = null,
    val assignedRewards: List<AssignedReward>? = null,
    val bountyTemplates: List<BountyTemplate>? = null,
    val bountyAssignments: List<BountyAssignment>? = null,
    val storeItems: List<StoreItem>? = null,
    val wheel: WheelState? = null,
    val history: List<HistoryEvent>? = null,
    val notifications: List<AppNotification>? = null,
    val home: Home? = null,
    val week: Week? = null,
    val inbox: Inbox? = null,
    @Serializable(with = com.homeflixlab.bribebank.core.network.InstantSerializer::class)
    val savedAt: Instant,
)
