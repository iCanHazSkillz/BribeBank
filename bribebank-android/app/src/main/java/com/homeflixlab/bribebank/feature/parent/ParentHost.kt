package com.homeflixlab.bribebank.feature.parent

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.PillTabs
import com.homeflixlab.bribebank.core.designsystem.component.UserAvatar
import com.homeflixlab.bribebank.core.designsystem.theme.Accent
import com.homeflixlab.bribebank.core.designsystem.theme.BrandTextStyles
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.designsystem.theme.MemberColors
import com.homeflixlab.bribebank.core.model.User
import com.homeflixlab.bribebank.feature.home.LocalHome

/** The parent's action holder, for the tab screens. Only provided when a parent is signed in. */
val LocalParent = staticCompositionLocalOf<ParentViewModel?> { null }

/** Wraps the parent shell: provides [ParentViewModel], sends its messages to the snackbar, shows the Give sheet. */
@Composable
fun ParentHost(onMessage: (String) -> Unit, content: @Composable () -> Unit) {
    val parent: ParentViewModel = hiltViewModel()
    val ui by parent.ui.collectAsStateWithLifecycle()
    LaunchedEffect(parent) { parent.messages.collect(onMessage) }
    // Text outside cards and sheets takes the theme's ink instead of the default black.
    CompositionLocalProvider(LocalParent provides parent, LocalContentColor provides BribeBankTheme.colors.ink) {
        content()
        ui.give?.let { request -> GiveSheet(request, ui.giving, onGive = parent::give, onDismiss = parent::closeGive) }
    }
}

private val QUICK_AMOUNTS = listOf(1, 5, 10, 25)

/**
 * Give tickets, a reward or a task: pick what, pick kids, confirm. Opens from the Give button,
 * a kid's page (kid chosen) or the library (template chosen).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GiveSheet(request: GiveRequest, giving: Boolean, onGive: (Gift, List<User>) -> Unit, onDismiss: () -> Unit) {
    val data = LocalHome.current.data
    val colors = BribeBankTheme.colors
    val kids = data.kids
    var kind by rememberSaveable { mutableStateOf(request.kind) }
    var amount by rememberSaveable { mutableIntStateOf(5) }
    var templateId by rememberSaveable { mutableStateOf(request.templateId) }
    var chosen by rememberSaveable { mutableStateOf(request.kidIds.ifEmpty { if (kids.size == 1) setOf(kids[0].id) else emptySet() }.toList()) }

    val gift: Gift? = when (kind) {
        GiftKind.TICKETS -> Gift.Tickets(amount)
        GiftKind.REWARD -> data.rewardTemplates.firstOrNull { it.id == templateId }?.let(Gift::Reward)
        GiftKind.TASK -> data.taskTemplates.firstOrNull { it.id == templateId }?.let(Gift::Task)
    }
    val picked = kids.filter { it.id in chosen }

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
            Text("give", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            PillTabs(
                listOf("Tickets", "Reward", "Task"),
                kind.ordinal,
                { index ->
                    val next = GiftKind.entries[index]
                    if (next != kind) templateId = null
                    kind = next
                },
            )
            when (kind) {
                GiftKind.TICKETS -> TicketPicker(amount) { amount = it }
                GiftKind.REWARD -> TemplatePicker(
                    rows = data.rewardTemplates.map { PickRow(it.id, it.emoji, it.title, it.description.takeIf { d -> d.isNotBlank() && !d.equals(it.title, ignoreCase = true) }) },
                    selected = templateId,
                    empty = "No rewards yet. Make some in Library.",
                    onSelect = { templateId = it },
                )
                GiftKind.TASK -> TemplatePicker(
                    rows = data.taskTemplates.map { PickRow(it.id, it.emoji, it.title, it.ticketReward?.let { p -> "+$p tickets" } ?: it.rewardValue) },
                    selected = templateId,
                    empty = "No tasks yet. Make some in Library.",
                    onSelect = { templateId = it },
                )
            }

            Text("TO", style = BrandTextStyles.overline, color = colors.muted)
            if (kids.isEmpty()) {
                Text("Add a kid first. Share your join code from the Kids tab.", style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                kids.forEach { kid ->
                    KidToggle(kid, MemberColors.accentFor(kid, data.members, colors), kid.id in chosen) { on ->
                        chosen = if (on) chosen + kid.id else chosen - kid.id
                    }
                }
            }

            BrandButton(
                text = when {
                    gift == null -> if (kind == GiftKind.TICKETS) "Give" else "Pick one above"
                    picked.isEmpty() -> "Pick who gets it"
                    gift is Gift.Task -> "Send ${ParentCopy.gift(gift)} to ${ParentCopy.names(picked.map(User::displayName))}"
                    else -> "Give ${ParentCopy.gift(gift)} to ${ParentCopy.names(picked.map(User::displayName))}"
                },
                onClick = { if (gift != null) onGive(gift, picked) },
                modifier = Modifier.fillMaxWidth(),
                accent = colors.win,
                enabled = gift != null && picked.isNotEmpty(),
                loading = giving,
            )
        }
    }
}

@Composable
private fun TicketPicker(amount: Int, onChange: (Int) -> Unit) {
    val colors = BribeBankTheme.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            RoundStep(Icons.Rounded.Remove, "Fewer tickets", enabled = amount > 1) { onChange((amount - 1).coerceAtLeast(1)) }
            Text(
                amount.toString(),
                style = MaterialTheme.typography.displayMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(120.dp),
            )
            RoundStep(Icons.Rounded.Add, "More tickets", enabled = amount < 999) { onChange((amount + 1).coerceAtMost(999)) }
        }
        Text("tickets", style = MaterialTheme.typography.labelMedium, color = colors.muted)
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QUICK_AMOUNTS.forEach { value ->
                val on = value == amount
                Surface(
                    onClick = { onChange(value) },
                    shape = CircleShape,
                    color = if (on) colors.ink else colors.surfaceHigh,
                    contentColor = if (on) colors.surface else colors.ink,
                    modifier = Modifier.heightIn(min = 48.dp).semantics { selected = on },
                ) {
                    Box(Modifier.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                        Text("$value", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 14.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundStep(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = BribeBankTheme.colors
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = colors.surfaceHigh,
        contentColor = if (enabled) colors.ink else colors.muted,
        modifier = Modifier.size(52.dp),
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = label) }
    }
}

private data class PickRow(val id: String, val emoji: String, val title: String, val subtitle: String?)

/** The list to pick from; once one is chosen (or it came chosen), just that one and "pick another". */
@Composable
private fun TemplatePicker(rows: List<PickRow>, selected: String?, empty: String, onSelect: (String) -> Unit) {
    val colors = BribeBankTheme.colors
    if (rows.isEmpty()) {
        Text(empty, style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        return
    }
    var browsing by rememberSaveable { mutableStateOf(selected == null) }
    val chosen = rows.filter { it.id == selected }
    val collapsed = !browsing && chosen.isNotEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        (if (collapsed) chosen else rows).forEach { row ->
            val on = row.id == selected
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .border(2.dp, if (on) colors.ink else colors.line, RoundedCornerShape(18.dp))
                    .background(if (on) colors.surfaceHigh else colors.surface, RoundedCornerShape(18.dp))
                    .selectable(selected = on, role = Role.RadioButton) { onSelect(row.id); browsing = false }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (row.emoji.isNotBlank()) Text(row.emoji, style = MaterialTheme.typography.titleLarge)
                Column(Modifier.weight(1f)) {
                    Text(row.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    row.subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                if (on) Icon(Icons.Rounded.Check, contentDescription = null)
            }
        }
        if (collapsed) {
            TextButton(onClick = { browsing = true }, modifier = Modifier.align(Alignment.End)) { Text("Pick another") }
        }
    }
}

@Composable
private fun KidToggle(kid: User, accent: Accent, on: Boolean, onChange: (Boolean) -> Unit) {
    val colors = BribeBankTheme.colors
    Column(
        Modifier
            .toggleable(value = on, role = Role.Checkbox, onValueChange = onChange)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            UserAvatar(kid.displayName, kid.avatarUrl, accent, size = 56.dp, ring = if (on) colors.ink else null)
            if (on) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .size(22.dp)
                        .background(colors.ink, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.surface, modifier = Modifier.size(14.dp)) }
            }
        }
        Text(kid.displayName, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
    }
}
