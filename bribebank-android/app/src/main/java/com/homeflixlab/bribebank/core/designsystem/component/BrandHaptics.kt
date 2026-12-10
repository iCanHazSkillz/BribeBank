package com.homeflixlab.bribebank.core.designsystem.component

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * Haptics for wins, approvals and swipes, through the View API: no VIBRATE permission, and it
 * respects the user's system haptics setting.
 */
class BrandHaptics(private val view: View) {
    /** A task done, an approval, a purchase. */
    fun confirm() = view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)

    /** Send back, a failed action. */
    fun reject() = view.performHapticFeedback(HapticFeedbackConstants.REJECT)

    /** Crossing a swipe threshold, stepping a counter. */
    fun tick() = view.performHapticFeedback(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CLOCK_TICK,
    )

    /** The win moment. */
    fun celebrate() {
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        view.postDelayed({ view.performHapticFeedback(HapticFeedbackConstants.GESTURE_END) }, 120)
    }
}

@Composable
fun rememberBrandHaptics(): BrandHaptics {
    val view = LocalView.current
    return remember(view) { BrandHaptics(view) }
}
