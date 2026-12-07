package com.homeflixlab.bribebank.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.auth.SessionState
import com.homeflixlab.bribebank.core.data.family.FamilyDataRepository
import com.homeflixlab.bribebank.core.model.BountyStatus
import com.homeflixlab.bribebank.core.model.CurrentUser
import com.homeflixlab.bribebank.core.model.Home
import com.homeflixlab.bribebank.di.ApplicationScope
import com.homeflixlab.bribebank.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the home-screen widgets show: a small copy of the signed-in person's numbers, saved so a
 * widget can draw without the app running. Holds no more than the widgets themselves display.
 */
@Serializable
data class WidgetSnapshot(
    val signedIn: Boolean = false,
    val isParent: Boolean = false,
    val balance: Int = 0,
    val earnedToday: Int = 0,
    val goal: WidgetGoal? = null,
    val streak: WidgetStreak? = null,
    val tasks: List<WidgetTask> = emptyList(),
    val moreTasks: Int = 0,
    val waiting: Int = 0,
    val waitingKids: List<String> = emptyList(),
) {
    companion object {
        const val MAX_TASKS = 4

        fun from(user: CurrentUser?, home: Home?): WidgetSnapshot {
            if (user == null) return WidgetSnapshot()
            if (user.user.isParent) {
                val kids = home?.kids.orEmpty().filter { it.waitingCount > 0 }
                return WidgetSnapshot(
                    signedIn = true,
                    isParent = true,
                    waiting = home?.inboxCount ?: kids.sumOf { it.waitingCount },
                    waitingKids = kids.map { "${it.displayName} ${it.waitingCount}" },
                )
            }
            val open = home?.tasks.orEmpty()
                .filter { it.status in OPEN }
                // Redos first, then new ones, then the rest, as on Today.
                .sortedBy { OPEN.indexOf(it.status) }
            return WidgetSnapshot(
                signedIn = true,
                balance = user.user.ticketBalance,
                earnedToday = home?.today?.earned ?: 0,
                goal = home?.goal?.let { WidgetGoal(it.title, it.cost, it.remaining.coerceAtLeast(0), it.reached) },
                streak = home?.streaks.orEmpty().filter { !it.paused && it.currentStreak > 0 }.maxByOrNull { it.currentStreak }
                    ?.let { WidgetStreak(it.currentStreak, it.title, it.emoji) },
                tasks = open.take(MAX_TASKS).map { task ->
                    WidgetTask(
                        emoji = task.bounty?.emoji ?: "✅",
                        title = task.bounty?.title ?: "Task",
                        note = when (task.status) {
                            BountyStatus.DENIED -> "redo"
                            BountyStatus.OFFERED -> "new"
                            else -> null
                        },
                    )
                },
                moreTasks = (open.size - MAX_TASKS).coerceAtLeast(0),
            )
        }

        private val OPEN = listOf(BountyStatus.DENIED, BountyStatus.OFFERED, BountyStatus.IN_PROGRESS)
    }
}

@Serializable
data class WidgetGoal(val title: String, val cost: Int, val remaining: Int, val reached: Boolean) {
    val progress: Float get() = if (cost <= 0 || reached) 1f else ((cost - remaining).toFloat() / cost).coerceIn(0f, 1f)
}

@Serializable
data class WidgetStreak(val days: Int, val title: String, val emoji: String)

@Serializable
data class WidgetTask(val emoji: String, val title: String, val note: String?)

/** Saves the snapshot (no-backup storage: it belongs to this phone's session) and redraws widgets. */
@Singleton
class Widgets @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sessions: SessionRepository,
    private val repository: FamilyDataRepository,
    private val json: Json,
    @ApplicationScope private val scope: CoroutineScope,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private val file get() = file(context)

    /** Follows the session and the family data for the app's lifetime. */
    @OptIn(FlowPreview::class)
    fun start() {
        scope.launch {
            combine(sessions.state, repository.home) { state, home ->
                when (state) {
                    SessionState.Loading -> null
                    is SessionState.SignedOut -> WidgetSnapshot()
                    // Wait for the family data rather than flashing empty widgets.
                    is SessionState.SignedIn -> home.data?.let { WidgetSnapshot.from(state.currentUser, it) }
                }
            }
                .filterNotNull()
                .debounce(DEBOUNCE_MS)
                .distinctUntilChanged()
                .collect { snapshot ->
                    if (snapshot != read()) {
                        withContext(io) { file.writeText(json.encodeToString(WidgetSnapshot.serializer(), snapshot)) }
                        updateAll()
                    }
                }
        }
    }

    private suspend fun read(): WidgetSnapshot = withContext(io) { read(context, json) }

    suspend fun updateAll() {
        runCatching {
            TicketsWidget().updateAll(context)
            StreakWidget().updateAll(context)
            TodoWidget().updateAll(context)
            InboxWidget().updateAll(context)
        }
    }

    companion object {
        private const val DEBOUNCE_MS = 500L
        private val fallbackJson = Json { ignoreUnknownKeys = true }

        private fun file(context: Context) = File(context.noBackupFilesDir, "widgets.json")

        /** For the widgets themselves; anything unreadable shows as signed out. */
        fun read(context: Context, json: Json = fallbackJson): WidgetSnapshot = runCatching {
            json.decodeFromString(WidgetSnapshot.serializer(), file(context).readText())
        }.getOrDefault(WidgetSnapshot())
    }
}
