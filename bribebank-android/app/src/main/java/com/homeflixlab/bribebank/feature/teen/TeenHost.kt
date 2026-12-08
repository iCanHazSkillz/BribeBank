package com.homeflixlab.bribebank.feature.teen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.BrandButtonStyle
import com.homeflixlab.bribebank.core.designsystem.component.WIN_AUTO_DISMISS_MILLIS
import com.homeflixlab.bribebank.core.designsystem.component.WinMoment
import com.homeflixlab.bribebank.core.designsystem.theme.BrandTextStyles
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.data.win.Win

/** The kid's action holder, for the tab screens. Only provided when a kid is signed in. */
val LocalTeen = staticCompositionLocalOf<TeenViewModel?> { null }

/**
 * Wraps the kid shell: provides [TeenViewModel] to the tabs, sends its messages to the
 * snackbar, and shows the win moment over whichever tab is open (live, or on the next open).
 */
@Composable
fun TeenHost(onMessage: (String) -> Unit, content: @Composable () -> Unit) {
    val teen: TeenViewModel = hiltViewModel()
    val win by teen.win.collectAsStateWithLifecycle()
    LaunchedEffect(teen) { teen.messages.collect(onMessage) }
    CompositionLocalProvider(LocalTeen provides teen) { content() }
    val gifts by teen.gifts.collectAsStateWithLifecycle()
    val ui by teen.ui.collectAsStateWithLifecycle()
    when {
        // The wheel finishes its spin (and shows what it landed on) before anything else.
        ui.spin != null -> Unit
        win != null -> WinScreen(win!!, teen)
        // Presents wait for the win moment to close; everything given arrives in one box.
        gifts.isNotEmpty() -> GiftUnboxing(
            gifts,
            fromName = { gift -> gift.assignedBy.substringBefore(' ').takeIf { it.isNotBlank() } },
            onUnwrapped = teen::unwrapped,
        )
    }
}

@Composable
private fun WinScreen(win: Win, teen: TeenViewModel) {
    val goal = win.goalUnlocked
    WinMoment(
        overline = "nice",
        amount = "+${win.amount}",
        headline = win.headline,
        body = "you have ${win.newBalance} tickets now",
        onDismiss = teen::dismissWin,
        // A goal-unlocked win asks a question (Get it / Keep saving), so it waits for an answer.
        autoDismissMillis = if (goal == null) WIN_AUTO_DISMISS_MILLIS else null,
        bottom = goal?.let {
            {
                val colors = BribeBankTheme.colors
                Text("GOAL UNLOCKED", style = BrandTextStyles.overline, color = colors.muted)
                Text("you can get ${goal.title}", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BrandButton("Keep saving", teen::dismissWin, Modifier.weight(1f), style = BrandButtonStyle.Outline)
                    BrandButton("Get it", { teen.buyGoal(goal) }, Modifier.weight(1f), accent = colors.win)
                }
            }
        },
    )
}
