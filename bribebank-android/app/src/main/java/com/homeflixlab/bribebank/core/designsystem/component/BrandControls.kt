package com.homeflixlab.bribebank.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.homeflixlab.bribebank.core.designsystem.theme.Accent
import com.homeflixlab.bribebank.core.designsystem.theme.BrandTextStyles
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme

enum class BrandButtonStyle { Primary, Secondary, Outline }

/**
 * Pill button, 52 dp tall. Primary = the theme's action color; [accent] overrides it.
 * [loading] shows a spinner instead of the icon and ignores taps (the label stays for TalkBack).
 */
@Composable
fun BrandButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: BrandButtonStyle = BrandButtonStyle.Primary,
    accent: Accent? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val colors = BribeBankTheme.colors
    val content: @Composable RowScope.() -> Unit = {
        if (loading) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
            Spacer(Modifier.width(8.dp))
        } else if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    val buttonModifier = modifier.heightIn(min = 52.dp)
    val padding = PaddingValues(horizontal = 20.dp)
    when (style) {
        BrandButtonStyle.Outline -> OutlinedButton(
            onClick = { if (!loading) onClick() },
            modifier = buttonModifier,
            enabled = enabled,
            border = BorderStroke(2.dp, colors.line),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.ink),
            contentPadding = padding,
            content = content,
        )
        else -> {
            val fill = when {
                accent != null -> accent
                style == BrandButtonStyle.Secondary -> Accent(colors.surfaceHigh, colors.ink)
                else -> colors.action
            }
            Button(
                onClick = { if (!loading) onClick() },
                modifier = buttonModifier,
                enabled = enabled,
                colors = ButtonDefaults.buttonColors(
                    containerColor = fill.container,
                    contentColor = fill.content,
                    disabledContainerColor = colors.surfaceHigh,
                    disabledContentColor = colors.muted,
                ),
                contentPadding = padding,
                content = content,
            )
        }
    }
}

/** Round "mark done" button on task rows (44 dp touch target). */
@Composable
fun CheckButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.Check,
    accent: Accent? = null,
    loading: Boolean = false,
) {
    val colors = BribeBankTheme.colors
    Surface(
        onClick = { if (!loading) onClick() },
        modifier = modifier
            .size(44.dp)
            .semantics { this.contentDescription = contentDescription },
        shape = CircleShape,
        color = accent?.container ?: colors.surface,
        contentColor = accent?.content ?: colors.ink,
        border = if (accent == null) BorderStroke(2.dp, colors.outline) else null,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
            else Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        }
    }
}

/** Segmented pills ("Tasks · Rewards · History"). */
@Composable
fun PillTabs(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = BribeBankTheme.colors
    Row(modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                Modifier
                    .defaultMinSize(minHeight = 44.dp)
                    .clip(CircleShape)
                    .background(if (selected) colors.action.container else colors.background)
                    .selectable(selected = selected, onClick = { onSelect(index) }, role = Role.Tab)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) colors.action.content else colors.muted,
                )
            }
        }
    }
}

/** Extended FAB ("Give", "New task") in the highlight color. */
@Composable
fun BrandFab(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = BribeBankTheme.colors
    // A phone on its side has little height: the button shrinks to its icon so it covers less.
    val compact = LocalWindowLayout.current.isShort
    Surface(
        onClick = onClick,
        modifier = modifier
            .height(56.dp)
            .then(if (compact) Modifier.semantics { contentDescription = text } else Modifier),
        shape = CircleShape,
        color = colors.highlight.container,
        contentColor = colors.highlight.content,
        shadowElevation = 6.dp,
    ) {
        if (compact) {
            Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null) }
        } else {
            Row(Modifier.padding(start = 16.dp, end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text(text, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/**
 * A list row: title, supporting line, optional points ("+5") and a trailing slot
 * (check button, tag...). [outline] draws the "needs attention" border.
 */
@Composable
fun TaskRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleAccent: Boolean = false,
    points: String? = null,
    outline: Accent? = null,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = BribeBankTheme.colors
    val shape = MaterialTheme.shapes.large
    val body: @Composable () -> Unit = {
        Row(
            Modifier
                .heightIn(min = 72.dp)
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            leading?.invoke()
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = colors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (subtitleAccent) colors.danger else colors.muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
            }
            if (points != null) Text(points, style = BrandTextStyles.points, color = colors.ink)
            trailing?.invoke()
        }
    }
    val border = outline?.let { BorderStroke(2.dp, it.container) }
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = shape, color = colors.surface, border = border, content = body)
    } else {
        Surface(modifier = modifier.fillMaxWidth(), shape = shape, color = colors.surface, border = border, content = body)
    }
}

/** Small status tag ("Check it", "On it", "Paused"). */
@Composable
fun StatusTag(text: String, accent: Accent, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = accent.content,
        modifier = modifier
            .clip(CircleShape)
            .background(accent.container)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

/** A tappable [StatusTag] ("grab it", "start") with a 48 dp touch target. */
@Composable
fun TagButton(
    text: String,
    accent: Accent,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
) {
    Surface(
        onClick = { if (!loading) onClick() },
        modifier = modifier.heightIn(min = 48.dp),
        shape = CircleShape,
        color = Color.Transparent,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(accent.container)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (loading) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = accent.content)
                    Spacer(Modifier.width(6.dp))
                }
                Text(text, style = MaterialTheme.typography.labelLarge, color = accent.content)
            }
        }
    }
}

/** Screen title row: big lowercase title, optional subtitle above, actions at the end. */
@Composable
fun BrandTopBar(
    title: String,
    modifier: Modifier = Modifier,
    overline: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = BribeBankTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            if (overline != null) Text(overline, style = MaterialTheme.typography.labelMedium, color = colors.muted)
            Text(
                title,
                style = MaterialTheme.typography.headlineLarge,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), content = actions)
    }
}

/** Round 44 dp icon button on a surface tile (bell, back, overflow). */
@Composable
fun TileIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: Boolean = false,
) {
    val colors = BribeBankTheme.colors
    Box(modifier) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .size(44.dp)
                .semantics { this.contentDescription = contentDescription },
            shape = CircleShape,
            color = colors.surface,
            contentColor = colors.ink,
        ) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp)) }
        }
        if (badge) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 9.dp, end = 10.dp)
                    .size(10.dp)
                    .border(2.dp, colors.surface, CircleShape)
                    .background(colors.streak.container, CircleShape),
            )
        }
    }
}

/** Placeholder for content that lands in a later milestone. */
@Composable
fun ComingSoon(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = BribeBankTheme.colors.muted,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
    )
}
