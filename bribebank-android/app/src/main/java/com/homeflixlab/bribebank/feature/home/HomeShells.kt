package com.homeflixlab.bribebank.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ListItem
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.homeflixlab.bribebank.core.realtime.RealtimeStatus
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homeflixlab.bribebank.core.designsystem.component.LocalNetworkPermissionCard
import com.homeflixlab.bribebank.core.designsystem.component.UserAvatar
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.model.CurrentUser
import com.homeflixlab.bribebank.core.model.Family
import com.homeflixlab.bribebank.core.model.Role
import com.homeflixlab.bribebank.core.model.User

enum class HomeTabId { ASSIGN, MANAGE, CREATE, STORE, FAMILY, REWARDS, TASKS, CHILD_STORE, HISTORY }

/** A bottom-navigation destination; [milestone] marks when its full screen lands. */
private data class HomeTab(val id: HomeTabId, val label: String, val icon: ImageVector, val title: String, val milestone: String)

/** Mirrors the web AdminView tabs. */
private val parentTabs = listOf(
    HomeTab(HomeTabId.ASSIGN, "Assign", Icons.AutoMirrored.Filled.Send, "Assign rewards & tasks", "M6"),
    HomeTab(HomeTabId.MANAGE, "Manage", Icons.Filled.CheckCircle, "Activity & approvals", "M6"),
    HomeTab(HomeTabId.CREATE, "Create", Icons.Filled.AddCircle, "Create templates", "M7"),
    HomeTab(HomeTabId.STORE, "Store", Icons.Filled.ShoppingBag, "Store & wheel", "M7"),
    HomeTab(HomeTabId.FAMILY, "Family", Icons.Filled.FamilyRestroom, "Family & settings", "M8"),
)

/** Mirrors the web WalletView tabs. */
private val childTabs = listOf(
    HomeTab(HomeTabId.REWARDS, "Rewards", Icons.Filled.Wallet, "My rewards", "M4"),
    HomeTab(HomeTabId.TASKS, "Tasks", Icons.Filled.TaskAlt, "My tasks", "M4"),
    HomeTab(HomeTabId.CHILD_STORE, "Store", Icons.Filled.ShoppingBag, "Store & prizes", "M5"),
    HomeTab(HomeTabId.HISTORY, "History", Icons.Filled.History, "History", "M4"),
)

@Composable
fun HomeRoute(onOpenSettings: () -> Unit, viewModel: HomeViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val previews by viewModel.previews.collectAsStateWithLifecycle()
    val currentUser = uiState.currentUser ?: return
    HomeShell(
        currentUser = currentUser,
        offline = uiState.offline,
        needsLocalNetworkPermission = uiState.needsLocalNetworkPermission,
        realtime = uiState.realtime,
        refreshing = uiState.refreshing,
        previews = previews,
        onRetry = viewModel::refresh,
        onOpenSettings = onOpenSettings,
        onLogout = viewModel::logout,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeShell(
    currentUser: CurrentUser,
    offline: Boolean,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit,
    needsLocalNetworkPermission: Boolean = false,
    realtime: RealtimeStatus = RealtimeStatus.DISCONNECTED,
    refreshing: Boolean = false,
    previews: Map<HomeTabId, List<PreviewRow>> = emptyMap(),
) {
    val user = currentUser.user
    val tabs = if (user.isParent) parentTabs else childTabs
    var selected by rememberSaveable { mutableStateOf(0) }
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var confirmLogout by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        UserAvatar(user.displayName, user.avatarColor, user.avatarUrl, size = 36.dp)
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(user.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                LiveDot(realtime)
                            }
                            currentUser.family?.name?.let {
                                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                },
                actions = {
                    if (!user.isParent) TicketBadge(user.ticketBalance)
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Account menu")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Settings") },
                            leadingIcon = { Icon(Icons.Filled.Settings, null) },
                            onClick = { menuOpen = false; onOpenSettings() },
                        )
                        DropdownMenuItem(
                            text = { Text("Sign out") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, null) },
                            onClick = { menuOpen = false; confirmLogout = true },
                        )
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selected == index,
                        onClick = { selected = index },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when {
                needsLocalNetworkPermission ->
                    LocalNetworkPermissionCard(onGranted = onRetry, modifier = Modifier.padding(12.dp))
                offline -> OfflineBanner(onRetry)
            }
            val tab = tabs[selected.coerceIn(tabs.indices)]
            PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRetry, modifier = Modifier.fillMaxSize()) {
                TabPreview(tab, previews[tab.id].orEmpty())
            }
        }
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Sign out?") },
            text = { Text("You'll need your username and password to sign back in on this device.") },
            confirmButton = { TextButton(onClick = { confirmLogout = false; onLogout() }) { Text("Sign out") } },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun TicketBadge(balance: Int) {
    Surface(
        shape = RoundedCornerShape(50),
        color = BribeBankTheme.extendedColors.ticket.copy(alpha = 0.18f),
        contentColor = BribeBankTheme.extendedColors.ticket,
        modifier = Modifier.padding(end = 4.dp),
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.ConfirmationNumber, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(" $balance", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun OfflineBanner(onRetry: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Filled.CloudOff, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("Offline: showing saved info", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = onRetry) { Text("Retry") }
        }
    }
}

/** Green = live updates, amber = connecting, grey = not connected. */
@Composable
private fun LiveDot(status: RealtimeStatus) {
    val (color, label) = when (status) {
        RealtimeStatus.CONNECTED -> BribeBankTheme.extendedColors.success to "Live updates on"
        RealtimeStatus.CONNECTING -> BribeBankTheme.extendedColors.warning to "Connecting for live updates"
        RealtimeStatus.DISCONNECTED -> MaterialTheme.colorScheme.outline to "Live updates off"
    }
    Box(
        Modifier
            .size(8.dp)
            .background(color, CircleShape)
            .semantics { contentDescription = label },
    )
}

/**
 * Interim content: the tab's live data as a simple list, so realtime sync is visible before the
 * real screens land (M4–M8).
 */
@Composable
private fun TabPreview(tab: HomeTab, rows: List<PreviewRow>) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(tab.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(tab.title, style = MaterialTheme.typography.titleLarge)
                }
                Text(
                    "Preview of live data. Full screen coming in milestone ${tab.milestone}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (rows.isEmpty()) {
            item {
                Text(
                    "Nothing here yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                )
            }
        }
        items(rows) { row ->
            ListItem(
                leadingContent = { Text(row.leading, style = MaterialTheme.typography.titleLarge) },
                headlineContent = { Text(row.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = row.subtitle?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
            )
        }
    }
}

@Preview
@Composable
private fun ChildShellPreview() {
    BribeBankTheme {
        HomeShell(
            currentUser = CurrentUser(
                User("u", "f", "casey", "Casey", Role.CHILD, "bg-pink-400", null, 42),
                Family("f", "The Smiths", null, null),
            ),
            offline = true, onRetry = {}, onOpenSettings = {}, onLogout = {},
        )
    }
}
