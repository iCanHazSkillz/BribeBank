package com.homeflixlab.bribebank.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homeflixlab.bribebank.core.data.settings.AppSettings
import com.homeflixlab.bribebank.core.data.settings.AppSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

sealed interface MainUiState {
    data object Loading : MainUiState
    data class Ready(val settings: AppSettings) : MainUiState
}

/** Activity-level state: theme and whether the app has been pointed at a server yet. */
@HiltViewModel
class MainViewModel @Inject constructor(
    settingsRepository: AppSettingsRepository,
) : ViewModel() {
    val uiState: StateFlow<MainUiState> = settingsRepository.settings
        .map<AppSettings, MainUiState> { MainUiState.Ready(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, MainUiState.Loading)
}
