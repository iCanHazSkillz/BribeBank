package com.homeflixlab.bribebank.feature.parent

import com.homeflixlab.bribebank.core.designsystem.component.gridItems
import com.homeflixlab.bribebank.core.designsystem.component.LocalWindowLayout
import com.homeflixlab.bribebank.core.designsystem.component.ContentWidth
import com.homeflixlab.bribebank.feature.home.NotificationAskCard
import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.homeflixlab.bribebank.core.designsystem.component.AvatarButton
import com.homeflixlab.bribebank.core.designsystem.component.BlockCard
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.BrandButtonStyle
import com.homeflixlab.bribebank.core.designsystem.component.BrandFab
import com.homeflixlab.bribebank.core.designsystem.component.BrandTopBar
import com.homeflixlab.bribebank.core.designsystem.component.SectionHeader
import com.homeflixlab.bribebank.core.designsystem.component.UserAvatar
import com.homeflixlab.bribebank.core.designsystem.theme.Accent
import com.homeflixlab.bribebank.core.designsystem.theme.BrandTextStyles
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.designsystem.theme.MemberColors
import com.homeflixlab.bribebank.core.model.AssignedReward
import com.homeflixlab.bribebank.core.model.BountyAssignment
import com.homeflixlab.bribebank.core.model.DenialReason
import com.homeflixlab.bribebank.core.model.HandledItem
import com.homeflixlab.bribebank.core.model.HandledOutcome
import com.homeflixlab.bribebank.core.model.User
import com.homeflixlab.bribebank.core.network.MediaUrls
import com.homeflixlab.bribebank.feature.home.HomeData
import com.homeflixlab.bribebank.feature.home.HomeFormat
import com.homeflixlab.bribebank.feature.home.LiveDot
import com.homeflixlab.bribebank.feature.home.LocalHome
import com.homeflixlab.bribebank.feature.home.TicketValue
import com.homeflixlab.bribebank.feature.home.homeContentPadding
import com.homeflixlab.bribebank.navigation.ParentProfileKey
import com.homeflixlab.bribebank.navigation.ParentReviewKey
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle

/** One thing waiting on a parent. */
sealed interface InboxEntry {
    val id: String
    val userId: String
    val at: Instant?

    data class Task(val task: BountyAssignment) : InboxEntry {
        override val id get() = task.id
        override val userId get() = task.userId
        override val at get() = task.completedAt
    }

    data class Claim(val reward: AssignedReward, val ticketCost: Int?) : InboxEntry {
        override val id get() = reward.id
        override val userId get() = reward.userId
        override val at get() = reward.claimedAt
    }
}

/** "all", "tasks", "rewards", or a kid's user id. */
object InboxFilter {
    const val ALL = "all"
    const val TASKS = "tasks"
    const val REWARDS = "rewards"

    /**
     * The inbox from the server (or, before it loads, from the lists), minus [hidden] items,
     * oldest first so nobody waits longest.
     */
    fun entries(data: HomeData, hidden: Set<String>): List<InboxEntry> {
        val inbox = data.inbox
        val tasks = (inbox?.tasks ?: data.toVerify).map(InboxEntry::Task)
        val claims = inbox?.claims?.map { InboxEntry.Claim(it.reward, it.ticketCost) }
            ?: data.claims.map { InboxEntry.Claim(it, null) }
        return (tasks + claims).filter { it.id !in hidden }.sortedBy { it.at ?: Instant.MAX }
    }

    fun apply(entries: List<InboxEntry>, filter: String): List<InboxEntry> = when (filter) {
        ALL -> entries
        TASKS -> entries.filterIsInstance<InboxEntry.Task>()
        REWARDS -> entries.filterIsInstance<InboxEntry.Claim>()
        else -> entries.filter { it.userId == filter }
    }
}

@Composable
internal fun ProfileButton() {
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
    val parent = LocalParent.current ?: return
    val ui by parent.ui.collectAsStateWithLifecycle()
    val data = home.data
    val colors = BribeBankTheme.colors
    val zone = remember { ZoneId.systemDefault() }
    val now = remember(data) { Instant.now() }
    val weekday = LocalDate.now(zone).dayOfWeek.getDisplayName(TextStyle.FULL, LocalConfiguration.current.locales[0])
    val all = InboxFilter.entries(data, ui.hidden)
    var filter by rememberSaveable { mutableStateOf(InboxFilter.ALL) }
    // A kid filter with nothing left for that kid falls back to everything.
    if (filter !in listOf(InboxFilter.ALL, InboxFilter.TASKS, InboxFilter.REWARDS) && all.none { it.userId == filter }) {
        filter = InboxFilter.ALL
    }
    val shown = InboxFilter.apply(all, filter)
    var sendingBack by remember { mutableStateOf<BountyAssignment?>(null) }
    val nameOf = { id: String -> data.members.firstOrNull { it.id == id }?.displayName ?: "your kid" }
    val columns = LocalWindowLayout.current.columns(minCell = 320.dp, maxColumns = 3)

    Box(Modifier.fillMaxSize()) {
        PullToRefreshBox(isRefreshing = home.ui.refreshing, onRefresh = home.actions.refresh, modifier = Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = homeContentPadding(maxWidth = ContentWidth.Wide)) {
                item {
                    BrandTopBar(
                        title = if (all.isEmpty()) "all caught up" else "${all.size} waiting on you",
                        overline = weekday,
                    ) {
                        LiveDot(home.ui.realtime)
                        ProfileButton()
                    }
                }
                if (all.isNotEmpty()) {
                    item { NotificationAskCard(isParent = true, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
                    item { FilterChips(all, data.members, filter) { filter = it } }
                }
                if (all.isEmpty()) {
                    item {
                        Text(
                            if (data.loading) "loading…" else "Nothing to check. Finished tasks and reward requests land here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                    }
                }
                gridItems(shown, columns, key = { it.id }, rowPadding = 5.dp) { entry, cellModifier ->
                    val kid = data.members.firstOrNull { it.id == entry.userId }
                    val kidName = kid?.displayName ?: "your kid"
                    val busy = entry.id in ui.busy
                    when (entry) {
                        is InboxEntry.Task -> {
                            val task = entry.task
                            val attempt = data.inbox?.previousAttempts?.get(task.id)
                            SwipeCard(
                                approveLabel = "Approve",
                                rejectLabel = "Send back",
                                onApprove = { parent.approveTask(task, kidName) },
                                onReject = { sendingBack = task },
                                modifier = cellModifier,
                            ) {
                                InboxCard(
                                    kid = kid,
                                    members = data.members,
                                    title = "$kidName · ${task.bounty?.title ?: "Task"}",
                                    subtitle = listOfNotNull(
                                        task.completedAt?.let { HomeFormat.timeAgo(it, now, zone) },
                                        if (attempt != null) "2nd try" else null,
                                    ).joinToString(" · "),
                                    points = HomeFormat.points(task),
                                    photoUrl = task.photoThumbUrl ?: task.photoUrl,
                                    showPhoto = task.bounty?.requiresPhoto == true || task.photoUrl != null,
                                    note = attempt?.let { "You sent it back: ${HomeFormat.denialReason(it.reason ?: DenialReason.UNKNOWN)}" },
                                    primary = HomeFormat.points(task)?.let { "Approve · $it" } ?: "Approve",
                                    secondary = "Send back",
                                    busy = busy,
                                    onOpen = { home.actions.navigate(ParentReviewKey(task.id)) },
                                    onPrimary = { parent.approveTask(task, kidName) },
                                    onSecondary = { sendingBack = task },
                                )
                            }
                        }
                        is InboxEntry.Claim -> {
                            val claim = entry.reward
                            SwipeCard(
                                approveLabel = "Approve",
                                rejectLabel = "Not now",
                                onApprove = { parent.approveClaim(claim, kidName) },
                                onReject = { parent.declineClaim(claim, kidName) },
                                modifier = cellModifier,
                            ) {
                                InboxCard(
                                    kid = kid,
                                    members = data.members,
                                    title = "$kidName wants ${claim.displayTitle}",
                                    subtitle = listOfNotNull(
                                        if (claim.isStorePurchase) "store" else "reward",
                                        claim.claimedAt?.let { HomeFormat.timeAgo(it, now, zone) },
                                    ).joinToString(" · "),
                                    points = null,
                                    photoUrl = null,
                                    showPhoto = false,
                                    note = entry.ticketCost?.let { cost ->
                                        val paid = TicketValue.format(cost, data.ticketRate)?.let { "$cost tickets ($it)" } ?: "$cost tickets"
                                        "Paid $paid. Not now gives them back."
                                    },
                                    primary = "Approve",
                                    secondary = "Not now",
                                    busy = busy,
                                    onOpen = null,
                                    onPrimary = { parent.approveClaim(claim, kidName) },
                                    onSecondary = { parent.declineClaim(claim, kidName) },
                                )
                            }
                        }
                    }
                }
                val handled = data.inbox?.handledToday.orEmpty()
                if (handled.isNotEmpty()) {
                    item { SectionHeader("Earlier today") }
                    gridItems(handled, columns, key = { "handled-${it.id}" }, rowPadding = 0.dp) { item, cellModifier ->
                        HandledRow(item, HomeFormat.timeAgo(item.at, now, zone), cellModifier)
                    }
                }
                item { Spacer(Modifier.height(72.dp)) }
            }
        }
        BrandFab(
            text = "Give",
            icon = Icons.Rounded.Add,
            onClick = { parent.openGive() },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(homeContentPadding(maxWidth = ContentWidth.Wide))
                .padding(end = 16.dp),
        )
    }

    sendingBack?.let { task ->
        SendBackSheet(
            title = task.bounty?.title ?: "Task",
            kidName = nameOf(task.userId),
            onSend = { reason, notes ->
                parent.sendBack(task, nameOf(task.userId), reason, notes)
                sendingBack = null
            },
            onDismiss = { sendingBack = null },
        )
    }
}

@Composable
private fun FilterChips(all: List<InboxEntry>, members: List<User>, filter: String, onSelect: (String) -> Unit) {
    val tasks = all.count { it is InboxEntry.Task }
    val claims = all.size - tasks
    val kids = members.filter { kid -> all.any { it.userId == kid.id } }
    val options = buildList {
        add(InboxFilter.ALL to "All ${all.size}")
        if (tasks > 0 && claims > 0) {
            add(InboxFilter.TASKS to "Tasks $tasks")
            add(InboxFilter.REWARDS to "Rewards $claims")
        }
        if (kids.size > 1) kids.forEach { add(it.id to it.displayName) }
    }
    if (options.size <= 1) return
    Row(
        Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (value, label) -> Chip(label, value == filter) { onSelect(value) } }
    }
}

@Composable
internal fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    val colors = BribeBankTheme.colors
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (on) colors.ink else colors.surfaceHigh,
        contentColor = if (on) colors.surface else colors.ink,
        modifier = Modifier.heightIn(min = 48.dp).semantics { selected = on },
    ) {
        Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 14.dp))
        }
    }
}

/**
 * Swipe right to approve, left for the other choice. TalkBack users get both as custom actions;
 * the card's own buttons do the same for everyone else.
 */
@Composable
private fun SwipeCard(
    approveLabel: String,
    rejectLabel: String,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = BribeBankTheme.colors
    val state = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()
    SwipeToDismissBox(
        state = state,
        modifier = modifier
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(approveLabel) { onApprove(); true },
                    CustomAccessibilityAction(rejectLabel) { onReject(); true },
                )
            },
        backgroundContent = {
            val direction = state.dismissDirection
            val approve = direction == SwipeToDismissBoxValue.StartToEnd
            val accent = if (approve) colors.win else colors.attention
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(MaterialTheme.shapes.extraLarge)
                    .background(if (direction == SwipeToDismissBoxValue.Settled) colors.background else accent.container)
                    .padding(horizontal = 24.dp),
                contentAlignment = if (approve) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                if (direction != SwipeToDismissBoxValue.Settled) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(if (approve) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.Undo, contentDescription = null, tint = accent.content)
                        Text(if (approve) approveLabel else rejectLabel, style = MaterialTheme.typography.titleMedium, color = accent.content)
                    }
                }
            }
        },
        onDismiss = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> onApprove()
                SwipeToDismissBoxValue.EndToStart -> onReject()
                SwipeToDismissBoxValue.Settled -> Unit
            }
            // Approving hides the card; sending back opens a sheet. Either way the card itself resets.
            scope.launch { state.reset() }
        },
    ) {
        content()
    }
}

@Composable
private fun InboxCard(
    kid: User?,
    members: List<User>,
    title: String,
    subtitle: String,
    points: String?,
    photoUrl: String?,
    showPhoto: Boolean,
    note: String?,
    primary: String,
    secondary: String,
    busy: Boolean,
    onOpen: (() -> Unit)?,
    onPrimary: () -> Unit,
    onSecondary: () -> Unit,
) {
    val colors = BribeBankTheme.colors
    BlockCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp), onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (kid != null) UserAvatar(kid.displayName, kid.avatarUrl, MemberColors.accentFor(kid, members, colors), size = 44.dp)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotEmpty()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.muted)
            }
            if (points != null) Text(points, style = BrandTextStyles.points)
        }
        if (showPhoto) {
            Box(
                Modifier
                    .padding(top = 12.dp)
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(colors.surfaceHigh)
                    .clearAndSetSemantics { contentDescription = if (photoUrl != null) "Photo proof. Open to see it full size" else "No photo yet" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Image, contentDescription = null, tint = colors.muted, modifier = Modifier.size(34.dp))
                MediaUrls.model(photoUrl)?.let { model ->
                    AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
        }
        if (note != null) {
            Text(note, style = MaterialTheme.typography.bodySmall, color = colors.muted, modifier = Modifier.padding(top = 10.dp))
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BrandButton(secondary, onClick = onSecondary, style = BrandButtonStyle.Outline, modifier = Modifier.weight(1f), enabled = !busy)
            BrandButton(primary, onClick = onPrimary, accent = colors.win, modifier = Modifier.weight(1.3f), loading = busy)
        }
    }
}

@Composable
private fun HandledRow(item: HandledItem, ago: String, modifier: Modifier = Modifier) {
    val colors = BribeBankTheme.colors
    val (verb, accent) = when (item.outcome) {
        HandledOutcome.APPROVED -> "approved" to colors.win
        HandledOutcome.SENT_BACK -> "sent back" to colors.attention
        HandledOutcome.DECLINED -> "said not now to" to Accent(colors.surfaceHigh, colors.ink)
        HandledOutcome.UNKNOWN -> "handled" to Accent(colors.surfaceHigh, colors.ink)
    }
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(36.dp).background(accent.container, CircleShape), contentAlignment = Alignment.Center) {
            if (item.emoji.isNotBlank()) Text(item.emoji, style = MaterialTheme.typography.titleSmall)
        }
        Column(Modifier.weight(1f)) {
            Text("${item.parentName} $verb ${item.kidName}'s ${item.title}", style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(ago, style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
        item.tickets?.let { Text("+$it", style = BrandTextStyles.points.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize)) }
    }
}

/** The send-back reasons as chips plus an optional note. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SendBackForm(
    kidName: String,
    reason: DenialReason?,
    notes: String,
    onReason: (DenialReason) -> Unit,
    onNotes: (String) -> Unit,
) {
    val colors = BribeBankTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("WHAT'S UP WITH IT?", style = BrandTextStyles.overline, color = colors.muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ParentCopy.REASONS.forEach { r -> Chip(ParentCopy.reason(r), r == reason) { onReason(r) } }
        }
        OutlinedTextField(
            value = notes,
            onValueChange = { if (it.length <= 300) onNotes(it) },
            label = { Text("Note for $kidName (optional)") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )
        if (reason == DenialReason.TOO_OLD_NO_LONGER_REQUIRED) {
            Text("This takes it off $kidName's list instead of asking for a redo.", style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SendBackSheet(title: String, kidName: String, onSend: (DenialReason, String?) -> Unit, onDismiss: () -> Unit) {
    val colors = BribeBankTheme.colors
    var reason by rememberSaveable { mutableStateOf<DenialReason?>(null) }
    var notes by rememberSaveable { mutableStateOf("") }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        contentColor = colors.ink,
    ) {
        Column(
            Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("send back · $title", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            SendBackForm(kidName, reason, notes, { reason = it }, { notes = it })
            BrandButton(
                if (reason == null) "Pick a reason" else "Send back to $kidName",
                onClick = { reason?.let { onSend(it, notes) } },
                modifier = Modifier.fillMaxWidth(),
                accent = colors.attention,
                enabled = reason != null,
            )
        }
    }
}
