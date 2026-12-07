package com.homeflixlab.bribebank.feature.account

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.homeflixlab.bribebank.core.data.auth.QuickLoginRepository
import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.auth.SessionState
import com.homeflixlab.bribebank.core.data.remote.AuthRemoteDataSource
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.model.Passkey
import com.homeflixlab.bribebank.core.network.ApiResult
import com.homeflixlab.bribebank.feature.auth.PasskeyOutcome
import com.homeflixlab.bribebank.feature.auth.Passkeys
import com.homeflixlab.bribebank.feature.auth.rememberBiometricAsk
import com.homeflixlab.bribebank.feature.home.SettingRow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

data class SignInOptionsUi(
    val biometricsAvailable: Boolean = false,
    val fingerprintOn: Boolean = false,
    val passkeys: List<Passkey>? = null,
    val busy: Boolean = false,
    /** Offer fingerprint sign-in once after signing in (the server remembers it was asked). */
    val offer: Boolean = false,
)

/** Fingerprint sign-in and passkeys for whoever is signed in. */
@HiltViewModel
class SignInOptionsViewModel @Inject constructor(
    private val quickLogin: QuickLoginRepository,
    private val passkeys: Passkeys,
    private val auth: AuthRemoteDataSource,
    sessions: SessionRepository,
) : ViewModel() {
    private val local = MutableStateFlow(SignInOptionsUi(biometricsAvailable = quickLogin.biometricsAvailable()))

    private val me = sessions.state.map { (it as? SessionState.SignedIn)?.currentUser?.user?.id }

    val ui: StateFlow<SignInOptionsUi> = combine(local, quickLogin.account, me) { ui, account, id ->
        ui.copy(fingerprintOn = account != null && account.userId == id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), local.value)

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    /** Once per account: if fingerprint sign-in isn't set up and they haven't been asked. */
    fun checkOffer() {
        if (!quickLogin.biometricsAvailable()) return
        viewModelScope.launch {
            val status = (auth.quickLoginStatus() as? ApiResult.Success)?.data ?: return@launch
            local.update { it.copy(offer = !status.setupPromptSeen && !ui.value.fingerprintOn) }
        }
    }

    fun offerAnswered() {
        local.update { it.copy(offer = false) }
        viewModelScope.launch { auth.markQuickLoginPromptSeen() }
    }

    fun loadPasskeys() {
        viewModelScope.launch {
            val list = (auth.listPasskeys() as? ApiResult.Success)?.data
            local.update { it.copy(passkeys = list ?: it.passkeys) }
        }
    }

    /** After the fingerprint check that says it's really them. */
    fun turnOnFingerprint() = work {
        when (quickLogin.enable()) {
            is ApiResult.Success -> say("Fingerprint sign-in is on")
            is ApiResult.Failure -> say("Fingerprint sign-in couldn't be turned on. Try again.")
        }
    }

    fun turnOffFingerprint() = work {
        quickLogin.disable()
        say("Fingerprint sign-in is off")
    }

    fun addPasskey(activity: Context) = work {
        when (val outcome = passkeys.create(activity)) {
            PasskeyOutcome.Done -> {
                say("Passkey added")
                loadPasskeys()
            }
            PasskeyOutcome.Cancelled -> Unit
            is PasskeyOutcome.Failed -> say(outcome.message)
        }
    }

    fun removePasskey(id: String) = work {
        if (auth.removePasskey(id) is ApiResult.Success) {
            local.update { it.copy(passkeys = it.passkeys?.filterNot { p -> p.id == id }) }
            say("Passkey removed")
        } else {
            say("That passkey couldn't be removed. Try again.")
        }
    }

    private fun work(block: suspend () -> Unit) {
        if (local.value.busy) return
        local.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                block()
            } finally {
                local.update { it.copy(busy = false) }
            }
        }
    }

    private fun say(text: String) {
        _messages.trySend(text)
    }
}

/** Rows for Me → settings: the fingerprint switch and passkeys. */
@Composable
fun SignInOptionsRows(onMessage: (String) -> Unit, viewModel: SignInOptionsViewModel = hiltViewModel()) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val colors = BribeBankTheme.colors
    val biometric = rememberBiometricAsk()
    var showPasskeys by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(viewModel) { viewModel.messages.collect(onMessage) }

    if (ui.biometricsAvailable) {
        val toggle = {
            if (ui.fingerprintOn) {
                viewModel.turnOffFingerprint()
            } else {
                biometric.ask(
                    title = "Turn on fingerprint sign-in",
                    subtitle = "Next time, sign in with a touch",
                    cipher = null,
                    onSuccess = { viewModel.turnOnFingerprint() },
                    onError = { message -> message?.let(onMessage) },
                )
            }
        }
        SettingRow(
            Icons.Rounded.Fingerprint,
            "Fingerprint sign-in",
            subtitle = if (ui.fingerprintOn) "On for this phone" else "Sign in with a touch instead of your password",
            onClick = { if (!ui.busy) toggle() },
        ) {
            Switch(
                checked = ui.fingerprintOn,
                enabled = !ui.busy,
                onCheckedChange = { toggle() },
                colors = SwitchDefaults.colors(checkedTrackColor = colors.action.container, checkedThumbColor = colors.action.content),
            )
        }
    }
    SettingRow(
        Icons.Rounded.Key,
        "Passkeys",
        subtitle = "Sign in on any of your devices without a password",
        onClick = {
            viewModel.loadPasskeys()
            showPasskeys = true
        },
    )
    if (showPasskeys) PasskeysDialog(ui, viewModel, onDismiss = { showPasskeys = false })
}

@Composable
private fun PasskeysDialog(ui: SignInOptionsUi, viewModel: SignInOptionsViewModel, onDismiss: () -> Unit) {
    val activity = LocalContext.current
    val colors = BribeBankTheme.colors
    val date = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Passkeys") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "A passkey lives in your password manager and works on your other devices too. It needs BribeBank on its own https web address.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                when {
                    ui.passkeys == null -> Text("Loading…", color = colors.muted)
                    ui.passkeys.isEmpty() -> Text("No passkeys yet.", color = colors.muted)
                    else -> ui.passkeys.forEachIndexed { i, passkey ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Passkey ${i + 1}", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    listOfNotNull(
                                        passkey.createdAt?.let { "added ${date.format(it)}" },
                                        passkey.lastUsedAt?.let { "last used ${date.format(it)}" },
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.muted,
                                )
                            }
                            IconButton(onClick = { viewModel.removePasskey(passkey.id) }, enabled = !ui.busy) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Remove passkey ${i + 1}")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { viewModel.addPasskey(activity) }, enabled = !ui.busy) { Text("Add a passkey") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

/** After signing in with a password: "Sign in with your fingerprint next time?" (asked once). */
@Composable
fun QuickLoginOffer(onMessage: (String) -> Unit, viewModel: SignInOptionsViewModel = hiltViewModel()) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val biometric = rememberBiometricAsk()
    LaunchedEffect(viewModel) { viewModel.checkOffer() }
    LaunchedEffect(viewModel) { viewModel.messages.collect(onMessage) }
    if (!ui.offer) return
    AlertDialog(
        onDismissRequest = viewModel::offerAnswered,
        icon = { Icon(Icons.Rounded.Fingerprint, contentDescription = null) },
        title = { Text("Sign in with a touch?") },
        text = { Text("Next time, use your fingerprint instead of typing your password. You can change this under Me.") },
        confirmButton = {
            TextButton(onClick = {
                viewModel.offerAnswered()
                biometric.ask(
                    title = "Turn on fingerprint sign-in",
                    subtitle = null,
                    cipher = null,
                    onSuccess = { viewModel.turnOnFingerprint() },
                    onError = { message -> message?.let(onMessage) },
                )
            }) { Text("Turn on") }
        },
        dismissButton = { TextButton(onClick = viewModel::offerAnswered) { Text("Not now") } },
    )
}

