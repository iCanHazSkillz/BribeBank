package com.homeflixlab.bribebank.core.designsystem.component

import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.homeflixlab.bribebank.core.designsystem.theme.Accent
import com.homeflixlab.bribebank.core.designsystem.theme.BrandTextStyles
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme

/**
 * Full-screen celebration ("approved · +10"). The number springs in with a haptic, decorative
 * shapes sit around it; both skip the motion when animations are off. [bottom] holds e.g. the
 * "goal unlocked" card. Content (wording, when to show it) is decided by M6.
 */
/** How long a win moment stays up before closing itself. */
const val WIN_AUTO_DISMISS_MILLIS = 3_500L

@Composable
fun WinMoment(
    overline: String,
    amount: String,
    headline: String,
    body: String?,
    onDismiss: () -> Unit,
    accent: Accent = BribeBankTheme.colors.win,
    /** Closes itself after this long (stretched for accessibility settings); null waits for a tap. */
    autoDismissMillis: Long? = WIN_AUTO_DISMISS_MILLIS,
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val colors = BribeBankTheme.colors
    val reduceMotion = BribeBankTheme.reduceMotion
    val haptics = rememberBrandHaptics()
    val scale = remember { Animatable(if (reduceMotion) 1f else 0.6f) }
    val accessibility = LocalAccessibilityManager.current
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    if (autoDismissMillis != null) {
        LaunchedEffect(autoDismissMillis) {
            // TalkBack and "time to take action" settings get the longer timeout they ask for.
            val timeout = accessibility?.calculateRecommendedTimeoutMillis(
                autoDismissMillis, containsIcons = true, containsText = true, containsControls = true,
            ) ?: autoDismissMillis
            delay(timeout)
            currentOnDismiss()
        }
    }
    LaunchedEffect(Unit) {
        haptics.celebrate()
        if (!reduceMotion) scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(accent.container),
        ) {
            Confetti(maxWidth, maxHeight)
            Column(
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(16.dp),
            ) {
                Box(Modifier.fillMaxWidth()) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(44.dp)
                            .background(accent.content.copy(alpha = 0.1f), CircleShape),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = accent.content)
                    }
                }
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(overline.uppercase(), style = BrandTextStyles.overline, color = accent.content)
                    Text(amount, style = BrandTextStyles.celebration, color = accent.content, modifier = Modifier.scale(scale.value))
                    Text(
                        headline,
                        style = MaterialTheme.typography.headlineSmall,
                        color = accent.content,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    if (body != null) {
                        Text(
                            body,
                            style = MaterialTheme.typography.bodyLarge,
                            color = accent.content,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
                if (bottom != null) {
                    BlockCard(accent = Accent(colors.background, colors.ink), modifier = Modifier.fillMaxWidth(), content = bottom)
                }
            }
        }
    }
}

/** Static decorative pills and dots around the number (no particles, no emoji). */
@Composable
private fun Confetti(width: Dp, height: Dp) {
    val colors = BribeBankTheme.colors
    data class Bit(val x: Float, val y: Float, val w: Dp, val h: Dp, val angle: Float, val accent: Accent)
    val bits = listOf(
        Bit(0.09f, 0.14f, 46.dp, 18.dp, -28f, colors.hero),
        Bit(0.82f, 0.11f, 26.dp, 26.dp, 0f, colors.streak),
        Bit(0.70f, 0.24f, 34.dp, 14.dp, 22f, colors.recap),
        Bit(0.15f, 0.36f, 16.dp, 16.dp, 18f, colors.recap),
        Bit(0.80f, 0.39f, 52.dp, 20.dp, -12f, colors.hero),
        Bit(0.38f, 0.08f, 14.dp, 14.dp, 0f, colors.streak),
    )
    bits.forEach { bit ->
        Box(
            Modifier
                .offset(x = width * bit.x, y = height * bit.y)
                .size(bit.w, bit.h)
                .rotate(bit.angle)
                .background(bit.accent.container, RoundedCornerShape(50)),
        )
    }
}
