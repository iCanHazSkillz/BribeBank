package com.homeflixlab.bribebank.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.theme.Accent
import com.homeflixlab.bribebank.core.designsystem.theme.BrandTextStyles
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.navigation.ParentInboxKey
import com.homeflixlab.bribebank.navigation.ParentKidsKey
import com.homeflixlab.bribebank.navigation.ParentLibraryKey
import com.homeflixlab.bribebank.navigation.ParentProfileKey
import com.homeflixlab.bribebank.navigation.TabKey
import com.homeflixlab.bribebank.navigation.TeenActivityKey
import com.homeflixlab.bribebank.navigation.TeenMeKey
import com.homeflixlab.bribebank.navigation.TeenShopKey
import com.homeflixlab.bribebank.navigation.TeenTodayKey

/** One stop of the tour: the real screen it opens ([tab], and [then] on top) and what to say there. */
data class TourStop(val tab: TabKey, val title: String, val body: String, val then: NavKey? = null)

/**
 * The quick look around after making an account, and again from Me → "Show me around". It walks
 * through the app's own tabs rather than pictures of them, so people see where things are.
 */
object AppTour {
    fun stops(isParent: Boolean, isOwner: Boolean): List<TourStop> = if (isParent) parent(isOwner) else kid

    private fun parent(isOwner: Boolean) = listOf(
        TourStop(
            ParentKidsKey, "Kids",
            "Your kids and what they're up to. Tap Give to hand out tickets, a task or a reward. Tap a kid to see everything of theirs.",
        ),
        TourStop(
            ParentLibraryKey, "Library",
            "Your family's tasks and rewards, with a few examples to start from. Fill the store with things kids can buy with tickets.",
        ),
        TourStop(
            ParentInboxKey, "Inbox",
            "When a kid finishes a task or wants to use a reward, it waits here for your OK.",
        ),
        TourStop(
            ParentKidsKey, "You",
            if (isOwner) {
                "Tap your picture, top right, to get here. Under Family, make a recovery key: it's how you get back in if you forget your password."
            } else {
                "Tap your picture, top right, to get here: your look, notifications, account and family settings."
            },
            then = ParentProfileKey,
        ),
    )

    private val kid = listOf(
        TourStop(TeenTodayKey, "Today", "What's on your list and what it earns. Finish a task, mark it done, and a parent checks it."),
        TourStop(TeenShopKey, "Shop", "Spend your tickets here. Not enough yet? Pick something to save up for."),
        TourStop(TeenActivityKey, "Activity", "Your week, and everything you've earned and spent."),
        TourStop(TeenMeKey, "Me", "Pick your vibe, change your photo and turn on notifications."),
    )
}

/**
 * The tour's card, docked between the screen it's about and the tabs so it hides neither.
 * [wide] puts the buttons beside the text, for windows with little height.
 */
@Composable
fun TourCard(
    stops: List<TourStop>,
    index: Int,
    wide: Boolean,
    maxHeight: Dp,
    onStep: (Int) -> Unit,
    onEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = BribeBankTheme.colors
    val stop = stops[index]
    val last = index == stops.lastIndex
    val text: @Composable (Modifier) -> Unit = { textModifier ->
        Column(
            textModifier.verticalScroll(rememberScrollState()).semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("QUICK TOUR · ${index + 1} OF ${stops.size}", style = BrandTextStyles.overline)
            Text(stop.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            Text(stop.body, style = MaterialTheme.typography.bodyMedium)
        }
    }
    val buttons: @Composable () -> Unit = {
        if (!last) TextButton(onClick = onEnd) { Text("Skip", color = colors.hero.content) }
        BrandButton(
            if (last) "Got it" else "Next",
            onClick = { if (last) onEnd() else onStep(index + 1) },
            accent = Accent(colors.hero.content, colors.hero.container),
        )
    }
    Surface(
        modifier = modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        shape = MaterialTheme.shapes.large,
        color = colors.hero.container,
        contentColor = colors.hero.content,
    ) {
        if (wide) {
            Row(
                Modifier.heightIn(max = maxHeight).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                text(Modifier.weight(1f))
                buttons()
            }
        } else {
            Column(Modifier.heightIn(max = maxHeight).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                text(Modifier.weight(1f, fill = false))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (index > 0) TextButton(onClick = { onStep(index - 1) }) { Text("Back", color = colors.hero.content) }
                    Spacer(Modifier.weight(1f))
                    buttons()
                }
            }
        }
    }
}
