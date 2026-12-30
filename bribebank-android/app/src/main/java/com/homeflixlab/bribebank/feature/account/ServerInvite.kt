package com.homeflixlab.bribebank.feature.account

import android.content.ClipData
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.homeflixlab.bribebank.core.data.invite.InviteKind
import com.homeflixlab.bribebank.core.data.invite.JoinInvite
import com.homeflixlab.bribebank.core.data.remote.AuthRemoteDataSource
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.BrandButtonStyle
import com.homeflixlab.bribebank.core.designsystem.component.BrandTopBar
import com.homeflixlab.bribebank.core.designsystem.component.TileIconButton
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.model.ServerInvite
import com.homeflixlab.bribebank.core.network.ApiResult
import com.homeflixlab.bribebank.feature.auth.AuthErrorBanner
import com.homeflixlab.bribebank.feature.home.LocalHome
import com.homeflixlab.bribebank.feature.home.homeContentPadding
import com.homeflixlab.bribebank.feature.parent.ParentViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

data class ServerInviteUi(val invite: ServerInvite? = null, val busy: Boolean = true, val error: String? = null)

@HiltViewModel
class ServerInviteViewModel @Inject constructor(private val auth: AuthRemoteDataSource) : ViewModel() {
    private val _ui = MutableStateFlow(ServerInviteUi())
    val ui: StateFlow<ServerInviteUi> = _ui.asStateFlow()

    init {
        load()
    }

    /** Shows the invite that works now, making one if there isn't any. */
    fun load() = request {
        val current = auth.serverInvite()
        if (current is ApiResult.Success && current.data == null) auth.renewServerInvite() else current
    }

    fun renew() = request { auth.renewServerInvite() }

    private fun request(call: suspend () -> ApiResult<ServerInvite?>) {
        _ui.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            val result = call()
            _ui.update {
                when (result) {
                    is ApiResult.Success -> ServerInviteUi(result.data, busy = false)
                    is ApiResult.Failure -> it.copy(busy = false, error = ParentViewModel.errorText(result.error))
                }
            }
        }
    }
}

/** What the server's owner sends to another family. */
internal object ServerInviteShare {
    private const val PLAY_STORE = "https://play.google.com/store/apps/details?id=com.homeflixlab.bribebank"

    fun until(invite: ServerInvite, zone: ZoneId = ZoneId.systemDefault()): String =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).format(invite.expiresAt.atZone(zone))

    fun text(invite: ServerInvite, serverUrl: String, zone: ZoneId = ZoneId.systemDefault()): String = listOf(
        "You're invited to BribeBank, an app for family chores and rewards!",
        "",
        "1. Install it on your Android phone: $PLAY_STORE",
        "2. Open your invite: ${JoinInvite.link(serverUrl, invite.code, InviteKind.SERVER)}",
        "",
        "Then create your own family and add your kids. The invite works until ${until(invite, zone)}.",
    ).joinToString("\n")
}

/** Server owner only: the link that lets other families start on this server. */
@Composable
fun ServerInviteScreen(viewModel: ServerInviteViewModel = hiltViewModel()) {
    val home = LocalHome.current
    val colors = BribeBankTheme.colors
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    var confirmRenew by rememberSaveable { mutableStateOf(false) }
    val server = home.ui.settings.serverUrl

    LazyColumn(Modifier.fillMaxSize(), contentPadding = homeContentPadding()) {
        item {
            Row(Modifier.padding(start = 12.dp, top = 12.dp)) {
                TileIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = home.actions.back)
            }
            BrandTopBar(title = "invite a family")
        }
        item {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Let another family use your server. They open the link, create their own family, and never have to set up a server.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.ink,
                )
                Text(
                    "Families can't see each other. Their data is stored on your server, so you look after it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }
        }
        item {
            Column(
                Modifier.padding(16.dp).fillMaxWidth().border(2.dp, colors.line, MaterialTheme.shapes.large).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AuthErrorBanner(ui.error)
                val invite = ui.invite
                if (invite == null || server == null) {
                    if (ui.busy) CircularProgressIndicator() else BrandButton("Try again", onClick = viewModel::load)
                } else {
                    val link = JoinInvite.link(server, invite.code, InviteKind.SERVER)
                    SelectionContainer { Text(link, style = MaterialTheme.typography.titleMedium, color = colors.ink) }
                    Text(
                        "Works until ${ServerInviteShare.until(invite)}, for as many families as you like." + when (invite.uses) {
                            0 -> ""
                            1 -> " 1 family has used it."
                            else -> " ${invite.uses} families have used it."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BrandButton(
                            "Copy",
                            icon = Icons.Rounded.ContentCopy,
                            style = BrandButtonStyle.Secondary,
                            onClick = { scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("BribeBank invite", link))) } },
                        )
                        BrandButton("Share", icon = Icons.Rounded.Share, onClick = { home.actions.share(ServerInviteShare.text(invite, server)) })
                    }
                    TextButton(onClick = { confirmRenew = true }, enabled = !ui.busy) { Text("Replace this link") }
                }
            }
        }
    }
    if (confirmRenew) {
        AlertDialog(
            onDismissRequest = { confirmRenew = false },
            title = { Text("Replace this link?") },
            text = { Text("The old link stops working for anyone who hasn't used it yet. Families that already joined aren't affected.") },
            confirmButton = { TextButton(onClick = { confirmRenew = false; viewModel.renew() }) { Text("Replace") } },
            dismissButton = { TextButton(onClick = { confirmRenew = false }) { Text("Cancel") } },
            containerColor = colors.surface,
        )
    }
}
