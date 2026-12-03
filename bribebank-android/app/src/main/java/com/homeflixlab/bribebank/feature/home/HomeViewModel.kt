package com.homeflixlab.bribebank.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.auth.SessionState
import com.homeflixlab.bribebank.core.data.family.FamilyDataRepository
import com.homeflixlab.bribebank.core.data.family.FamilySync
import com.homeflixlab.bribebank.core.model.BountyStatus
import com.homeflixlab.bribebank.core.model.CurrentUser
import com.homeflixlab.bribebank.core.model.PrizeStatus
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

data class HomeUiState(
    val currentUser: CurrentUser? = null,
    val offline: Boolean = false,
    val refreshing: Boolean = false,
    /** Offline because Android 17+ blocks the LAN server until local network access is granted. */
    val needsLocalNetworkPermission: Boolean = false,
    val realtime: RealtimeStatus = RealtimeStatus.DISCONNECTED,
)

/** One line in a tab's interim data preview (replaced by the real screens in M4–M8). */
data class PreviewRow(val leading: String, val title: String, val subtitle: String? = null)

/** Shared by the parent and child shells: who is signed in, connectivity, previews, sign out. */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val familySync: FamilySync,
    repository: FamilyDataRepository,
    private val serverConfig: ServerConfig,
    private val localNetwork: LocalNetworkPermission,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val refreshing = MutableStateFlow(false)
    private val localNetworkBlocked = MutableStateFlow(false)

    val uiState: StateFlow<HomeUiState> = combine(
        sessionRepository.state,
        refreshing,
        localNetworkBlocked,
        familySync.connectionStatus,
    ) { session, isRefreshing, blocked, realtime ->
        val signedIn = session as? SessionState.SignedIn
        val offline = signedIn?.offline == true
        HomeUiState(signedIn?.currentUser, offline, isRefreshing, offline && blocked, realtime)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    /** Interim previews per tab, straight from the live repositories. */
    val previews: StateFlow<Map<HomeTabId, List<PreviewRow>>> = combine(
        combine(repository.members, repository.rewardTemplates, repository.assignedRewards) { a, b, c -> Triple(a, b, c) },
        combine(repository.bountyTemplates, repository.bountyAssignments, repository.storeItems) { a, b, c -> Triple(a, b, c) },
        combine(repository.wheel, repository.history, sessionRepository.state) { a, b, c -> Triple(a, b, c) },
    ) { (members, rewardTemplates, assigned), (bountyTemplates, assignments, store), (wheel, history, session) ->
        val me = (session as? SessionState.SignedIn)?.currentUser?.user
        val names = members.data.orEmpty().associate { it.id to it.displayName }
        val historyRows = history.data.orEmpty().take(30).map {
            PreviewRow(it.emoji, "${it.userName}: ${it.title}", "${it.action.lowercase().replace('_', ' ')} · ${it.actorName}")
        }
        val storeRows = store.data.orEmpty().map { PreviewRow("🛍️", it.title, "${it.cost} tickets") } +
            wheel.data?.segments.orEmpty().map { PreviewRow("🎡", it.label, "wheel · spin cost ${wheel.data?.config?.spinCost}") }
        mapOf(
            HomeTabId.ASSIGN to members.data.orEmpty().filter { !it.isParent }.map {
                PreviewRow("🧒", it.displayName, "${it.ticketBalance} tickets")
            },
            HomeTabId.MANAGE to assigned.data.orEmpty().filter { it.status == PrizeStatus.PENDING_APPROVAL }.map {
                PreviewRow(it.emoji, it.title, "${names[it.userId] ?: "?"} wants to use it")
            } + assignments.data.orEmpty().filter { it.status == BountyStatus.COMPLETED }.map {
                PreviewRow(it.bounty?.emoji ?: "✅", it.bounty?.title ?: "Task", "${names[it.userId] ?: "?"} finished · verify")
            } + historyRows,
            HomeTabId.CREATE to rewardTemplates.data.orEmpty().map { PreviewRow(it.emoji, it.title, "reward · ${it.type.name.lowercase()}") } +
                bountyTemplates.data.orEmpty().map { PreviewRow(it.emoji, it.title, "task · ${it.rewardValue}") },
            HomeTabId.STORE to storeRows,
            HomeTabId.FAMILY to members.data.orEmpty().map {
                PreviewRow(if (it.isParent) "🧑" else "🧒", it.displayName, "@${it.username} · ${it.role.name.lowercase()}")
            },
            HomeTabId.REWARDS to assigned.data.orEmpty().filter { it.userId == me?.id && it.status != PrizeStatus.REDEEMED }.map {
                PreviewRow(it.emoji, it.title, it.status.name.lowercase().replace('_', ' '))
            },
            HomeTabId.TASKS to assignments.data.orEmpty()
                .filter { it.userId == me?.id && it.status != BountyStatus.VERIFIED }
                .map { PreviewRow(it.bounty?.emoji ?: "📋", it.bounty?.title ?: "Task", it.status.name.lowercase().replace('_', ' ')) },
            HomeTabId.CHILD_STORE to storeRows,
            HomeTabId.HISTORY to historyRows,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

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

    private suspend fun updateLocalNetworkBlocked() {
        val url = serverConfig.baseUrl.value
        localNetworkBlocked.value = url != null && !localNetwork.isGranted() &&
            LocalAddresses.resolvesToLocalNetwork(url.host, ioDispatcher)
    }

    fun logout() {
        viewModelScope.launch { sessionRepository.logout() }
    }
}
