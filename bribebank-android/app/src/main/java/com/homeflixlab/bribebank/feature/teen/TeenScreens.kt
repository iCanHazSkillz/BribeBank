package com.homeflixlab.bribebank.feature.teen

import androidx.compose.foundation.layout.IntrinsicSize
import com.homeflixlab.bribebank.core.designsystem.component.GridSpacing
import com.homeflixlab.bribebank.core.designsystem.component.gridItems
import com.homeflixlab.bribebank.core.designsystem.component.LocalWindowLayout
import com.homeflixlab.bribebank.core.designsystem.component.ContentWidth
import androidx.compose.ui.platform.LocalDensity
import com.homeflixlab.bribebank.feature.home.NotificationAskCard
import androidx.compose.foundation.shape.CircleShape
import com.homeflixlab.bribebank.feature.home.ActivityFeed
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.ModalBottomSheet
import com.homeflixlab.bribebank.core.designsystem.component.WholePicture
import com.homeflixlab.bribebank.core.model.StoreItem
import com.homeflixlab.bribebank.core.network.MediaUrls
import com.homeflixlab.bribebank.core.model.AssignedReward
import com.homeflixlab.bribebank.core.designsystem.component.RewardCard
import com.homeflixlab.bribebank.core.designsystem.component.TagButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.homeflixlab.bribebank.core.designsystem.component.AvatarButton
import com.homeflixlab.bribebank.core.designsystem.component.BlockCard
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.BrandProgressBar
import com.homeflixlab.bribebank.core.designsystem.component.BrandTopBar
import com.homeflixlab.bribebank.core.designsystem.component.CheckButton
import com.homeflixlab.bribebank.core.designsystem.component.GoalProgress
import com.homeflixlab.bribebank.core.designsystem.component.HeroBalance
import com.homeflixlab.bribebank.core.designsystem.component.SectionHeader
import com.homeflixlab.bribebank.core.designsystem.component.StatusTag
import com.homeflixlab.bribebank.core.designsystem.component.Sticker
import com.homeflixlab.bribebank.core.designsystem.component.StreakCard
import com.homeflixlab.bribebank.core.designsystem.component.TaskRow
import com.homeflixlab.bribebank.core.designsystem.component.TaskCard
import com.homeflixlab.bribebank.core.designsystem.component.TicketChip
import com.homeflixlab.bribebank.core.designsystem.component.TileIconButton
import com.homeflixlab.bribebank.core.designsystem.theme.Accent
import com.homeflixlab.bribebank.core.designsystem.theme.BrandTextStyles
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.designsystem.theme.MemberColors
import com.homeflixlab.bribebank.core.model.BountyAssignment
import com.homeflixlab.bribebank.core.model.BountyStatus
import com.homeflixlab.bribebank.core.model.PrizeStatus
import com.homeflixlab.bribebank.core.model.RewardKind
import com.homeflixlab.bribebank.feature.home.HomeFormat
import com.homeflixlab.bribebank.feature.home.LiveDot
import com.homeflixlab.bribebank.feature.home.LocalHome
import com.homeflixlab.bribebank.feature.home.homeContentPadding
import com.homeflixlab.bribebank.navigation.TeenActivityKey
import com.homeflixlab.bribebank.navigation.TeenMeKey
import com.homeflixlab.bribebank.core.model.Week
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen() {
    val home = LocalHome.current
    val data = home.data
    val me = data.me ?: return
    val colors = BribeBankTheme.colors
    val zone = remember { ZoneId.systemDefault() }
    val now = remember(data) { Instant.now() }
    val teen = LocalTeen.current ?: return
    val teenUi by teen.ui.collectAsStateWithLifecycle()
    // API 2.0 home (server-ordered: redos first, then by deadline); the family lists until it loads.
    val tasks = data.home?.tasks ?: data.myTasks
    val rewards = data.home?.rewards ?: data.myRewards
    val streakTask = tasks.filter { it.streakEnabled }.maxByOrNull { it.series?.currentStreak ?: 0 }
    val upForGrabs = tasks.filter { it.status != BountyStatus.COMPLETED }.sumOf { it.bounty?.ticketReward ?: 0 }

    // The open task sheet, the task a camera/gallery pick is for, and the photo waiting for
    // "send it" (all survive the camera app).
    var sheetTaskId by rememberSaveable { mutableStateOf<String?>(null) }
    var photoTaskId by rememberSaveable { mutableStateOf<String?>(null) }
    var preview by rememberSaveable(stateSaver = PhotoPreview.Saver) { mutableStateOf<PhotoPreview?>(null) }
    var rewardPrompt by remember { mutableStateOf<AssignedReward?>(null) }
    val capture = rememberPhotoCapture { uri, fromCamera ->
        photoTaskId?.let { preview = PhotoPreview(it, uri, fromCamera) }
        photoTaskId = null
    }
    fun takePhoto(task: BountyAssignment) {
        photoTaskId = task.id
        capture.takePhoto()
    }
    fun pickPhoto(task: BountyAssignment) {
        photoTaskId = task.id
        capture.chooseFromGallery()
    }

    val layout = LocalWindowLayout.current
    val columns = layout.columns(minCell = 320.dp, maxColumns = 3)
    // Wide windows put the streak beside the balance instead of under it.
    val heroBeside = columns > 1 && streakTask != null

    PullToRefreshBox(isRefreshing = home.ui.refreshing, onRefresh = home.actions.refresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = homeContentPadding(maxWidth = ContentWidth.Wide)) {
            item {
                BrandTopBar(title = "hey ${me.displayName.substringBefore(' ').lowercase()}") {
                    LiveDot(home.ui.realtime)
                    TileIconButton(
                        Icons.Rounded.Notifications,
                        contentDescription = if (data.unreadCount > 0) "Activity, ${data.unreadCount} new" else "Activity",
                        onClick = { home.actions.navigate(TeenActivityKey) },
                        badge = data.unreadCount > 0,
                    )
                    AvatarButton(
                        name = me.displayName,
                        avatarUrl = me.avatarUrl,
                        accent = MemberColors.accentFor(me, data.members, colors),
                        contentDescription = "Me",
                        onClick = { home.actions.navigate(TeenMeKey) },
                    )
                }
            }
            item {
                val hero = @Composable { modifier: Modifier ->
                    HeroBalance(
                        balance = me.ticketBalance,
                        todayDelta = data.home?.today?.earned,
                        goal = data.home?.goal?.let { GoalProgress(it.title, it.cost, me.ticketBalance) },
                        modifier = modifier,
                    )
                }
                if (heroBeside && streakTask != null) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 6.dp).height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(GridSpacing),
                    ) {
                        hero(Modifier.weight(1.4f))
                        TodayStreak(streakTask, Modifier.weight(1f).fillMaxHeight(), tall = true)
                    }
                } else {
                    hero(Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                }
            }
            // Just sent something for a check: the moment to offer notifications.
            if (data.home?.tasks.orEmpty().any { it.status == BountyStatus.COMPLETED }) {
                item { NotificationAskCard(isParent = false, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
            }
            if (streakTask != null && !heroBeside) {
                item { TodayStreak(streakTask, Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
            }
            item {
                SectionHeader("on your list", trailing = if (upForGrabs > 0) "$upForGrabs tickets up for grabs" else null)
            }
            if (tasks.isEmpty()) {
                item { EmptyNote(if (data.loading) "loading your list…" else "nothing on your list. enjoy it.") }
            }
            gridItems(tasks, columns, key = { it.id }) { task, cellModifier ->
                TodayTaskRow(
                    task = task,
                    now = now,
                    zone = zone,
                    busy = task.id in teenUi.busy,
                    onOpen = { sheetTaskId = task.id },
                    onStart = { teen.start(task) },
                    onDone = { teen.done(task) },
                    onPhoto = { takePhoto(task) },
                    modifier = cellModifier,
                )
            }
            if (rewards.isNotEmpty()) {
                item { SectionHeader("your rewards", trailing = rewards.size.toString()) }
                gridItems(rewards, columns, key = { it.id }) { reward, cellModifier ->
                    val waiting = reward.status == PrizeStatus.PENDING_APPROVAL
                    val busy = reward.id in teenUi.busy
                    val accent = MemberColors.accentForReward(reward.themeColor, reward.displayTitle)
                    RewardCard(
                        title = reward.displayTitle,
                        emoji = reward.emoji,
                        label = when {
                            waiting && reward.isStorePurchase -> "bought · waiting for a parent"
                            waiting -> "waiting for a yes"
                            reward.isStorePurchase -> "bought · ready to use"
                            else -> "${MemberColors.rewardLabel(reward.type, reward.themeColor)} · ready to use"
                        },
                        accent = accent,
                        seed = reward.id,
                        description = reward.description,
                        modifier = cellModifier,
                        onClick = { rewardPrompt = reward },
                        actions = {
                            TagButton(
                                if (waiting) "waiting" else "use it",
                                Accent(accent.content, accent.container),
                                { rewardPrompt = reward },
                                loading = busy,
                            )
                        },
                    )
                }
            }
        }
    }

    tasks.firstOrNull { it.id == sheetTaskId }?.let { task ->
        TaskSheet(
            task = task,
            busy = task.id in teenUi.busy,
            uploading = teenUi.uploadingPhotoFor == task.id,
            // Each action closes the sheet; the row shows progress and the result.
            onStart = { sheetTaskId = null; teen.start(task) },
            onDone = { sheetTaskId = null; teen.done(task) },
            onTakeBack = { sheetTaskId = null; teen.takeBack(task) },
            capture = PhotoCapture(
                takePhoto = { sheetTaskId = null; takePhoto(task) },
                chooseFromGallery = { sheetTaskId = null; pickPhoto(task) },
            ),
            onDismiss = { sheetTaskId = null },
        )
    }

    preview?.let { p ->
        val task = tasks.firstOrNull { it.id == p.taskId }
        if (task == null) {
            // The task went away (a parent removed it) while the camera was open.
            LaunchedEffect(p) { teen.discardPhoto(p.uri); preview = null }
        } else {
            PhotoConfirm(
                photo = p.uri,
                title = task.bounty?.title ?: "your task",
                fromCamera = p.fromCamera,
                onSend = { preview = null; teen.done(task, p.uri) },
                onRetake = {
                    teen.discardPhoto(p.uri)
                    preview = null
                    if (p.fromCamera) takePhoto(task) else pickPhoto(task)
                },
                onCancel = { teen.discardPhoto(p.uri); preview = null },
            )
        }
    }

    rewardPrompt?.let { reward ->
        val waiting = reward.status == PrizeStatus.PENDING_APPROVAL
        AlertDialog(
            onDismissRequest = { rewardPrompt = null },
            title = {
                Text(
                    when {
                        waiting && reward.isStorePurchase -> "Cancel this purchase?"
                        waiting -> "Take back your request?"
                        else -> "Use ${reward.displayTitle}?"
                    },
                )
            },
            text = {
                Text(
                    when {
                        waiting && reward.isStorePurchase -> "Your tickets for ${reward.displayTitle} come back."
                        waiting -> "${reward.displayTitle} goes back to ready to use."
                        else -> reward.description?.takeIf { it.isNotBlank() } ?: "A parent gets a heads-up to say yes."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    rewardPrompt = null
                    if (waiting) teen.cancelReward(reward) else teen.useReward(reward)
                }) { Text(if (waiting) "Take it back" else "Use it") }
            },
            dismissButton = { TextButton(onClick = { rewardPrompt = null }) { Text(if (waiting) "Keep waiting" else "Not now") } },
            containerColor = colors.surface,
        )
    }
}

/** One task on Today. Tap opens the sheet; the trailing control is the one-tap action. */
/** The streak worth showing on Today: how far along it is and the next bonus. */
@Composable
private fun TodayStreak(task: BountyAssignment, modifier: Modifier, tall: Boolean = false) {
    val current = task.series?.currentStreak ?: 0
    val next = task.bounty?.streakMilestones?.sortedBy { it.threshold }?.firstOrNull { it.threshold > current }
    StreakCard(
        title = streakTitle(current, task.bounty?.title?.lowercase() ?: "task"),
        filled = current,
        total = next?.threshold ?: 7,
        bonusHint = next?.takeIf { it.rewardType == RewardKind.TICKETS }?.let { "+${it.rewardValue}\nat ${it.threshold}" },
        modifier = modifier,
        tall = tall,
    )
}

@Composable
private fun TodayTaskRow(
    task: BountyAssignment,
    now: Instant,
    zone: ZoneId,
    busy: Boolean,
    onOpen: () -> Unit,
    onStart: () -> Unit,
    onDone: () -> Unit,
    onPhoto: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = BribeBankTheme.colors
    val (line, highlight) = HomeFormat.taskLine(task, now, zone)
    val bounty = task.bounty
    val title = bounty?.title ?: "Task"
    val label = when {
        task.status == BountyStatus.DENIED -> "redo"
        task.status == BountyStatus.COMPLETED -> "sent"
        task.series?.paused == true -> "paused"
        task.status == BountyStatus.OFFERED && bounty?.isFcfs == true -> "up for grabs"
        task.isRecurring -> HomeFormat.cadence(bounty?.recurrence?.cadence)
        else -> "to do"
    }
    TaskCard(
        title = title,
        emoji = bounty?.emoji.orEmpty(),
        label = label,
        // The label already says "redo" or "daily": don't say it twice.
        subtitle = line.removePrefix("redo · ").takeUnless { it.equals(label, ignoreCase = true) },
        outline = if (highlight) colors.ink else null,
        accent = MemberColors.accentForReward(bounty?.themeColor, title),
        points = HomeFormat.points(task),
        modifier = modifier,
        onClick = onOpen,
        actions = {
            when (taskAction(task)) {
                TaskAction.WAITING -> StatusTag("sent", Accent(colors.surfaceHigh, colors.ink))
                TaskAction.PAUSED -> StatusTag("paused", Accent(colors.surfaceHigh, colors.muted))
                TaskAction.GRAB -> TagButton("grab it", colors.win, onStart, loading = busy)
                TaskAction.START -> TagButton("start", colors.win, onStart, loading = busy)
                TaskAction.PHOTO -> CheckButton(
                    onClick = onPhoto,
                    contentDescription = "Take a photo and send $title",
                    icon = Icons.Rounded.PhotoCamera,
                    accent = if (highlight) colors.attention else null,
                    loading = busy,
                )
                TaskAction.DONE -> CheckButton(
                    onClick = onDone,
                    contentDescription = "Mark $title done",
                    accent = if (highlight) colors.attention else null,
                    loading = busy,
                )
            }
        },
    )
}

private fun streakTitle(days: Int, task: String) = when (days) {
    0 -> "start a $task streak"
    1 -> "1 day of $task. keep going"
    else -> "$days-day $task streak"
}

@Composable
private fun EmptyNote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = BribeBankTheme.colors.muted,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopScreen() {
    val home = LocalHome.current
    val data = home.data
    val me = data.me ?: return
    val colors = BribeBankTheme.colors
    val itemAccents = listOf(colors.win, null, null, colors.recap)
    val teen = LocalTeen.current ?: return
    val teenUi by teen.ui.collectAsStateWithLifecycle()
    var buying by remember { mutableStateOf<StoreItem?>(null) }

    val shopColumns = LocalWindowLayout.current.columns(minCell = 168.dp, maxColumns = 5).coerceAtLeast(2)

    PullToRefreshBox(isRefreshing = home.ui.refreshing, onRefresh = home.actions.refresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = homeContentPadding(maxWidth = ContentWidth.Wide)) {
            item { BrandTopBar(title = "shop") { TicketChip(me.ticketBalance) } }
            data.wheel?.takeIf { it.segments.isNotEmpty() }?.let { wheel ->
                item {
                    WheelCard(
                        prizes = wheel.segments.size,
                        spinCost = wheel.config.spinCost,
                        canSpin = me.ticketBalance >= wheel.config.spinCost,
                        onSpin = { teen.spin(wheel) },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
            }
            item { SectionHeader("treat yourself", trailing = if (data.storeItems.isEmpty()) null else "cheapest first") }
            if (data.storeItems.isEmpty()) item { EmptyNote("the store is empty for now.") }
            val rows = data.storeItems.chunked(shopColumns)
            items(rows.size) { rowIndex ->
                Row(
                    Modifier
                        .padding(horizontal = 16.dp, vertical = 5.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rows[rowIndex].forEachIndexed { col, item ->
                        val accent = itemAccents[(rowIndex * shopColumns + col) % itemAccents.size]
                        val toGo = item.cost - me.ticketBalance
                        val isGoal = me.goalStoreItemId == item.id
                        BlockCard(
                            modifier = Modifier.weight(1f).heightIn(min = 168.dp),
                            accent = accent,
                            shape = MaterialTheme.shapes.large,
                            contentPadding = PaddingValues(14.dp),
                        ) {
                            MediaUrls.model(item.imageUrl, thumb = true)?.let { model ->
                                WholePicture(
                                    model = model,
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier
                                        .padding(bottom = 10.dp)
                                        .fillMaxWidth()
                                        .aspectRatio(4f / 3f),
                                )
                            }
                            Row(verticalAlignment = Alignment.Top) {
                                Text(
                                    item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    // Large text gets a third line before the name is cut short.
                                    maxLines = if (LocalDensity.current.fontScale > 1.3f) 3 else 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(top = 12.dp),
                                )
                                IconToggleButton(
                                    checked = isGoal,
                                    onCheckedChange = { teen.toggleGoal(item) },
                                    enabled = "goal-${item.id}" !in teenUi.busy,
                                ) {
                                    Icon(
                                        if (isGoal) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = if (isGoal) "Saving for ${item.title}. Stop saving" else "Save for ${item.title}",
                                    )
                                }
                            }
                            Spacer(Modifier.weight(1f, fill = false).height(28.dp))
                            Text(item.cost.toString(), style = MaterialTheme.typography.displaySmall)
                            Spacer(Modifier.height(8.dp))
                            if (toGo <= 0) {
                                BrandButton(
                                    "Buy",
                                    onClick = { buying = item },
                                    modifier = Modifier.fillMaxWidth(),
                                    loading = item.id in teenUi.busy,
                                )
                            } else {
                                Text("$toGo to go", style = MaterialTheme.typography.labelMedium)
                                Spacer(Modifier.height(6.dp))
                                BrandProgressBar(
                                    fraction = me.ticketBalance.toFloat() / item.cost,
                                    color = accent?.content ?: colors.hero.container,
                                    trackColor = (accent?.content ?: colors.ink).copy(alpha = 0.15f),
                                    height = 6.dp,
                                )
                            }
                        }
                    }
                    repeat(shopColumns - rows[rowIndex].size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }

    teenUi.spin?.let { spin ->
        WheelSpinDialog(
            spin = spin,
            balance = me.ticketBalance,
            onSpinAgain = { data.wheel?.let(teen::spin) },
            onClose = teen::closeSpin,
        )
    }
    buying?.let { item ->
        BuySheet(
            item = item,
            balance = me.ticketBalance,
            onBuy = {
                buying = null
                teen.buy(item)
            },
            onDismiss = { buying = null },
        )
    }
}

@Composable
private fun WheelCard(prizes: Int, spinCost: Int, canSpin: Boolean, onSpin: () -> Unit, modifier: Modifier = Modifier) {
    val colors = BribeBankTheme.colors
    val accent = colors.streak
    val slices = listOf(colors.background, colors.hero.container, colors.win.container, colors.recap.container)
    // At least 176dp, taller when large text needs it (the Spin button must stay on the card).
    BlockCard(modifier = modifier.fillMaxWidth().heightIn(min = 176.dp), accent = accent, contentPadding = PaddingValues(0.dp)) {
        Box(Modifier.fillMaxWidth()) {
            // requiredSize: the wheel is larger than the card (it bleeds off the edge), so it must
            // not be squeezed to the card's height, or the slices become an oval inside the ring.
            // matchParentSize: the wheel is sized to the card, so it never decides the card's height.
            Box(Modifier.matchParentSize()) {
                Canvas(
                    Modifier
                        .requiredSize(220.dp)
                        .align(Alignment.CenterEnd)
                        .offset(x = 70.dp, y = (-20).dp)
                        .clearAndSetSemantics { },
                ) {
                    val ring = 6.dp.toPx()
                    // Slices and ring share one square, with the ring centred on the slices' edge.
                    val radius = size.minDimension / 2 - ring / 2
                    val topLeft = Offset(center.x - radius, center.y - radius)
                    val square = Size(radius * 2, radius * 2)
                    val sweep = 360f / 8
                    repeat(8) { i ->
                        drawArc(slices[i % slices.size], startAngle = i * sweep, sweepAngle = sweep, useCenter = true, topLeft = topLeft, size = square)
                    }
                    drawCircle(accent.content, radius = radius, style = androidx.compose.ui.graphics.drawscope.Stroke(width = ring))
                    drawCircle(accent.content, radius = 18.dp.toPx())
                }
            }
            Column(Modifier.padding(20.dp).heightIn(min = 136.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("feeling\nlucky?", style = MaterialTheme.typography.headlineMedium)
                    Text("$prizes prizes on the wheel", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp, bottom = 12.dp))
                }
                BrandButton(
                    if (canSpin) "Spin · $spinCost" else "$spinCost to spin",
                    onClick = onSpin,
                    accent = Accent(accent.content, accent.container),
                    enabled = canSpin,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityScreen() {
    val home = LocalHome.current
    val data = home.data
    val colors = BribeBankTheme.colors
    val zone = remember { ZoneId.systemDefault() }
    val today = remember(data) { LocalDate.now(zone) }
    val now = remember(data) { Instant.now() }
    val teen = LocalTeen.current
    val feed = remember(data.history, data.notifications) {
        ActivityFeed.build(data.history.take(80), data.notifications, forParent = false)
    }
    val grouped = feed.groupBy { it.event.timestamp.atZone(zone).toLocalDate() }

    PullToRefreshBox(isRefreshing = home.ui.refreshing, onRefresh = home.actions.refresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = homeContentPadding()) {
            item {
                BrandTopBar(title = "activity") {
                    if (data.unreadCount > 0 && teen != null) {
                        TagButton("mark all read", Accent(colors.surfaceHigh, colors.ink), teen::markAllRead)
                    }
                }
            }
            data.week?.let { week ->
                item { WeekRecap(week, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
            }
            if (grouped.isEmpty()) item { EmptyNote(if (data.loading) "loading…" else "nothing yet. it'll fill up fast.") }
            grouped.forEach { (day, events) ->
                item(key = "day-$day") {
                    Text(
                        HomeFormat.dayLabel(day, today).uppercase(),
                        style = BrandTextStyles.overline,
                        color = colors.muted,
                        modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 4.dp),
                    )
                }
                items(events, key = { it.event.id }) { item ->
                    FeedRow(item.line, HomeFormat.timeAgo(item.event.timestamp, now, zone), item.amount, item.unread)
                }
            }
        }
    }
}

/** "Your week": tickets earned (big), tasks done and spent, and earnings per day. */
@Composable
private fun WeekRecap(week: Week, modifier: Modifier = Modifier) {
    val accent = BribeBankTheme.colors.recap
    val perDay = week.days.map { it.earned }
    val max = (perDay.maxOrNull() ?: 0).coerceAtLeast(1)
    BlockCard(modifier = modifier.fillMaxWidth(), accent = accent) {
        Box(Modifier.fillMaxWidth()) {
            Column {
                Text("YOUR WEEK", style = BrandTextStyles.overline)
                Text("+${week.earned}", style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(top = 4.dp))
                Text(HomeFormat.weekLine(week), style = MaterialTheme.typography.labelMedium)
            }
            if (week.tasksDone >= 3) Sticker("on a roll", accent = Accent(accent.content, accent.container), modifier = Modifier.align(Alignment.TopEnd), rotation = 8f)
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 14.dp)
                .clearAndSetSemantics { contentDescription = "Tickets earned per day this week: ${perDay.joinToString()}" },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { i, label ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val fraction = perDay[i].toFloat() / max
                    // Bars get a fixed area; the day letter below it grows with the font size.
                    Box(Modifier.fillMaxWidth().height(50.dp), contentAlignment = Alignment.BottomCenter) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height((4 + 46 * fraction).dp)
                                .background(accent.content.copy(alpha = if (perDay[i] == 0) 0.25f else 1f), RoundedCornerShape(8.dp)),
                        )
                    }
                    Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

@Composable
internal fun FeedRow(line: HomeFormat.FeedLine, time: String, amount: Int? = null, unread: Boolean = false) {
    val colors = BribeBankTheme.colors
    val (accent, icon) = when (line.kind) {
        HomeFormat.FeedKind.EARNED -> colors.hero to Icons.Rounded.ConfirmationNumber
        HomeFormat.FeedKind.GOOD -> colors.win to Icons.Rounded.Check
        HomeFormat.FeedKind.SPENT -> Accent(colors.surfaceHigh, colors.ink) to Icons.Rounded.ShoppingBag
        HomeFormat.FeedKind.SENT_BACK -> colors.streak to Icons.Rounded.Undo
        HomeFormat.FeedKind.NEUTRAL -> Accent(colors.surfaceHigh, colors.ink) to Icons.Rounded.Star
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(44.dp).background(accent.container, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = accent.content)
        }
        Column(Modifier.weight(1f)) {
            Text(line.title, style = MaterialTheme.typography.titleSmall, color = colors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (unread) "new · $time" else time, style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
        if (amount != null) {
            Text(
                ActivityFeed.formatAmount(amount),
                style = BrandTextStyles.points,
                color = if (amount > 0) colors.ink else colors.muted,
            )
        }
        if (unread) Box(Modifier.size(8.dp).background(colors.streak.container, CircleShape))
    }
}


/** Confirms a purchase: what it costs and what's left after. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BuySheet(item: StoreItem, balance: Int, onBuy: () -> Unit, onDismiss: () -> Unit) {
    val colors = BribeBankTheme.colors
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surface, contentColor = colors.ink) {
        Column(
            Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MediaUrls.model(item.imageUrl)?.let { model ->
                WholePicture(model, MaterialTheme.shapes.large, Modifier.fillMaxWidth().height(200.dp))
            }
            Text(item.title, style = MaterialTheme.typography.headlineSmall)
            item.description?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.muted) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("costs", style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                Text("${item.cost} tickets", style = MaterialTheme.typography.titleMedium)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("you'll have left", style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                Text("${balance - item.cost}", style = MaterialTheme.typography.titleMedium)
            }
            Text("A parent gets it to you.", style = MaterialTheme.typography.bodySmall, color = colors.muted)
            BrandButton("Buy for ${item.cost}", onBuy, Modifier.fillMaxWidth(), enabled = balance >= item.cost)
        }
    }
}
