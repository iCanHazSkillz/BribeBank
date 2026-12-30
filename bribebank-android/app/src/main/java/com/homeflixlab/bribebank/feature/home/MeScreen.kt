package com.homeflixlab.bribebank.feature.home

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.ManageAccounts
import com.homeflixlab.bribebank.feature.account.FamilySettings
import com.homeflixlab.bribebank.navigation.MemberKey
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.draw.clip
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homeflixlab.bribebank.core.designsystem.component.BlockCard
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.BrandButtonStyle
import com.homeflixlab.bribebank.core.designsystem.theme.Accent
import com.homeflixlab.bribebank.feature.teen.LocalTeen
import com.homeflixlab.bribebank.feature.teen.rememberPhotoCapture
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GroupAdd
import com.homeflixlab.bribebank.navigation.ServerInviteKey
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.homeflixlab.bribebank.core.designsystem.component.SectionHeader
import com.homeflixlab.bribebank.core.designsystem.component.TileIconButton
import com.homeflixlab.bribebank.core.designsystem.component.UserAvatar
import com.homeflixlab.bribebank.core.designsystem.component.WinMoment
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.designsystem.theme.MemberColors
import com.homeflixlab.bribebank.core.designsystem.theme.brandColorsFor
import com.homeflixlab.bribebank.core.model.AppTheme
import com.homeflixlab.bribebank.core.realtime.RealtimeStatus

/** Kid "Me" tab and the parent profile: who you are, pick your vibe, settings, sign out. */
@Composable
fun MeScreen() {
    val home = LocalHome.current
    val me = home.data.me ?: return
    val colors = BribeBankTheme.colors
    var confirmLogout by rememberSaveable { mutableStateOf(false) }
    var previewWin by rememberSaveable { mutableStateOf(false) }
    val notifications = rememberNotificationAccess()
    var avatarMenu by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val accent = MemberColors.accentFor(me, home.data.members, colors)
    // Kid-only actions; parents get theirs in M9.
    val teen = LocalTeen.current
    val teenUi = teen?.ui?.collectAsStateWithLifecycle()?.value
    val capture = rememberPhotoCapture { uri, _ -> teen?.changeAvatar(uri) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = homeContentPadding(top = 8)) {
        if (me.isParent) {
            item {
                TileIconButton(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = home.actions.back,
                    modifier = Modifier.padding(start = 12.dp, top = 8.dp),
                )
            }
        }
        item {
            Row(
                Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val avatarModifier = if (teen != null) {
                        Modifier
                            .clip(CircleShape)
                            .clickable(onClickLabel = "Change photo") { avatarMenu = true }
                    } else {
                        Modifier
                    }
                    UserAvatar(me.displayName, me.avatarUrl, accent, size = 72.dp, ring = colors.hero.container, modifier = avatarModifier.rotate(-4f))
                    if (teenUi?.avatarBusy == true) CircularProgressIndicator(Modifier.size(32.dp), color = colors.hero.container)
                }
                Column(Modifier.weight(1f)) {
                    Text(me.displayName.lowercase(), style = MaterialTheme.typography.headlineLarge, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val family = home.ui.currentUser?.family?.name
                    Text(
                        listOfNotNull("@${me.username}", family).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                        LiveDot(home.ui.realtime)
                        Text(
                            when (home.ui.realtime) {
                                RealtimeStatus.CONNECTED -> "  live updates on"
                                RealtimeStatus.CONNECTING -> "  connecting…"
                                RealtimeStatus.DISCONNECTED -> "  live updates off"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.muted,
                        )
                    }
                }
            }
        }
        home.data.home?.stats?.let { stats ->
            item {
                Row(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatBlock("earned, all time", stats.allTimeEarned.toString(), colors.hero, Modifier.weight(1f))
                    StatBlock(if (stats.tasksDone == 1) "task done" else "tasks done", stats.tasksDone.toString(), colors.win, Modifier.weight(1f))
                }
            }
        }
        item { SectionHeader("pick your vibe") }
        item {
            val selected = home.ui.theme
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AppTheme.entries.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { theme ->
                            ThemeOption(theme, selected = theme == selected, onSelect = { home.actions.setTheme(theme) }, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        item { SectionHeader("account") }
        item {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingRow(
                    Icons.Rounded.ManageAccounts,
                    "Edit my account",
                    subtitle = "Name, username and password",
                    onClick = { home.actions.navigate(MemberKey(me.id)) },
                )
            }
        }
        if (me.isParent) {
            item { SectionHeader("family") }
            item {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    FamilySettings { title, subtitle, onClick ->
                        SettingRow(Icons.Rounded.FamilyRestroom, title, onClick = onClick ?: {}, subtitle = subtitle)
                    }
                }
            }
        }
        val runsServer = home.ui.currentUser?.serverOwner
        if (runsServer == true) {
            item { SectionHeader("your server") }
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    SettingRow(
                        Icons.Rounded.GroupAdd,
                        "Invite a family",
                        subtitle = "Let another family use your server",
                        onClick = { home.actions.navigate(ServerInviteKey) },
                    )
                }
            }
        }
        item { SectionHeader("settings") }
        item {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingRow(Icons.Rounded.AutoAwesome, "Win animations", subtitle = "Tap to preview", onClick = { previewWin = true }) {
                    Switch(
                        checked = home.ui.settings.celebrations,
                        onCheckedChange = home.actions.setCelebrations,
                        // The row previews; the switch is its own control, so it needs its own name.
                        modifier = Modifier.semantics { contentDescription = "Win animations" },
                        colors = SwitchDefaults.colors(checkedTrackColor = colors.action.container, checkedThumbColor = colors.action.content),
                    )
                }
                SettingRow(
                    Icons.Rounded.Notifications,
                    "Notifications",
                    subtitle = when {
                        !notifications.pushAvailable -> "Not set up in this version of the app"
                        notifications.granted -> "On · choose which kinds"
                        else -> "Off · tap to turn on"
                    },
                    onClick = {
                        when {
                            !notifications.pushAvailable -> home.actions.message("This copy of the app was built without push")
                            notifications.granted -> notifications.openSettings()
                            else -> notifications.request()
                        }
                    },
                )
                com.homeflixlab.bribebank.feature.account.SignInOptionsRows(onMessage = home.actions.message)
                // Whoever runs the server sees its version next to the latest one, with a green dot
                // when they match and a red one when it's behind. A server too old to say who runs
                // it is exactly the one to warn about, so there the family's owner sees it.
                val owner = runsServer ?: com.homeflixlab.bribebank.feature.account.FamilyPermissions.isOwner(me, home.ui.currentUser?.family)
                val versions = if (owner) ServerVersionCopy.versions(home.ui.serverVersion) else null
                SettingRow(
                    Icons.Rounded.Dns,
                    "Server & app",
                    subtitle = versions ?: "Server address and app info",
                    onClick = home.actions.openSettings,
                    trailing = if (versions != null) {
                        { VersionDot(behind = home.ui.serverOutdated) }
                    } else null,
                )
                SettingRow(Icons.Rounded.Explore, "Show me around", subtitle = "The quick tour of the app", onClick = home.actions.startTour)
                SettingRow(Icons.AutoMirrored.Rounded.Logout, "Sign out", onClick = { confirmLogout = true })
                if (teen != null) {
                    SettingRow(
                        Icons.Rounded.DeleteForever,
                        "Delete my account",
                        subtitle = "Removes you and your history from the family",
                        onClick = { confirmDelete = true },
                    )
                }
            }
        }
    }

    if (avatarMenu && teen != null) {
        AvatarSheet(
            hasPhoto = me.avatarUrl != null,
            onTakePhoto = { avatarMenu = false; capture.takePhoto() },
            onChoose = { avatarMenu = false; capture.chooseFromGallery() },
            onRemove = { avatarMenu = false; teen.removeAvatar() },
            onDismiss = { avatarMenu = false },
        )
    }
    if (confirmDelete && teen != null) {
        DeleteAccountDialog(
            username = me.username,
            deleting = teenUi?.deleting == true,
            onDelete = teen::deleteAccount,
            onDismiss = { confirmDelete = false },
        )
    }
    if (previewWin) {
        WinMoment(
            overline = "approved",
            amount = "+10",
            headline = "this is what a win looks like",
            body = "You'll see it when a parent approves something.",
            onDismiss = { previewWin = false },
        )
    }
    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Sign out?") },
            text = { Text("You'll need your username and password to sign back in on this phone.") },
            confirmButton = { TextButton(onClick = { confirmLogout = false; home.actions.logout() }) { Text("Sign out") } },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Cancel") } },
            containerColor = colors.surface,
        )
    }
}

/** A mini preview of [theme] drawn with its own tokens. */
@Composable
private fun ThemeOption(theme: AppTheme, selected: Boolean, onSelect: () -> Unit, modifier: Modifier = Modifier) {
    val current = BribeBankTheme.colors
    val preview = brandColorsFor(theme)
    Column(
        modifier
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = preview.surface.takeIf { preview.isDark } ?: preview.background,
            border = if (selected) BorderStroke(3.dp, current.hero.container) else BorderStroke(1.dp, current.line),
            modifier = Modifier.fillMaxWidth().height(112.dp),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .background(preview.hero.container, RoundedCornerShape(14.dp))
                        .padding(start = 10.dp, bottom = 2.dp),
                    contentAlignment = Alignment.BottomStart,
                ) {
                    Text("35", style = MaterialTheme.typography.headlineMedium, color = preview.hero.content)
                }
                Box(Modifier.fillMaxWidth(0.8f).height(10.dp).background(preview.line, CircleShape))
                Box(Modifier.fillMaxWidth(0.5f).height(10.dp).background(preview.streak.container, CircleShape))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(theme.label, style = MaterialTheme.typography.titleSmall, color = current.ink)
            if (selected) {
                Spacer(Modifier.size(6.dp))
                Icon(Icons.Rounded.Check, contentDescription = null, tint = current.ink, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** Green when the server is on the version this app expects, red when it's behind. */
@Composable
private fun VersionDot(behind: Boolean) {
    val colors = BribeBankTheme.colors
    Box(
        Modifier
            .size(12.dp)
            .background(if (behind) colors.danger else colors.success, CircleShape)
            .semantics { contentDescription = if (behind) "Server is behind" else "Server is up to date" },
    )
}

@Composable
internal fun SettingRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = BribeBankTheme.colors
    Surface(onClick = onClick, color = colors.surface, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .heightIn(min = 60.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(icon, contentDescription = null, tint = colors.muted)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.muted)
            }
            trailing?.invoke()
        }
    }
}

@Composable
private fun StatBlock(label: String, value: String, accent: Accent, modifier: Modifier = Modifier) {
    BlockCard(modifier = modifier, accent = accent, shape = MaterialTheme.shapes.large, contentPadding = PaddingValues(14.dp)) {
        Text(value, style = MaterialTheme.typography.headlineLarge)
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AvatarSheet(
    hasPhoto: Boolean,
    onTakePhoto: () -> Unit,
    onChoose: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = BribeBankTheme.colors
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surface, contentColor = colors.ink) {
        Column(
            Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("your photo", style = MaterialTheme.typography.headlineSmall)
            BrandButton("Take a photo", onTakePhoto, Modifier.fillMaxWidth(), icon = Icons.Rounded.PhotoCamera)
            BrandButton("Choose from gallery", onChoose, Modifier.fillMaxWidth(), style = BrandButtonStyle.Outline, icon = Icons.Rounded.PhotoLibrary)
            if (hasPhoto) BrandButton("Remove photo", onRemove, Modifier.fillMaxWidth(), style = BrandButtonStyle.Outline)
        }
    }
}

/** Deleting can't be undone, so the kid types their username to confirm. */
@Composable
private fun DeleteAccountDialog(username: String, deleting: Boolean, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val colors = BribeBankTheme.colors
    var typed by rememberSaveable { mutableStateOf("") }
    val matches = typed.trim().equals(username, ignoreCase = true)
    AlertDialog(
        onDismissRequest = { if (!deleting) onDismiss() },
        title = { Text("Delete your account?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Your tickets, rewards and history go too. This can't be undone. Type $username to confirm.")
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    singleLine = true,
                    label = { Text("Username") },
                    enabled = !deleting,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDelete, enabled = matches && !deleting) {
                Text(if (deleting) "Deleting…" else "Delete forever", color = if (matches) colors.danger else colors.muted)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !deleting) { Text("Keep my account") } },
        containerColor = colors.surface,
    )
}
