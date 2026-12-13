package com.homeflixlab.bribebank.feature.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homeflixlab.bribebank.core.data.settings.AppSettingsRepository
import com.homeflixlab.bribebank.core.network.LocalAddresses
import com.homeflixlab.bribebank.core.network.LocalNetworkPermission
import com.homeflixlab.bribebank.core.network.ServerProbe
import com.homeflixlab.bribebank.core.network.ServerUrl
import com.homeflixlab.bribebank.di.IoDispatcher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ConnectionStatus {
    data object Idle : ConnectionStatus
    data object Checking : ConnectionStatus

    /** The address is on the local network and Android 17+ needs ACCESS_LOCAL_NETWORK; the UI asks for it. */
    data object NeedsLocalNetworkPermission : ConnectionStatus
    /** Check failed. [canSaveAnyway] lets the user keep an address that is temporarily offline. */
    data class Failed(val reason: FailureReason, val canSaveAnyway: Boolean) : ConnectionStatus
}

enum class FailureReason { EMPTY, INVALID_URL, UNREACHABLE, NOT_BRIBEBANK, CLEARTEXT_BLOCKED, TLS_ERROR, LOCAL_NETWORK_DENIED }

data class ServerSetupUiState(
    val input: String = "",
    val status: ConnectionStatus = ConnectionStatus.Idle,
)

@HiltViewModel
class ServerSetupViewModel @Inject constructor(
    private val settingsRepository: AppSettingsRepository,
    private val probe: ServerProbe,
    private val localNetwork: LocalNetworkPermission,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ServerSetupUiState())
    val uiState: StateFlow<ServerSetupUiState> = _uiState.asStateFlow()

    private val _connected = Channel<Unit>(Channel.CONFLATED)
    /** Emits once the address has been saved. */
    val connected = _connected.receiveAsFlow()

    init {
        viewModelScope.launch {
            val existing = settingsRepository.settings.first().serverUrl
            if (existing != null && _uiState.value.input.isEmpty()) {
                _uiState.update { it.copy(input = existing) }
            }
        }
    }

    fun onInputChange(value: String) {
        _uiState.update { it.copy(input = value, status = ConnectionStatus.Idle) }
    }

    fun connect() {
        val parsed = ServerUrl.parse(_uiState.value.input)
        val valid = when (parsed) {
            ServerUrl.ParseResult.Empty -> return fail(FailureReason.EMPTY, canSaveAnyway = false)
            ServerUrl.ParseResult.Invalid -> return fail(FailureReason.INVALID_URL, canSaveAnyway = false)
            is ServerUrl.ParseResult.Valid -> parsed
        }
        _uiState.update { it.copy(input = valid.normalized, status = ConnectionStatus.Checking) }

        viewModelScope.launch {
            if (!localNetwork.isGranted() && LocalAddresses.resolvesToLocalNetwork(valid.url.host, ioDispatcher)) {
                _uiState.update { it.copy(status = ConnectionStatus.NeedsLocalNetworkPermission) }
                return@launch
            }
            when (probe.probe(valid.url)) {
                is ServerProbe.Result.Online -> save(valid.normalized)
                is ServerProbe.Result.NotBribeBank -> fail(FailureReason.NOT_BRIBEBANK, canSaveAnyway = false)
                ServerProbe.Result.CleartextBlocked -> fail(FailureReason.CLEARTEXT_BLOCKED, canSaveAnyway = false)
                is ServerProbe.Result.TlsError -> fail(FailureReason.TLS_ERROR, canSaveAnyway = false)
                is ServerProbe.Result.Unreachable -> fail(FailureReason.UNREACHABLE, canSaveAnyway = true)
            }
        }
    }

    /** Result of the system permission dialog requested for [ConnectionStatus.NeedsLocalNetworkPermission]. */
    fun onLocalNetworkPermissionResult(granted: Boolean) {
        if (granted) connect() else fail(FailureReason.LOCAL_NETWORK_DENIED, canSaveAnyway = false)
    }

    /** Save an address whose check failed only because it could not be reached right now. */
    fun saveAnyway() {
        val parsed = ServerUrl.parse(_uiState.value.input) as? ServerUrl.ParseResult.Valid ?: return
        viewModelScope.launch { save(parsed.normalized) }
    }

    private suspend fun save(normalized: String) {
        settingsRepository.setServerUrl(normalized)
        _uiState.update { it.copy(status = ConnectionStatus.Idle) }
        _connected.send(Unit)
    }

    private fun fail(reason: FailureReason, canSaveAnyway: Boolean) {
        _uiState.update { it.copy(status = ConnectionStatus.Failed(reason, canSaveAnyway)) }
    }
}
