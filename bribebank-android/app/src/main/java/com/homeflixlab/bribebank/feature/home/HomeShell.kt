package com.homeflixlab.bribebank.feature.home

import android.content.Intent
import androidx.compose.foundation.background
import com.homeflixlab.bribebank.core.designsystem.component.WindowLayout
import com.homeflixlab.bribebank.core.designsystem.component.NavRail
import com.homeflixlab.bribebank.core.designsystem.component.LocalWindowLayout
import com.homeflixlab.bribebank.core.designsystem.component.ContentWidth
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.homeflixlab.bribebank.feature.teen.TeenHost
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.homeflixlab.bribebank.core.designsystem.component.BottomNavBar
import com.homeflixlab.bribebank.core.designsystem.component.LocalNetworkPermissionCard
import com.homeflixlab.bribebank.core.designsystem.component.NavItem
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.model.AppTheme
import com.homeflixlab.bribebank.core.realtime.RealtimeStatus
import com.homeflixlab.bribebank.feature.parent.KidScreen
import com.homeflixlab.bribebank.feature.parent.KidsScreen
import com.homeflixlab.bribebank.feature.parent.LibraryScreen
import com.homeflixlab.bribebank.feature.parent.ParentHost
import com.homeflixlab.bribebank.feature.parent.ParentInboxScreen
import com.homeflixlab.bribebank.feature.parent.ReviewScreen
import com.homeflixlab.bribebank.feature.teen.ActivityScreen
import com.homeflixlab.bribebank.feature.teen.ShopScreen
import com.homeflixlab.bribebank.feature.teen.TodayScreen
import com.homeflixlab.bribebank.navigation.ClosesOnTabSwitch
import com.homeflixlab.bribebank.navigation.ParentInboxKey
import com.homeflixlab.bribebank.navigation.ParentKidKey
import com.homeflixlab.bribebank.navigation.ParentReviewKey
import com.homeflixlab.bribebank.navigation.ParentKidsKey
import com.homeflixlab.bribebank.navigation.ParentLibraryKey
import com.homeflixlab.bribebank.navigation.ParentProfileKey
import com.homeflixlab.bribebank.navigation.ParentAddMemberKey
import com.homeflixlab.bribebank.navigation.MemberKey
import com.homeflixlab.bribebank.navigation.TaskEditorKey
import com.homeflixlab.bribebank.navigation.RewardEditorKey
import com.homeflixlab.bribebank.navigation.StoreItemEditorKey
import com.homeflixlab.bribebank.navigation.WheelEditorKey
import com.homeflixlab.bribebank.feature.library.TaskEditorScreen
import com.homeflixlab.bribebank.feature.library.RewardEditorScreen
import com.homeflixlab.bribebank.feature.library.StoreItemEditorScreen
import com.homeflixlab.bribebank.feature.library.WheelEditorScreen
import com.homeflixlab.bribebank.feature.account.MemberScreen
import com.homeflixlab.bribebank.feature.account.ServerInviteScreen
import com.homeflixlab.bribebank.feature.onboarding.AppTour
import com.homeflixlab.bribebank.feature.onboarding.FamilySetup
import com.homeflixlab.bribebank.feature.onboarding.TourCard
import com.homeflixlab.bribebank.navigation.ServerInviteKey
import com.homeflixlab.bribebank.feature.parent.AddMemberScreen
import com.homeflixlab.bribebank.navigation.TabKey
import com.homeflixlab.bribebank.core.push.PushDestination
import com.homeflixlab.bribebank.feature.parent.LocalParent
import com.homeflixlab.bribebank.navigation.TeenActivityKey
import com.homeflixlab.bribebank.navigation.TeenMeKey
import com.homeflixlab.bribebank.navigation.TeenShopKey
import com.homeflixlab.bribebank.navigation.TeenTodayKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch

/** What every home screen can do; screens get it (with the state) from [LocalHome]. */
class HomeActions(
    val refresh: () -> Unit,
    /** Shows a message, e.g. for actions that land in a later milestone. */
    val message: (String) -> Unit,
    val openSettings: () -> Unit,
    val logout: () -> Unit,
    val setTheme: (AppTheme) -> Unit,
    val setCelebrations: (Boolean) -> Unit,
    /** A [TabKey] switches tab; anything else opens on top of the current tab. */
    val navigate: (NavKey) -> Unit,
    val back: () -> Unit,
    val share: (String) -> Unit,
    /**
     * A message with an Undo button, up for a few seconds: [onUndo] runs if it's tapped,
     * otherwise [onDone] runs once it goes away (timed out, replaced, or the screen closed).
     */
    val undoable: (text: String, onUndo: () -> Unit, onDone: () -> Unit) -> Unit = { text, _, onDone -> message(text); onDone() },
    /** The quick look around the tabs (see AppTour). */
    val startTour: () -> Unit = {},
)

class HomeState(val ui: HomeUiState, val data: HomeData, val actions: HomeActions)

/** Read by the tab screens; provided by [HomeShell] so cached nav entries always see fresh data. */
val LocalHome = compositionLocalOf<HomeState> { error("No HomeState provided") }

/**
 * Padding for a tab's list: breathing room at the end, and on wide windows equal sides that
 * centre the content at no more than [maxWidth] (pass [ContentWidth.Wide] for card grids). With
 * the navigation rail there's no docked bar below the content, so the end also clears the
 * system navigation bar.
 */
@Composable
fun homeContentPadding(top: Int = 0, maxWidth: Dp = ContentWidth.Readable): PaddingValues {
    val layout = LocalWindowLayout.current
    val side = layout.gutter(maxWidth)
    val navBar = if (layout.railed) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp
    return PaddingValues(start = side, end = side, top = top.dp, bottom = 16.dp + navBar)
}

private data class TabSpec(val key: TabKey, val item: NavItem)

@Composable
fun HomeRoute(onOpenSettings: () -> Unit, viewModel: HomeViewModel = hiltViewModel()) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val data by viewModel.data.collectAsStateWithLifecycle()
    if (ui.currentUser == null) return
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val isParent = ui.currentUser?.user?.isParent == true
    val tabs = if (isParent) {
        listOf(
            TabSpec(ParentInboxKey, NavItem("Inbox", Icons.Rounded.Inbox, badgeCount = data.inboxCount, badgeWord = "waiting")),
            TabSpec(ParentKidsKey, NavItem("Kids", Icons.Rounded.Groups)),
            TabSpec(ParentLibraryKey, NavItem("Library", Icons.Rounded.SpaceDashboard)),
        )
    } else {
        listOf(
            TabSpec(TeenTodayKey, NavItem("Today", Icons.Rounded.Home)),
            TabSpec(TeenShopKey, NavItem("Shop", Icons.Rounded.ShoppingBag)),
            TabSpec(TeenActivityKey, NavItem("Activity", Icons.Rounded.BarChart, badgeCount = data.unreadCount)),
            TabSpec(TeenMeKey, NavItem("Me", Icons.Rounded.Person)),
        )
    }
    val destination by viewModel.destination.collectAsStateWithLifecycle()
    val start = rememberStartTab(isParent, data, destination) ?: run {
        // A parent's first tab depends on the inbox: wait (briefly) for the saved data first.
        Box(Modifier.fillMaxSize().background(BribeBankTheme.colors.background))
        return
    }
    val navigation = rememberTabNavigation(tabs.map { it.key }, start)
    // Which stop of the tour is showing; -1 = no tour.
    var tourStop by rememberSaveable { mutableIntStateOf(-1) }
    val actions = remember(navigation) {
        HomeActions(
            refresh = viewModel::refresh,
            message = { text -> scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(text) } },
            undoable = { text, onUndo, onDone ->
                scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    var undone = false
                    try {
                        undone = snackbar.showSnackbar(text, actionLabel = "Undo", duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed
                    } finally {
                        // Also when this is cancelled (the shell left the screen): onDone must still run.
                        if (undone) onUndo() else onDone()
                    }
                }
            },
            openSettings = onOpenSettings,
            logout = viewModel::logout,
            setTheme = viewModel::setTheme,
            setCelebrations = viewModel::setCelebrations,
            navigate = navigation::navigate,
            back = navigation::goBack,
            share = { text ->
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                context.startActivity(Intent.createChooser(send, null))
            },
            startTour = { tourStop = 0 },
        )
    }
    CompositionLocalProvider(LocalHome provides HomeState(ui, data, actions)) {
        val shell = @Composable shell@{
            val parent = LocalParent.current
            LaunchedEffect(destination, navigation) {
                val target = destination ?: return@LaunchedEffect
                viewModel.takeDestination()
                openDestination(target, navigation, isParent, openGive = { parent?.openGive() })
            }
            val me = ui.currentUser?.user
            val isOwner = ui.currentUser?.family?.isOwner(me?.id) == true
            val newAccount = me != null && ui.settings.welcomeUserId == me.id
            if (newAccount) {
                // Just made this account. Whoever created the family adds the others first;
                // everyone gets the tour.
                val begin = { tourStop = 0; viewModel.finishWelcome() }
                if (isOwner) {
                    FamilySetup(snackbar, onDone = begin)
                    return@shell
                }
                val keyboard = LocalSoftwareKeyboardController.current
                LaunchedEffect(Unit) {
                    keyboard?.hide() // still up from the sign-up form
                    begin()
                }
            }
            // Once, after a password sign-in: offer fingerprint sign-in (the tour goes first).
            if (tourStop < 0 && !newAccount) com.homeflixlab.bribebank.feature.account.QuickLoginOffer(onMessage = actions.message)
            val stops = AppTour.stops(isParent, isOwner)
            LaunchedEffect(tourStop, navigation) {
                stops.getOrNull(tourStop)?.let { navigation.open(it.tab, it.then) }
            }
            HomeShell(
                tour = if (tourStop in stops.indices) {
                    { wide, maxHeight ->
                        TourCard(
                            stops, tourStop.coerceIn(stops.indices), wide, maxHeight,
                            onStep = { tourStop = it },
                            onEnd = { tourStop = -1; navigation.open(navigation.homeTab) },
                        )
                    }
                } else null,
                tabs = tabs,
                navigation = navigation,
                ui = ui,
                snackbar = snackbar,
                onRetry = viewModel::refresh,
            )
        }
        if (isParent) ParentHost(onMessage = actions.message, onUndoable = actions.undoable, content = shell) else TeenHost(onMessage = actions.message, content = shell)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeShell(
    tabs: List<TabSpec>,
    navigation: TabNavigation,
    ui: HomeUiState,
    snackbar: SnackbarHostState,
    onRetry: () -> Unit,
    /** The tour's card, when it's on: given whether to lay out sideways and how tall it may be. */
    tour: (@Composable (wide: Boolean, maxHeight: Dp) -> Unit)? = null,
) {
    val colors = BribeBankTheme.colors
    val provider = entryProvider<NavKey> {
        entry<TeenTodayKey> { TodayScreen() }
        entry<TeenShopKey> { ShopScreen() }
        entry<TeenActivityKey> { ActivityScreen() }
        entry<TeenMeKey> { MeScreen() }
        entry<ParentInboxKey> { ParentInboxScreen() }
        entry<ParentKidsKey> { KidsScreen() }
        entry<ParentLibraryKey> { LibraryScreen() }
        entry<ParentProfileKey> { MeScreen() }
        entry<ParentKidKey> { key -> KidScreen(key.userId) }
        entry<ParentReviewKey> { key -> ReviewScreen(key.assignmentId) }
        entry<ParentAddMemberKey> { AddMemberScreen() }
        entry<ServerInviteKey> { ServerInviteScreen() }
        entry<MemberKey> { key -> MemberScreen(key.userId) }
        entry<TaskEditorKey> { key -> TaskEditorScreen(key.templateId, key.giveAfter) }
        entry<RewardEditorKey> { key -> RewardEditorScreen(key.templateId, key.giveAfter) }
        entry<StoreItemEditorKey> { key -> StoreItemEditorScreen(key.itemId) }
        entry<WheelEditorKey> { WheelEditorScreen() }
    }
    val tabItems = tabs.map { it.item }
    val selectedTab = tabs.indexOfFirst { it.key == navigation.currentTab }
    val selectTab = { index: Int -> navigation.navigate(tabs[index].key) }
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.background)) {
        val railed = WindowLayout.usesRail(maxWidth, maxHeight)
        val windowHeight = maxHeight
        Row(Modifier.fillMaxSize()) {
            if (railed) NavRail(tabItems, selectedTab, selectTab)
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(if (railed) WindowInsetsSides.End else WindowInsetsSides.Horizontal)),
            ) {
                when {
                    ui.needsLocalNetworkPermission -> LocalNetworkPermissionCard(onGranted = onRetry, modifier = Modifier.padding(12.dp))
                    ui.offline -> OfflineBanner(onRetry)
                }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val layout = WindowLayout(width = maxWidth, height = maxHeight, railed = railed)
                    CompositionLocalProvider(LocalWindowLayout provides layout) {
                        NavDisplay(
                            entries = navigation.decoratedEntries(provider),
                            onBack = navigation::goBack,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    SnackbarHost(
                        snackbar,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .widthIn(max = 600.dp)
                            .padding(bottom = 8.dp)
                            .then(if (railed) Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)) else Modifier),
                    ) { data ->
                        Snackbar(
                            action = data.visuals.actionLabel?.let { label ->
                                {
                                    // Same colour as the message, bold: an accent colour on the inverted snackbar was hard to read.
                                    TextButton(onClick = data::performAction) {
                                        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = colors.background)
                                    }
                                }
                            },
                            shape = MaterialTheme.shapes.medium,
                            containerColor = colors.ink,
                            contentColor = colors.background,
                        ) { Text(data.visuals.message) }
                    }
                }
                tour?.let { card ->
                    Box(
                        Modifier
                            .align(Alignment.CenterHorizontally)
                            .then(if (railed) Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)) else Modifier),
                    ) { card(windowHeight < 480.dp, windowHeight * 0.45f) }
                }
                // Docked, not floating: nothing scrolls behind it. While typing it steps aside so the
                // keyboard pushes forms up from the real bottom of the screen.
                if (!railed && !WindowInsets.isImeVisible) {
                    BottomNavBar(items = tabItems, selectedIndex = selectedTab, onSelect = selectTab)
                }
            }
        }
    }
}

/** Opens what a notification tap or app shortcut points at, for this person's tabs. */
private fun openDestination(target: PushDestination, navigation: TabNavigation, isParent: Boolean, openGive: () -> Unit) {
    if (isParent) {
        when (target) {
            is PushDestination.Review -> navigation.open(ParentInboxKey, ParentReviewKey(target.assignmentId))
            PushDestination.Shop -> navigation.open(ParentLibraryKey)
            PushDestination.Give -> {
                navigation.open(ParentKidsKey)
                openGive()
            }
            PushDestination.Home -> navigation.open(navigation.homeTab)
            else -> navigation.open(ParentInboxKey)
        }
    } else {
        when (target) {
            PushDestination.Shop -> navigation.open(TeenShopKey)
            PushDestination.Activity -> navigation.open(TeenActivityKey)
            else -> navigation.open(TeenTodayKey)
        }
    }
}

/**
 * One back stack per tab (Nav3 "multiple back stacks" recipe): the tab the app opened on is home,
 * so Back from another tab's root returns there, and Back on home's root leaves the app.
 * Re-selecting the current tab pops it to its root.
 */
class TabNavigation(
    private val tabs: List<TabKey>,
    private val selected: MutableIntState,
    val stacks: Map<TabKey, NavBackStack<NavKey>>,
    private val home: Int = 0,
) {
    val currentTab: TabKey get() = tabs[selected.intValue.coerceIn(tabs.indices)]
    val homeTab: TabKey get() = tabs[home.coerceIn(tabs.indices)]

    fun navigate(key: NavKey) {
        if (key is TabKey && key in stacks) {
            if (key == currentTab) {
                val stack = stacks.getValue(key)
                while (stack.size > 1) stack.removeLastOrNull()
            } else {
                // Profile and the like belong to the moment, not the tab: leaving closes them.
                stacks.values.forEach { stack -> stack.removeAll { it is ClosesOnTabSwitch } }
                selected.intValue = tabs.indexOf(key)
            }
        } else {
            stacks.getValue(currentTab).add(key)
        }
    }

    /** Shows [tab] from its root (closing what was open), then [then] on top of it if given. */
    fun open(tab: TabKey, then: NavKey? = null) {
        if (tab !in stacks) return
        stacks.values.forEach { stack -> stack.removeAll { it is ClosesOnTabSwitch } }
        selected.intValue = tabs.indexOf(tab)
        val stack = stacks.getValue(tab)
        while (stack.size > 1) stack.removeLastOrNull()
        then?.let { stack.add(it) }
    }

    fun goBack() {
        val stack = stacks.getValue(currentTab)
        when {
            stack.size > 1 -> stack.removeLastOrNull()
            currentTab != homeTab -> selected.intValue = tabs.indexOf(homeTab)
        }
    }

    @Composable
    fun decoratedEntries(provider: (NavKey) -> NavEntry<NavKey>): List<NavEntry<NavKey>> {
        val decorated = stacks.mapValues { (_, stack) ->
            rememberDecoratedNavEntries(
                backStack = stack,
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
                entryProvider = provider,
            )
        }
        val home = homeTab
        val inUse = if (currentTab == home) listOf(home) else listOf(home, currentTab)
        return inUse.flatMap { decorated[it].orEmpty() }
    }
}

@Composable
private fun rememberTabNavigation(tabs: List<TabKey>, start: TabKey): TabNavigation {
    val home = tabs.indexOf(start).coerceAtLeast(0)
    val selected = rememberSaveable { mutableIntStateOf(home) }
    val stacks = tabs.associateWith { rememberNavBackStack(it) }
    return remember(tabs, stacks, home) { TabNavigation(tabs, selected, stacks, home) }
}

/**
 * The tab to open on, chosen once per launch (kept across rotation and process death). Kids open
 * on Today. A parent opens on the Inbox when something is waiting, else on Kids. The saved
 * snapshot can be stale (a task finished while the app was closed), so this waits up to
 * [LANDING_WAIT_MS] for the server's inbox, then decides from whatever is known. Null while waiting.
 */
@Composable
private fun rememberStartTab(isParent: Boolean, data: HomeData, opening: PushDestination?): TabKey? {
    if (!isParent) return TeenTodayKey
    var onKids by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val latestData by rememberUpdatedState(data)
    val latestOpening by rememberUpdatedState(opening)
    LaunchedEffect(Unit) {
        if (onKids != null) return@LaunchedEffect
        withTimeoutOrNull(LANDING_WAIT_MS) { snapshotFlow { latestData.inboxFresh }.first { it } }
        onKids = parentStartTab(latestData.inboxCount, latestOpening) == ParentKidsKey
    }
    return onKids?.let { if (it) ParentKidsKey else ParentInboxKey }
}

/** Inbox when a notification about waiting work was tapped or anything is waiting; otherwise Kids. */
internal fun parentStartTab(inboxCount: Int, opening: PushDestination?): TabKey = when (opening) {
    PushDestination.Inbox, is PushDestination.Review, PushDestination.Activity -> ParentInboxKey
    else -> if (inboxCount > 0) ParentInboxKey else ParentKidsKey
}

private const val LANDING_WAIT_MS = 1_500L

@Composable
private fun OfflineBanner(onRetry: () -> Unit) {
    val colors = BribeBankTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .background(colors.dangerContainer.container, CircleShape)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = colors.dangerContainer.content, modifier = Modifier.size(18.dp))
        Text("Offline: showing saved info", style = MaterialTheme.typography.labelMedium, color = colors.dangerContainer.content, modifier = Modifier.weight(1f))
        TextButton(onClick = onRetry) { Text("Retry", color = colors.dangerContainer.content) }
    }
}

/** Server version wording (the family owner sees it under Me → Server & app). */
object ServerVersionCopy {
    /** "Server v0 · latest v1"; null until the server has answered. */
    fun versions(server: Int?, latest: Int = com.homeflixlab.bribebank.core.network.ServerCompatibility.LATEST_API_VERSION): String? =
        server?.let { "Server v$it · latest v$latest" }

    const val CARD_STYLE = "Card styles need a server update."
}

/**
 * Says nothing while live updates work. A dot appears only when they've been down for a few
 * seconds (a blip while reconnecting stays silent), and not while the offline banner already
 * explains it.
 */
@Composable
fun LiveDot(status: RealtimeStatus, modifier: Modifier = Modifier) {
    val colors = BribeBankTheme.colors
    val offline = LocalHome.current.ui.offline
    var troubled by remember { mutableStateOf(false) }
    LaunchedEffect(status) {
        troubled = false
        if (status != RealtimeStatus.CONNECTED) {
            delay(LIVE_GRACE_MS)
            troubled = true
        }
    }
    if (!troubled || offline) return
    val (color, label) = when (status) {
        RealtimeStatus.CONNECTING -> colors.warning to "Reconnecting for live updates"
        else -> colors.outline to "Live updates off. Pull down to refresh"
    }
    Box(
        modifier
            .size(10.dp)
            .background(color, CircleShape)
            .semantics { contentDescription = label },
    )
}

private const val LIVE_GRACE_MS = 5_000L
