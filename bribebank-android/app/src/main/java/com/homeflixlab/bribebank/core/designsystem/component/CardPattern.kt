package com.homeflixlab.bribebank.core.designsystem.component

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import com.homeflixlab.bribebank.core.designsystem.theme.CardPattern

/**
 * Draws a kid's card [pattern] behind the content, in [color] (the card's text colour, faded),
 * as in the M14 design. Decoration only: nothing to read or announce.
 */
fun Modifier.cardPattern(pattern: CardPattern, color: Color, alpha: Float = 0.12f): Modifier =
    if (pattern == CardPattern.PLAIN) this else drawBehind {
        clipRect { drawPattern(pattern, color.copy(alpha = alpha)) }
    }

private fun DrawScope.drawPattern(pattern: CardPattern, color: Color) {
    val u = density // drawing units are dp, as in the design's SVG tiles
    val stroke = Stroke(width = 2f * u)
    fun tiles(w: Float, h: Float, draw: DrawScope.() -> Unit) {
        var y = 0f
        while (y < size.height) {
            var x = 0f
            while (x < size.width) {
                translate(x, y) { draw() }
                x += w * u
            }
            y += h * u
        }
    }
    when (pattern) {
        CardPattern.STARS -> tiles(44f, 44f) {
            drawPath(star(14f * u, 14f * u, 8f * u), color)
            drawPath(star(34f * u, 32f * u, 4f * u), color)
        }
        CardPattern.DOTS -> tiles(18f, 18f) { drawCircle(color, 2.5f * u, Offset(9f * u, 9f * u)) }
        CardPattern.WAVES -> tiles(40f, 20f) {
            val p = Path().apply {
                moveTo(0f, 10f * u)
                quadraticTo(10f * u, 2f * u, 20f * u, 10f * u)
                quadraticTo(30f * u, 18f * u, 40f * u, 10f * u)
            }
            drawPath(p, color, style = stroke)
        }
        CardPattern.ZIGZAG -> tiles(32f, 18f) {
            val p = Path().apply {
                moveTo(0f, 13f * u); lineTo(8f * u, 5f * u); lineTo(16f * u, 13f * u); lineTo(24f * u, 5f * u); lineTo(32f * u, 13f * u)
            }
            drawPath(p, color, style = stroke)
        }
        CardPattern.CONFETTI -> tiles(56f, 56f) {
            confetti(color, 13f, 12f, 10f, 4f, 30f, u)
            confetti(color, 36f, 11f, 4f, 10f, -20f, u)
            confetti(color, 19f, 38f, 10f, 4f, -35f, u)
            drawCircle(color, 3f * u, Offset(40f * u, 38f * u))
        }
        CardPattern.CHECKS -> tiles(28f, 28f) {
            drawRect(color, Offset.Zero, Size(14f * u, 14f * u))
            drawRect(color, Offset(14f * u, 14f * u), Size(14f * u, 14f * u))
        }
        CardPattern.RINGS -> {
            val center = Offset(size.width, 0f)
            var r = 40f * u
            while (r < size.width + size.height) {
                drawCircle(color, r, center, style = stroke)
                r += 40f * u
            }
        }
        CardPattern.PLAIN -> Unit
    }
}

/** A four-point sparkle centred on ([cx], [cy]). */
private fun star(cx: Float, cy: Float, r: Float): Path = Path().apply {
    val i = r * 0.25f
    moveTo(cx, cy - r)
    lineTo(cx + i, cy - i); lineTo(cx + r, cy); lineTo(cx + i, cy + i)
    lineTo(cx, cy + r)
    lineTo(cx - i, cy + i); lineTo(cx - r, cy); lineTo(cx - i, cy - i)
    close()
}

private fun DrawScope.confetti(color: Color, cx: Float, cy: Float, w: Float, h: Float, degrees: Float, u: Float) {
    rotate(degrees, Offset(cx * u, cy * u)) {
        drawRoundRect(color, Offset((cx - w / 2) * u, (cy - h / 2) * u), Size(w * u, h * u), CornerRadius(2f * u))
    }
}
