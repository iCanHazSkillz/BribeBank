package com.homeflixlab.bribebank.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.homeflixlab.bribebank.R

/** Inter (variable font, bundled), the typeface used by the web app. */
@OptIn(ExperimentalTextApi::class)
val InterFontFamily = FontFamily(
    listOf(300, 400, 500, 600, 700, 800).map { weight ->
        Font(
            resId = R.font.inter_variable,
            weight = FontWeight(weight),
            variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
        )
    },
)

private val defaults = Typography()

private fun TextStyle.inter(weight: FontWeight? = null) =
    copy(fontFamily = InterFontFamily, fontWeight = weight ?: fontWeight)

val BribeBankTypography = Typography(
    displayLarge = defaults.displayLarge.inter(FontWeight.Bold),
    displayMedium = defaults.displayMedium.inter(FontWeight.Bold),
    displaySmall = defaults.displaySmall.inter(FontWeight.Bold),
    headlineLarge = defaults.headlineLarge.inter(FontWeight.Bold),
    headlineMedium = defaults.headlineMedium.inter(FontWeight.Bold),
    headlineSmall = defaults.headlineSmall.inter(FontWeight.SemiBold),
    titleLarge = defaults.titleLarge.inter(FontWeight.SemiBold),
    titleMedium = defaults.titleMedium.inter(FontWeight.SemiBold),
    titleSmall = defaults.titleSmall.inter(FontWeight.Medium),
    bodyLarge = defaults.bodyLarge.inter(),
    bodyMedium = defaults.bodyMedium.inter(),
    bodySmall = defaults.bodySmall.inter(),
    labelLarge = defaults.labelLarge.inter(FontWeight.SemiBold),
    labelMedium = defaults.labelMedium.inter(FontWeight.Medium),
    labelSmall = defaults.labelSmall.inter(FontWeight.Medium),
)
