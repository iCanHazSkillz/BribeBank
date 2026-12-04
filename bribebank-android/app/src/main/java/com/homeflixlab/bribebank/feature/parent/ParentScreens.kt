package com.homeflixlab.bribebank.feature.parent

import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import com.homeflixlab.bribebank.core.network.MediaUrls
import coil3.compose.AsyncImage
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.homeflixlab.bribebank.core.designsystem.component.AvatarButton
import com.homeflixlab.bribebank.core.designsystem.component.BlockCard
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.BrandButtonStyle
import com.homeflixlab.bribebank.core.designsystem.component.BrandFab
import com.homeflixlab.bribebank.core.designsystem.component.BrandTopBar
import com.homeflixlab.bribebank.core.designsystem.component.PillTabs
import com.homeflixlab.bribebank.core.designsystem.component.StatusTag
import com.homeflixlab.bribebank.core.designsystem.component.TaskRow
import com.homeflixlab.bribebank.core.designsystem.component.TileIconButton
import com.homeflixlab.bribebank.core.designsystem.component.UserAvatar
import com.homeflixlab.bribebank.core.designsystem.theme.Accent
import com.homeflixlab.bribebank.core.designsystem.theme.BrandTextStyles
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.designsystem.theme.MemberColors
import com.homeflixlab.bribebank.core.model.BountyStatus
import com.homeflixlab.bribebank.core.model.PrizeStatus
import com.homeflixlab.bribebank.core.model.User
import com.homeflixlab.bribebank.feature.home.ActivityFeed
import com.homeflixlab.bribebank.feature.home.HomeFormat
import com.homeflixlab.bribebank.feature.home.LiveDot
import com.homeflixlab.bribebank.feature.home.LocalHome
import com.homeflixlab.bribebank.feature.home.homeContentPadding
import com.homeflixlab.bribebank.feature.teen.FeedRow
import com.homeflixlab.bribebank.navigation.ParentKidKey
import com.homeflixlab.bribebank.navigation.ParentProfileKey
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

private const val COMING_REVIEW = "Approving and sending back arrive in the next update"
private const val COMING_GIVE = "Giving tickets, rewards and tasks arrives in the next update"
private const val COMING_EDIT = "Editing the library arrives in a later update"

/** The parent's avatar (top right of every parent tab) opens the profile. */
@Composable
private fun ProfileButton() {
    val home = LocalHome.current
    val me = home.data.me ?: return
    AvatarButton(
        name = me.displayName,
        avatarUrl = me.avatarUrl,
        accent = BribeBankTheme.colors.action,
        contentDescription = "Profile, family and settings",
        onClick = { home.actions.navigate(ParentProfileKey) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParentInboxScreen() {
    val home = LocalHome.current
    val data = home.data
    val colors = BribeBankTheme.colors
    val zone = remember { ZoneId.systemDefault() }
    val now = remember(data) { Instant.now() }
    val weekday = LocalDate.now(zone).dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    val count = data.inboxCount
    Box(Modifier.fillMaxSize()) {
        PullToRefreshBox(isRefreshing = home.ui.refreshing, onRefresh = home.actions.refresh, modifier = Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = homeContentPadding()) {
                item {
                    BrandTopBar(
                        title = if (count == 0) "all caught up" else "$count waiting on you",
                        overline = weekday,
                    ) {
                        LiveDot(home.ui.realtime)
                        ProfileButton()
                    }
                }
                if (count == 0) {
                    item {
                        Text(
                            if (data.loading) "loading…" else "Nothing to check. Finished tasks and reward requests land here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                    }
                }
                items(data.toVerify, key = { it.id }) { task ->
                    val kid = data.members.firstOrNull { it.id == task.userId }
                    InboxCard(
                        kid = kid,
                        members = data.members,
                        title = "${kid?.displayName ?: "?"} · ${task.bounty?.title ?: "Task"}",
                        subtitle = listOfNotNull(
                            task.completedAt?.let { HomeFormat.timeAgo(it, now, zone) },
                            if (task.denial != null) "2nd try" else null,
                        ).joinToString(" · "),
                        points = HomeFormat.points(task),
                        photo = task.bounty?.requiresPhoto == true || task.photoUrl != null,
                        photoUrl = task.photoUrl,
                        primary = "Approve",
                        secondary = "Send back",
                        onAction = { home.actions.message(COMING_REVIEW) },
                    )
                }
                items(data.claims, key = { it.id }) { claim ->
                    val kid = data.members.firstOrNull { it.id == claim.userId }
                    InboxCard(
                        kid = kid,
                        members = data.members,
                        title = "${kid?.displayName ?: "?"} wants ${claim.displayTitle}",
                        subtitle = listOfNotNull("reward", claim.claimedAt?.let { HomeFormat.timeAgo(it, now, zone) }).joinToString(" · "),
                        points = null,
                        photo = false,
                        primary = "Approve",
                        secondary = "Not now",
                        onAction = { home.actions.message(COMING_REVIEW) },
                    )
                }
            }
        }
        BrandFab(
            text = "Give",
            icon = Icons.Rounded.Add,
            onClick = { home.actions.message(COMING_GIVE) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(homeContentPadding())
                .padding(end = 16.dp),
        )
    }
}

@Composable
private fun InboxCard(
    kid: User?,
    members: List<User>,
    title: String,
    subtitle: String,
    points: String?,
    photo: Boolean,
    photoUrl: String? = null,
    primary: String,
    secondary: String,
    onAction: () -> Unit,
) {
    val colors = BribeBankTheme.colors
    BlockCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (kid != null) UserAvatar(kid.displayName, kid.avatarUrl, MemberColors.accentFor(kid, members, colors), size = 44.dp)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotEmpty()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.muted)
            }
            if (points != null) Text(points, style = BrandTextStyles.points)
        }
        if (photo) {
            Box(
                Modifier
                    .padding(top = 12.dp)
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(colors.surfaceHigh)
                    .clearAndSetSemantics { contentDescription = "Photo proof" },
                contentAlignment = Alignment.Center,
            ) {
                // The icon stays visible while the photo loads, and if there is none yet.
                Icon(Icons.Rounded.Image, contentDescription = null, tint = colors.muted, modifier = Modifier.size(34.dp))
                MediaUrls.model(photoUrl)?.let { model ->
                    AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BrandButton(secondary, onClick = onAction, style = BrandButtonStyle.Outline, modifier = Modifier.weight(1f))
            BrandButton(primary, onClick = onAction, modifier = Modifier.weight(1.3f))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KidsScreen() {
    val home = LocalHome.current
    val data = home.data
    val colors = BribeBankTheme.colors
    val joinCode = home.ui.currentUser?.family?.joinCode
    PullToRefreshBox(isRefreshing = home.ui.refreshing, onRefresh = home.actions.refresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = homeContentPadding()) {
            item { BrandTopBar(title = "kids") { ProfileButton() } }
            items(data.kids, key = { it.id }) { kid ->
                val accent = MemberColors.accentFor(kid, data.members, colors)
                val open = data.allAssignments.count { it.userId == kid.id && it.status != BountyStatus.VERIFIED }
                val waiting = data.toVerify.count { it.userId == kid.id } + data.claims.count { it.userId == kid.id }
                val streak = data.allAssignments.filter { it.userId == kid.id && it.streakEnabled }.maxOfOrNull { it.series?.currentStreak ?: 0 } ?: 0
                KidCard(
                    kid = kid,
                    accent = accent,
                    lines = listOfNotNull(
                        "$open to do" + if (waiting > 0) " · $waiting waiting on you" else "",
                        if (streak > 0) "$streak-day streak" else null,
                    ),
                    onOpen = { home.actions.navigate(ParentKidKey(kid.id)) },
                    onGive = { home.actions.message(COMING_GIVE) },
                )
            }
            item {
                Row(
                    Modifier
                        .padding(16.dp)
                        .fillMaxWidth()
                        .border(2.dp, colors.line, MaterialTheme.shapes.large)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Add a kid", style = MaterialTheme.typography.titleMedium, color = colors.ink)
                        Text(
                            if (joinCode != null) "Join code $joinCode, they enter it on their phone" else "Create a join code under Profile",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                        )
                    }
                    if (joinCode != null) {
                        BrandButton("Share", onClick = { home.actions.share("Join our family on BribeBank with code $joinCode") })
                    }
                }
            }
        }
    }
}

@Composable
private fun KidCard(kid: User, accent: Accent, lines: List<String>, onOpen: () -> Unit, onGive: () -> Unit) {
    var amount by rememberSaveable(kid.id) { mutableIntStateOf(5) }
    BlockCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth(), accent = accent, onClick = onOpen) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(kid.displayName, style = MaterialTheme.typography.headlineSmall)
                lines.forEach { Text(it, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 3.dp)) }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(kid.ticketBalance.toString(), style = MaterialTheme.typography.displayMedium)
                Text("tickets", style = MaterialTheme.typography.labelMedium)
            }
        }
        Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StepButton(Icons.Rounded.Remove, "Less", accent) { amount = (amount - 1).coerceAtLeast(1) }
            Text(amount.toString(), style = BrandTextStyles.points, modifier = Modifier.width(40.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            StepButton(Icons.Rounded.Add, "More", accent) { amount += 1 }
            BrandButton("Give $amount", onClick = onGive, accent = Accent(accent.content, accent.container), modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun StepButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, accent: Accent, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = accent.content.copy(alpha = 0.12f), contentColor = accent.content, modifier = Modifier.size(44.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = label, modifier = Modifier.size(18.dp)) }
    }
}

@Composable
fun KidScreen(userId: String) {
    val home = LocalHome.current
    val data = home.data
    val colors = BribeBankTheme.colors
    val kid = data.members.firstOrNull { it.id == userId } ?: return
    val accent = MemberColors.accentFor(kid, data.members, colors)
    val zone = remember { ZoneId.systemDefault() }
    val now = remember(data) { Instant.now() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tasks = data.allAssignments.filter { it.userId == userId && it.status != BountyStatus.VERIFIED }
    val rewards = data.allRewards.filter { it.userId == userId && it.status != PrizeStatus.REDEEMED }
    val history = data.history.filter { it.userId == userId }.take(40)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = homeContentPadding()) {
        item {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(accent.container, RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp))
                    .padding(16.dp),
            ) {
                Row {
                    TileIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = home.actions.back)
                }
                Row(Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text(kid.displayName, style = MaterialTheme.typography.headlineLarge, color = accent.content)
                        Text("@${kid.username}", style = MaterialTheme.typography.labelMedium, color = accent.content)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(kid.ticketBalance.toString(), style = MaterialTheme.typography.displayMedium, color = accent.content)
                        Text("tickets", style = MaterialTheme.typography.labelMedium, color = accent.content)
                    }
                }
                Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val dark = Accent(accent.content, accent.container)
                    BrandButton("Tickets", onClick = { home.actions.message(COMING_GIVE) }, accent = dark, icon = Icons.Rounded.ConfirmationNumber, modifier = Modifier.weight(1f))
                    BrandButton("Reward", onClick = { home.actions.message(COMING_GIVE) }, accent = dark, icon = Icons.Rounded.Redeem, modifier = Modifier.weight(1f))
                    BrandButton("Task", onClick = { home.actions.message(COMING_GIVE) }, accent = dark, icon = Icons.Rounded.Check, modifier = Modifier.weight(1f))
                }
            }
        }
        item {
            PillTabs(listOf("Tasks", "Rewards", "History"), tab, { tab = it }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp))
        }
        when (tab) {
            0 -> items(tasks, key = { it.id }) { task ->
                val (line, redo) = HomeFormat.taskLine(task, now, zone)
                val (tag, tagAccent) = when (task.status) {
                    BountyStatus.COMPLETED -> "Check it" to colors.attention
                    BountyStatus.IN_PROGRESS -> "On it" to colors.hero
                    BountyStatus.DENIED -> "Redo" to colors.attention
                    BountyStatus.OFFERED -> "Offered" to Accent(colors.surfaceHigh, colors.ink)
                    else -> "To do" to Accent(colors.surfaceHigh, colors.ink)
                }
                TaskRow(
                    title = task.bounty?.title ?: "Task",
                    subtitle = if (task.series?.paused == true) "paused" else line,
                    subtitleAccent = redo,
                    points = HomeFormat.points(task),
                    outline = if (task.status == BountyStatus.COMPLETED) colors.attention else null,
                    onClick = { home.actions.message(COMING_REVIEW) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    trailing = { StatusTag(if (task.series?.paused == true) "Paused" else tag, tagAccent) },
                )
            }
            1 -> items(rewards, key = { it.id }) { reward ->
                TaskRow(
                    title = reward.displayTitle,
                    subtitle = if (reward.status == PrizeStatus.PENDING_APPROVAL) "wants to use it" else "ready to use",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    trailing = {
                        if (reward.status == PrizeStatus.PENDING_APPROVAL) StatusTag("Check it", colors.attention)
                    },
                )
            }
            else -> items(history, key = { it.id }) { event ->
                FeedRow(HomeFormat.feedLine(event, forParent = false), HomeFormat.timeAgo(event.timestamp, now, zone), ActivityFeed.amount(event))
            }
        }
        val empty = when (tab) { 0 -> tasks.isEmpty(); 1 -> rewards.isEmpty(); else -> history.isEmpty() }
        if (empty) {
            item {
                Text("Nothing here yet.", style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(20.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen() {
    val home = LocalHome.current
    val data = home.data
    val colors = BribeBankTheme.colors
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize()) {
        PullToRefreshBox(isRefreshing = home.ui.refreshing, onRefresh = home.actions.refresh, modifier = Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = homeContentPadding()) {
                item { BrandTopBar(title = "library") { ProfileButton() } }
                item {
                    PillTabs(listOf("Tasks", "Rewards", "Store", "Wheel"), tab, { tab = it }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                }
                val rows: List<LibraryRow> = when (tab) {
                    0 -> data.taskTemplates.map { t ->
                        val bits = buildList {
                            t.recurrence?.let { add(HomeFormat.cadence(it.cadence)) }
                            t.deadlineHours?.let { add("due $it h after assigning") }
                            if (t.requiresPhoto) add("photo needed")
                            if (t.isFcfs) add("first kid to grab it")
                            if (t.ticketReward == null) add("reward: ${t.rewardValue}")
                        }
                        LibraryRow(t.id, t.title, bits.joinToString(" · "), t.ticketReward?.let { "+$it" } ?: "★", MemberColors.accentForTemplate(t.themeColor, colors))
                    }
                    1 -> data.rewardTemplates.map { r -> LibraryRow(r.id, r.title, r.description.ifBlank { r.type.name.lowercase() }, "★", MemberColors.accentForTemplate(r.themeColor, colors)) }
                    2 -> data.storeItems.map { s -> LibraryRow(s.id, s.title, s.description ?: "store item", s.cost.toString(), colors.recap) }
                    else -> data.wheel?.segments.orEmpty().map { w -> LibraryRow(w.id, w.label, "${(w.probability * 100).toInt()}% chance", "", colors.win) }
                }
                if (rows.isEmpty()) {
                    item { Text("Nothing here yet.", style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(20.dp)) }
                }
                items(rows, key = { it.id }) { row ->
                    TaskRow(
                        title = row.title,
                        subtitle = row.subtitle,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        leading = {
                            val tile = row.accent ?: Accent(colors.surfaceHigh, colors.ink)
                            Box(Modifier.size(48.dp).background(tile.container, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                                Text(row.value, style = BrandTextStyles.points.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize), color = tile.content)
                            }
                        },
                        trailing = if (tab <= 1) {
                            { BrandButton("Assign", onClick = { home.actions.message(COMING_GIVE) }, style = BrandButtonStyle.Secondary) }
                        } else {
                            null
                        },
                    )
                }
                item { Spacer(Modifier.height(72.dp)) }
            }
        }
        BrandFab(
            text = when (tab) { 0 -> "New task"; 1 -> "New reward"; 2 -> "New item"; else -> "Edit wheel" },
            icon = Icons.Rounded.Add,
            onClick = { home.actions.message(COMING_EDIT) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(homeContentPadding())
                .padding(end = 16.dp),
        )
    }
}

private data class LibraryRow(val id: String, val title: String, val subtitle: String, val value: String, val accent: Accent?)
