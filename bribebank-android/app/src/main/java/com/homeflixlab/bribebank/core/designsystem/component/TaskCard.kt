package com.homeflixlab.bribebank.core.designsystem.component

import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.homeflixlab.bribebank.core.designsystem.theme.Accent
import com.homeflixlab.bribebank.core.designsystem.theme.BrandTextStyles

/**
 * A task drawn as a page from a to-do pad: ruled lines with a margin rule, a tick box holding
 * the emoji, and the payout as a rubber stamp. The chips along the bottom say how it works
 * (repeats, deadline, photo, first to grab it). The companion to the reward coupon: same colors,
 * different object.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskCard(
    title: String,
    emoji: String,
    label: String,
    accent: Accent,
    modifier: Modifier = Modifier,
    /** "+5", or null for a task that pays something other than tickets. */
    points: String? = null,
    chips: List<String> = emptyList(),
    /** A line under the title: when it's due, why it came back. */
    subtitle: String? = null,
    /** Draws attention (a redo, a deadline close by): a ring around the card and a bold subtitle. */
    outline: Color? = null,
    onClick: (() -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val ink = accent.content
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 104.dp)
            .clip(shape)
            .background(accent.container)
            .then(if (outline != null) Modifier.border(3.dp, outline, shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .drawBehind {
                // Ruled paper: faint lines every 22 dp, and a margin rule beside the tick box.
                val step = 22.dp.toPx()
                var y = 40.dp.toPx()
                while (y < size.height) {
                    drawLine(ink.copy(alpha = 0.08f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5.dp.toPx())
                    y += step
                }
                val x = if (layoutDirection == LayoutDirection.Ltr) MarginX.toPx() else size.width - MarginX.toPx()
                drawLine(ink.copy(alpha = 0.22f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
                // Binding holes along the top edge.
                var hx = 24.dp.toPx()
                while (hx < size.width - 12.dp.toPx()) {
                    drawCircle(ink.copy(alpha = 0.16f), radius = 3.dp.toPx(), center = Offset(hx, 9.dp.toPx()))
                    hx += 18.dp.toPx()
                }
            },
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 22.dp, bottom = 14.dp)) {
            // The tick box.
            Box(
                Modifier
                    .size(48.dp)
                    .border(2.5.dp, ink.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .clearAndSetSemantics { },
                contentAlignment = Alignment.Center,
            ) {
                Text(emoji.ifBlank { "✓" }, fontSize = 24.sp)
            }
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 22.dp)
                    .semantics(mergeDescendants = true) { },
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(label.uppercase(), style = BrandTextStyles.overline, color = ink.copy(alpha = 0.75f))
                Text(title, style = MaterialTheme.typography.titleLarge, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (outline != null) FontWeight.Bold else null),
                        color = ink.copy(alpha = if (outline != null) 1f else 0.8f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (chips.isNotEmpty()) {
                    FlowRow(
                        Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        chips.forEach { chip ->
                            Text(
                                chip,
                                style = MaterialTheme.typography.labelSmall,
                                color = ink,
                                modifier = Modifier
                                    .background(ink.copy(alpha = 0.10f), CircleShape)
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                if (actions != null) {
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
                }
            }
            if (points != null) PayStamp(points, accent)
        }
    }
}

/** The payout, inked on like a rubber stamp: a tilted double ring. */
@Composable
private fun PayStamp(points: String, accent: Accent) {
    val ink = accent.content
    // Large text grows the stamp (up to 1.4x) and the text inside stops there, so it always fits.
    val density = LocalDensity.current
    val scale = density.fontScale.coerceAtMost(MAX_STAMP_SCALE)
    Box(
        Modifier
            .padding(start = 8.dp)
            .size(64.dp * scale)
            .rotate(-10f)
            .drawBehind {
                drawCircle(ink.copy(alpha = 0.7f), style = Stroke(2.5.dp.toPx()))
                drawCircle(
                    ink.copy(alpha = 0.5f),
                    radius = size.minDimension / 2 - 5.dp.toPx(),
                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalDensity provides Density(density.density, scale)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(points, style = BrandTextStyles.points.copy(fontSize = 20.sp, lineHeight = 20.sp), color = ink)
                Text("TICKETS", style = BrandTextStyles.overline.copy(fontSize = 8.sp, lineHeight = 9.sp), color = ink.copy(alpha = 0.8f))
            }
        }
    }
}

private const val MAX_STAMP_SCALE = 1.4f

private val MarginX = 76.dp
