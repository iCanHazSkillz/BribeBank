package com.homeflixlab.bribebank.core.designsystem.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.homeflixlab.bribebank.core.designsystem.theme.Accent
import com.homeflixlab.bribebank.core.designsystem.theme.BrandTextStyles
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme

/**
 * A rounded color block, the main v2 container. [accent] null = a plain surface card.
 * Clickable when [onClick] is set.
 */
@Composable
fun BlockCard(
    modifier: Modifier = Modifier,
    accent: Accent? = null,
    onClick: (() -> Unit)? = null,
    shape: Shape = MaterialTheme.shapes.extraLarge,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = BribeBankTheme.colors
    val container = accent?.container ?: colors.surface
    val contentColor = accent?.content ?: colors.ink
    val body: @Composable () -> Unit = { Column(Modifier.padding(contentPadding), content = content) }
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier, shape = shape, color = container, contentColor = contentColor, content = body)
    } else {
        Surface(modifier = modifier, shape = shape, color = container, contentColor = contentColor, content = body)
    }
}

/** A tilted pill ("+10 today", "top earner"). Decorative tilt; the text stays readable. */
@Composable
fun Sticker(
    text: String,
    accent: Accent,
    modifier: Modifier = Modifier,
    rotation: Float = 6f,
) {
    Text(
        text = text,
        style = BrandTextStyles.points.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
        color = accent.content,
        maxLines = 1,
        modifier = modifier
            .rotate(rotation)
            .background(accent.container, CircleShape)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    )
}

/** Ticket count pill: "🎟 35". */
@Composable
fun TicketChip(count: Int, modifier: Modifier = Modifier, accent: Accent = BribeBankTheme.colors.hero) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(accent.container)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .clearAndSetSemantics { contentDescription = "$count tickets" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Rounded.ConfirmationNumber, contentDescription = null, tint = accent.content, modifier = Modifier.size(18.dp))
        // Rolls down (spending) or up (earning) when the count changes.
        val reduceMotion = BribeBankTheme.reduceMotion
        AnimatedContent(
            targetState = count,
            transitionSpec = {
                val down = targetState < initialState
                if (reduceMotion) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else {
                    (slideInVertically { if (down) -it else it } + fadeIn()) togetherWith
                        (slideOutVertically { if (down) it else -it } + fadeOut())
                }
            },
            label = "tickets",
        ) { value ->
            Text(value.toString(), style = BrandTextStyles.points.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize), color = accent.content)
        }
    }
}

/** Rounded progress bar; animates unless the user turned animations off. */
@Composable
fun BrandProgressBar(
    fraction: Float,
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
) {
    val target = fraction.coerceIn(0f, 1f)
    val reduceMotion = BribeBankTheme.reduceMotion
    val animated by animateFloatAsState(target, animationSpec = tween(if (reduceMotion) 0 else 600), label = "progress")
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(trackColor)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(target, 0f..1f) },
    ) {
        Box(
            Modifier
                .fillMaxWidth(animated)
                .height(height)
                .clip(CircleShape)
                .background(color),
        )
    }
}

/** Segments for a streak: [filled] of [total] days lit. */
@Composable
fun StreakStrip(
    filled: Int,
    total: Int,
    modifier: Modifier = Modifier,
    color: Color = BribeBankTheme.colors.streak.container,
    trackColor: Color = BribeBankTheme.colors.line,
) {
    Row(
        modifier.clearAndSetSemantics { contentDescription = "$filled of $total days" },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repeat(total) { index ->
            Box(
                Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(if (index < filled) color else trackColor),
            )
        }
    }
}

/** Streak card: tilted flame tile, title, strip and the bonus hint. */
@Composable
fun StreakCard(
    title: String,
    filled: Int,
    total: Int,
    modifier: Modifier = Modifier,
    bonusHint: String? = null,
    tall: Boolean = false,
) {
    val colors = BribeBankTheme.colors
    if (tall) {
        // Beside the balance on wide screens: as tall as the balance card, so stacked and centred.
        BlockCard(modifier = modifier, shape = MaterialTheme.shapes.large, contentPadding = PaddingValues(20.dp)) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            ) {
                Box(
                    Modifier
                        .size(64.dp)
                        .rotate(-6f)
                        .background(colors.streak.container, RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = colors.streak.content, modifier = Modifier.size(34.dp))
                }
                Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                StreakStrip(filled = filled.coerceAtMost(total), total = total)
                if (bonusHint != null) {
                    Text(bonusHint.replace('\n', ' '), style = MaterialTheme.typography.labelLarge, color = colors.muted)
                }
            }
        }
        return
    }
    BlockCard(modifier = modifier, shape = MaterialTheme.shapes.large, contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                Modifier
                    .size(44.dp)
                    .rotate(-6f)
                    .background(colors.streak.container, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = colors.streak.content)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                StreakStrip(filled = filled.coerceAtMost(total), total = total)
            }
            if (bonusHint != null) {
                Text(bonusHint, style = MaterialTheme.typography.labelMedium, color = colors.muted)
            }
        }
    }
}

/** "on your list" + optional trailing note, as a heading. */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 20.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            color = BribeBankTheme.colors.ink,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (trailing != null) {
            Text(trailing, style = MaterialTheme.typography.bodySmall, color = BribeBankTheme.colors.muted)
        }
    }
}

/** Progress toward a store item the kid saved for. */
data class GoalProgress(val title: String, val cost: Int, val balance: Int) {
    val remaining: Int get() = (cost - balance).coerceAtLeast(0)
    val fraction: Float get() = if (cost <= 0) 1f else (balance.toFloat() / cost).coerceIn(0f, 1f)
    val reached: Boolean get() = remaining == 0
}

/**
 * The ticket balance hero block: label, huge number (rolls when it changes), a "+N today"
 * sticker and, when set, the savings-goal bar.
 */
@Composable
fun HeroBalance(
    balance: Int,
    modifier: Modifier = Modifier,
    label: String = "your tickets",
    todayDelta: Int? = null,
    goal: GoalProgress? = null,
    onGoalClick: (() -> Unit)? = null,
) {
    val colors = BribeBankTheme.colors
    val hero = colors.hero
    val reduceMotion = BribeBankTheme.reduceMotion
    BlockCard(modifier = modifier.fillMaxWidth(), accent = hero) {
        Box(Modifier.fillMaxWidth()) {
            Column {
                Text(label, style = MaterialTheme.typography.titleSmall)
                AnimatedContent(
                    targetState = balance,
                    transitionSpec = {
                        if (reduceMotion) {
                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        } else {
                            (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut())
                        }
                    },
                    label = "balance",
                ) { value ->
                    Text(
                        value.toString(),
                        style = MaterialTheme.typography.displayLarge,
                        modifier = Modifier.semantics { contentDescription = "$value tickets" },
                    )
                }
            }
            if (todayDelta != null && todayDelta > 0) {
                Sticker("+$todayDelta today", accent = colors.streak, modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp))
            }
        }
        if (goal != null) {
            Spacer(Modifier.height(14.dp))
            val goalBody: @Composable ColumnScope.() -> Unit = {
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        "saving for ${goal.title}",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(if (goal.reached) "unlocked" else "${goal.remaining} to go", style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(10.dp))
                BrandProgressBar(goal.fraction, color = hero.container, trackColor = hero.container.copy(alpha = 0.25f))
            }
            BlockCard(
                accent = Accent(hero.content, hero.container),
                onClick = onGoalClick,
                shape = MaterialTheme.shapes.medium,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                content = goalBody,
            )
        }
    }
}
