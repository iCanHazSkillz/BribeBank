package com.homeflixlab.bribebank.feature.teen

import com.homeflixlab.bribebank.core.model.AssignedReward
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

private const val COMING_SHOP = "Buying and spinning arrive in the next update"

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

    // The open task sheet and the task a camera/gallery pick is for (both survive the camera app).
    var sheetTaskId by rememberSaveable { mutableStateOf<String?>(null) }
    var photoTaskId by rememberSaveable { mutableStateOf<String?>(null) }
    var rewardPrompt by remember { mutableStateOf<AssignedReward?>(null) }
    val capture = rememberPhotoCapture { uri ->
        tasks.firstOrNull { it.id == photoTaskId }?.let { teen.done(it, uri) }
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

    PullToRefreshBox(isRefreshing = home.ui.refreshing, onRefresh = home.actions.refresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = homeContentPadding()) {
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
                HeroBalance(
                    balance = me.ticketBalance,
                    todayDelta = data.home?.today?.earned,
                    goal = data.home?.goal?.let { GoalProgress(it.title, it.cost, me.ticketBalance) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
            if (streakTask != null) {
                item {
                    val current = streakTask.series?.currentStreak ?: 0
                    val next = streakTask.bounty?.streakMilestones?.sortedBy { it.threshold }?.firstOrNull { it.threshold > current }
                    StreakCard(
                        title = streakTitle(current, streakTask.bounty?.title?.lowercase() ?: "task"),
                        filled = current,
                        total = next?.threshold ?: 7,
                        bonusHint = next?.takeIf { it.rewardType == RewardKind.TICKETS }?.let { "+${it.rewardValue}\nat ${it.threshold}" },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
            }
            item {
                SectionHeader("on your list", trailing = if (upForGrabs > 0) "$upForGrabs tickets up for grabs" else null)
            }
            if (tasks.isEmpty()) {
                item { EmptyNote(if (data.loading) "loading your list…" else "nothing on your list. enjoy it.") }
            }
            items(tasks, key = { it.id }) { task ->
                TodayTaskRow(
                    task = task,
                    now = now,
                    zone = zone,
                    busy = task.id in teenUi.busy,
                    onOpen = { sheetTaskId = task.id },
                    onStart = { teen.start(task) },
                    onDone = { teen.done(task) },
                    onPhoto = { takePhoto(task) },
                )
            }
            if (rewards.isNotEmpty()) {
                item { SectionHeader("your rewards", trailing = rewards.size.toString()) }
                items(rewards, key = { it.id }) { reward ->
                    val waiting = reward.status == PrizeStatus.PENDING_APPROVAL
                    val busy = reward.id in teenUi.busy
                    TaskRow(
                        title = reward.displayTitle,
                        subtitle = when {
                            waiting && reward.isStorePurchase -> "bought · waiting for a parent"
                            waiting -> "waiting for a yes"
                            else -> "ready to use"
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        onClick = { rewardPrompt = reward },
                        trailing = {
                            if (waiting) TagButton("waiting", Accent(colors.surfaceHigh, colors.ink), { rewardPrompt = reward }, loading = busy)
                            else TagButton("use it", colors.win, { rewardPrompt = reward }, loading = busy)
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
            capture = PhotoCapture(
                takePhoto = { sheetTaskId = null; takePhoto(task) },
                chooseFromGallery = { sheetTaskId = null; pickPhoto(task) },
            ),
            onDismiss = { sheetTaskId = null },
        )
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
) {
    val colors = BribeBankTheme.colors
    val (line, highlight) = HomeFormat.taskLine(task, now, zone)
    val title = task.bounty?.title ?: "Task"
    TaskRow(
        title = title,
        subtitle = line,
        subtitleAccent = highlight,
        points = HomeFormat.points(task),
        outline = if (highlight) colors.attention else null,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        onClick = onOpen,
        trailing = {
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

    PullToRefreshBox(isRefreshing = home.ui.refreshing, onRefresh = home.actions.refresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = homeContentPadding()) {
            item { BrandTopBar(title = "shop") { TicketChip(me.ticketBalance) } }
            data.wheel?.takeIf { it.segments.isNotEmpty() }?.let { wheel ->
                item {
                    WheelCard(
                        prizes = wheel.segments.size,
                        spinCost = wheel.config.spinCost,
                        onSpin = { home.actions.message(COMING_SHOP) },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
            }
            item { SectionHeader("treat yourself", trailing = if (data.storeItems.isEmpty()) null else "cheapest first") }
            if (data.storeItems.isEmpty()) item { EmptyNote("the store is empty for now.") }
            val rows = data.storeItems.chunked(2)
            items(rows.size) { rowIndex ->
                Row(
                    Modifier
                        .padding(horizontal = 16.dp, vertical = 5.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rows[rowIndex].forEachIndexed { col, item ->
                        val accent = itemAccents[(rowIndex * 2 + col) % itemAccents.size]
                        val toGo = item.cost - me.ticketBalance
                        BlockCard(
                            modifier = Modifier.weight(1f).heightIn(min = 168.dp),
                            accent = accent,
                            shape = MaterialTheme.shapes.large,
                            contentPadding = PaddingValues(14.dp),
                        ) {
                            Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.weight(1f, fill = false).height(28.dp))
                            Text(item.cost.toString(), style = MaterialTheme.typography.displaySmall)
                            Spacer(Modifier.height(8.dp))
                            if (toGo <= 0) {
                                BrandButton("Buy", onClick = { home.actions.message(COMING_SHOP) }, modifier = Modifier.fillMaxWidth())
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
                    if (rows[rowIndex].size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun WheelCard(prizes: Int, spinCost: Int, onSpin: () -> Unit, modifier: Modifier = Modifier) {
    val colors = BribeBankTheme.colors
    val accent = colors.streak
    val slices = listOf(colors.background, colors.hero.container, colors.win.container, colors.recap.container)
    BlockCard(modifier = modifier.fillMaxWidth().height(176.dp), accent = accent, contentPadding = PaddingValues(0.dp)) {
        Box(Modifier.fillMaxSize()) {
            // requiredSize: the wheel is larger than the card (it bleeds off the edge), so it must
            // not be squeezed to the card's height, or the slices become an oval inside the ring.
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
            Column(Modifier.padding(20.dp).fillMaxHeight()) {
                Text("feeling\nlucky?", style = MaterialTheme.typography.headlineMedium)
                Text("$prizes prizes on the wheel", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.weight(1f))
                BrandButton("Spin · $spinCost", onClick = onSpin, accent = Accent(accent.content, accent.container))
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
    val grouped = data.history.take(80).groupBy { LocalDate.ofInstant(it.timestamp, zone) }

    PullToRefreshBox(isRefreshing = home.ui.refreshing, onRefresh = home.actions.refresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = homeContentPadding()) {
            item { BrandTopBar(title = "activity") }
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
                items(events, key = { it.id }) { event ->
                    val line = HomeFormat.feedLine(event, forParent = false)
                    FeedRow(line, HomeFormat.timeAgo(event.timestamp, now, zone))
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
                .height(84.dp)
                .padding(top = 14.dp)
                .clearAndSetSemantics { contentDescription = "Tickets earned per day this week: ${perDay.joinToString()}" },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { i, label ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val fraction = perDay[i].toFloat() / max
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height((4 + 46 * fraction).dp)
                            .background(accent.content.copy(alpha = if (perDay[i] == 0) 0.25f else 1f), RoundedCornerShape(8.dp)),
                    )
                    Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

@Composable
internal fun FeedRow(line: HomeFormat.FeedLine, time: String) {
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
            Text(time, style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
    }
}

