package com.homeflixlab.bribebank.feature.parent

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.UserAvatar
import com.homeflixlab.bribebank.core.designsystem.component.cardPattern
import com.homeflixlab.bribebank.core.designsystem.theme.Accent
import com.homeflixlab.bribebank.core.designsystem.theme.BrandTextStyles
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.designsystem.theme.CardPattern
import com.homeflixlab.bribebank.core.designsystem.theme.CardStyle
import com.homeflixlab.bribebank.core.model.User
import com.homeflixlab.bribebank.feature.home.TicketValue

/** What a kid card shows besides the kid: worked out by the Kids tab from the family data. */
data class KidCardInfo(
    val toDo: Int,
    val waiting: Int,
    val streak: Int,
    /** "Saving for Movie night · 5 to go", or null with no goal. */
    val goal: String?,
)

/**
 * The M14 "player card" on the Kids tab: the kid's colour and pattern in a band, their photo
 * overlapping it, then tickets (with their money value), streak and to-dos, and a quick Give.
 */
@Composable
fun KidCard(
    kid: User,
    accent: Accent,
    pattern: CardPattern,
    info: KidCardInfo,
    rate: Int?,
    onOpen: () -> Unit,
    onGive: (Int) -> Unit,
) {
    val colors = BribeBankTheme.colors
    var amount by rememberSaveable(kid.id) { mutableIntStateOf(5) }
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(32.dp),
        color = colors.surface,
        contentColor = colors.ink,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth(),
    ) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(76.dp)
                    .background(accent.container)
                    .cardPattern(pattern, accent.content, alpha = 0.14f),
            ) {
                if (info.waiting > 0) {
                    Row(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(14.dp)
                            .background(colors.ink, CircleShape)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = colors.surface, modifier = Modifier.size(14.dp))
                        Text("${info.waiting} waiting", style = MaterialTheme.typography.labelMedium, color = colors.surface)
                    }
                }
            }
            Column(Modifier.pullUp(40.dp).padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    RingedAvatar(kid, accent, size = 80.dp, ring = colors.surface)
                    Column(Modifier.weight(1f).padding(bottom = 6.dp)) {
                        Text(kid.displayName, style = MaterialTheme.typography.headlineSmall)
                        Text(info.goal ?: "No savings goal yet", style = MaterialTheme.typography.labelMedium, color = colors.muted)
                    }
                }
                Row(Modifier.padding(top = 12.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile(
                        kid.ticketBalance.toString(),
                        TicketValue.format(kid.ticketBalance, rate)?.let { "tickets · $it" } ?: "tickets",
                        Modifier.weight(1f),
                    )
                    StatTile(if (info.streak > 0) info.streak.toString() else "–", "day streak", Modifier.weight(1f))
                    StatTile(info.toDo.toString(), "to do", Modifier.weight(1f))
                }
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RoundButton(Icons.Rounded.Remove, "Fewer tickets for ${kid.displayName}") { amount = (amount - 1).coerceAtLeast(1) }
                    Text(amount.toString(), style = BrandTextStyles.points, modifier = Modifier.width(36.dp), textAlign = TextAlign.Center)
                    RoundButton(Icons.Rounded.Add, "More tickets for ${kid.displayName}") { amount = (amount + 1).coerceAtMost(999) }
                    val worth = TicketValue.format(amount, rate)
                    BrandButton(
                        if (worth != null) "Give $amount · $worth" else "Give $amount",
                        onClick = { onGive(amount) },
                        accent = colors.action,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** The kid's photo (or initial) with a solid ring, so it reads over the patterned band. */
@Composable
fun RingedAvatar(kid: User, accent: Accent, size: Dp, ring: androidx.compose.ui.graphics.Color) {
    Box(Modifier.background(ring, CircleShape).padding(4.dp)) {
        UserAvatar(kid.displayName, kid.avatarUrl, accent, size = size)
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    val colors = BribeBankTheme.colors
    Column(modifier.fillMaxHeight().background(colors.surfaceHigh, RoundedCornerShape(18.dp)).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(value, style = BrandTextStyles.points.copy(fontSize = MaterialTheme.typography.headlineSmall.fontSize))
        Text(label, style = MaterialTheme.typography.labelMedium, color = colors.muted, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val colors = BribeBankTheme.colors
    Surface(onClick = onClick, shape = CircleShape, color = colors.surfaceHigh, contentColor = colors.ink, modifier = Modifier.size(44.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = label, modifier = Modifier.size(18.dp)) }
    }
}

/** Lays the content out [by] higher than it would sit, taking that much less room (the avatar overlap). */
private fun Modifier.pullUp(by: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val dy = by.roundToPx()
    layout(placeable.width, (placeable.height - dy).coerceAtLeast(0)) { placeable.place(0, -dy) }
}

/**
 * A parent picks a kid's card style: eight colour + pattern presets, or back to the kid's
 * default colour. Applied on Done.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardStyleSheet(kid: User, defaultAccent: Accent, onDone: (CardStyle?) -> Unit, onDismiss: () -> Unit) {
    val colors = BribeBankTheme.colors
    var chosen by rememberSaveable(kid.id) { mutableStateOf(CardStyle.byId(kid.cardStyle)) }
    val accent = chosen?.accent ?: defaultAccent
    val pattern = chosen?.pattern ?: CardPattern.PLAIN
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = colors.surface) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text("${kid.displayName}'s card", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Shows on the Kids tab and at the top of ${kid.displayName}'s page.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
                modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(accent.container)
                    .cardPattern(pattern, accent.content)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RingedAvatar(kid, accent, size = 44.dp, ring = colors.surface)
                Text(kid.displayName, style = MaterialTheme.typography.titleLarge, color = accent.content, modifier = Modifier.weight(1f))
                Text(kid.ticketBalance.toString(), style = BrandTextStyles.points, color = accent.content)
            }
            CardStyle.entries.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    row.forEach { style -> Swatch(style, selected = style == chosen) { chosen = style } }
                }
            }
            if (chosen != null) {
                TextButton(onClick = { chosen = null }, modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp)) {
                    Text("Use ${kid.displayName}'s own colour", color = colors.ink)
                }
            }
            Spacer(Modifier.height(12.dp))
            BrandButton("Done", onClick = { onDone(chosen) }, accent = colors.action, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Swatch(style: CardStyle, selected: Boolean, onClick: () -> Unit) {
    val colors = BribeBankTheme.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(76.dp)) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(22.dp),
            color = style.accent.container,
            modifier = Modifier
                .size(68.dp)
                .then(if (selected) Modifier.border(3.dp, colors.ink, RoundedCornerShape(22.dp)) else Modifier)
                .semantics { contentDescription = "${style.label} card"; this.selected = selected },
        ) {
            Box(Modifier.cardPattern(style.pattern, style.accent.content, alpha = 0.16f), contentAlignment = Alignment.TopEnd) {
                if (selected) {
                    Box(Modifier.padding(6.dp).size(22.dp).background(colors.ink, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.surface, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
        Text(style.label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp).clearAndSetSemantics {})
    }
}
