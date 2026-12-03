package com.homeflixlab.bribebank.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.homeflixlab.bribebank.core.designsystem.component.UserAvatar
import com.homeflixlab.bribebank.core.model.CurrentUser
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homeflixlab.bribebank.BuildConfig
import com.homeflixlab.bribebank.core.data.settings.AppSettings
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.model.ThemeMode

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
        onThemeModeChange = viewModel::setThemeMode,
        onDynamicColorChange = viewModel::setDynamicColor,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    account: CurrentUser?,
    onBack: () -> Unit,
    onChangeServer: () -> Unit,
    onLogout: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
) {
    var confirmServerChange by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            if (account != null) {
                SectionHeader("Account")
                ListItem(
                    leadingContent = {
                        UserAvatar(account.user.displayName, account.user.avatarColor, account.user.avatarUrl)
                    },
                    headlineContent = { Text(account.user.displayName) },
                    supportingContent = {
                        val role = if (account.user.isParent) "Parent" else "Child"
                        Text(listOfNotNull("@${account.user.username}", role, account.family?.name).joinToString(" · "))
                    },
                )
                ListItem(
                    leadingContent = { Icon(Icons.AutoMirrored.Filled.Logout, null) },
                    headlineContent = { Text("Sign out") },
                    modifier = Modifier.clickable(onClick = onLogout),
                )
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
            }

            SectionHeader("Appearance")
            ListItem(
                leadingContent = { Icon(Icons.Filled.Palette, null) },
                headlineContent = { Text("Theme") },
                supportingContent = {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        val modes = ThemeMode.entries
                        modes.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = settings.themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                            ) { Text(mode.label()) }
                        }
                    }
                },
            )
            ListItem(
                headlineContent = { Text("Dynamic color") },
                supportingContent = { Text("Use colours from your wallpaper instead of BribeBank's") },
                trailingContent = {
                    Switch(checked = settings.dynamicColor, onCheckedChange = onDynamicColorChange)
                },
                modifier = Modifier.clickable { onDynamicColorChange(!settings.dynamicColor) },
            )
            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            SectionHeader("Server")
            ListItem(
                leadingContent = { Icon(Icons.Filled.Dns, null) },
                headlineContent = { Text("Server address") },
                supportingContent = { Text(settings.serverUrl ?: "Not set") },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                modifier = Modifier.clickable {
                    if (account != null) confirmServerChange = true else onChangeServer()
                },
            )
            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            SectionHeader("About")
            ListItem(
                leadingContent = { Icon(Icons.Filled.Info, null) },
                headlineContent = { Text("Version") },
                supportingContent = { Text("${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})") },
            )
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
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

private fun ThemeMode.label() = when (this) {
    ThemeMode.SYSTEM -> "System"
    ThemeMode.LIGHT -> "Light"
    ThemeMode.DARK -> "Dark"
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
            onThemeModeChange = {},
            onDynamicColorChange = {},
        )
    }
}
