package com.homeflixlab.bribebank.feature.auth

import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.text.font.FontWeight
import com.homeflixlab.bribebank.core.designsystem.component.BlockCard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import com.homeflixlab.bribebank.core.designsystem.component.TileIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homeflixlab.bribebank.core.data.auth.SignOutReason
import com.homeflixlab.bribebank.core.designsystem.component.LocalNetworkPermissionCard
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme

@Composable
fun LoginRoute(
    onCreateFamily: () -> Unit,
    onJoinFamily: () -> Unit,
    onHaveInvite: () -> Unit,
    onForgotPassword: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.checkServer()
        onPauseOrDispose {}
    }
    val biometric = rememberBiometricAsk()
    val quickSignIn = {
            viewModel.startQuickSignIn { cipher ->
                biometric.ask(
                    title = "Sign in to BribeBank",
                    subtitle = uiState.quickAccount?.let { "as ${it.displayName}" },
                    cipher = cipher,
                    onSuccess = { unlocked -> unlocked?.let(viewModel::finishQuickSignIn) },
                    onError = { message -> message?.let(viewModel::quickSignInError) },
                )
            }
        }
    // Set up for fingerprint sign-in: ask right away instead of waiting for a tap.
    LaunchedEffect(uiState.autoPrompt) {
        if (uiState.autoPrompt) {
            viewModel.autoPromptShown()
            quickSignIn()
        }
    }
    LoginScreen(
        uiState = uiState,
        onQuickSignIn = quickSignIn,
        onUsernameChange = viewModel::onUsernameChange,
        onPasswordChange = viewModel::onPasswordChange,
        onSubmit = viewModel::submit,
        onCreateFamily = onCreateFamily,
        onJoinFamily = onJoinFamily,
        onHaveInvite = onHaveInvite,
        onForgotPassword = onForgotPassword,
        onOpenSettings = onOpenSettings,
        onLocalNetworkGranted = viewModel::checkServer,
    )
}

@Composable
fun LoginScreen(
    uiState: LoginUiState,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onCreateFamily: () -> Unit,
    onJoinFamily: () -> Unit,
    onForgotPassword: () -> Unit,
    onOpenSettings: () -> Unit,
    onLocalNetworkGranted: () -> Unit = {},
    onQuickSignIn: () -> Unit = {},
    onHaveInvite: () -> Unit = {},
) {
    val focusManager = LocalFocusManager.current
    AuthLayout(
        title = "welcome back",
        topEnd = {
            TileIconButton(Icons.Filled.Settings, "Server & app settings", onClick = onOpenSettings)
        },
    ) {
        // The server only comes up when it's the problem.
        if (uiState.serverStatus == ServerStatus.OFFLINE) ServerChip(uiState.serverLabel, onClick = onOpenSettings)
        if (uiState.needsLocalNetworkPermission) LocalNetworkPermissionCard(onGranted = onLocalNetworkGranted)
        uiState.signOutReason?.let { SignOutNotice(it) }
        AuthErrorBanner(uiState.error)
        uiState.quickAccount?.let { account ->
            QuickSignInCard(account.displayName, busy = uiState.quickBusy, onClick = onQuickSignIn)
            Text(
                "or sign in with a password",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }

        AuthTextField(
            value = uiState.username,
            onValueChange = onUsernameChange,
            label = "Username",
            leadingIcon = Icons.Filled.Person,
            enabled = !uiState.submitting,
            autofill = ContentType.Username,
        )
        PasswordField(
            value = uiState.password,
            onValueChange = onPasswordChange,
            label = "Password",
            enabled = !uiState.submitting,
            imeAction = ImeAction.Go,
            onImeAction = {
                focusManager.clearFocus()
                onSubmit()
            },
        )
        SubmitButton("Sign in", loading = uiState.submitting, onClick = {
            focusManager.clearFocus()
            onSubmit()
        })
        TextButton(onClick = onForgotPassword, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Forgot parent password?")
        }

        HorizontalDivider()
        Text(
            "First time here?",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        OutlinedButton(onClick = onCreateFamily, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.FamilyRestroom, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
            Text("Create a new family")
        }
        OutlinedButton(onClick = onJoinFamily, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.GroupAdd, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
            Text("Join a family with a code")
        }
        TextButton(onClick = onHaveInvite, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("I have an invite link")
        }
    }
}

/** "Continue as Kiddo": one tap and a fingerprint. */
@Composable
private fun QuickSignInCard(name: String, busy: Boolean, onClick: () -> Unit) {
    val colors = BribeBankTheme.colors
    BlockCard(accent = colors.hero, onClick = if (busy) null else onClick, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("welcome back", style = MaterialTheme.typography.labelLarge)
                Text("Continue as ${name.substringBefore(' ')}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            if (busy) {
                CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp, color = LocalContentColor.current)
            } else {
                Icon(Icons.Filled.Fingerprint, contentDescription = "Sign in with fingerprint", modifier = Modifier.size(40.dp))
            }
        }
    }
}

/** Shown when the server can't be reached; tap to check or change the address. */
@Composable
private fun ColumnScope.ServerChip(label: String?, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.align(Alignment.CenterHorizontally),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.error, CircleShape))
            Text("Can't reach ${label ?: "the server"}. Tap to check", style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun SignOutNotice(reason: SignOutReason) {
    val message = when (reason) {
        SignOutReason.PASSWORD_CHANGED -> "Your password was changed, so you've been signed out. Please sign in again."
        SignOutReason.SESSION_EXPIRED -> "Your session expired. Please sign in again."
        SignOutReason.SERVER_CHANGED -> "You switched servers. Please sign in to the new server."
    }
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.Info, contentDescription = null)
            Text(message, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Preview
@Composable
private fun LoginScreenPreview() {
    BribeBankTheme {
        LoginScreen(
            uiState = LoginUiState(
                username = "pat",
                serverLabel = "bribebank.example.com",
                serverStatus = ServerStatus.ONLINE,
                signOutReason = SignOutReason.PASSWORD_CHANGED,
            ),
            onUsernameChange = {}, onPasswordChange = {}, onSubmit = {},
            onCreateFamily = {}, onJoinFamily = {}, onForgotPassword = {}, onOpenSettings = {},
        )
    }
}
