package com.homeflixlab.bribebank.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.homeflixlab.bribebank.MainActivity
import com.homeflixlab.bribebank.core.push.PushDestination

/*
 * Home-screen widgets, in the app's block style: one bold number on a brand color. They draw from
 * the saved WidgetSnapshot and open the matching screen when tapped.
 */

private object WidgetColors {
    val lime = Color(0xFFD7FA5A)
    val limeInk = Color(0xFF1A1A0A)
    val coral = Color(0xFFFF7B6E)
    val coralInk = Color(0xFF2B0E0A)
    val lilac = Color(0xFFC4B0FF)
    val lilacInk = Color(0xFF1D1530)
    val surface = Color(0xFF1F1A26)
    val surfaceInk = Color(0xFFF7F2FB)
    val muted = Color(0xFFB9AFC6)
}

private fun openApp(context: Context, destination: PushDestination) =
    actionStartActivity(
        Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .setData(Uri.parse(destination.toUri()))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
    )

@Composable
private fun Block(
    context: Context,
    color: Color,
    destination: PushDestination,
    content: @Composable () -> Unit,
) {
    Box(
        GlanceModifier
            .fillMaxSize()
            .cornerRadius(24.dp)
            .background(color)
            .padding(14.dp)
            .clickable(openApp(context, destination)),
        contentAlignment = Alignment.TopStart,
    ) { content() }
}

@Composable
private fun Label(text: String, ink: Color) =
    Text(text.uppercase(), style = TextStyle(color = ColorProvider(ink), fontSize = 11.sp, fontWeight = FontWeight.Bold))

@Composable
private fun BigNumber(value: String, ink: Color) =
    Text(value, style = TextStyle(color = ColorProvider(ink), fontSize = 40.sp, fontWeight = FontWeight.Bold))

@Composable
private fun Small(text: String, ink: Color, bold: Boolean = false, maxLines: Int = 1) =
    Text(
        text,
        maxLines = maxLines,
        style = TextStyle(color = ColorProvider(ink), fontSize = 13.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal),
    )

/** Signed out, or the wrong kind of account for this widget. */
@Composable
private fun Nudge(context: Context, color: Color, ink: Color, label: String, text: String) {
    Block(context, color, PushDestination.Home) {
        Column {
            Label(label, ink)
            Spacer(GlanceModifier.height(6.dp))
            Small(text, ink, bold = true, maxLines = 3)
        }
    }
}

private const val SIGN_IN = "Open BribeBank to sign in"
private const val FOR_KIDS = "This one's for kids' accounts"

/** Kid: tickets, today's gain and the goal bar (lime). */
class TicketsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = Widgets.read(context)
        provideContent { Tickets(context, snapshot) }
    }

    @Composable
    private fun Tickets(context: Context, s: WidgetSnapshot) {
        val ink = WidgetColors.limeInk
        when {
            !s.signedIn -> return Nudge(context, WidgetColors.lime, ink, "Tickets", SIGN_IN)
            s.isParent -> return Nudge(context, WidgetColors.lime, ink, "Tickets", FOR_KIDS)
        }
        Block(context, WidgetColors.lime, if (s.goal != null) PushDestination.Shop else PushDestination.Home) {
            Column(GlanceModifier.fillMaxWidth()) {
                Label("🎟 Tickets", ink)
                BigNumber(s.balance.toString(), ink)
                if (s.earnedToday > 0) Small("+${s.earnedToday} today", ink, bold = true)
                s.goal?.let { goal ->
                    Spacer(GlanceModifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = goal.progress,
                        modifier = GlanceModifier.fillMaxWidth().height(8.dp).cornerRadius(4.dp),
                        color = ColorProvider(ink),
                        backgroundColor = ColorProvider(ink.copy(alpha = 0.18f)),
                    )
                    Spacer(GlanceModifier.height(4.dp))
                    Small(if (goal.reached) "${goal.title} · you can get it!" else "${goal.title} · ${goal.remaining} to go", ink)
                }
            }
        }
    }
}

class TicketsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TicketsWidget()
}

/** Kid: the longest running streak (coral). */
class StreakWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = Widgets.read(context)
        provideContent { Streak(context, snapshot) }
    }

    @Composable
    private fun Streak(context: Context, s: WidgetSnapshot) {
        val ink = WidgetColors.coralInk
        when {
            !s.signedIn -> return Nudge(context, WidgetColors.coral, ink, "Streak", SIGN_IN)
            s.isParent -> return Nudge(context, WidgetColors.coral, ink, "Streak", FOR_KIDS)
        }
        Block(context, WidgetColors.coral, PushDestination.Home) {
            Column {
                Label("🔥 Streak", ink)
                val streak = s.streak
                if (streak == null) {
                    Spacer(GlanceModifier.height(6.dp))
                    Small("No streak yet", ink, bold = true)
                    Small("Keep a repeating task going to start one", ink, maxLines = 3)
                } else {
                    BigNumber(streak.days.toString(), ink)
                    Small(if (streak.days == 1) "day" else "days", ink, bold = true)
                    Small("${streak.emoji} ${streak.title}", ink)
                }
            }
        }
    }
}

class StreakWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StreakWidget()
}

/** Kid: what's left to do today. */
class TodoWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = Widgets.read(context)
        provideContent { Todo(context, snapshot) }
    }

    @Composable
    private fun Todo(context: Context, s: WidgetSnapshot) {
        val ink = WidgetColors.surfaceInk
        when {
            !s.signedIn -> return Nudge(context, WidgetColors.surface, ink, "To do", SIGN_IN)
            s.isParent -> return Nudge(context, WidgetColors.surface, ink, "To do", FOR_KIDS)
        }
        Block(context, WidgetColors.surface, PushDestination.Home) {
            Column(GlanceModifier.fillMaxWidth()) {
                val count = s.tasks.size + s.moreTasks
                Label(if (count == 0) "To do" else "To do · $count", WidgetColors.lime)
                Spacer(GlanceModifier.height(6.dp))
                if (s.tasks.isEmpty()) {
                    Small("All done ✨", ink, bold = true)
                    Small("Nothing left on your list", WidgetColors.muted)
                }
                s.tasks.forEach { task ->
                    Row(GlanceModifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(task.emoji, style = TextStyle(fontSize = 15.sp))
                        Spacer(GlanceModifier.width(8.dp))
                        Text(
                            task.title,
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight(),
                            style = TextStyle(color = ColorProvider(ink), fontSize = 14.sp, fontWeight = FontWeight.Medium),
                        )
                        task.note?.let { Small(it, if (it == "redo") WidgetColors.coral else WidgetColors.lime, bold = true) }
                    }
                }
                if (s.moreTasks > 0) Small("+${s.moreTasks} more", WidgetColors.muted)
            }
        }
    }
}

class TodoWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodoWidget()
}

/** Parent: how much is waiting, and from whom (lilac). */
class InboxWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = Widgets.read(context)
        provideContent { Inbox(context, snapshot) }
    }

    @Composable
    private fun Inbox(context: Context, s: WidgetSnapshot) {
        val ink = WidgetColors.lilacInk
        when {
            !s.signedIn -> return Nudge(context, WidgetColors.lilac, ink, "Inbox", SIGN_IN)
            !s.isParent -> return Nudge(context, WidgetColors.lilac, ink, "Inbox", "This one's for parents")
        }
        Block(context, WidgetColors.lilac, PushDestination.Inbox) {
            Column {
                Label("📥 Inbox", ink)
                BigNumber(s.waiting.toString(), ink)
                Small(if (s.waiting == 0) "All caught up" else "waiting for you", ink, bold = true)
                if (s.waitingKids.isNotEmpty()) Small(s.waitingKids.joinToString(" · "), ink, maxLines = 2)
            }
        }
    }
}

class InboxWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = InboxWidget()
}
