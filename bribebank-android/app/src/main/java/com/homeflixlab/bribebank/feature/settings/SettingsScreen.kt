package com.homeflixlab.bribebank.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homeflixlab.bribebank.BuildConfig
import com.homeflixlab.bribebank.core.data.settings.AppSettings
import com.homeflixlab.bribebank.core.designsystem.component.BrandBackground
import com.homeflixlab.bribebank.core.designsystem.component.BrandTopBar
import com.homeflixlab.bribebank.core.designsystem.component.SectionHeader
import com.homeflixlab.bribebank.core.designsystem.component.TileIconButton
import com.homeflixlab.bribebank.core.designsystem.component.UserAvatar
import com.homeflixlab.bribebank.core.designsystem.component.defaultAvatarAccent
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.model.CurrentUser

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onChangeServer: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val account by viewModel.account.collectAsStateWithLifecycle()
    SettingsScreen(
        settings = settings,
        account = account,
        onBack = onBack,
        onChangeServer = onChangeServer,
        onLogout = viewModel::logout,
    )
}

/** "Server & app": account summary, server address, version. The look is picked under Me. */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    account: CurrentUser?,
    onBack: () -> Unit,
    onChangeServer: () -> Unit,
    onLogout: () -> Unit,
) {
    val colors = BribeBankTheme.colors
    var confirmServerChange by rememberSaveable { mutableStateOf(false) }
    BrandBackground {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState()),
        ) {
            TileIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack, modifier = Modifier.padding(start = 12.dp, top = 8.dp))
            BrandTopBar(title = "server & app")

            if (account != null) {
                SectionHeader("account")
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Surface(color = colors.surface, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            UserAvatar(account.user.displayName, account.user.avatarUrl, defaultAvatarAccent(account.user.isParent))
                            Column {
                                Text(account.user.displayName, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                val role = if (account.user.isParent) "Parent" else "Kid"
                                Text(
                                    listOfNotNull("@${account.user.username}", role, account.family?.name).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.muted,
                                )
                            }
                        }
                    }
                    SettingsRow(Icons.AutoMirrored.Rounded.Logout, "Sign out", onClick = onLogout)
                }
            }

            SectionHeader("server")
            Column(Modifier.padding(horizontal = 16.dp)) {
                SettingsRow(
                    Icons.Rounded.Dns,
                    "Server address",
                    subtitle = settings.serverUrl ?: "Not set",
                    onClick = { if (account != null) confirmServerChange = true else onChangeServer() },
                    chevron = true,
                )
            }

            SectionHeader("about")
            Column(Modifier.padding(horizontal = 16.dp)) {
                SettingsRow(Icons.Rounded.Info, "Version", subtitle = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            }
        }
    }

    if (confirmServerChange) {
        AlertDialog(
            onDismissRequest = { confirmServerChange = false },
            title = { Text("Change server?") },
            text = { Text("Switching to a different server signs you out of this one.") },
            confirmButton = {
                TextButton(onClick = { confirmServerChange = false; onChangeServer() }) { Text("Continue") }
            },
            dismissButton = { TextButton(onClick = { confirmServerChange = false }) { Text("Cancel") } },
            containerColor = colors.surface,
        )
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    chevron: Boolean = false,
) {
    val colors = BribeBankTheme.colors
    val content: @Composable () -> Unit = {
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
            if (chevron) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = colors.muted)
        }
    }
    if (onClick != null) {
        Surface(onClick = onClick, color = colors.surface, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(), content = content)
    } else {
        Surface(color = colors.surface, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Preview
@Composable
private fun SettingsScreenPreview() {
    BribeBankTheme {
        SettingsScreen(
            settings = AppSettings(serverUrl = "https://bribebank.example.com"),
            account = null,
            onBack = {},
            onChangeServer = {},
            onLogout = {},
        )
    }
}
