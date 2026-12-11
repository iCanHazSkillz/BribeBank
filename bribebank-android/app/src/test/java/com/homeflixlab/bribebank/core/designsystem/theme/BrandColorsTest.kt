package com.homeflixlab.bribebank.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import com.homeflixlab.bribebank.core.model.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Every text/background pair in every theme meets WCAG AA (4.5:1 text, 3:1 UI outlines). */
class BrandColorsTest {

    private fun channel(c: Float): Double = if (c <= 0.03928f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

    private fun luminance(color: Color) = 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun failures(colors: BrandColors): List<String> = buildList {
        fun check(name: String, fg: Color, bg: Color, min: Double = 4.5) {
            val ratio = contrast(fg, bg)
            if (ratio < min) add("${colors.theme} $name: %.2f < $min".format(ratio))
        }
        listOf("background" to colors.background, "surface" to colors.surface, "surfaceHigh" to colors.surfaceHigh).forEach { (bgName, bg) ->
            check("ink on $bgName", colors.ink, bg)
            check("muted on $bgName", colors.muted, bg)
        }
        check("danger on background", colors.danger, colors.background)
        check("danger on surface", colors.danger, colors.surface)
        check("outline on background", colors.outline, colors.background, min = 3.0)
        check("outline on surface", colors.outline, colors.surface, min = 3.0)
        colors.accents.forEach { (name, accent) -> check("$name content", accent.content, accent.container) }
        listOf("background" to colors.background, "surface" to colors.surface).forEach { (bgName, bg) ->
            check("success on $bgName", colors.success, bg)
            check("warning on $bgName", colors.warning, bg)
        }
        // The snackbar is inverted: background-coloured text on ink.
        check("snackbar text", colors.background, colors.ink)
    }

    /** [fg] drawn at [alpha] over [bg], as the screen shows it. */
    private fun over(fg: Color, alpha: Float, bg: Color) = Color(
        red = fg.red * alpha + bg.red * (1 - alpha),
        green = fg.green * alpha + bg.green * (1 - alpha),
        blue = fg.blue * alpha + bg.blue * (1 - alpha),
    )

    /** Reward and task cards use these in every theme, with labels and descriptions faded to 75%. */
    @Test fun `reward card colors pass WCAG AA, faded text included`() {
        val problems = RewardPalette.all.flatMap { accent ->
            val name = "card %08X".format(accent.container.value.toLong() ushr 32)
            buildList {
                listOf(1f to 4.5, FADED_TEXT to 4.5).forEach { (alpha, min) ->
                    val ratio = contrast(over(accent.content, alpha, accent.container), accent.container)
                    if (ratio < min) add("$name text at ${(alpha * 100).toInt()}%%: %.2f < $min".format(ratio))
                }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /** Kid card styles (M14): text stays readable on the colour and on the pattern drawn over it (16% at most). */
    @Test fun `card styles pass WCAG AA, pattern included`() {
        val problems = CardStyle.entries.flatMap { style ->
            val a = style.accent
            listOf(a.container, over(a.content, 0.16f, a.container)).mapNotNull { bg ->
                val ratio = contrast(a.content, bg)
                if (ratio < 4.5) "${style.label}: %.2f < 4.5".format(ratio) else null
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test fun `card style ids are unique and unknown ones fall back`() {
        assertEquals(CardStyle.entries.size, CardStyle.entries.map { it.id }.toSet().size)
        assertTrue(CardStyle.entries.all { Regex("^[a-z][a-z0-9_]{0,31}$").matches(it.id) })
        assertEquals(CardStyle.STARS, CardStyle.byId("stars_lilac"))
        assertEquals(null, CardStyle.byId("from_a_newer_app"))
        assertEquals(null, CardStyle.byId(null))
    }

    @Test fun `retired themes read as their replacements`() {
        assertEquals(AppTheme.DEEP_SEA, AppTheme.fromName("MATCHA"))
        assertEquals(AppTheme.LEMONADE, AppTheme.fromName("CLOUD"))
        assertEquals(AppTheme.SORBET, AppTheme.fromName("SORBET"))
        assertEquals(null, AppTheme.fromName("SOMETHING_NEW"))
        assertEquals(null, AppTheme.fromName(null))
    }

    @Test fun `all themes pass WCAG AA`() {
        val problems = AppTheme.entries.flatMap { failures(brandColorsFor(it)) }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test fun `each theme maps to its own tokens`() {
        AppTheme.entries.forEach { assertEquals(it, brandColorsFor(it).theme) }
        assertEquals(AppTheme.MIDNIGHT, AppTheme.defaultFor(isParent = false))
        assertEquals(AppTheme.SORBET, AppTheme.defaultFor(isParent = true))
    }

    @Test fun `kid colors cycle`() {
        val c = MidnightColors
        assertEquals(c.kidAccent(0), c.kidAccent(4))
        assertEquals(4, c.kidPalette.toSet().size)
    }

    private companion object {
        /** The lowest alpha used for text on cards (labels, descriptions). */
        const val FADED_TEXT = 0.75f
    }
}
