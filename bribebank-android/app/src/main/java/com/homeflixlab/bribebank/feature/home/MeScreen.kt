package com.homeflixlab.bribebank.feature.home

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
    val accent = MemberColors.accentFor(me, home.data.members, colors)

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
                UserAvatar(me.displayName, me.avatarUrl, accent, size = 72.dp, ring = colors.hero.container, modifier = Modifier.rotate(-4f))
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
        item { SectionHeader("settings") }
        item {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingRow(Icons.Rounded.AutoAwesome, "Win animations", subtitle = "Tap to preview", onClick = { previewWin = true }) {
                    Switch(
                        checked = home.ui.settings.celebrations,
                        onCheckedChange = home.actions.setCelebrations,
                        colors = SwitchDefaults.colors(checkedTrackColor = colors.action.container, checkedThumbColor = colors.action.content),
                    )
                }
                SettingRow(Icons.Rounded.Notifications, "Notifications", subtitle = "Deadlines and approvals, coming soon", onClick = {
                    home.actions.message("Push notifications arrive in a later update")
                })
                SettingRow(Icons.Rounded.Dns, "Server & app", subtitle = "Server address and app info", onClick = home.actions.openSettings)
                SettingRow(Icons.AutoMirrored.Rounded.Logout, "Sign out", onClick = { confirmLogout = true })
            }
        }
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

@Composable
private fun SettingRow(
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
