package com.homeflixlab.bribebank.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * How much room the app has, measured where the screens draw (beside the navigation rail when
 * there is one). Phone portrait is the base layout; everything wider adds columns and keeps text
 * at a readable width instead of stretching it.
 *
 * Breakpoints follow Material's window size classes: compact below 600dp, medium below 840dp,
 * expanded from 840dp. A window under 480dp tall (a phone on its side) counts as short.
 * [railed] says the tabs are on a side rail rather than a bottom bar.
 */
@Immutable
data class WindowLayout(val width: Dp, val height: Dp, val railed: Boolean = false) {
    val isCompact: Boolean get() = width < 600.dp
    val isExpanded: Boolean get() = width >= 840.dp
    val isShort: Boolean get() = height < 480.dp

    /**
     * How many cards fit side by side in a list capped at [maxWidth], each at least [minCell]
     * wide, with the list's 16dp sides and [spacing] between cards. Never fewer than one.
     */
    fun columns(minCell: Dp, maxWidth: Dp = ContentWidth.Wide, spacing: Dp = GridSpacing, maxColumns: Int = 4): Int {
        val usable = minOf(width, maxWidth) - 32.dp
        val n = ((usable + spacing) / (minCell + spacing)).toInt()
        return n.coerceIn(1, maxColumns)
    }

    /** Side padding that centres a list no wider than [maxWidth] in this window. */
    fun gutter(maxWidth: Dp): Dp = ((width - maxWidth) / 2).coerceAtLeast(0.dp)

    companion object {
        /**
         * Whether the tabs move from the bottom bar to a rail on the side: very wide windows,
         * medium ones held sideways, and short ones where a bottom bar would take a big share of
         * the height. A tablet held upright keeps the bottom bar, like a phone, so the content
         * keeps the full width.
         */
        fun usesRail(width: Dp, height: Dp): Boolean =
            width >= 840.dp || (width >= 600.dp && width > height) || height < 480.dp
    }
}

/** Widest a screen's content grows. */
object ContentWidth {
    /** Lists of text, forms and detail screens: about 80 characters of body text. */
    val Readable = 720.dp

    /** Card grids (tasks, shop, kids, inbox). */
    val Wide = 1240.dp
}

val GridSpacing = 12.dp

/** The window as the screens see it. The default (a typical phone) applies in previews and tests. */
val LocalWindowLayout = staticCompositionLocalOf { WindowLayout(width = 400.dp, height = 800.dp) }

/**
 * [items] in rows of [columns] cards inside a LazyColumn. The row carries the list's usual card
 * padding (16dp sides, 6dp between rows), so a card passes the [Modifier] it's handed and adds
 * none of its own. With one column this is exactly the old one-card-per-row list. An unfinished
 * last row keeps its cards at the same width as the rows above.
 */
fun <T> LazyListScope.gridItems(
    items: List<T>,
    columns: Int,
    key: (T) -> Any,
    rowPadding: Dp = 6.dp,
    content: @Composable LazyItemScope.(item: T, modifier: Modifier) -> Unit,
) {
    val rows = items.chunked(columns.coerceAtLeast(1))
    items(
        count = rows.size,
        key = { index -> rows[index].let { row -> if (row.size == 1 && columns == 1) key(row[0]) else "row:" + row.joinToString("|") { key(it).toString() } } },
    ) { index ->
        val row = rows[index]
        Row(
            Modifier
                .animateItem()
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = rowPadding),
            horizontalArrangement = Arrangement.spacedBy(GridSpacing),
            verticalAlignment = Alignment.Top,
        ) {
            row.forEach { item ->
                Box(Modifier.weight(1f)) { content(item, Modifier.fillMaxWidth()) }
            }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/**
 * Centres a full-screen form or detail page at [ContentWidth.Readable] on wide windows: fields
 * and buttons stay at a comfortable width instead of running across a tablet.
 */
fun Modifier.readableWidth(maxWidth: Dp = ContentWidth.Readable): Modifier =
    fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = maxWidth)
