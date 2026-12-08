package com.homeflixlab.bribebank.feature.account

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.homeflixlab.bribebank.core.data.auth.QuickLoginRepository
import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.auth.SessionState
import com.homeflixlab.bribebank.core.data.remote.AuthRemoteDataSource
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.network.ApiResult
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
import javax.inject.Inject

data class SignInOptionsUi(
    val biometricsAvailable: Boolean = false,
    val fingerprintOn: Boolean = false,
    val busy: Boolean = false,
    /** Offer fingerprint sign-in once after signing in (the server remembers it was asked). */
    val offer: Boolean = false,
)

/** Fingerprint sign-in for whoever is signed in. */
@HiltViewModel
class SignInOptionsViewModel @Inject constructor(
    private val quickLogin: QuickLoginRepository,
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

/** Me → settings: the fingerprint switch (only on phones with a strong biometric). */
@Composable
fun SignInOptionsRows(onMessage: (String) -> Unit, viewModel: SignInOptionsViewModel = hiltViewModel()) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val colors = BribeBankTheme.colors
    val biometric = rememberBiometricAsk()
    LaunchedEffect(viewModel) { viewModel.messages.collect(onMessage) }
    if (!ui.biometricsAvailable) return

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
            modifier = Modifier.semantics { contentDescription = "Fingerprint sign-in" },
            onCheckedChange = { toggle() },
            colors = SwitchDefaults.colors(checkedTrackColor = colors.action.container, checkedThumbColor = colors.action.content),
        )
    }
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
