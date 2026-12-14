package com.homeflixlab.bribebank.core.designsystem.component

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowLayoutTest {

    // Content widths as the screens see them (beside the rail where there is one).
    private val phonePortrait = WindowLayout(width = 393.dp, height = 760.dp)
    private val phoneLandscape = WindowLayout(width = 719.dp, height = 370.dp, railed = true)
    private val tablet7Portrait = WindowLayout(width = 600.dp, height = 880.dp)
    private val tablet10Portrait = WindowLayout(width = 800.dp, height = 1200.dp)
    private val tablet10Landscape = WindowLayout(width = 1192.dp, height = 760.dp, railed = true)

    @Test fun `card grids keep one column on phones and small tablets held upright`() {
        assertEquals(1, phonePortrait.columns(minCell = 320.dp, maxColumns = 3))
        assertEquals(1, tablet7Portrait.columns(minCell = 320.dp, maxColumns = 3))
    }

    @Test fun `card grids add columns as the window widens`() {
        assertEquals(2, phoneLandscape.columns(minCell = 320.dp, maxColumns = 3))
        assertEquals(2, tablet10Portrait.columns(minCell = 320.dp, maxColumns = 3))
        assertEquals(3, tablet10Landscape.columns(minCell = 320.dp, maxColumns = 3))
    }

    @Test fun `columns are capped by maxColumns and by the content width cap`() {
        val huge = WindowLayout(width = 3000.dp, height = 1500.dp)
        assertEquals(3, huge.columns(minCell = 320.dp, maxColumns = 3))
        // 1240dp cap: (1240 - 32 + 12) / (168 + 12) = 6, held to 5.
        assertEquals(5, huge.columns(minCell = 168.dp, maxColumns = 5))
    }

    @Test fun `never fewer than one column, even when a cell is wider than the window`() {
        assertEquals(1, WindowLayout(width = 200.dp, height = 400.dp).columns(minCell = 320.dp))
    }

    @Test fun `gutter centres content no wider than the cap`() {
        assertEquals(0.dp, phonePortrait.gutter(ContentWidth.Readable))
        assertEquals(236.dp, tablet10Landscape.gutter(ContentWidth.Readable))
        assertEquals(0.dp, tablet10Landscape.gutter(ContentWidth.Wide))
    }

    @Test fun `rail for wide, sideways and short windows, bottom bar for upright phones and tablets`() {
        assertFalse(WindowLayout.usesRail(393.dp, 851.dp)) // phone upright
        assertTrue(WindowLayout.usesRail(851.dp, 393.dp)) // phone on its side
        assertFalse(WindowLayout.usesRail(600.dp, 960.dp)) // 7" upright
        assertTrue(WindowLayout.usesRail(960.dp, 600.dp)) // 7" sideways
        assertFalse(WindowLayout.usesRail(800.dp, 1280.dp)) // 10" upright
        assertTrue(WindowLayout.usesRail(1280.dp, 800.dp)) // 10" sideways
        assertTrue(WindowLayout.usesRail(900.dp, 1000.dp)) // expanded, e.g. an unfolded foldable
        assertTrue(WindowLayout.usesRail(500.dp, 420.dp)) // short split-screen window
    }

    @Test fun `short means a phone on its side`() {
        assertTrue(phoneLandscape.isShort)
        assertFalse(phonePortrait.isShort)
        assertFalse(tablet10Landscape.isShort)
    }
}
