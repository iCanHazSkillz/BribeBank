package com.homeflixlab.bribebank.feature.parent

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.BrandButtonStyle
import com.homeflixlab.bribebank.core.designsystem.component.RewardCard
import com.homeflixlab.bribebank.core.designsystem.component.TagButton
import com.homeflixlab.bribebank.core.designsystem.component.TaskCard
import com.homeflixlab.bribebank.core.designsystem.theme.Accent
import com.homeflixlab.bribebank.core.designsystem.theme.BrandTextStyles
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.designsystem.theme.MemberColors
import com.homeflixlab.bribebank.core.model.BountyTemplate
import com.homeflixlab.bribebank.core.model.RewardTemplate
import com.homeflixlab.bribebank.core.model.User
import com.homeflixlab.bribebank.feature.home.HomeFormat
import com.homeflixlab.bribebank.feature.home.LocalHome

// ---- The cards, the same everywhere a template shows ----------------------------------------

@Composable
fun RewardTemplateCard(
    reward: RewardTemplate,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    actions: (@Composable androidx.compose.foundation.layout.RowScope.() -> Unit)? = null,
) {
    RewardCard(
        title = reward.title,
        emoji = reward.emoji,
        label = MemberColors.rewardLabel(reward.type, reward.themeColor),
        accent = MemberColors.accentForReward(reward.themeColor, reward.title),
        seed = reward.id,
        description = reward.description,
        modifier = modifier,
        onClick = onClick,
        actions = actions,
    )
}

@Composable
fun TaskTemplateCard(
    task: BountyTemplate,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    actions: (@Composable androidx.compose.foundation.layout.RowScope.() -> Unit)? = null,
) {
    TaskCard(
        title = task.title,
        emoji = task.emoji,
        label = TaskCopy.label(task),
        accent = MemberColors.accentForReward(task.themeColor, task.title),
        points = task.ticketReward?.let { "+$it" },
        chips = TaskCopy.chips(task),
        modifier = modifier,
        onClick = onClick,
        actions = actions,
    )
}

/** Wording on task cards, kept here so it can be unit tested. */
object TaskCopy {
    fun label(task: BountyTemplate): String = when {
        task.recurrence != null -> "repeats ${HomeFormat.cadence(task.recurrence.cadence)}"
        task.isFcfs -> "first come, first served"
        else -> "task"
    }

    fun chips(task: BountyTemplate): List<String> = buildList {
        task.deadlineHours?.let { add("${it}h to finish") }
        if (task.requiresPhoto) add("📷 photo")
        if (task.recurrence != null && task.isFcfs) add("first to grab it")
        if (task.streakEnabled && task.streakMilestones.isNotEmpty()) add("🔥 streak bonus")
        if (task.ticketReward == null && task.rewardValue.isNotBlank()) add("earns: ${task.rewardValue}")
    }
}

// ---- The stack ------------------------------------------------------------------------------

/**
 * The rewards or tasks about to be given, as their cards. Swipe one away (or use its remove
 * action) to drop it; "Add another" opens the list, which stays open to stack as many as wanted.
 * The list starts with "New reward" / "New task" ([onCreate]), then the library's.
 */
@Composable
fun GiftStack(kind: GiftKind, chosen: List<String>, onCreate: () -> Unit, onChange: (List<String>) -> Unit) {
    val data = LocalHome.current.data
    val colors = BribeBankTheme.colors
    val all: List<Pair<String, String>> = when (kind) {
        GiftKind.REWARD -> data.rewardTemplates.map { it.id to it.title }
        GiftKind.TASK -> data.taskTemplates.map { it.id to it.title }
        GiftKind.TICKETS -> emptyList()
    }
    val noun = if (kind == GiftKind.TASK) "task" else "reward"
    if (all.isEmpty()) {
        CreateRow(noun, onCreate)
        Text("No ${noun}s in the library yet.", style = MaterialTheme.typography.bodySmall, color = colors.muted)
        return
    }
    var browsing by rememberSaveable(kind) { mutableStateOf(chosen.isEmpty()) }
    val stillChosen = chosen.filter { id -> all.any { it.first == id } }

    Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        stillChosen.forEach { id ->
            key(id) {
                SwipeAway(
                    label = "Remove ${all.first { it.first == id }.second}",
                    onRemove = { onChange(chosen - id).also { if (chosen.size == 1) browsing = true } },
                ) { card ->
                    GiftCard(kind, id, card)
                }
            }
        }
        if (stillChosen.size > 1) {
            Text("swipe a card away to drop it", style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
        if (browsing) {
            val left = all.filter { it.first !in chosen }
            if (stillChosen.isNotEmpty()) {
                Text("ADD ANOTHER", style = BrandTextStyles.overline, color = colors.muted)
            }
            CreateRow(noun, onCreate)
            // The list stays open after a pick, so several can be stacked in a row.
            left.forEach { (id, _) ->
                PickRow(kind, id) { onChange(chosen + id) }
            }
            if (left.isEmpty()) Text("That's all of them.", style = MaterialTheme.typography.bodySmall, color = colors.muted)
        } else {
            BrandButton(
                "Add another $noun",
                onClick = { browsing = true },
                style = BrandButtonStyle.Secondary,
                icon = Icons.Rounded.Add,
                enabled = all.size > stillChosen.size,
            )
        }
    }
}

@Composable
private fun GiftCard(kind: GiftKind, id: String, remove: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val data = LocalHome.current.data
    when (kind) {
        GiftKind.REWARD -> data.rewardTemplates.firstOrNull { it.id == id }?.let { RewardTemplateCard(it, actions = remove) }
        GiftKind.TASK -> data.taskTemplates.firstOrNull { it.id == id }?.let { TaskTemplateCard(it, actions = remove) }
        GiftKind.TICKETS -> Unit
    }
}

/** A compact row to add one more: emoji, title, and what it is. */
@Composable
private fun PickRow(kind: GiftKind, id: String, onPick: () -> Unit) {
    val data = LocalHome.current.data
    val colors = BribeBankTheme.colors
    val (emoji, title, sub, accent) = when (kind) {
        GiftKind.REWARD -> data.rewardTemplates.first { it.id == id }.let {
            Quad(it.emoji, it.title, MemberColors.rewardLabel(it.type, it.themeColor), MemberColors.accentForReward(it.themeColor, it.title))
        }
        else -> data.taskTemplates.first { it.id == id }.let {
            Quad(it.emoji, it.title, listOfNotNull(it.ticketReward?.let { p -> "+$p tickets" }, TaskCopy.label(it)).joinToString(" · "), MemberColors.accentForReward(it.themeColor, it.title))
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .border(2.dp, colors.line, RoundedCornerShape(18.dp))
            .selectable(selected = false, role = Role.Button, onClick = onPick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.background(accent.container, RoundedCornerShape(12.dp)).padding(8.dp)) {
            Text(emoji.ifBlank { "•" }, style = MaterialTheme.typography.titleMedium)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.muted)
    }
}

/** First in the list: make a new one, then come back to this sheet with it picked. */
@Composable
private fun CreateRow(noun: String, onCreate: () -> Unit) {
    val colors = BribeBankTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .border(2.dp, colors.ink, RoundedCornerShape(18.dp))
            .selectable(selected = false, role = Role.Button, onClick = onCreate)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.background(colors.win.container, RoundedCornerShape(12.dp)).padding(8.dp)) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.win.content)
        }
        Column(Modifier.weight(1f)) {
            Text("New $noun", style = MaterialTheme.typography.titleSmall)
            Text("Make one, then give it", style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
    }
}

private data class Quad(val emoji: String, val title: String, val sub: String, val accent: Accent)

/** Swipe either way to remove; the card also gets a small remove button and a TalkBack action. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeAway(label: String, onRemove: () -> Unit, content: @Composable (remove: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) -> Unit) {
    val colors = BribeBankTheme.colors
    val state = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = state,
        modifier = Modifier.semantics { customActions = listOf(CustomAccessibilityAction(label) { onRemove(); true }) },
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (state.dismissDirection == SwipeToDismissBoxValue.Settled) colors.surface else colors.dangerContainer.container)
                    .padding(horizontal = 24.dp),
                contentAlignment = if (state.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                if (state.dismissDirection != SwipeToDismissBoxValue.Settled) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, tint = colors.dangerContainer.content)
                }
            }
        },
        onDismiss = { onRemove() },
    ) {
        content {
            TagButton("remove", Accent(colors.surface.copy(alpha = 0.85f), colors.ink), onRemove)
        }
    }
}

// ---- Assign from the Library ----------------------------------------------------------------

/**
 * Library "Assign": only rewards (or only tasks), starting with the one tapped. Stack more with
 * "Add another", swipe to drop, pick kids, give. No tickets tab, so it can't drift elsewhere.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssignSheet(
    request: GiveRequest,
    onGive: (List<Gift>, List<User>) -> Unit,
    onCreate: (GiftKind, List<String>, List<String>, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val data = LocalHome.current.data
    val colors = BribeBankTheme.colors
    val kids = data.kids
    var chosen by rememberSaveable { mutableStateOf(request.templateIds) }
    var kidIds by rememberSaveable { mutableStateOf(request.kidIds.ifEmpty { if (kids.size == 1) setOf(kids[0].id) else emptySet() }.toList()) }
    val gifts = giftsFor(request.kind, chosen)
    val picked = kids.filter { it.id in kidIds }
    val noun = if (request.kind == GiftKind.TASK) "task" else "reward"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        contentColor = colors.ink,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (request.kind == GiftKind.TASK) "assign tasks" else "give rewards",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                Icon(Icons.Rounded.Close, contentDescription = "Close", modifier = Modifier.clip(RoundedCornerShape(12.dp)).selectable(false, onClick = onDismiss).padding(8.dp))
            }
            GiftStack(request.kind, chosen, onCreate = { onCreate(request.kind, kidIds, chosen, true) }) { chosen = it }

            Text("TO", style = BrandTextStyles.overline, color = colors.muted)
            KidPicker(kids, kidIds) { kidIds = it }

            BrandButton(
                text = when {
                    gifts.isEmpty() -> "Add a $noun above"
                    picked.isEmpty() -> "Pick who gets ${if (gifts.size == 1) "it" else "them"}"
                    else -> ParentCopy.giveButton(gifts, picked.map(User::displayName))
                },
                onClick = { onGive(gifts, picked) },
                modifier = Modifier.fillMaxWidth(),
                accent = colors.win,
                enabled = gifts.isNotEmpty() && picked.isNotEmpty(),
            )
        }
    }
}

@Composable
fun giftsFor(kind: GiftKind, ids: List<String>): List<Gift> {
    val data = LocalHome.current.data
    return when (kind) {
        GiftKind.REWARD -> ids.mapNotNull { id -> data.rewardTemplates.firstOrNull { it.id == id }?.let(Gift::Reward) }
        GiftKind.TASK -> ids.mapNotNull { id -> data.taskTemplates.firstOrNull { it.id == id }?.let(Gift::Task) }
        GiftKind.TICKETS -> emptyList()
    }
}

@Composable
fun KidPicker(kids: List<User>, chosen: List<String>, onChange: (List<String>) -> Unit) {
    val data = LocalHome.current.data
    val colors = BribeBankTheme.colors
    if (kids.isEmpty()) {
        Text("Add a kid first, from the Kids tab.", style = MaterialTheme.typography.bodyMedium, color = colors.muted)
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        kids.forEach { kid ->
            KidToggle(kid, MemberColors.accentFor(kid, data.members, colors), kid.id in chosen) { on ->
                onChange(if (on) chosen + kid.id else chosen - kid.id)
            }
        }
    }
}
