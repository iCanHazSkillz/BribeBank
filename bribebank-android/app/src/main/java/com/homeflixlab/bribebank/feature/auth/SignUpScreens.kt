package com.homeflixlab.bribebank.feature.auth

import androidx.activity.compose.LocalActivity
import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import kotlinx.coroutines.delay

// ---- Create family ----------------------------------------------------------------------------

@Composable
fun RegisterRoute(onBack: () -> Unit, viewModel: RegisterViewModel = hiltViewModel()) {
    val s by viewModel.uiState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    AuthLayout(title = "Create your family", onBack = onBack) {
        val invite by viewModel.invite.collectAsStateWithLifecycle()
        Text(
            if (invite != null) "Your invite is ready. You'll be the family's first parent, and you'll add everyone else next."
            else "You'll be the family's first parent. You'll add everyone else next.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AuthErrorBanner(s.error)
        AuthTextField(
            s.familyName, { v -> viewModel.update { it.copy(familyName = v) } }, "Family name", Icons.Filled.FamilyRestroom,
            placeholder = "e.g. The Smiths", enabled = !s.submitting, capitalization = KeyboardCapitalization.Words,
        )
        AuthTextField(
            s.displayName, { v -> viewModel.update { it.copy(displayName = v) } }, "Your name", Icons.Filled.Badge,
            placeholder = "e.g. Dad", enabled = !s.submitting, capitalization = KeyboardCapitalization.Words,
            autofill = ContentType.PersonFullName,
        )
        AuthTextField(
            s.username, { v -> viewModel.update { it.copy(username = v) } }, "Username", Icons.Filled.Person,
            enabled = !s.submitting, autofill = ContentType.NewUsername,
        )
        PasswordField(
            s.password, { v -> viewModel.update { it.copy(password = v) } }, "Password",
            placeholder = "At least $MIN_PASSWORD_LENGTH characters", enabled = !s.submitting,
            isNewPassword = true, imeAction = ImeAction.Next,
        )
        PasswordField(
            s.confirmPassword, { v -> viewModel.update { it.copy(confirmPassword = v) } }, "Confirm password",
            enabled = !s.submitting, isNewPassword = true, imeAction = ImeAction.Go,
            onImeAction = { focusManager.clearFocus(); viewModel.submit() },
        )
        SubmitButton("Create family", loading = s.submitting, onClick = { focusManager.clearFocus(); viewModel.submit() })
    }
}

// ---- Join with a code -------------------------------------------------------------------------

@Composable
fun JoinFamilyRoute(onBack: () -> Unit, viewModel: JoinFamilyViewModel = hiltViewModel()) {
    val s by viewModel.uiState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    AuthLayout(title = "Join your family", onBack = onBack) {
        Text(
            "Ask a parent for the family's join code. It works for 24 hours.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AuthErrorBanner(s.error)
        AuthTextField(
            s.joinCode, viewModel::onJoinCodeChange, "Join code", Icons.Filled.Pin,
            placeholder = "ABC123", enabled = !s.submitting, capitalization = KeyboardCapitalization.Characters,
            keyboardType = KeyboardType.Ascii,
        )
        AuthTextField(
            s.displayName, { v -> viewModel.update { it.copy(displayName = v) } }, "Your name", Icons.Filled.Badge,
            enabled = !s.submitting, capitalization = KeyboardCapitalization.Words,
        )
        AuthTextField(
            s.username, { v -> viewModel.update { it.copy(username = v) } }, "Username", Icons.Filled.Person,
            enabled = !s.submitting, autofill = ContentType.NewUsername,
        )
        PasswordField(
            s.password, { v -> viewModel.update { it.copy(password = v) } }, "Password",
            placeholder = "At least $MIN_PASSWORD_LENGTH characters", enabled = !s.submitting,
            isNewPassword = true, imeAction = ImeAction.Next,
        )
        PasswordField(
            s.confirmPassword, { v -> viewModel.update { it.copy(confirmPassword = v) } }, "Confirm password",
            enabled = !s.submitting, isNewPassword = true, imeAction = ImeAction.Go,
            onImeAction = { focusManager.clearFocus(); viewModel.submit() },
        )
        SubmitButton("Join family", loading = s.submitting, onClick = { focusManager.clearFocus(); viewModel.submit() })
    }
}

// ---- Forgot parent password -------------------------------------------------------------------

@Composable
fun ForgotPasswordRoute(onBack: () -> Unit, viewModel: ForgotPasswordViewModel = hiltViewModel()) {
    val s by viewModel.uiState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    AuthLayout(title = "Recover parent password", onBack = onBack) {
        val newKey = s.newRecoveryKey
        if (newKey != null) {
            RecoveryKeyResult(newKey, onDone = onBack)
            return@AuthLayout
        }
        Text(
            "Use your family recovery key to set a new password. Every device signed in to this account will be signed out.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AuthErrorBanner(s.error)
        AuthTextField(
            s.username, { v -> viewModel.update { it.copy(username = v) } }, "Parent username", Icons.Filled.Person,
            enabled = !s.submitting, autofill = ContentType.Username,
        )
        PasswordField(
            s.recoveryKey, { v -> viewModel.update { it.copy(recoveryKey = v) } }, "Family recovery key",
            placeholder = "XXXX-XXXX-XXXX-…", enabled = !s.submitting, leadingIcon = Icons.Filled.Key, imeAction = ImeAction.Next,
        )
        PasswordField(
            s.newPassword, { v -> viewModel.update { it.copy(newPassword = v) } }, "New password",
            placeholder = "At least $MIN_PASSWORD_LENGTH characters", enabled = !s.submitting,
            isNewPassword = true, imeAction = ImeAction.Next,
        )
        PasswordField(
            s.confirmPassword, { v -> viewModel.update { it.copy(confirmPassword = v) } }, "Confirm new password",
            enabled = !s.submitting, isNewPassword = true, imeAction = ImeAction.Go,
            onImeAction = { focusManager.clearFocus(); viewModel.submit() },
        )
        SubmitButton("Reset password", loading = s.submitting, onClick = { focusManager.clearFocus(); viewModel.submit() })
        Text(
            "No recovery key? Ask whoever runs your BribeBank server: they can reset it from the server.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Shows the rotated recovery key once, with copy; screenshots are blocked while it is visible. */
@Composable
private fun RecoveryKeyResult(key: String, onDone: () -> Unit) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    SecureWindow()
    LaunchedEffect(copied) {
        if (copied) {
            delay(2_000)
            copied = false
        }
    }
    Surface(
        color = BribeBankTheme.colors.success.copy(alpha = 0.15f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Password reset successful", style = MaterialTheme.typography.titleMedium, color = BribeBankTheme.colors.success)
            Text("Your family has a new recovery key. It is shown only once:", style = MaterialTheme.typography.bodyMedium)
            SelectionContainer {
                Text(key, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleMedium)
            }
            FilledTonalButton(onClick = { copySensitive(context, key); copied = true }) {
                Icon(if (copied) Icons.Filled.Check else Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                Text(if (copied) "Copied" else "Copy recovery key")
            }
            Text(
                "Store it somewhere safe, like a password manager. The old key no longer works.",
                style = MaterialTheme.typography.bodySmall,
                color = BribeBankTheme.colors.warning,
            )
        }
    }
    Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Back to sign in") }
}

/** Copies text marked as sensitive so the clipboard preview hides it. */
internal fun copySensitive(context: Context, text: String) {
    val clip = ClipData.newPlainText("BribeBank recovery key", text).apply {
        description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    }
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
}

/** Blocks screenshots and the recents thumbnail while in composition. */
@Composable
internal fun SecureWindow() {
    val activity = LocalActivity.current ?: return
    DisposableEffect(activity) {
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}
