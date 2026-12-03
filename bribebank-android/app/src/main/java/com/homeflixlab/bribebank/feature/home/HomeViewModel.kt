package com.homeflixlab.bribebank.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.auth.SessionState
import com.homeflixlab.bribebank.core.model.CurrentUser
import com.homeflixlab.bribebank.core.network.LocalAddresses
import com.homeflixlab.bribebank.core.network.LocalNetworkPermission
import com.homeflixlab.bribebank.core.network.ServerConfig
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
)

/** Shared by the parent and child shells: who is signed in, connectivity, sign out. */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val serverConfig: ServerConfig,
    private val localNetwork: LocalNetworkPermission,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val refreshing = MutableStateFlow(false)
    private val localNetworkBlocked = MutableStateFlow(false)

    val uiState: StateFlow<HomeUiState> =
        combine(sessionRepository.state, refreshing, localNetworkBlocked) { session, isRefreshing, blocked ->
            val signedIn = session as? SessionState.SignedIn
            val offline = signedIn?.offline == true
            HomeUiState(signedIn?.currentUser, offline, isRefreshing, needsLocalNetworkPermission = offline && blocked)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        viewModelScope.launch { updateLocalNetworkBlocked() }
    }

    fun refresh() {
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            updateLocalNetworkBlocked()
            sessionRepository.refresh()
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
