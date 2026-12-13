package com.homeflixlab.bribebank.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.homeflixlab.bribebank.core.model.AppTheme

/** A color block and the text/icon color that sits on it (always WCAG AA, see BrandColorsTest). */
@Immutable
data class Accent(val container: Color, val content: Color)

/**
 * Design tokens for one theme of the v2 "Bold" design. Screens use these through
 * `BribeBankTheme.colors`; Material components get them through [toColorScheme].
 */
@Immutable
data class BrandColors(
    val theme: AppTheme,
    val background: Color,
    /** Cards and rows. */
    val surface: Color,
    /** Raised elements on a surface: nav bar, inputs, tiles. */
    val surfaceHigh: Color,
    /** Hairlines and dividers. */
    val line: Color,
    /** Outlined buttons and unchecked controls. */
    val outline: Color,
    val ink: Color,
    val muted: Color,
    /** Filled primary buttons. */
    val action: Accent,
    /** Selected nav pill, FAB. */
    val highlight: Accent,
    /** Ticket balance block, ticket chip. */
    val hero: Accent,
    /** Streaks. */
    val streak: Accent,
    /** Needs attention: a redo, a task waiting for a parent's check. */
    val attention: Accent,
    /** Win moment, goals. */
    val win: Accent,
    /** Weekly recap. */
    val recap: Accent,
    /** Error text on [surface]/[background]. */
    val danger: Color,
    val dangerContainer: Accent,
    /** Live dot (connected) and success text. */
    val success: Color,
    /** Live dot (connecting) and warning text. */
    val warning: Color,
) {
    val isDark: Boolean get() = theme.isDark

    /** Colors handed out to kids (avatar, kid cards); stable per kid via [kidAccent]. */
    val kidPalette: List<Accent> get() = listOf(win, recap, hero, streak)

    fun kidAccent(index: Int): Accent = kidPalette[index.mod(kidPalette.size)]

    /** All accent pairs, for contrast checks. */
    val accents: List<Pair<String, Accent>>
        get() = listOf(
            "action" to action, "highlight" to highlight, "hero" to hero, "streak" to streak, "attention" to attention,
            "win" to win, "recap" to recap, "dangerContainer" to dangerContainer,
        )
}

private val Lime = Accent(Color(0xFFD7FA5A), Color(0xFF1A1A0A))
private val Lilac = Accent(Color(0xFFC4B0FF), Color(0xFF1D1530))
private val Coral = Accent(Color(0xFFFF7B6E), Color(0xFF2B0E0A))
private val Pink = Accent(Color(0xFFFFA3D7), Color(0xFF3A0A26))
private val Mint = Accent(Color(0xFFB8F2C4), Color(0xFF0B2A17))
private val Butter = Accent(Color(0xFFF6E27A), Color(0xFF2E2600))
private val Peach = Accent(Color(0xFFFFB38A), Color(0xFF3A1600))
private val Sky = Accent(Color(0xFF9FD3FF), Color(0xFF07243A))
private val Sunny = Accent(Color(0xFFFFD94A), Color(0xFF2E2600))

/**
 * Reward coupon colors: the brand pastels with dark ink, the same in every theme (a reward
 * looks like itself wherever it shows). Keyed by the web-era color family a parent picked.
 */
object RewardPalette {
    val byFamily: Map<String, Accent> = mapOf(
        "red" to Coral, "rose" to Coral,
        "orange" to Peach,
        "amber" to Butter, "yellow" to Butter,
        "lime" to Lime,
        "green" to Mint, "emerald" to Mint, "teal" to Mint, "cyan" to Sky,
        "sky" to Sky, "blue" to Sky,
        "indigo" to Lilac, "violet" to Lilac, "purple" to Lilac,
        "pink" to Pink, "fuchsia" to Pink,
    )
    val all: List<Accent> = listOf(Coral, Peach, Butter, Lime, Mint, Sky, Lilac, Pink)
}

/** The motif drawn over a kid's card colour. */
enum class CardPattern { STARS, WAVES, CONFETTI, ZIGZAG, DOTS, RINGS, CHECKS, PLAIN }

/**
 * A kid's card look, picked by a parent (M14): a brand pastel plus a pattern, the same in every
 * theme, like reward colours. [id] is what the server stores; adding one is an app change only.
 */
enum class CardStyle(val id: String, val label: String, val accent: Accent, val pattern: CardPattern) {
    STARS("stars_lilac", "Stars", Lilac, CardPattern.STARS),
    WAVES("waves_coral", "Waves", Coral, CardPattern.WAVES),
    CONFETTI("confetti_pink", "Confetti", Pink, CardPattern.CONFETTI),
    ZIGZAG("zigzag_lime", "Zigzag", Lime, CardPattern.ZIGZAG),
    DOTS("dots_mint", "Dots", Mint, CardPattern.DOTS),
    RINGS("rings_sky", "Rings", Sky, CardPattern.RINGS),
    CHECKS("checks_butter", "Checks", Butter, CardPattern.CHECKS),
    PLAIN("plain_peach", "Plain", Peach, CardPattern.PLAIN),
    ;

    companion object {
        /** Null for no style or one this app version doesn't know (the kid keeps the default look). */
        fun byId(id: String?): CardStyle? = entries.firstOrNull { it.id == id }
    }
}

val MidnightColors = BrandColors(
    theme = AppTheme.MIDNIGHT,
    background = Color(0xFF131018),
    surface = Color(0xFF1F1A26),
    surfaceHigh = Color(0xFF2A2433),
    line = Color(0xFF3A3345),
    outline = Color(0xFF6F6681),
    ink = Color(0xFFF7F2FB),
    muted = Color(0xFFB9AFC6),
    action = Lime,
    highlight = Lime,
    hero = Lime,
    streak = Coral,
    attention = Coral,
    win = Lilac,
    recap = Pink,
    danger = Color(0xFFFF9E94),
    dangerContainer = Accent(Color(0xFF4A1F22), Color(0xFFFFDAD6)),
    success = Color(0xFFD7FA5A),
    warning = Color(0xFFFFD58A),
)

val SorbetColors = BrandColors(
    theme = AppTheme.SORBET,
    background = Color(0xFFFBF1EA),
    surface = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFEFE3DA),
    line = Color(0xFFE3D6CC),
    outline = Color(0xFF8A7B70),
    ink = Color(0xFF1C1820),
    muted = Color(0xFF5C5363),
    action = Accent(Color(0xFF1C1820), Color(0xFFFFFFFF)),
    highlight = Coral,
    hero = Coral,
    streak = Lime,
    attention = Coral,
    win = Lilac,
    recap = Pink,
    danger = Color(0xFFB3261E),
    dangerContainer = Accent(Color(0xFFFFDAD6), Color(0xFF410002)),
    success = Color(0xFF2E7D32),
    warning = Color(0xFF8A5A00),
)

/** Navy with sky blue (dark), picked by the 2.0 test group to replace Matcha. */
val DeepSeaColors = BrandColors(
    theme = AppTheme.DEEP_SEA,
    background = Color(0xFF0A1322),
    surface = Color(0xFF13203A),
    surfaceHigh = Color(0xFF1B2C4C),
    line = Color(0xFF263A5E),
    outline = Color(0xFF6B80A6),
    ink = Color(0xFFEEF4FF),
    muted = Color(0xFFA8B9D6),
    action = Sky,
    highlight = Sky,
    hero = Sky,
    streak = Peach,
    attention = Coral,
    win = Mint,
    recap = Pink,
    danger = Color(0xFFFF9E94),
    dangerContainer = Accent(Color(0xFF4A1F22), Color(0xFFFFDAD6)),
    success = Color(0xFFB8F2C4),
    warning = Color(0xFFFFD58A),
)

/** Pale yellow with sunny yellow (light), picked by the 2.0 test group to replace Cloud. */
val LemonadeColors = BrandColors(
    theme = AppTheme.LEMONADE,
    background = Color(0xFFFFF9E3),
    surface = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFF6EDC8),
    line = Color(0xFFEADFB5),
    outline = Color(0xFF857A57),
    ink = Color(0xFF1F1A0E),
    muted = Color(0xFF5C5438),
    action = Accent(Color(0xFF1F1A0E), Color(0xFFFFFFFF)),
    highlight = Sunny,
    hero = Sunny,
    streak = Coral,
    attention = Coral,
    win = Sky,
    recap = Lilac,
    danger = Color(0xFFB3261E),
    dangerContainer = Accent(Color(0xFFFFDAD6), Color(0xFF410002)),
    success = Color(0xFF2E7D32),
    warning = Color(0xFF8A5A00),
)

fun brandColorsFor(theme: AppTheme): BrandColors = when (theme) {
    AppTheme.MIDNIGHT -> MidnightColors
    AppTheme.SORBET -> SorbetColors
    AppTheme.DEEP_SEA -> DeepSeaColors
    AppTheme.LEMONADE -> LemonadeColors
}

/** Maps the tokens onto Material 3 roles so stock components (fields, switches, dialogs) match. */
fun BrandColors.toColorScheme(): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = action.container,
        onPrimary = action.content,
        primaryContainer = highlight.container,
        onPrimaryContainer = highlight.content,
        secondary = win.container,
        onSecondary = win.content,
        secondaryContainer = surfaceHigh,
        onSecondaryContainer = ink,
        tertiary = streak.container,
        onTertiary = streak.content,
        tertiaryContainer = recap.container,
        onTertiaryContainer = recap.content,
        background = background,
        onBackground = ink,
        surface = background,
        onSurface = ink,
        surfaceVariant = surfaceHigh,
        onSurfaceVariant = muted,
        surfaceTint = Color.Transparent,
        inverseSurface = ink,
        inverseOnSurface = background,
        inversePrimary = highlight.container,
        surfaceBright = surfaceHigh,
        surfaceDim = background,
        surfaceContainerLowest = background,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceHigh,
        surfaceContainerHighest = surfaceHigh,
        outline = outline,
        outlineVariant = line,
        error = danger,
        onError = if (isDark) Color(0xFF410002) else Color.White,
        errorContainer = dangerContainer.container,
        onErrorContainer = dangerContainer.content,
        scrim = Color.Black,
    )
}
