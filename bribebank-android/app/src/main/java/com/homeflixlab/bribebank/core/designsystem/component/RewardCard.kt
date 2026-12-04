package com.homeflixlab.bribebank.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.homeflixlab.bribebank.core.designsystem.theme.Accent
import com.homeflixlab.bribebank.core.designsystem.theme.BrandTextStyles
import kotlin.math.abs

/**
 * A reward drawn as the thing itself: a coupon with a torn-off stub holding its emoji, notches
 * at the perforation, and a big faint copy of the emoji in the corner. Each reward keeps its own
 * color and one of a few background patterns (picked from [seed]), so no two look alike.
 */
@Composable
fun RewardCard(
    title: String,
    emoji: String,
    label: String,
    accent: Accent,
    seed: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    onClick: (() -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val ink = accent.content
    val pattern = RewardPattern.entries[abs(seed.hashCode()) % RewardPattern.entries.size]
    val shape = TicketShape(stub = StubWidth, notch = 11.dp, corner = 24.dp)
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 104.dp)
            .clip(shape)
            .background(accent.container)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .drawBehind {
                drawPattern(pattern, ink.copy(alpha = 0.08f))
                val x = if (layoutDirection == LayoutDirection.Ltr) StubWidth.toPx() else size.width - StubWidth.toPx()
                drawLine(
                    ink.copy(alpha = 0.35f),
                    Offset(x, 14.dp.toPx()),
                    Offset(x, size.height - 14.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())),
                )
            },
    ) {
        // The keepsake: a huge, faint, tilted copy of the emoji peeking from the corner.
        Text(
            emoji,
            fontSize = 112.sp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 22.dp, y = 30.dp)
                .graphicsLayer { alpha = 0.16f; rotationZ = -14f }
                .clearAndSetSemantics { },
        )
        Row(Modifier.height(IntrinsicSize.Min).fillMaxWidth()) {
            Box(Modifier.width(StubWidth).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Text(emoji, fontSize = 38.sp, modifier = Modifier.clearAndSetSemantics { })
            }
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)
                    .semantics(mergeDescendants = true) { },
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(label.uppercase(), style = BrandTextStyles.overline, color = ink.copy(alpha = 0.75f))
                Text(title, style = MaterialTheme.typography.titleLarge, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!description.isNullOrBlank() && !description.trim().equals(title.trim(), ignoreCase = true)) {
                    Text(description, style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.8f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (actions != null) {
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
                }
            }
        }
    }
}

private val StubWidth = 84.dp

private enum class RewardPattern { STRIPES, DOTS, RINGS, PLAIN }

private fun DrawScope.drawPattern(pattern: RewardPattern, color: androidx.compose.ui.graphics.Color) {
    val step = 18.dp.toPx()
    when (pattern) {
        RewardPattern.STRIPES -> {
            var x = -size.height
            while (x < size.width) {
                drawLine(color, Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = 5.dp.toPx())
                x += step
            }
        }
        RewardPattern.DOTS -> {
            var y = step / 2
            var row = 0
            while (y < size.height) {
                var x = if (row % 2 == 0) step / 2 else step
                while (x < size.width) {
                    drawCircle(color, radius = 2.5.dp.toPx(), center = Offset(x, y))
                    x += step
                }
                y += step
                row++
            }
        }
        RewardPattern.RINGS -> {
            val center = Offset(size.width, 0f)
            var r = step
            while (r < size.width * 1.2f) {
                drawCircle(color, radius = r, center = center, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                r += step * 1.4f
            }
        }
        RewardPattern.PLAIN -> Unit
    }
}

/** Rounded rectangle with half-circle notches top and bottom where the stub tears off. */
private class TicketShape(private val stub: Dp, private val notch: Dp, private val corner: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val body = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(corner.toPx()))) }
        val x = if (layoutDirection == LayoutDirection.Ltr) stub.toPx() else size.width - stub.toPx()
        val r = notch.toPx()
        val holes = Path().apply {
            addOval(androidx.compose.ui.geometry.Rect(Offset(x, 0f), r))
            addOval(androidx.compose.ui.geometry.Rect(Offset(x, size.height), r))
        }
        Outline.Generic(Path.combine(PathOperation.Difference, body, holes))
    }
}
