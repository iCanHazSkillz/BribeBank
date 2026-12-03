package com.homeflixlab.bribebank.core.designsystem.theme

import android.provider.Settings
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import com.homeflixlab.bribebank.core.model.AppTheme

val LocalBrandColors = staticCompositionLocalOf { MidnightColors }

/** True when the user turned animations off (Settings → Accessibility → Remove animations). */
val LocalReduceMotion = staticCompositionLocalOf { false }

val BribeBankShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** App theme: one of the four v2 looks (see [AppTheme]). */
@Composable
fun BribeBankTheme(
    theme: AppTheme = AppTheme.MIDNIGHT,
    content: @Composable () -> Unit,
) {
    val colors = brandColorsFor(theme)
    val context = LocalContext.current
    val inspection = LocalInspectionMode.current
    val reduceMotion = remember(context, inspection) {
        !inspection && Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    CompositionLocalProvider(
        LocalBrandColors provides colors,
        LocalReduceMotion provides reduceMotion,
    ) {
        MaterialTheme(
            colorScheme = colors.toColorScheme(),
            typography = BribeBankTypography,
            shapes = BribeBankShapes,
            content = content,
        )
    }
}

/** Brand tokens: `BribeBankTheme.colors.hero`. */
object BribeBankTheme {
    val colors: BrandColors
        @Composable @ReadOnlyComposable get() = LocalBrandColors.current

    val reduceMotion: Boolean
        @Composable @ReadOnlyComposable get() = LocalReduceMotion.current
}
