package com.homeflixlab.bribebank.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homeflixlab.bribebank.core.data.invite.InviteRepository
import com.homeflixlab.bribebank.core.data.invite.JoinInvite
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.BrandButtonStyle
import com.homeflixlab.bribebank.core.designsystem.component.BrandFormLayout
import com.homeflixlab.bribebank.core.designsystem.component.BrandMark
import com.homeflixlab.bribebank.core.designsystem.component.TileIconButton
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class InviteEntryUi(val input: String = "", val error: String? = null)

@HiltViewModel
class InviteEntryViewModel @Inject constructor(private val invites: InviteRepository) : ViewModel() {
    private val _ui = MutableStateFlow(InviteEntryUi())
    val ui: StateFlow<InviteEntryUi> = _ui.asStateFlow()

    fun onInput(value: String) = _ui.update { InviteEntryUi(input = value) }

    /** Hands a good invite to InviteGate, which asks to go ahead and connects. */
    fun submit() {
        val invite = JoinInvite.fromText(_ui.value.input)
        if (invite != null) invites.offer(invite) else _ui.update { it.copy(error = InviteEntryCopy.problem(it.input)) }
    }
}

internal object InviteEntryCopy {
    private val CODE_ONLY = Regex("^[A-Za-z0-9]{3} ?[A-Za-z0-9]{1,9}$")

    fun problem(input: String): String = when {
        input.isBlank() -> "Copy the invite you were sent, then paste it here."
        CODE_ONLY.matches(input.trim()) -> "That's only the code. Paste the whole invite link, so the app knows where to connect."
        else -> "There's no invite link in that. It looks like https://…/invite/… or https://…/join/…"
    }
}

/**
 * The app's first screen, also reachable from sign-in ([onBack] set): paste an invite and the app
 * takes care of the server. Typing a server address is the other way in.
 */
@Composable
fun InviteEntryRoute(onOwnServer: (() -> Unit)?, onBack: (() -> Unit)?, viewModel: InviteEntryViewModel = hiltViewModel()) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    InviteEntryScreen(
        ui = ui,
        onInput = viewModel::onInput,
        onPaste = {
            scope.launch {
                val text = clipboard.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)
                viewModel.onInput(text?.toString().orEmpty().take(MAX_PASTE))
                viewModel.submit()
            }
        },
        onSubmit = viewModel::submit,
        onOwnServer = onOwnServer,
        onBack = onBack,
    )
}

private const val MAX_PASTE = 2_000

@Composable
fun InviteEntryScreen(
    ui: InviteEntryUi,
    onInput: (String) -> Unit,
    onPaste: () -> Unit,
    onSubmit: () -> Unit,
    onOwnServer: (() -> Unit)?,
    onBack: (() -> Unit)?,
) {
    val focus = LocalFocusManager.current
    val colors = BribeBankTheme.colors
    BrandFormLayout(
        stackedAlignment = Alignment.Center,
        stackedPadding = 24.dp,
        gap = 32.dp,
        header = {
            if (onBack != null) {
                Box(Modifier.fillMaxWidth()) { TileIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onClick = onBack) }
            }
            BrandMark(tagline = "family rewards")
        },
    ) {
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = colors.surface),
        ) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Got an invite?", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Tap the link you were sent, or paste it here. You can paste the whole message.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
                OutlinedTextField(
                    value = ui.input,
                    onValueChange = onInput,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Invite link") },
                    maxLines = 3,
                    isError = ui.error != null,
                    supportingText = ui.error?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onGo = { focus.clearFocus(); onSubmit() }),
                )
                if (ui.input.isBlank()) {
                    BrandButton("Paste invite", onClick = onPaste, icon = Icons.Rounded.ContentPaste, modifier = Modifier.fillMaxWidth())
                } else {
                    BrandButton("Continue", onClick = { focus.clearFocus(); onSubmit() }, modifier = Modifier.fillMaxWidth())
                }
                if (onOwnServer != null) {
                    BrandButton("I have a server address", onClick = onOwnServer, style = BrandButtonStyle.Outline, modifier = Modifier.fillMaxWidth())
                    Text(
                        "BribeBank runs on a server that you, or someone you trust, looks after.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
            }
        }
    }
}

@Preview
@Composable
private fun InviteEntryPreview() {
    BribeBankTheme { InviteEntryScreen(InviteEntryUi(), {}, {}, {}, {}, null) }
}
