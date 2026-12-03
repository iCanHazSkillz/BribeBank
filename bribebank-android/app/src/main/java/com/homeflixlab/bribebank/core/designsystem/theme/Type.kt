package com.homeflixlab.bribebank.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.homeflixlab.bribebank.R

/** Inter (variable, bundled): body and UI text. */
@OptIn(ExperimentalTextApi::class)
val InterFontFamily = FontFamily(
    listOf(400, 500, 600, 700, 800).map { weight ->
        Font(
            resId = R.font.inter_variable,
            weight = FontWeight(weight),
            variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
        )
    },
)

/**
 * Bricolage Grotesque (variable, bundled): titles and the big numbers. Its optical-size axis is
 * pinned per family: [DisplayFontFamily] for hero numbers, [TitleFontFamily] for headings.
 */
@OptIn(ExperimentalTextApi::class)
private fun bricolage(opticalSize: Float) = FontFamily(
    listOf(500, 700, 800).map { weight ->
        Font(
            resId = R.font.bricolage_grotesque_variable,
            weight = FontWeight(weight),
            variationSettings = FontVariation.Settings(
                FontVariation.weight(weight),
                FontVariation.Setting("opsz", opticalSize),
            ),
        )
    },
)

val DisplayFontFamily = bricolage(opticalSize = 96f)
val TitleFontFamily = bricolage(opticalSize = 24f)

private fun display(size: Int, lineHeight: Int, tracking: TextUnit) = TextStyle(
    fontFamily = DisplayFontFamily,
    fontWeight = FontWeight.ExtraBold,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking,
)

private fun title(size: Int, lineHeight: Int, weight: FontWeight = FontWeight.ExtraBold) = TextStyle(
    fontFamily = TitleFontFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = (-0.01).em,
)

private fun inter(size: Int, lineHeight: Int, weight: FontWeight, tracking: TextUnit = 0.sp) = TextStyle(
    fontFamily = InterFontFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking,
)

/**
 * Material roles mapped to the v2 type scale:
 * display* = big numbers, headline* = screen and section titles, title/body/label = Inter UI text.
 */
val BribeBankTypography = Typography(
    displayLarge = display(104, 96, (-0.04).em),
    displayMedium = display(72, 68, (-0.04).em),
    displaySmall = display(44, 46, (-0.03).em),
    headlineLarge = title(32, 36),
    headlineMedium = title(28, 32),
    headlineSmall = title(22, 28),
    titleLarge = title(20, 26, FontWeight.Bold),
    titleMedium = inter(16, 22, FontWeight.SemiBold),
    titleSmall = inter(14, 20, FontWeight.SemiBold),
    bodyLarge = inter(16, 24, FontWeight.Normal),
    bodyMedium = inter(14, 20, FontWeight.Normal),
    bodySmall = inter(13, 18, FontWeight.Normal),
    labelLarge = inter(15, 20, FontWeight.SemiBold),
    labelMedium = inter(13, 18, FontWeight.SemiBold),
    labelSmall = inter(12, 16, FontWeight.SemiBold, 0.02.em),
)

/** Styles outside the Material roles. */
object BrandTextStyles {
    /** The win moment's "+10". */
    val celebration = display(168, 160, (-0.05).em)

    /** Points on a task row ("+5"), prices. */
    val points = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, lineHeight = 24.sp)

    /** Small uppercase labels ("YOUR WEEK", "APPROVED"). */
    val overline = inter(12, 16, FontWeight.Bold, 0.08.em)
}
