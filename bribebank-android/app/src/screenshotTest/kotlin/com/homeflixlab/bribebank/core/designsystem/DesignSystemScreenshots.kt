package com.homeflixlab.bribebank.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.BrandButtonStyle
import com.homeflixlab.bribebank.core.designsystem.component.BrandFab
import com.homeflixlab.bribebank.core.designsystem.component.CheckButton
import com.homeflixlab.bribebank.core.designsystem.component.BottomNavBar
import com.homeflixlab.bribebank.core.designsystem.component.GoalProgress
import com.homeflixlab.bribebank.core.designsystem.component.HeroBalance
import com.homeflixlab.bribebank.core.designsystem.component.NavItem
import com.homeflixlab.bribebank.core.designsystem.component.PillTabs
import com.homeflixlab.bribebank.core.designsystem.component.RewardCard
import com.homeflixlab.bribebank.core.designsystem.component.SectionHeader
import com.homeflixlab.bribebank.core.designsystem.component.StatusTag
import com.homeflixlab.bribebank.core.designsystem.component.StreakCard
import com.homeflixlab.bribebank.core.designsystem.component.TaskRow
import com.homeflixlab.bribebank.core.designsystem.component.TicketChip
import com.homeflixlab.bribebank.core.designsystem.component.TagButton
import com.homeflixlab.bribebank.core.designsystem.theme.Accent
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.designsystem.theme.MemberColors
import com.homeflixlab.bribebank.core.model.PrizeType
import com.homeflixlab.bribebank.core.model.AppTheme

class ThemeProvider : PreviewParameterProvider<AppTheme> {
    override val values = AppTheme.entries.asSequence()
}

@Composable
private fun Frame(theme: AppTheme, content: @Composable () -> Unit) {
    BribeBankTheme(theme) {
        Column(
            Modifier
                .width(390.dp)
                .background(BribeBankTheme.colors.background)
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) { content() }
    }
}

/** Hero, streak and section header: the top of the kid's Today screen. */
@PreviewTest
@Preview(widthDp = 390)
@Composable
fun HeroAndStreak(@PreviewParameter(ThemeProvider::class) theme: AppTheme) = Frame(theme) {
    HeroBalance(35, Modifier.padding(horizontal = 16.dp), todayDelta = 10, goal = GoalProgress("Movie night pick", 40, 35))
    StreakCard("4-day reading streak", filled = 4, total = 7, bonusHint = "+10\nat 7", modifier = Modifier.padding(horizontal = 16.dp))
    SectionHeader("on your list", trailing = "18 tickets up for grabs")
}

/** Task rows in their states, plus tags and chips. */
@PreviewTest
@Preview(widthDp = 390)
@Composable
fun Rows(@PreviewParameter(ThemeProvider::class) theme: AppTheme) = Frame(theme) {
    val c = BribeBankTheme.colors
    val pad = Modifier.padding(horizontal = 16.dp)
    TaskRow("Clean your room", pad, subtitle = "redo · \"Floor still has Lego\"", subtitleAccent = true, points = "+10", outline = c.attention) {
        CheckButton({}, "Add photo", icon = Icons.Rounded.PhotoCamera, accent = c.attention)
    }
    TaskRow("Empty the dishwasher", pad, subtitle = "due 7 PM · 3 h left", points = "+5") { CheckButton({}, "Mark done") }
    TaskRow("Mow the lawn", pad, subtitle = "first to grab it", points = "+25") { StatusTag("grab it", c.win) }
    Row(pad, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TicketChip(35)
        StatusTag("Check it", c.attention)
        StatusTag("waiting", c.dangerContainer)
    }
}

/** Buttons, tabs, FAB and the bottom nav bar. */
@PreviewTest
@Preview(widthDp = 390)
@Composable
fun Controls(@PreviewParameter(ThemeProvider::class) theme: AppTheme) = Frame(theme) {
    val pad = Modifier.padding(horizontal = 16.dp)
    Row(pad, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BrandButton("Approve", {})
        BrandButton("Send back", {}, style = BrandButtonStyle.Outline)
        BrandButton("Assign", {}, style = BrandButtonStyle.Secondary)
    }
    PillTabs(listOf("Tasks", "Rewards", "History"), 0, {}, pad)
    BrandFab("Give", Icons.Rounded.Add, {}, pad)
    BottomNavBar(
        items = listOf(
            NavItem("Today", Icons.Rounded.Home),
            NavItem("Shop", Icons.Rounded.ShoppingBag),
            NavItem("Activity", Icons.Rounded.BarChart, badgeCount = 2),
            NavItem("Me", Icons.Rounded.Person),
        ),
        selectedIndex = 0,
        onSelect = {},
    )
}

/** Rewards as coupons: each its own color and pattern. */
@PreviewTest
@Preview(widthDp = 390)
@Composable
fun Rewards(@PreviewParameter(ThemeProvider::class) theme: AppTheme) = Frame(theme) {
    val colors = BribeBankTheme.colors
    listOf(
        Triple("Movie night pick", "🍿", PrizeType.ACTIVITY),
        Triple("Bubble tea run", "🧋", PrizeType.FOOD),
        Triple("Stay up 30 min late", "🌙", PrizeType.PRIVILEGE),
    ).forEachIndexed { i, (title, emoji, type) ->
        val accent = MemberColors.accentForReward(null, title)
        RewardCard(
            title = title,
            emoji = emoji,
            label = "${MemberColors.rewardLabel(type)} · ready to use",
            accent = accent,
            seed = "seed-$i",
            description = if (i == 0) "You choose the movie, we bring snacks" else null,
            modifier = Modifier.padding(horizontal = 16.dp),
            actions = { TagButton("use it", Accent(accent.content, accent.container), {}) },
        )
    }
}

/** Tasks as pages from a to-do pad, payout stamped on. */
@PreviewTest
@Preview(widthDp = 390)
@Composable
fun Tasks(@PreviewParameter(ThemeProvider::class) theme: AppTheme) = Frame(theme) {
    listOf(
        Triple("Unload the dishwasher", "🍽️", listOf("📷 photo", "🔥 streak bonus")),
        Triple("Walk the dog", "🐕", listOf("2h to finish")),
        Triple("Read 20 minutes", "📚", emptyList()),
    ).forEachIndexed { i, (title, emoji, chips) ->
        val accent = MemberColors.accentForReward(null, title)
        com.homeflixlab.bribebank.core.designsystem.component.TaskCard(
            title = title,
            emoji = emoji,
            label = if (i == 0) "repeats daily" else "task",
            accent = accent,
            points = if (i == 2) null else "+${(i + 1) * 3}",
            chips = chips,
            modifier = Modifier.padding(horizontal = 16.dp),
            actions = if (i == 1) ({ TagButton("Assign", Accent(accent.content, accent.container), {}) }) else null,
        )
    }
}
