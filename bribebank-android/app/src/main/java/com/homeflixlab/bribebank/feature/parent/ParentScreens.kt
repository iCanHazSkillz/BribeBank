package com.homeflixlab.bribebank.feature.parent

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.homeflixlab.bribebank.core.designsystem.component.BlockCard
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.BrandButtonStyle
import com.homeflixlab.bribebank.core.designsystem.component.BrandFab
import com.homeflixlab.bribebank.core.designsystem.component.BrandTopBar
import com.homeflixlab.bribebank.core.designsystem.component.PillTabs
import com.homeflixlab.bribebank.core.designsystem.component.RewardCard
import com.homeflixlab.bribebank.core.designsystem.component.StatusTag
import com.homeflixlab.bribebank.core.designsystem.component.TaskRow
import com.homeflixlab.bribebank.core.designsystem.component.TaskCard
import com.homeflixlab.bribebank.core.designsystem.component.TileIconButton
import com.homeflixlab.bribebank.core.designsystem.theme.Accent
import com.homeflixlab.bribebank.core.designsystem.theme.BrandTextStyles
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.designsystem.theme.MemberColors
import com.homeflixlab.bribebank.core.model.BountyStatus
import com.homeflixlab.bribebank.core.model.PrizeStatus
import com.homeflixlab.bribebank.core.model.User
import com.homeflixlab.bribebank.feature.home.ActivityFeed
import com.homeflixlab.bribebank.feature.home.HomeFormat
import com.homeflixlab.bribebank.feature.home.LocalHome
import com.homeflixlab.bribebank.feature.home.homeContentPadding
import com.homeflixlab.bribebank.feature.teen.FeedRow
import com.homeflixlab.bribebank.navigation.ParentAddMemberKey
import com.homeflixlab.bribebank.navigation.MemberKey
import com.homeflixlab.bribebank.feature.account.FamilyPermissions
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import com.homeflixlab.bribebank.navigation.ParentKidKey
import com.homeflixlab.bribebank.core.designsystem.component.UserAvatar
import com.homeflixlab.bribebank.core.model.Role
import androidx.compose.material.icons.rounded.PersonAdd
import com.homeflixlab.bribebank.navigation.ParentReviewKey
import java.time.Instant
import java.time.ZoneId

private const val COMING_EDIT = "Editing the library arrives in a later update"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KidsScreen() {
    val home = LocalHome.current
    val parent = LocalParent.current ?: return
    val data = home.data
    val colors = BribeBankTheme.colors
    Box(Modifier.fillMaxSize()) {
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
                    onGive = { amount -> parent.give(Gift.Tickets(amount), listOf(kid)) },
                )
            }
            item { ParentsAndAdd() }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }
        BrandFab(
            text = "Give",
            icon = Icons.Rounded.Add,
            onClick = { parent.openGive() },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(homeContentPadding())
                .padding(end = 16.dp),
        )
    }
}

@Composable
private fun KidCard(kid: User, accent: Accent, lines: List<String>, onOpen: () -> Unit, onGive: (Int) -> Unit) {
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
            BrandButton("Give $amount", onClick = { onGive(amount) }, accent = Accent(accent.content, accent.container), modifier = Modifier.weight(1f))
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
    val parent = LocalParent.current ?: return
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
                    Spacer(Modifier.weight(1f))
                    TileIconButton(Icons.Rounded.Edit, "Edit ${kid.displayName}'s account", onClick = { home.actions.navigate(MemberKey(kid.id)) })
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
                    BrandButton("Tickets", onClick = { parent.openGive(GiveRequest(GiftKind.TICKETS, setOf(kid.id))) }, accent = dark, icon = Icons.Rounded.ConfirmationNumber, modifier = Modifier.weight(1f))
                    BrandButton("Reward", onClick = { parent.openGive(GiveRequest(GiftKind.REWARD, setOf(kid.id))) }, accent = dark, icon = Icons.Rounded.Redeem, modifier = Modifier.weight(1f))
                    BrandButton("Task", onClick = { parent.openGive(GiveRequest(GiftKind.TASK, setOf(kid.id))) }, accent = dark, icon = Icons.Rounded.Check, modifier = Modifier.weight(1f))
                }
            }
        }
        item {
            PillTabs(listOf("Tasks", "Rewards", "History"), tab, { tab = it }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp))
        }
        when (tab) {
            0 -> items(tasks, key = { it.id }) { task ->
                val (line, _) = HomeFormat.taskLine(task, now, zone)
                val (tag, tagAccent) = when (task.status) {
                    BountyStatus.COMPLETED -> "Check it" to colors.attention
                    BountyStatus.IN_PROGRESS -> "On it" to colors.hero
                    BountyStatus.DENIED -> "Redo" to colors.attention
                    BountyStatus.OFFERED -> "Offered" to Accent(colors.surfaceHigh, colors.ink)
                    else -> "To do" to Accent(colors.surfaceHigh, colors.ink)
                }
                val bounty = task.bounty
                TaskCard(
                    title = bounty?.title ?: "Task",
                    emoji = bounty?.emoji.orEmpty(),
                    label = if (task.series?.paused == true) "paused" else line,
                    accent = MemberColors.accentForReward(bounty?.themeColor, bounty?.title ?: task.id),
                    points = HomeFormat.points(task),
                    chips = bounty?.let(TaskCopy::chips).orEmpty(),
                    onClick = if (task.status == BountyStatus.COMPLETED) {
                        { home.actions.navigate(ParentReviewKey(task.id)) }
                    } else {
                        null
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    actions = { StatusTag(if (task.series?.paused == true) "Paused" else tag, tagAccent) },
                )
            }
            1 -> items(rewards, key = { it.id }) { reward ->
                val waiting = reward.status == PrizeStatus.PENDING_APPROVAL
                RewardCard(
                    title = reward.displayTitle,
                    emoji = reward.emoji,
                    label = when {
                        waiting -> "wants to use it"
                        reward.isStorePurchase -> "bought · ready to use"
                        else -> "${MemberColors.rewardLabel(reward.type, reward.themeColor)} · ready to use"
                    },
                    accent = MemberColors.accentForReward(reward.themeColor, reward.displayTitle),
                    seed = reward.id,
                    description = reward.description,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    actions = if (waiting) {
                        { StatusTag("Check it in your inbox", colors.attention) }
                    } else {
                        null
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
    val parent = LocalParent.current ?: return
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
                if (tab == 0) {
                    items(data.taskTemplates, key = { it.id }) { t ->
                        val accent = MemberColors.accentForReward(t.themeColor, t.title)
                        TaskTemplateCard(
                            t,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            actions = {
                                BrandButton(
                                    "Assign",
                                    onClick = { parent.openGive(GiveRequest(GiftKind.TASK, templateIds = listOf(t.id), fromLibrary = true)) },
                                    accent = Accent(accent.content, accent.container),
                                )
                            },
                        )
                    }
                }
                if (tab == 1) {
                    items(data.rewardTemplates, key = { it.id }) { r ->
                        val accent = MemberColors.accentForReward(r.themeColor, r.title)
                        RewardTemplateCard(
                            r,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            actions = {
                                BrandButton(
                                    "Assign",
                                    onClick = { parent.openGive(GiveRequest(GiftKind.REWARD, templateIds = listOf(r.id), fromLibrary = true)) },
                                    accent = Accent(accent.content, accent.container),
                                )
                            },
                        )
                    }
                }
                items(if (tab <= 1) emptyList() else rows, key = { it.id }) { row ->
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

/** The parents, owner first, then "Add someone" with how full the family is. */
@Composable
private fun ParentsAndAdd() {
    val home = LocalHome.current
    val data = home.data
    val colors = BribeBankTheme.colors
    val family = home.ui.currentUser?.family
    val room = FamilyRoom.of(data.members, family, data.me)
    val parents = data.members.filter { it.isParent }.sortedWith(compareBy({ !family.isOwnerOf(it) }, { it.createdAt }))
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("PARENTS", style = BrandTextStyles.overline, color = colors.muted, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
        parents.forEach { p ->
            val manage = FamilyPermissions.canManage(data.me, p, family)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(colors.surface)
                    .then(if (manage) Modifier.clickable(onClickLabel = "Edit ${p.displayName}'s account") { home.actions.navigate(MemberKey(p.id)) } else Modifier)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                UserAvatar(p.displayName, p.avatarUrl, MemberColors.accentFor(p, data.members, colors), size = 36.dp)
                Column(Modifier.weight(1f)) {
                    Text(p.displayName + if (p.id == data.me?.id) " (you)" else "", style = MaterialTheme.typography.titleSmall, color = colors.ink)
                    Text("@${p.username}", style = MaterialTheme.typography.bodySmall, color = colors.muted)
                }
                if (family.isOwnerOf(p)) StatusTag("Owner", Accent(colors.surfaceHigh, colors.ink))
            }
        }
        Surface(
            onClick = { home.actions.navigate(ParentAddMemberKey) },
            shape = MaterialTheme.shapes.large,
            color = colors.surface,
            contentColor = colors.ink,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp).border(2.dp, colors.line, MaterialTheme.shapes.large),
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.PersonAdd, contentDescription = null)
                Column(Modifier.weight(1f)) {
                    Text(if (room.owner) "Add a kid or parent" else "Add a kid", style = MaterialTheme.typography.titleMedium)
                    Text(room.nearNote ?: "Share a code, or set up their account here", style = MaterialTheme.typography.bodySmall, color = colors.muted)
                }
            }
        }
    }
}

private fun com.homeflixlab.bribebank.core.model.Family?.isOwnerOf(user: User) = this?.isOwner(user.id) == true

internal object JoinCodeFormat {
    private val time = java.time.format.DateTimeFormatter.ofPattern("h:mm a")

    /** "9:20 PM today", "9:20 PM tomorrow". */
    fun until(expiry: Instant, now: Instant, zone: ZoneId = ZoneId.systemDefault()): String {
        val at = expiry.atZone(zone)
        val day = when (at.toLocalDate()) {
            now.atZone(zone).toLocalDate() -> "today"
            now.atZone(zone).toLocalDate().plusDays(1) -> "tomorrow"
            else -> at.toLocalDate().toString()
        }
        return "${time.format(at)} $day"
    }
}
