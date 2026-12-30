package com.homeflixlab.bribebank.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.auth.SessionState
import com.homeflixlab.bribebank.core.data.family.FamilyDataRepository
import com.homeflixlab.bribebank.core.data.family.FamilySync
import com.homeflixlab.bribebank.core.data.family.WheelState
import com.homeflixlab.bribebank.core.data.settings.AppSettings
import com.homeflixlab.bribebank.core.data.settings.AppSettingsRepository
import com.homeflixlab.bribebank.core.data.settings.PreferencesSync
import com.homeflixlab.bribebank.core.model.Home
import com.homeflixlab.bribebank.core.model.Inbox
import com.homeflixlab.bribebank.core.model.Week
import com.homeflixlab.bribebank.core.model.AppNotification
import com.homeflixlab.bribebank.core.model.AppTheme
import com.homeflixlab.bribebank.core.model.AssignedReward
import com.homeflixlab.bribebank.core.model.BountyAssignment
import com.homeflixlab.bribebank.core.model.BountyStatus
import com.homeflixlab.bribebank.core.model.BountyTemplate
import com.homeflixlab.bribebank.core.model.CurrentUser
import com.homeflixlab.bribebank.core.model.HistoryEvent
import com.homeflixlab.bribebank.core.model.PrizeStatus
import com.homeflixlab.bribebank.core.model.RewardTemplate
import com.homeflixlab.bribebank.core.model.StoreItem
import com.homeflixlab.bribebank.core.model.User
import com.homeflixlab.bribebank.core.network.LocalAddresses
import com.homeflixlab.bribebank.core.network.LocalNetworkPermission
import com.homeflixlab.bribebank.core.network.ServerConfig
import com.homeflixlab.bribebank.core.realtime.RealtimeStatus
import com.homeflixlab.bribebank.core.realtime.SyncTarget
import com.homeflixlab.bribebank.di.IoDispatcher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Connection and account state shown by both shells. */
data class HomeUiState(
    val currentUser: CurrentUser? = null,
    val offline: Boolean = false,
    val refreshing: Boolean = false,
    /** Offline because Android 17+ blocks the LAN server until local network access is granted. */
    val needsLocalNetworkPermission: Boolean = false,
    val realtime: RealtimeStatus = RealtimeStatus.DISCONNECTED,
    val settings: AppSettings = AppSettings(),
    /** The server is older than this app needs: some changes won't save (shown to parents under Me). */
    val serverOutdated: Boolean = false,
    /** The server's version, once it has answered (see ServerCompatibility). */
    val serverVersion: Int? = null,
) {
    val theme: AppTheme
        get() = settings.theme ?: AppTheme.defaultFor(currentUser?.user?.isParent == true)
}

/**
 * The signed-in family's data, already split the way the tabs need it: the M3 list slices plus
 * the API 2.0 aggregates ([home], [week], [inbox]) for totals the lists can't give.
 */
data class HomeData(
    val me: User? = null,
    val members: List<User> = emptyList(),
    /** Kid: own open tasks (anything not verified). */
    val myTasks: List<BountyAssignment> = emptyList(),
    /** Kid: own rewards that aren't used up. */
    val myRewards: List<AssignedReward> = emptyList(),
    val storeItems: List<StoreItem> = emptyList(),
    val wheel: WheelState? = null,
    val history: List<HistoryEvent> = emptyList(),
    val notifications: List<AppNotification> = emptyList(),
    /** Parent: tasks kids marked done, waiting for a check. */
    val toVerify: List<BountyAssignment> = emptyList(),
    /** Parent: rewards kids want to use. */
    val claims: List<AssignedReward> = emptyList(),
    val allAssignments: List<BountyAssignment> = emptyList(),
    val allRewards: List<AssignedReward> = emptyList(),
    val rewardTemplates: List<RewardTemplate> = emptyList(),
    val taskTemplates: List<BountyTemplate> = emptyList(),
    /** `/me/home`: today's delta, goal and streaks (kid) or per-kid summaries (parent). */
    val home: Home? = null,
    /** Kid: this week's ticket recap. */
    val week: Week? = null,
    /** Parent: what's waiting, from the server. */
    val inbox: Inbox? = null,
    /** True until the first data arrives (snapshot or network). */
    val loading: Boolean = true,
    /** Parent: [inbox] came from the server this launch, not from the saved snapshot. */
    val inboxFresh: Boolean = false,
) {
    val kids: List<User> get() = members.filter { !it.isParent }
    val inboxCount: Int get() = inbox?.count ?: (toVerify.size + claims.size)
    val unreadCount: Int get() = notifications.count { !it.isRead }
    /** Tickets per one unit of money (family settings); null when unknown or turned off. */
    val ticketRate: Int? get() = wheel?.config?.ticketConversionRate?.takeIf { it > 0 }
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val familySync: FamilySync,
    repository: FamilyDataRepository,
    private val settingsRepository: AppSettingsRepository,
    private val preferences: PreferencesSync,
    private val serverConfig: ServerConfig,
    serverCompatibility: com.homeflixlab.bribebank.core.network.ServerCompatibility,
    private val localNetwork: LocalNetworkPermission,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val pushNavigation: com.homeflixlab.bribebank.core.push.PushNavigation,
) : ViewModel() {

    /** A notification tap or shortcut waiting to be opened. */
    val destination = pushNavigation.pending

    fun takeDestination() = pushNavigation.take()

    private val refreshing = MutableStateFlow(false)
    private val localNetworkBlocked = MutableStateFlow(false)

    val uiState: StateFlow<HomeUiState> = combine(
        sessionRepository.state,
        refreshing,
        localNetworkBlocked,
        familySync.connectionStatus,
        combine(settingsRepository.settings, serverCompatibility.outdated, serverCompatibility.serverVersion) { settings, outdated, version ->
            Triple(settings, outdated, version)
        },
    ) { session, isRefreshing, blocked, realtime, (settings, outdated, version) ->
        val signedIn = session as? SessionState.SignedIn
        val offline = signedIn?.offline == true
        HomeUiState(signedIn?.currentUser, offline, isRefreshing, offline && blocked, realtime, settings, outdated, version)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    val data: StateFlow<HomeData> = combine(
        combine(repository.members, repository.assignedRewards, repository.bountyAssignments) { a, b, c -> Triple(a, b, c) },
        combine(repository.storeItems, repository.wheel, repository.history) { a, b, c -> Triple(a, b, c) },
        combine(repository.notifications, repository.rewardTemplates, repository.bountyTemplates) { a, b, c -> Triple(a, b, c) },
        combine(repository.home, repository.week, repository.inbox) { a, b, c -> Triple(a, b, c) },
        sessionRepository.state,
    ) { (members, rewards, assignments), (store, wheel, history), (notifications, rewardTemplates, taskTemplates), (home, week, inbox), session ->
        val me = (session as? SessionState.SignedIn)?.currentUser?.user
        val allRewards = rewards.data.orEmpty()
        val allAssignments = assignments.data.orEmpty()
        HomeData(
            me = me,
            members = members.data.orEmpty(),
            myTasks = allAssignments
                .filter { it.userId == me?.id && it.status != BountyStatus.VERIFIED }
                .sortedWith(compareBy({ it.status != BountyStatus.DENIED }, { it.deadlineExpiresAt ?: java.time.Instant.MAX })),
            myRewards = allRewards.filter { it.userId == me?.id && it.status != PrizeStatus.REDEEMED },
            storeItems = store.data.orEmpty().sortedBy { it.cost },
            wheel = wheel.data,
            history = history.data.orEmpty().sortedByDescending { it.timestamp },
            notifications = notifications.data.orEmpty().sortedByDescending { it.timestamp },
            toVerify = allAssignments.filter { it.status == BountyStatus.COMPLETED }.sortedBy { it.completedAt },
            claims = allRewards.filter { it.status == PrizeStatus.PENDING_APPROVAL }.sortedBy { it.claimedAt },
            allAssignments = allAssignments,
            allRewards = allRewards,
            rewardTemplates = rewardTemplates.data.orEmpty(),
            taskTemplates = taskTemplates.data.orEmpty(),
            home = home.data,
            week = week.data,
            inbox = inbox.data,
            loading = members.data == null && assignments.data == null,
            inboxFresh = inbox.data != null && !inbox.restored,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeData())

    init {
        viewModelScope.launch { updateLocalNetworkBlocked() }
    }

    /** Retry after offline, and pull-to-refresh: re-checks the session and reloads all family data. */
    fun refresh() {
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            updateLocalNetworkBlocked()
            sessionRepository.refresh()
            familySync.requestRefresh(SyncTarget.ALL)
            refreshing.value = false
        }
    }

    /** Applies at once on this phone and follows the account to other devices. */
    fun setTheme(theme: AppTheme) {
        viewModelScope.launch { preferences.setTheme(theme) }
    }

    fun setCelebrations(enabled: Boolean) {
        viewModelScope.launch { preferences.setCelebrations(enabled) }
    }

    private suspend fun updateLocalNetworkBlocked() {
        val url = serverConfig.baseUrl.value
        localNetworkBlocked.value = url != null && !localNetwork.isGranted() &&
            LocalAddresses.resolvesToLocalNetwork(url.host, ioDispatcher)
    }

    /** The new account's first-time setup is over (or skipped): don't show it again. */
    fun finishWelcome() {
        viewModelScope.launch { settingsRepository.setWelcomeUserId(null) }
    }

    fun logout() {
        viewModelScope.launch { sessionRepository.logout() }
    }
}
