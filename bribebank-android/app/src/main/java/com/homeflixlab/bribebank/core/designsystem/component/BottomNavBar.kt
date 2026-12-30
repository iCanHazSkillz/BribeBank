package com.homeflixlab.bribebank.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.material3.VerticalDivider
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme

/** [badgeWord] reads after the count for accessibility: "Inbox, 3 waiting", "Activity, 2 new". */
data class NavItem(val label: String, val icon: ImageVector, val badgeCount: Int = 0, val badgeWord: String = "new")

/**
 * The bottom bar, docked to the screen edge (content ends above it rather than scrolling
 * underneath). Every tab shows its icon and label and takes an equal share of the width; the
 * selected one sits on a highlight pill. Nothing grows or shrinks when the selection moves.
 * It reaches down behind the system navigation bar.
 */
@Composable
fun BottomNavBar(
    items: List<NavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = BribeBankTheme.colors
    Surface(modifier = modifier.fillMaxWidth(), color = colors.surface) {
        Column {
            HorizontalDivider(thickness = 2.dp, color = colors.line)
            Row(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .height(72.dp)
                    .padding(horizontal = 8.dp)
                    .selectableGroup(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEachIndexed { index, item ->
                    NavTab(item, selected = index == selectedIndex, onClick = { onSelect(index) }, modifier = Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

/** One tab: its icon on a pill (filled when selected), a count badge, and the label under it. */
@Composable
private fun NavTab(item: NavItem, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = BribeBankTheme.colors
    val tint = if (selected) colors.ink else colors.muted
    val description = buildString {
        append(item.label)
        if (item.badgeCount > 0) append(", ${item.badgeCount} ${item.badgeWord}")
    }
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
            .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(width = 60.dp, height = 32.dp)
                .background(if (selected) colors.highlight.container else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                item.icon,
                contentDescription = null,
                tint = if (selected) colors.highlight.content else tint,
                modifier = Modifier.size(22.dp),
            )
            if (item.badgeCount > 0) {
                Text(
                    if (item.badgeCount > 99) "99+" else item.badgeCount.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.streak.content,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-4).dp, y = (-4).dp)
                        .background(colors.streak.container, CircleShape)
                        .padding(horizontal = 6.dp),
                )
            }
        }
        Text(
            item.label,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            maxLines = 1,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/**
 * The same tabs as [BottomNavBar], down the start edge, for wide windows and phones on their
 * side (see `WindowLayout.usesRail`). Tabs sit at the top; the rail reaches behind the status
 * bar, the navigation bar and any cutout on its side.
 */
@Composable
fun NavRail(
    items: List<NavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = BribeBankTheme.colors
    Surface(modifier = modifier.fillMaxHeight(), color = colors.surface) {
        Row {
            Column(
                Modifier
                    .fillMaxHeight()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical))
                    .width(88.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 16.dp, horizontal = 4.dp)
                    .selectableGroup(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items.forEachIndexed { index, item ->
                    NavTab(item, selected = index == selectedIndex, onClick = { onSelect(index) }, modifier = Modifier.fillMaxWidth().height(72.dp))
                }
            }
            VerticalDivider(thickness = 2.dp, color = colors.line)
        }
    }
}
