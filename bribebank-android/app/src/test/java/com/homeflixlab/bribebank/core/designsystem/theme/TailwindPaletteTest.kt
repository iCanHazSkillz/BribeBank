package com.homeflixlab.bribebank.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TailwindPaletteTest {

    @Test fun `resolves avatar colour classes`() {
        assertEquals(Color(0xFF3B82F6), TailwindPalette.fromClass("bg-blue-500"))
        assertEquals(Color(0xFFF472B6), TailwindPalette.fromClass("bg-pink-400"))
        assertEquals(Color(0xFF2DD4BF), TailwindPalette.fromClass("bg-teal-400"))
    }

    @Test fun `unknown classes resolve to null`() {
        assertNull(TailwindPalette.fromClass("bg-chartreuse-500"))
        assertNull(TailwindPalette.fromClass("bg-blue-550"))
        assertNull(TailwindPalette.fromClass("rounded-xl"))
    }

    @Test fun `parses pastel theme string`() {
        val theme = TailwindThemeColors.parse("bg-red-100 text-red-800 border-red-200")
        assertEquals(Color(0xFFFEE2E2), theme.background)
        assertEquals(Color(0xFF991B1B), theme.content)
        assertEquals(Color(0xFFFECACA), theme.border)
    }

    @Test fun `parses legacy bounty theme with text-white`() {
        val theme = TailwindThemeColors.parse("bg-amber-500 text-white")
        assertEquals(Color(0xFFF59E0B), theme.background)
        assertEquals(Color.White, theme.content)
        assertNull(theme.border)
    }

    @Test fun `null or special values parse to all-null`() {
        assertEquals(TailwindThemeColors(null, null, null), TailwindThemeColors.parse(null))
        assertEquals(TailwindThemeColors(null, null, null), TailwindThemeColors.parse("prize-wheel-gradient"))
    }
}
