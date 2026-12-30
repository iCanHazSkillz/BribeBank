package com.homeflixlab.bribebank.feature.auth

import com.homeflixlab.bribebank.core.data.auth.QuickLoginAccount
import com.homeflixlab.bribebank.core.data.auth.QuickLoginRepository
import javax.crypto.Cipher
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.auth.SessionState
import com.homeflixlab.bribebank.core.data.auth.SignOutReason
import com.homeflixlab.bribebank.core.data.settings.AppSettingsRepository
import com.homeflixlab.bribebank.core.network.ApiResult
import com.homeflixlab.bribebank.core.network.LocalAddresses
import com.homeflixlab.bribebank.core.network.LocalNetworkPermission
import com.homeflixlab.bribebank.core.network.ServerConfig
import com.homeflixlab.bribebank.core.network.ServerProbe
import com.homeflixlab.bribebank.di.IoDispatcher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.homeflixlab.bribebank.core.data.invite.InviteRepository
import com.homeflixlab.bribebank.core.data.invite.JoinInvite
import javax.inject.Inject

// ---- Sign in -------------------------------------------------------------------------------

enum class ServerStatus { CHECKING, ONLINE, OFFLINE }

data class LoginUiState(
    val username: String = "",
    val password: String = "",
    val submitting: Boolean = false,
    val error: String? = null,
    /** Why the previous session ended, shown once above the form. */
    val signOutReason: SignOutReason? = null,
    val serverLabel: String? = null,
    val serverStatus: ServerStatus = ServerStatus.CHECKING,
    /** Android 17+ blocks the LAN server until the user grants local network access. */
    val needsLocalNetworkPermission: Boolean = false,
    /** Set up for fingerprint sign-in on this phone (and this server). */
    val quickAccount: QuickLoginAccount? = null,
    /** Fingerprint sign-in in progress. */
    val quickBusy: Boolean = false,
    /** Ask for the fingerprint as soon as the screen shows (once). */
    val autoPrompt: Boolean = false,
)

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val settingsRepository: AppSettingsRepository,
    private val serverConfig: ServerConfig,
    private val probe: ServerProbe,
    private val localNetwork: LocalNetworkPermission,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val quickLogin: QuickLoginRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()
    private var probeJob: Job? = null

    init {
        viewModelScope.launch {
            val lastUsername = settingsRepository.settings.first().lastUsername
            val reason = (sessionRepository.state.value as? SessionState.SignedOut)?.reason
            _uiState.update {
                it.copy(username = if (it.username.isEmpty()) lastUsername.orEmpty() else it.username, signOutReason = reason)
            }
        }
    }

    fun checkServer() {
        probeJob?.cancel()
        probeJob = viewModelScope.launch {
            val url = serverConfig.baseUrl.filterNotNull().first()
            val label = buildString {
                append(url.host)
                if (url.port != 80 && url.port != 443) append(":").append(url.port)
                url.encodedPath.removeSuffix("/").takeIf { it.isNotEmpty() }?.let(::append)
            }
            _uiState.update { it.copy(serverLabel = label, serverStatus = ServerStatus.CHECKING) }
            val blocked = !localNetwork.isGranted() && LocalAddresses.resolvesToLocalNetwork(url.host, ioDispatcher)
            val online = !blocked && probe.probe(url) is ServerProbe.Result.Online
            _uiState.update {
                it.copy(
                    serverStatus = if (online) ServerStatus.ONLINE else ServerStatus.OFFLINE,
                    needsLocalNetworkPermission = blocked,
                )
            }
        }
    }

    init {
        viewModelScope.launch {
            quickLogin.account.collect { account ->
                val usable = account?.takeIf { quickLogin.biometricsAvailable() }
                // Decided once, when the screen opens: the account flow also re-emits while a
                // password sign-in is finishing, and must not pop the fingerprint sheet then.
                val prompt = !autoPromptDecided && usable != null && shouldAutoPrompt()
                autoPromptDecided = true
                _uiState.update { it.copy(quickAccount = usable, autoPrompt = prompt || it.autoPrompt) }
            }
        }
    }

    /** Gets the vault's cipher ready, then [prompt] shows the fingerprint sheet with it. */
    fun startQuickSignIn(prompt: (Cipher) -> Unit) {
        if (_uiState.value.quickBusy) return
        viewModelScope.launch {
            val cipher = quickLogin.unlockCipher()
            if (cipher == null) {
                _uiState.update { it.copy(error = QUICK_RESET) }
            } else {
                prompt(cipher)
            }
        }
    }

    fun finishQuickSignIn(cipher: Cipher) {
        _uiState.update { it.copy(quickBusy = true, error = null, signOutReason = null) }
        viewModelScope.launch {
            val result = quickLogin.signIn(cipher)
            _uiState.update {
                when (result) {
                    QuickLoginRepository.SignInResult.Success -> it.copy(quickBusy = false)
                    QuickLoginRepository.SignInResult.Revoked -> it.copy(quickBusy = false, error = QUICK_REVOKED)
                    is QuickLoginRepository.SignInResult.Failed -> it.copy(quickBusy = false, error = result.error.toAuthMessage())
                }
            }
        }
    }

    private var autoPrompted = false
    private var autoPromptDecided = false

    /**
     * Straight to the fingerprint, once per visit, unless they just signed out on purpose (then
     * they're likely switching accounts) or the password changed (the server ended it).
     */
    private fun shouldAutoPrompt(): Boolean {
        val signedOut = sessionRepository.state.value as? SessionState.SignedOut ?: return false
        val reason = signedOut.reason
        return !autoPrompted && !sessionRepository.signedOutOnPurpose && reason != SignOutReason.PASSWORD_CHANGED
    }

    fun autoPromptShown() {
        autoPrompted = true
        _uiState.update { it.copy(autoPrompt = false) }
    }

    fun quickSignInError(message: String) = _uiState.update { it.copy(error = message) }

    fun onUsernameChange(value: String) = _uiState.update { it.copy(username = value, error = null) }
    fun onPasswordChange(value: String) = _uiState.update { it.copy(password = value, error = null) }

    fun submit() {
        val state = _uiState.value
        if (state.submitting) return
        if (state.username.isBlank() || state.password.isEmpty()) {
            _uiState.update { it.copy(error = "Username and password are required.") }
            return
        }
        // Typing a password is an answer too: no fingerprint sheet from here on.
        autoPrompted = true
        _uiState.update { it.copy(submitting = true, autoPrompt = false, error = null, signOutReason = null) }
        viewModelScope.launch {
            val result = sessionRepository.login(state.username, state.password)
            // On success the session state switches the whole app to the signed-in flow.
            _uiState.update {
                when (result) {
                    is ApiResult.Success -> it.copy(submitting = false, password = "")
                    is ApiResult.Failure -> it.copy(submitting = false, error = result.error.toAuthMessage())
                }
            }
        }
    }
}

internal const val QUICK_RESET =
    "Fingerprint sign-in was switched off because a fingerprint was added or changed. Sign in with your password, then turn it on again under Me."
internal const val QUICK_REVOKED =
    "Fingerprint sign-in isn't set up anymore (the password changed, or it was turned off). Sign in with your password."

// ---- Create family (parent sign-up) ---------------------------------------------------------

data class RegisterUiState(
    val familyName: String = "",
    val displayName: String = "",
    val username: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val submitting: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class RegisterViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val settingsRepository: AppSettingsRepository,
    private val invites: InviteRepository,
) : ViewModel() {

    /** The invite this family starts with, if there is one. */
    val invite: StateFlow<JoinInvite?> = invites.serverInvite

    private val _uiState = MutableStateFlow(RegisterUiState())
    val uiState: StateFlow<RegisterUiState> = _uiState.asStateFlow()

    fun update(transform: (RegisterUiState) -> RegisterUiState) = _uiState.update { transform(it).copy(error = null) }

    fun submit() {
        val s = _uiState.value
        if (s.submitting) return
        val error = when {
            listOf(s.familyName, s.displayName, s.username, s.password).any { it.isBlank() } -> "All fields are required."
            s.username.trim().contains(' ') -> "Usernames can't contain spaces."
            s.password.length < MIN_PASSWORD_LENGTH -> "Password must be at least $MIN_PASSWORD_LENGTH characters."
            s.password != s.confirmPassword -> "Passwords do not match."
            else -> null
        }
        if (error != null) {
            _uiState.update { it.copy(error = error) }
            return
        }
        _uiState.update { it.copy(submitting = true, error = null) }
        viewModelScope.launch {
            // An invite only counts on the server it's for.
            val server = settingsRepository.settings.first().serverUrl
            val inviteCode = invites.serverInvite.value?.takeIf { it.server == server }?.code
            val result = sessionRepository.registerParent(s.familyName, s.displayName, s.username, s.password, inviteCode = inviteCode)
            if (result is ApiResult.Success) invites.clearServerInvite()
            _uiState.update {
                when (result) {
                    is ApiResult.Success -> it.copy(submitting = false)
                    is ApiResult.Failure -> it.copy(submitting = false, error = result.error.toAuthMessage())
                }
            }
        }
    }
}

// ---- Join a family with a code (child sign-up) ----------------------------------------------

data class JoinFamilyUiState(
    val joinCode: String = "",
    val displayName: String = "",
    val username: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val submitting: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class JoinFamilyViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    invites: InviteRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(JoinFamilyUiState())
    val uiState: StateFlow<JoinFamilyUiState> = _uiState.asStateFlow()

    init {
        // A code from a join link fills itself in (also when this screen is already open).
        viewModelScope.launch {
            invites.prefill.collect { code -> if (code != null) invites.takePrefill()?.let(::onJoinCodeChange) }
        }
    }

    fun update(transform: (JoinFamilyUiState) -> JoinFamilyUiState) = _uiState.update { transform(it).copy(error = null) }

    /** Join codes are 6 letters/digits; normalize as the user types. */
    fun onJoinCodeChange(value: String) = update { state ->
        // Someone pasted the whole invite link: take the code out of it.
        val typed = JoinInvite.fromText(value)?.code ?: value
        state.copy(joinCode = typed.uppercase().filter { it.isLetterOrDigit() }.take(JOIN_CODE_LENGTH))
    }

    fun submit() {
        val s = _uiState.value
        if (s.submitting) return
        val error = when {
            listOf(s.joinCode, s.displayName, s.username, s.password).any { it.isBlank() } -> "All fields are required."
            s.joinCode.length != JOIN_CODE_LENGTH -> "Join codes are $JOIN_CODE_LENGTH characters."
            s.username.trim().contains(' ') -> "Usernames can't contain spaces."
            s.password.length < MIN_PASSWORD_LENGTH -> "Password must be at least $MIN_PASSWORD_LENGTH characters."
            s.password != s.confirmPassword -> "Passwords do not match."
            else -> null
        }
        if (error != null) {
            _uiState.update { it.copy(error = error) }
            return
        }
        _uiState.update { it.copy(submitting = true, error = null) }
        viewModelScope.launch {
            val result = sessionRepository.joinFamily(s.joinCode, s.displayName, s.username, s.password)
            _uiState.update {
                when (result) {
                    is ApiResult.Success -> it.copy(submitting = false)
                    is ApiResult.Failure -> it.copy(submitting = false, error = result.error.toAuthMessage())
                }
            }
        }
    }

    companion object {
        const val JOIN_CODE_LENGTH = 6
    }
}

// ---- Forgot parent password (family recovery key) -------------------------------------------

data class ForgotPasswordUiState(
    val username: String = "",
    val recoveryKey: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val submitting: Boolean = false,
    val error: String? = null,
    /** The rotated family recovery key after a successful reset (shown once). */
    val newRecoveryKey: String? = null,
)

@HiltViewModel
class ForgotPasswordViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    settingsRepository: AppSettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ForgotPasswordUiState())
    val uiState: StateFlow<ForgotPasswordUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val last = settingsRepository.settings.first().lastUsername
            if (last != null) _uiState.update { if (it.username.isEmpty()) it.copy(username = last) else it }
        }
    }

    fun update(transform: (ForgotPasswordUiState) -> ForgotPasswordUiState) = _uiState.update { transform(it).copy(error = null) }

    fun submit() {
        val s = _uiState.value
        if (s.submitting) return
        val error = when {
            listOf(s.username, s.recoveryKey, s.newPassword, s.confirmPassword).any { it.isBlank() } -> "All fields are required."
            s.newPassword.length < MIN_PASSWORD_LENGTH -> "New password must be at least $MIN_PASSWORD_LENGTH characters."
            s.newPassword != s.confirmPassword -> "Passwords do not match."
            else -> null
        }
        if (error != null) {
            _uiState.update { it.copy(error = error) }
            return
        }
        _uiState.update { it.copy(submitting = true, error = null) }
        viewModelScope.launch {
            val result = sessionRepository.resetForgottenPassword(s.username, s.recoveryKey, s.newPassword)
            _uiState.update {
                when (result) {
                    is ApiResult.Success -> it.copy(
                        submitting = false,
                        newRecoveryKey = result.data.key,
                        recoveryKey = "",
                        newPassword = "",
                        confirmPassword = "",
                    )
                    is ApiResult.Failure -> it.copy(submitting = false, error = result.error.toAuthMessage())
                }
            }
        }
    }
}
