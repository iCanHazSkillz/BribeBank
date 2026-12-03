package com.homeflixlab.bribebank.feature.teen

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

private const val COMING_TASKS = "Marking tasks done arrives in the next update"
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
    val streakTask = data.myTasks.filter { it.streakEnabled }.maxByOrNull { it.series?.currentStreak ?: 0 }
    val upForGrabs = data.myTasks.filter { it.status != BountyStatus.COMPLETED }.sumOf { it.bounty?.ticketReward ?: 0 }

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
            if (data.myTasks.isEmpty()) {
                item { EmptyNote(if (data.loading) "loading your list…" else "nothing on your list. enjoy it.") }
            }
            items(data.myTasks, key = { it.id }) { task ->
                TodayTaskRow(task, now, zone, onAction = { home.actions.message(COMING_TASKS) })
            }
            if (data.myRewards.isNotEmpty()) {
                item { SectionHeader("your rewards", trailing = data.myRewards.size.toString()) }
                items(data.myRewards, key = { it.id }) { reward ->
                    val waiting = reward.status == PrizeStatus.PENDING_APPROVAL
                    TaskRow(
                        title = reward.title,
                        subtitle = if (waiting) "waiting for a yes" else "ready to use",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        onClick = { home.actions.message("Using rewards arrives in the next update") },
                        trailing = {
                            if (waiting) StatusTag("waiting", Accent(colors.surfaceHigh, colors.ink))
                            else StatusTag("use it", colors.win)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun TodayTaskRow(task: BountyAssignment, now: Instant, zone: ZoneId, onAction: () -> Unit) {
    val colors = BribeBankTheme.colors
    val (line, highlight) = HomeFormat.taskLine(task, now, zone)
    val title = task.bounty?.title ?: "Task"
    val photo = task.bounty?.requiresPhoto == true
    TaskRow(
        title = title,
        subtitle = line,
        subtitleAccent = highlight,
        points = HomeFormat.points(task),
        outline = if (highlight) colors.attention else null,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        onClick = onAction,
        trailing = {
            when (task.status) {
                BountyStatus.COMPLETED -> StatusTag("sent", Accent(colors.surfaceHigh, colors.ink))
                BountyStatus.OFFERED -> StatusTag(if (task.bounty?.isFcfs == true) "grab it" else "start", colors.win)
                else -> CheckButton(
                    onClick = onAction,
                    contentDescription = if (photo) "Add photo and send $title" else "Mark $title done",
                    icon = if (photo) Icons.Rounded.PhotoCamera else Icons.Rounded.Check,
                    accent = if (highlight) colors.attention else null,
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

