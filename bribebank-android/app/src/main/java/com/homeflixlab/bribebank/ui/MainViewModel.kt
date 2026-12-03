package com.homeflixlab.bribebank.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.auth.SessionState
import com.homeflixlab.bribebank.core.data.settings.AppSettings
import com.homeflixlab.bribebank.core.data.settings.AppSettingsRepository
import com.homeflixlab.bribebank.core.model.AppTheme
import com.homeflixlab.bribebank.core.model.Role
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Which top-level flow the app shows. */
sealed interface AppFlow {
    data object ServerSetup : AppFlow
    data object SignedOut : AppFlow

    /** [userId] keys the back stack so a different account starts fresh. */
    data class SignedIn(val userId: String, val role: Role) : AppFlow
}

sealed interface MainUiState {
    data object Loading : MainUiState
    data class Ready(val settings: AppSettings, val flow: AppFlow) : MainUiState {
        /** The user's pick, else the role default (kids Midnight, parents Sorbet; Midnight before sign-in). */
        val theme: AppTheme
            get() = settings.theme ?: AppTheme.defaultFor(isParent = (flow as? AppFlow.SignedIn)?.role == Role.PARENT)
    }
}

/** Activity-level state: theme plus which flow to show (server setup, sign-in, or home). */
@HiltViewModel
class MainViewModel @Inject constructor(
    settingsRepository: AppSettingsRepository,
    sessionRepository: SessionRepository,
) : ViewModel() {
    val uiState: StateFlow<MainUiState> =
        combine(settingsRepository.settings, sessionRepository.state) { settings, session ->
            val flow = when {
                settings.serverUrl == null -> AppFlow.ServerSetup
                session is SessionState.Loading -> return@combine MainUiState.Loading
                session is SessionState.SignedIn -> AppFlow.SignedIn(session.currentUser.user.id, session.currentUser.user.role)
                else -> AppFlow.SignedOut
            }
            MainUiState.Ready(settings, flow)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, MainUiState.Loading)
}
