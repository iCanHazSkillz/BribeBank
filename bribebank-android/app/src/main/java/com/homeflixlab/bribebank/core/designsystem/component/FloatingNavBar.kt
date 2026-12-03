package com.homeflixlab.bribebank.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme

/** [badgeWord] reads after the count for accessibility: "Inbox, 3 waiting", "Activity, 2 new". */
data class NavItem(val label: String, val icon: ImageVector, val badgeCount: Int = 0, val badgeWord: String = "new")

/** Height the bar takes over content (bar + its margin), not counting the system nav bar. */
val FloatingNavBarHeight = 96.dp

/**
 * The v2 floating pill bar. The selected item shows icon + label on the highlight color;
 * the rest are icon-only (labels go to accessibility).
 */
@Composable
fun FloatingNavBar(
    items: List<NavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = BribeBankTheme.colors
    val reduceMotion = BribeBankTheme.reduceMotion
    Surface(
        modifier = modifier
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .fillMaxWidth()
            .height(64.dp),
        shape = CircleShape,
        color = if (colors.isDark) colors.surfaceHigh else colors.ink,
        shadowElevation = 10.dp,
    ) {
        Row(
            Modifier
                .padding(horizontal = 8.dp)
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            items.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                val idle = if (colors.isDark) colors.muted else colors.background.copy(alpha = 0.78f)
                val description = buildString {
                    append(item.label)
                    if (item.badgeCount > 0) append(", ${item.badgeCount} ${item.badgeWord}")
                }
                Row(
                    Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(CircleShape)
                        .background(if (selected) colors.highlight.container else colors.highlight.container.copy(alpha = 0f))
                        .selectable(selected = selected, onClick = { onSelect(index) }, role = Role.Tab)
                        .semantics(mergeDescendants = true) { contentDescription = description }
                        .padding(horizontal = 14.dp)
                        .animateContentSize(tween(if (reduceMotion) 0 else 220)),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Box {
                        Icon(
                            item.icon,
                            contentDescription = null,
                            tint = if (selected) colors.highlight.content else idle,
                            modifier = Modifier.size(if (selected) 20.dp else 24.dp),
                        )
                        if (item.badgeCount > 0 && !selected) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .size(9.dp)
                                    .background(colors.streak.container, CircleShape),
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = selected,
                        enter = if (reduceMotion) fadeIn(tween(0)) else expandHorizontally() + fadeIn(),
                        exit = if (reduceMotion) fadeOut(tween(0)) else shrinkHorizontally() + fadeOut(),
                    ) {
                        Row {
                            Spacer(Modifier.width(8.dp))
                            val label = if (item.badgeCount > 0) "${item.label} · ${item.badgeCount}" else item.label
                            Text(label, style = MaterialTheme.typography.labelLarge, color = colors.highlight.content, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
