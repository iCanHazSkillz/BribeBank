package com.homeflixlab.bribebank.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.auth.SessionState
import com.homeflixlab.bribebank.core.model.CurrentUser
import dagger.hilt.android.lifecycle.HiltViewModel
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
)

/** Shared by the parent and child shells: who is signed in, connectivity, sign out. */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
) : ViewModel() {

    private val refreshing = MutableStateFlow(false)

    val uiState: StateFlow<HomeUiState> = combine(sessionRepository.state, refreshing) { session, isRefreshing ->
        val signedIn = session as? SessionState.SignedIn
        HomeUiState(signedIn?.currentUser, signedIn?.offline == true, isRefreshing)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun refresh() {
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            sessionRepository.refresh()
            refreshing.value = false
        }
    }

    fun logout() {
        viewModelScope.launch { sessionRepository.logout() }
    }
}
