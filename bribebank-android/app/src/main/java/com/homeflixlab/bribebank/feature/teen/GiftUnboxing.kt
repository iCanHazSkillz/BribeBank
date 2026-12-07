package com.homeflixlab.bribebank.feature.teen

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.RewardCard
import com.homeflixlab.bribebank.core.designsystem.component.rememberBrandHaptics
import com.homeflixlab.bribebank.core.designsystem.theme.Accent
import com.homeflixlab.bribebank.core.designsystem.theme.BrandTextStyles
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.designsystem.theme.MemberColors
import com.homeflixlab.bribebank.core.model.AssignedReward
import kotlinx.coroutines.launch

/**
 * A reward a parent gave, still wrapped. Tap: it shakes, the lid flies off and the coupon comes
 * out. With several, they open one by one ("2 more"). Shown only with win animations on; with the
 * system's "remove animations" the coupon is revealed without the motion.
 */
@Composable
fun GiftUnboxing(gifts: List<AssignedReward>, fromName: (AssignedReward) -> String?, onUnwrapped: (AssignedReward) -> Unit) {
    val gift = gifts.firstOrNull() ?: return
    val colors = BribeBankTheme.colors
    Dialog(onDismissRequest = {}, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnBackPress = false)) {
        Box(Modifier.fillMaxSize().background(colors.background)) {
            // A fresh state per present, so the next one starts wrapped.
            key(gift.id) { Present(gift, fromName(gift), remaining = gifts.size - 1, onDone = { onUnwrapped(gift) }) }
        }
    }
}

private enum class Stage { WRAPPED, OPENING, OPEN }

@Composable
private fun Present(gift: AssignedReward, from: String?, remaining: Int, onDone: () -> Unit) {
    val colors = BribeBankTheme.colors
    val reduceMotion = BribeBankTheme.reduceMotion
    val haptics = rememberBrandHaptics()
    val scope = rememberCoroutineScope()
    val accent = MemberColors.accentForReward(gift.themeColor, gift.displayTitle)
    var stage by remember { mutableStateOf(Stage.WRAPPED) }
    val shake = remember { Animatable(0f) }
    val lift = remember { Animatable(0f) }
    val boxFade = remember { Animatable(1f) }
    val coupon = remember { Animatable(0f) }
    val bob = remember { Animatable(0f) }

    fun open() {
        if (stage != Stage.WRAPPED) return
        stage = Stage.OPENING
        scope.launch {
            if (reduceMotion) {
                lift.snapTo(1f); boxFade.snapTo(0f); coupon.snapTo(1f)
            } else {
                repeat(3) {
                    haptics.tick()
                    shake.animateTo(-9f, tween(55))
                    shake.animateTo(9f, tween(110))
                }
                shake.animateTo(0f, tween(55))
                launch { lift.animateTo(1f, tween(420)) }
                launch { boxFade.animateTo(0f, tween(360)) }
                coupon.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
            }
            haptics.celebrate()
            stage = Stage.OPEN
        }
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                (if (stage == Stage.OPEN) "it's yours" else "for you").uppercase(),
                style = BrandTextStyles.overline,
                color = colors.muted,
            )
            Text(
                when {
                    stage == Stage.OPEN -> gift.displayTitle
                    from != null -> "$from sent you something"
                    else -> "something came for you"
                },
                style = MaterialTheme.typography.headlineMedium,
                color = colors.ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp, bottom = 28.dp),
            )
            Box(Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
                if (stage != Stage.OPEN) {
                    GiftBox(
                        accent = accent,
                        ribbon = colors.hero,
                        lift = lift.value,
                        modifier = Modifier
                            .size(220.dp)
                            .alpha(boxFade.value)
                            .graphicsLayer {
                                rotationZ = shake.value
                                translationY = bob.value.dp.toPx()
                                val s = 0.85f + 0.15f * boxFade.value
                                scaleX = s
                                scaleY = s
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClickLabel = "Open the present",
                                onClick = ::open,
                            ),
                    )
                }
                if (coupon.value > 0f) {
                    RewardCard(
                        title = gift.displayTitle,
                        emoji = gift.emoji,
                        label = "${MemberColors.rewardLabel(gift.type, gift.themeColor)} · ready to use",
                        accent = accent,
                        seed = gift.id,
                        description = gift.description,
                        modifier = Modifier.graphicsLayer {
                            val s = 0.4f + 0.6f * coupon.value
                            scaleX = s
                            scaleY = s
                            alpha = coupon.value.coerceIn(0f, 1f)
                        },
                    )
                }
            }
            if (stage == Stage.WRAPPED) {
                Text(
                    "tap to open",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.muted,
                    modifier = Modifier.padding(top = 20.dp),
                )
            }
        }
        if (stage == Stage.OPEN) {
            BrandButton(
                text = if (remaining > 0) "Next present · $remaining more" else "Nice!",
                onClick = onDone,
                modifier = Modifier.fillMaxWidth(),
                accent = colors.win,
            )
        } else {
            BrandButton(text = "Open it", onClick = ::open, modifier = Modifier.fillMaxWidth(), enabled = stage == Stage.WRAPPED, accent = accent)
        }
        Spacer(Modifier.height(8.dp))
    }
    // A gentle idle wobble keeps the wrapped present from looking like a static picture.
    if (!reduceMotion && stage == Stage.WRAPPED) {
        LaunchedEffect(Unit) {
            while (true) {
                bob.animateTo(-6f, tween(700))
                bob.animateTo(0f, tween(700))
            }
        }
    }
}

/** The wrapped box: body, lid (lifting off as [lift] goes 0→1), ribbon both ways and a bow. */
@Composable
private fun GiftBox(accent: Accent, ribbon: Accent, lift: Float, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val bodyTop = h * 0.38f
        val bodyLeft = w * 0.12f
        val bodyWidth = w * 0.76f
        val corner = CornerRadius(w * 0.06f)
        val ribbonWidth = w * 0.13f
        val shadow = accent.content.copy(alpha = 0.18f)

        // Body
        drawRoundRect(accent.container, Offset(bodyLeft, bodyTop), Size(bodyWidth, h - bodyTop), corner)
        drawRect(shadow, Offset(bodyLeft, bodyTop), Size(bodyWidth, h * 0.05f))
        drawRect(ribbon.container, Offset(w / 2 - ribbonWidth / 2, bodyTop), Size(ribbonWidth, h - bodyTop))

        // Lid and bow, lifted and tipped as it opens
        val lidY = bodyTop - h * 0.14f - lift * h * 0.9f
        val lidLeft = w * 0.06f
        val lidWidth = w * 0.88f
        val tilt = -24f * lift
        rotate(tilt, pivot = Offset(w / 2, lidY + h * 0.07f)) {
            drawRoundRect(accent.container, Offset(lidLeft, lidY), Size(lidWidth, h * 0.16f), corner)
            drawRect(shadow, Offset(lidLeft, lidY + h * 0.13f), Size(lidWidth, h * 0.03f))
            drawRect(ribbon.container, Offset(w / 2 - ribbonWidth / 2, lidY), Size(ribbonWidth, h * 0.16f))
            val bowY = lidY - h * 0.06f
            drawOval(ribbon.container, Offset(w / 2 - w * 0.22f, bowY - h * 0.05f), Size(w * 0.2f, h * 0.13f))
            drawOval(ribbon.container, Offset(w / 2 + w * 0.02f, bowY - h * 0.05f), Size(w * 0.2f, h * 0.13f))
            drawCircle(ribbon.content.copy(alpha = 0.25f), radius = w * 0.045f, center = Offset(w / 2, bowY + h * 0.02f))
            drawCircle(ribbon.container, radius = w * 0.04f, center = Offset(w / 2, bowY + h * 0.02f))
        }
    }
}
