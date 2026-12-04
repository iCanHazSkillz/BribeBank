package com.homeflixlab.bribebank.feature.teen

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.BrandButtonStyle
import com.homeflixlab.bribebank.core.designsystem.component.TicketChip
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.alpha
import com.homeflixlab.bribebank.core.designsystem.component.rememberBrandHaptics
import com.homeflixlab.bribebank.core.designsystem.theme.Accent
import com.homeflixlab.bribebank.core.designsystem.theme.BrandTextStyles
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.model.WheelSegment

/**
 * Rotation (degrees, clockwise) that puts the middle of slice [index] under the pointer at the
 * top, after at least [turns] full turns past [from]. Slices are equal and start at the top.
 */
fun wheelTarget(from: Float, index: Int, count: Int, turns: Int = 5): Float {
    val sweep = 360f / count
    val landing = (360f - (index + 0.5f) * sweep).mod(360f)
    val base = from - from.mod(360f) + turns * 360f
    return if (base + landing - from < turns * 360f) base + 360f + landing else base + landing
}

/**
 * The prize wheel, full screen. It turns as soon as the kid taps Spin and, once the server's
 * result arrives, eases out onto the winning slice. With reduced motion it just shows where it
 * landed.
 */
@Composable
fun WheelSpinDialog(
    spin: SpinUi,
    balance: Int,
    onSpinAgain: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = BribeBankTheme.colors
    val reduceMotion = BribeBankTheme.reduceMotion
    val haptics = rememberBrandHaptics()
    val rotation = remember { Animatable(0f) }
    val result = spin.result
    val done = result != null && !rotation.isRunning

    // Each spin: a tick, and the "−cost" floats up from the ticket chip.
    val pop = remember { Animatable(1f) }
    LaunchedEffect(spin.spins) {
        haptics.tick()
        pop.snapTo(0f)
        if (!reduceMotion) pop.animateTo(1f, tween(1100)) else pop.snapTo(1f)
    }

    LaunchedEffect(result) {
        if (result == null) {
            // Free spin while waiting for the server (a few hundred ms).
            if (!reduceMotion) {
                while (true) rotation.animateTo(rotation.value + 360f, tween(700, easing = LinearEasing))
            }
        } else {
            val target = wheelTarget(rotation.value, result.segmentIndex, spin.segments.size)
            if (reduceMotion) rotation.snapTo(target)
            else rotation.animateTo(target, tween(3200, easing = CubicBezierEasing(0.1f, 0.7f, 0.2f, 1f)))
            if (result.won) haptics.celebrate() else haptics.tick()
        }
    }

    Dialog(onDismissRequest = { if (done) onClose() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(
            Modifier
                .fillMaxSize()
                .background(colors.streak.container)
                .safeDrawingPadding()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(
                    "PRIZE WHEEL",
                    style = BrandTextStyles.overline,
                    color = colors.streak.content,
                    modifier = Modifier.align(Alignment.CenterStart),
                )
                Box(Modifier.align(Alignment.CenterEnd)) {
                    TicketChip(spin.balance, accent = Accent(colors.streak.content, colors.streak.container))
                    if (pop.value < 1f) {
                        Text(
                            "\u2212${spin.cost}",
                            style = BrandTextStyles.points,
                            color = colors.streak.content,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .offset(y = (28 - 36 * pop.value).dp)
                                .alpha(1f - pop.value)
                                .clearAndSetSemantics { },
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Wheel(
                segments = spin.segments,
                rotation = rotation.value,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clearAndSetSemantics { },
            )
            Spacer(Modifier.height(28.dp))
            Box(Modifier.height(96.dp).semantics { liveRegion = LiveRegionMode.Polite }, contentAlignment = Alignment.Center) {
                when {
                    !done -> Text("spinning…", style = MaterialTheme.typography.headlineSmall, color = colors.streak.content)
                    result!!.won -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("you won", style = MaterialTheme.typography.titleMedium, color = colors.streak.content)
                        Text(
                            result.prize,
                            style = MaterialTheme.typography.headlineLarge,
                            color = colors.streak.content,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.semantics { contentDescription = "You won ${result.prize}. It's in your rewards." },
                        )
                    }
                    else -> Text("no luck this time", style = MaterialTheme.typography.headlineMedium, color = colors.streak.content)
                }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BrandButton("Done", onClose, Modifier.weight(1f), style = BrandButtonStyle.Outline, enabled = done)
                BrandButton(
                    "Spin again · ${spin.cost}",
                    onSpinAgain,
                    Modifier.weight(1f),
                    accent = Accent(colors.streak.content, colors.streak.container),
                    enabled = done && balance >= spin.cost,
                )
            }
        }
    }
}

@Composable
private fun Wheel(segments: List<WheelSegment>, rotation: Float, modifier: Modifier = Modifier) {
    val colors = BribeBankTheme.colors
    val measurer = rememberTextMeasurer()
    val slices = remember(segments) { segments.map { parseHex(it.color) ?: colors.surfaceHigh } }
    Canvas(modifier) {
        val ring = 8.dp.toPx()
        val radius = size.minDimension / 2 - ring
        val center = Offset(size.width / 2, size.height / 2)
        val sweep = 360f / segments.size
        rotate(rotation, center) {
            segments.forEachIndexed { i, segment ->
                drawArc(
                    slices[i],
                    startAngle = -90f + i * sweep,
                    sweepAngle = sweep,
                    useCenter = true,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2, radius * 2),
                )
                // Label along the slice's middle, reading outward.
                val mid = -90f + (i + 0.5f) * sweep
                rotate(mid + 90f, center) {
                    val label = segment.label.let { if (it.length > 16) it.take(15) + "…" else it }
                    val ink = if (slices[i].luminance() > 0.45f) Color(0xFF1C1820) else Color.White
                    val layout = measurer.measure(
                        label,
                        TextStyle(color = ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                    )
                    drawText(layout, topLeft = Offset(center.x - layout.size.width / 2f, center.y - radius + 18.dp.toPx()))
                }
            }
        }
        drawCircle(colors.streak.content, radius = radius + ring / 2, center = center, style = Stroke(width = ring))
        drawCircle(colors.streak.content, radius = 22.dp.toPx(), center = center)
        // Pointer at the top.
        val tip = 22.dp.toPx()
        drawPath(
            Path().apply {
                moveTo(center.x - tip * 0.7f, 0f)
                lineTo(center.x + tip * 0.7f, 0f)
                lineTo(center.x, tip * 1.4f)
                close()
            },
            colors.streak.content,
        )
    }
}

private fun parseHex(hex: String): Color? = runCatching {
    val clean = hex.removePrefix("#")
    if (clean.length != 6) return null
    Color(0xFF000000 or clean.toLong(16))
}.getOrNull()
