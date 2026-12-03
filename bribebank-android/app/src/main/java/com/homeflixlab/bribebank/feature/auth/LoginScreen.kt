package com.homeflixlab.bribebank.feature.auth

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
import androidx.compose.material3.FilledTonalIconButton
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
    onForgotPassword: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.checkServer()
        onPauseOrDispose {}
    }
    LoginScreen(
        uiState = uiState,
        onUsernameChange = viewModel::onUsernameChange,
        onPasswordChange = viewModel::onPasswordChange,
        onSubmit = viewModel::submit,
        onCreateFamily = onCreateFamily,
        onJoinFamily = onJoinFamily,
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
) {
    val focusManager = LocalFocusManager.current
    AuthLayout(
        title = "Welcome back",
        topEnd = {
            FilledTonalIconButton(onClick = onOpenSettings) {
                Icon(Icons.Filled.Settings, contentDescription = "Settings")
            }
        },
    ) {
        ServerChip(uiState.serverLabel, uiState.serverStatus, onClick = onOpenSettings)
        if (uiState.needsLocalNetworkPermission) LocalNetworkPermissionCard(onGranted = onLocalNetworkGranted)
        uiState.signOutReason?.let { SignOutNotice(it) }
        AuthErrorBanner(uiState.error)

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
    }
}

/** Which server we're talking to, with a live status dot; tap to change it. */
@Composable
private fun ColumnScope.ServerChip(label: String?, status: ServerStatus, onClick: () -> Unit) {
    val dot = when (status) {
        ServerStatus.CHECKING -> MaterialTheme.colorScheme.outline
        ServerStatus.ONLINE -> BribeBankTheme.extendedColors.success
        ServerStatus.OFFLINE -> MaterialTheme.colorScheme.error
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.align(Alignment.CenterHorizontally),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(8.dp).background(dot, CircleShape))
            Text(
                text = when (status) {
                    ServerStatus.OFFLINE -> "${label ?: "Server"} · unreachable"
                    else -> label ?: "Checking server…"
                },
                style = MaterialTheme.typography.labelMedium,
            )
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
