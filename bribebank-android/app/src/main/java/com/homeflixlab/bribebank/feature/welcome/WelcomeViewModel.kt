package com.homeflixlab.bribebank.feature.welcome

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homeflixlab.bribebank.core.network.ServerConfig
import com.homeflixlab.bribebank.core.network.ServerProbe
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ServerStatus { CHECKING, ONLINE, OFFLINE }

data class WelcomeUiState(
    val serverUrl: String? = null,
    val status: ServerStatus = ServerStatus.CHECKING,
)

@HiltViewModel
class WelcomeViewModel @Inject constructor(
    private val serverConfig: ServerConfig,
    private val probe: ServerProbe,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WelcomeUiState())
    val uiState: StateFlow<WelcomeUiState> = _uiState.asStateFlow()

    private var checkJob: Job? = null

    fun refresh() {
        checkJob?.cancel()
        checkJob = viewModelScope.launch {
            val url = serverConfig.baseUrl.filterNotNull().first()
            _uiState.update { it.copy(serverUrl = url.toString().removeSuffix("/"), status = ServerStatus.CHECKING) }
            val online = probe.probe(url) == ServerProbe.Result.Online
            _uiState.update { it.copy(status = if (online) ServerStatus.ONLINE else ServerStatus.OFFLINE) }
        }
    }
}
