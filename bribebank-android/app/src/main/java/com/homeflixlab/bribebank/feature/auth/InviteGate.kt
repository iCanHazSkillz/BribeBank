package com.homeflixlab.bribebank.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.homeflixlab.bribebank.core.data.invite.InviteKind
import com.homeflixlab.bribebank.core.data.invite.InviteRepository
import com.homeflixlab.bribebank.core.data.invite.JoinInvite
import com.homeflixlab.bribebank.core.data.settings.AppSettingsRepository
import com.homeflixlab.bribebank.core.designsystem.component.rememberLocalNetworkPermissionRequest
import com.homeflixlab.bribebank.core.network.LocalAddresses
import com.homeflixlab.bribebank.core.network.LocalNetworkPermission
import com.homeflixlab.bribebank.core.network.ServerProbe
import com.homeflixlab.bribebank.core.network.ServerUrl
import com.homeflixlab.bribebank.di.IoDispatcher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class InviteUi(
    val connecting: Boolean = false,
    val error: String? = null,
    /** Android 17+ needs local network access before the invite's home-network server can be reached. */
    val needsLocalNetwork: Boolean = false,
)

/**
 * Answers an invite: when it names a different server, check that server is BribeBank and switch
 * to it; then open "Join your family" or "Create your family" with the code.
 */
@HiltViewModel
class InviteViewModel @Inject constructor(
    private val invites: InviteRepository,
    private val settings: AppSettingsRepository,
    private val probe: ServerProbe,
    private val localNetwork: LocalNetworkPermission,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {
    val pending: StateFlow<JoinInvite?> = invites.pending

    private val _ui = MutableStateFlow(InviteUi())
    val ui: StateFlow<InviteUi> = _ui

    fun accept(invite: JoinInvite) {
        if (_ui.value.connecting) return
        _ui.value = InviteUi(connecting = true)
        viewModelScope.launch {
            val current = settings.settings.first().serverUrl
            val target = invite.server
            if (target == null || target == current) {
                if (current == null) return@launch fail("This link didn't say which server to use. Set up the server first, then enter the code ${invite.code}.")
                return@launch done(invite, current)
            }
            val url = (ServerUrl.parse(target) as? ServerUrl.ParseResult.Valid)?.url ?: return@launch fail("This link's server address isn't valid.")
            if (!localNetwork.isGranted() && LocalAddresses.resolvesToLocalNetwork(url.host, io)) {
                _ui.value = InviteUi(needsLocalNetwork = true)
                return@launch
            }
            when (probe.probe(url)) {
                is ServerProbe.Result.Online -> {
                    // Accepted first: saving the address swaps in the sign-in flow, which looks for it.
                    done(invite, target)
                    settings.setServerUrl(target)
                }
                is ServerProbe.Result.NotBribeBank -> fail("${url.host} isn't a BribeBank server.")
                else -> fail("Couldn't reach ${url.host}. If it's your home server, join the home Wi-Fi and try again.")
            }
        }
    }

    fun onLocalNetworkResult(invite: JoinInvite, granted: Boolean) {
        if (granted) accept(invite) else fail("BribeBank needs local network access to reach your family's server.")
    }

    fun dismiss() {
        _ui.value = InviteUi()
        invites.dismiss()
    }

    private fun done(invite: JoinInvite, server: String) {
        _ui.value = InviteUi()
        invites.accepted(invite, server)
    }

    private fun fail(message: String) = _ui.update { InviteUi(error = message) }
}

/**
 * Shown over whatever screen is up when the app opens from a join link. Signed in, it only
 * explains that joining means signing out first (nothing changes on its own).
 */
@Composable
fun InviteGate(signedIn: Boolean, viewModel: InviteViewModel = hiltViewModel()) {
    val invite by viewModel.pending.collectAsStateWithLifecycle()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val current = invite ?: return
    val requestLocalNetwork = rememberLocalNetworkPermissionRequest { granted -> viewModel.onLocalNetworkResult(current, granted) }
    LaunchedEffect(ui.needsLocalNetwork) { if (ui.needsLocalNetwork) requestLocalNetwork() }

    if (signedIn) {
        AlertDialog(
            onDismissRequest = viewModel::dismiss,
            title = { Text("You're already signed in") },
            text = {
                Text(
                    if (current.kind == InviteKind.SERVER) "This invite is for starting a new family. To use it, sign out first (Me → Sign out), then open the link again."
                    else "To join a family with code ${current.code}, sign out first (Me → Sign out), then open the link again.",
                )
            },
            confirmButton = { TextButton(onClick = viewModel::dismiss) { Text("OK") } },
        )
        return
    }
    val host = current.server?.let { (ServerUrl.parse(it) as? ServerUrl.ParseResult.Valid)?.url?.host }
    AlertDialog(
        onDismissRequest = { if (!ui.connecting) viewModel.dismiss() },
        title = { Text(if (current.kind == InviteKind.SERVER) "Start your family?" else "Join a family?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (current.kind == InviteKind.SERVER) "You're invited to BribeBank. Next you'll name your family and pick a username and password."
                    else "You were invited with the code ${current.code}. Next you'll pick your name, username and password.",
                )
                if (host != null) Text("Server: $host", style = MaterialTheme.typography.bodySmall)
                ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (ui.connecting) CircularProgressIndicator()
            }
        },
        confirmButton = {
            TextButton(onClick = { viewModel.accept(current) }, enabled = !ui.connecting) { Text(if (ui.error != null) "Try again" else if (current.kind == InviteKind.SERVER) "Continue" else "Join") }
        },
        dismissButton = { TextButton(onClick = viewModel::dismiss, enabled = !ui.connecting) { Text("Not now") } },
    )
}
