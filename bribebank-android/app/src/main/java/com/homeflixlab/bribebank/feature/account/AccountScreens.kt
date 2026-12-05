package com.homeflixlab.bribebank.feature.account

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.BrandButtonStyle
import com.homeflixlab.bribebank.core.designsystem.component.BrandTopBar
import com.homeflixlab.bribebank.core.designsystem.component.PillTabs
import com.homeflixlab.bribebank.core.designsystem.component.TileIconButton
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.model.FamilyLimits
import com.homeflixlab.bribebank.core.model.Role
import com.homeflixlab.bribebank.core.model.User
import com.homeflixlab.bribebank.feature.auth.AuthErrorBanner
import com.homeflixlab.bribebank.feature.auth.AuthTextField
import com.homeflixlab.bribebank.feature.auth.MIN_PASSWORD_LENGTH
import com.homeflixlab.bribebank.feature.auth.PasswordField
import com.homeflixlab.bribebank.feature.auth.SecureWindow
import com.homeflixlab.bribebank.feature.auth.copySensitive
import com.homeflixlab.bribebank.feature.home.LocalHome
import com.homeflixlab.bribebank.feature.home.homeContentPadding

/**
 * One person's account: name and username, password, and for the owner their role, making them
 * the owner, or removing them. Opens for yourself (from Me), a kid (from their page) or, for the
 * owner, another parent (from the Kids tab). Sections you aren't allowed to use don't show.
 */
@Composable
fun MemberScreen(userId: String, viewModel: AccountViewModel = hiltViewModel(key = "member-$userId")) {
    val home = LocalHome.current
    val colors = BribeBankTheme.colors
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val me = home.data.me
    val family = home.ui.currentUser?.family
    val target = home.data.members.firstOrNull { it.id == userId } ?: me?.takeIf { it.id == userId }
    LaunchedEffect(viewModel) { viewModel.messages.collect(home.actions.message) }
    LaunchedEffect(ui.removed) { if (ui.removed) home.actions.back() }
    if (target == null || !FamilyPermissions.canManage(me, target, family)) {
        LaunchedEffect(Unit) { home.actions.back() }
        return
    }
    val self = target.id == me?.id
    val focus = LocalFocusManager.current

    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = homeContentPadding()) {
        item {
            Row(Modifier.padding(start = 12.dp, top = 12.dp)) {
                TileIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = home.actions.back)
            }
            BrandTopBar(
                title = if (self) "my account" else target.displayName.lowercase(),
                overline = listOfNotNull(
                    if (target.isParent) "parent" else "kid",
                    "owner".takeIf { family?.isOwner(target.id) == true },
                ).joinToString(" · "),
            )
        }

        // Name and username.
        item {
            var name by rememberSaveable(target.id, ui.saved[AccountJob.PROFILE]) { mutableStateOf(target.displayName) }
            var username by rememberSaveable(target.id, ui.saved[AccountJob.PROFILE]) { mutableStateOf(target.username) }
            Section("Name and username") {
                AuthErrorBanner(ui.errors[AccountJob.PROFILE])
                AuthTextField(name, { name = it; viewModel.clearError(AccountJob.PROFILE) }, "Name", Icons.Filled.Badge, capitalization = KeyboardCapitalization.Words)
                AuthTextField(
                    username, { username = it; viewModel.clearError(AccountJob.PROFILE) }, "Username", Icons.Filled.Person,
                    imeAction = ImeAction.Done, onImeAction = { focus.clearFocus() },
                )
                if (!self) {
                    Text("A new username is what they type to sign in.", style = MaterialTheme.typography.bodySmall, color = colors.muted)
                }
                BrandButton(
                    "Save",
                    onClick = { focus.clearFocus(); viewModel.saveProfile(target, name, username) },
                    enabled = name.trim() != target.displayName || username.trim().lowercase() != target.username,
                    loading = AccountJob.PROFILE in ui.busy,
                )
            }
        }

        // Password.
        item {
            var current by rememberSaveable(target.id, ui.saved[AccountJob.PASSWORD]) { mutableStateOf("") }
            var next by rememberSaveable(target.id, ui.saved[AccountJob.PASSWORD]) { mutableStateOf("") }
            var confirm by rememberSaveable(target.id, ui.saved[AccountJob.PASSWORD]) { mutableStateOf("") }
            val submit = { focus.clearFocus(); viewModel.setPassword(target, next, confirm, current.takeIf { self }) }
            Section(if (self) "Change my password" else "Set a new password") {
                Text(
                    if (self) "Your other phones will be signed out." else "They'll be signed out and sign in again with the new one.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
                AuthErrorBanner(ui.errors[AccountJob.PASSWORD])
                if (self) {
                    PasswordField(current, { current = it; viewModel.clearError(AccountJob.PASSWORD) }, "Current password", imeAction = ImeAction.Next)
                }
                PasswordField(
                    next, { next = it; viewModel.clearError(AccountJob.PASSWORD) }, "New password",
                    placeholder = "At least $MIN_PASSWORD_LENGTH characters", isNewPassword = true, imeAction = ImeAction.Next,
                )
                PasswordField(
                    confirm, { confirm = it; viewModel.clearError(AccountJob.PASSWORD) }, "Confirm new password",
                    isNewPassword = true, imeAction = ImeAction.Go, onImeAction = submit,
                )
                BrandButton("Set password", onClick = submit, loading = AccountJob.PASSWORD in ui.busy, enabled = next.isNotEmpty())
            }
        }

        // Role (owner only, not for themselves or the owner).
        if (FamilyPermissions.canChangeRole(me, target, family)) {
            item {
                var confirmRole by rememberSaveable { mutableStateOf<Role?>(null) }
                Section("Kid or parent") {
                    Text(
                        "Parents check tasks, give tickets and run the family. Kids earn and spend.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                    AuthErrorBanner(ui.errors[AccountJob.ROLE])
                    PillTabs(
                        listOf("Kid", "Parent"),
                        if (target.isParent) 1 else 0,
                        { i ->
                            val role = if (i == 1) Role.PARENT else Role.CHILD
                            if (role != target.role) confirmRole = role
                        },
                    )
                }
                confirmRole?.let { role ->
                    ConfirmDialog(
                        title = if (role == Role.PARENT) "Make ${target.displayName} a parent?" else "Make ${target.displayName} a kid?",
                        text = if (role == Role.PARENT) {
                            "They'll be able to check tasks, give tickets and add kids. A family can have up to ${FamilyLimits.MAX_PARENTS} parents."
                        } else {
                            "They'll lose parent access and get a kid's screens. A family can have up to ${FamilyLimits.MAX_KIDS} kids."
                        },
                        confirm = "Change",
                        onConfirm = { confirmRole = null; viewModel.changeRole(target, role) },
                        onDismiss = { confirmRole = null },
                    )
                }
            }
        }

        // Hand over the family (owner, to another parent).
        if (FamilyPermissions.canMakeOwner(me, target, family)) {
            item {
                var confirmOwner by rememberSaveable { mutableStateOf(false) }
                Section("Family owner") {
                    Text(
                        "The owner adds and removes parents, makes the recovery key and can delete the family. There's one owner at a time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                    AuthErrorBanner(ui.errors[AccountJob.OWNER])
                    BrandButton(
                        "Make ${target.displayName} the owner",
                        onClick = { confirmOwner = true },
                        style = BrandButtonStyle.Secondary,
                        loading = AccountJob.OWNER in ui.busy,
                    )
                }
                if (confirmOwner) {
                    ConfirmDialog(
                        title = "Hand the family to ${target.displayName}?",
                        text = "They become the owner and you stay a parent. Only they can hand it back.",
                        confirm = "Hand it over",
                        onConfirm = { confirmOwner = false; viewModel.makeOwner(target) },
                        onDismiss = { confirmOwner = false },
                    )
                }
            }
        }

        // Remove someone else, or (parents) delete your own account. Kids delete theirs from Me.
        if (!self || target.isParent) {
            item {
                var confirmRemove by rememberSaveable { mutableStateOf(false) }
                val parents = home.data.members.count { it.isParent }
                val lastParent = self && parents <= 1
                Section(if (self) "Delete my account" else "Remove from the family") {
                    Text(
                        when {
                            lastParent -> "You're the only parent, so this deletes the whole family: every account, task and reward."
                            self && family?.isOwner(target.id) == true -> "The family passes to the parent who joined first after you."
                            self -> "Your account and history are removed from the family."
                            else -> "Their account and history are deleted. This can't be undone."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                    AuthErrorBanner(ui.errors[AccountJob.REMOVE])
                    BrandButton(
                        if (self) "Delete my account" else "Remove ${target.displayName}",
                        onClick = { confirmRemove = true },
                        style = BrandButtonStyle.Outline,
                        loading = AccountJob.REMOVE in ui.busy,
                    )
                }
                if (confirmRemove) {
                    TypeToConfirmDialog(
                        title = if (self) "Delete your account?" else "Remove ${target.displayName}?",
                        text = "Type ${target.username} to confirm.",
                        expected = target.username,
                        confirm = if (lastParent) "Delete everything" else if (self) "Delete" else "Remove",
                        onConfirm = { confirmRemove = false; viewModel.remove(target) },
                        onDismiss = { confirmRemove = false },
                    )
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

/**
 * The parent's "Family" settings on Me: who owns it, and for the owner the recovery key and
 * deleting the family.
 */
@Composable
fun FamilySettings(row: @Composable (title: String, subtitle: String?, onClick: (() -> Unit)?) -> Unit) {
    val home = LocalHome.current
    val viewModel: AccountViewModel = hiltViewModel(key = "family-settings")
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val me = home.data.me ?: return
    val family = home.ui.currentUser?.family ?: return
    val owner = home.data.members.firstOrNull { family.isOwner(it.id) }
    val isOwner = FamilyPermissions.isOwner(me, family)
    var confirmKey by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(viewModel) { viewModel.messages.collect(home.actions.message) }
    LaunchedEffect(ui.errors) { ui.errors.values.firstOrNull()?.let { home.actions.message(it); viewModel.clearError(ui.errors.keys.first()) } }

    row(
        "Owner: ${owner?.displayName ?: "nobody yet"}",
        if (isOwner) "That's you. Hand it over from another parent's account." else "Only the owner can change family settings.",
        null,
    )
    if (isOwner) {
        row("New recovery key", "For resetting a parent password. The old key stops working.") { confirmKey = true }
        row("Delete the family", "Every account, task and reward, for good") { confirmDelete = true }
    }

    if (confirmKey) {
        ConfirmDialog(
            title = "Make a new recovery key?",
            text = "It's shown once. Keep it somewhere safe, like a password manager. The old key stops working.",
            confirm = "Make it",
            onConfirm = { confirmKey = false; viewModel.newRecoveryKey() },
            onDismiss = { confirmKey = false },
        )
    }
    ui.newRecoveryKey?.let { key -> RecoveryKeyDialog(key, onDone = viewModel::recoveryKeyShown) }
    if (confirmDelete) {
        TypeToConfirmDialog(
            title = "Delete ${family.name}?",
            text = "Every account, task, reward and photo is deleted for good. Type ${family.name} to confirm.",
            expected = family.name,
            confirm = "Delete everything",
            onConfirm = { confirmDelete = false; viewModel.deleteFamily() },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun RecoveryKeyDialog(key: String, onDone: () -> Unit) {
    val context = LocalContext.current
    var copied by rememberSaveable { mutableStateOf(false) }
    SecureWindow()
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Your new recovery key") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("It's shown only this once.")
                SelectionContainer { Text(key, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleMedium) }
                BrandButton(
                    if (copied) "Copied" else "Copy",
                    icon = Icons.Rounded.ContentCopy,
                    style = BrandButtonStyle.Secondary,
                    onClick = { copySensitive(context, key); copied = true },
                )
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text("I saved it") } },
    )
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = BribeBankTheme.colors
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .border(2.dp, colors.line, MaterialTheme.shapes.large)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = colors.ink)
        content()
    }
}

@Composable
private fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun TypeToConfirmDialog(title: String, text: String, expected: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val colors = BribeBankTheme.colors
    var typed by rememberSaveable { mutableStateOf("") }
    val matches = typed.trim().equals(expected.trim(), ignoreCase = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text)
                OutlinedTextField(typed, { typed = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = matches) {
                Text(confirm, color = if (matches) colors.danger else colors.muted)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
