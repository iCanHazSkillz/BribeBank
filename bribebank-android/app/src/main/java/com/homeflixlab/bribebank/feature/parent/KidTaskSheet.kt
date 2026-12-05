package com.homeflixlab.bribebank.feature.parent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.BrandButtonStyle
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.model.BountyAssignment
import com.homeflixlab.bribebank.core.model.User
import com.homeflixlab.bribebank.feature.account.ConfirmDialog
import com.homeflixlab.bribebank.feature.home.HomeFormat
import java.time.Instant
import java.time.ZoneId

/** What a parent can do with one of a kid's tasks. */
object KidTaskActions {
    enum class Action { PAUSE, RESUME, STOP, REMOVE }

    fun of(task: BountyAssignment): List<Action> {
        val series = task.series
        return when {
            task.isRecurring && series != null && series.active ->
                listOf(if (series.paused) Action.RESUME else Action.PAUSE, Action.STOP)
            else -> listOf(Action.REMOVE)
        }
    }
}

/**
 * A kid's task, from their page: pause or resume a repeating one, stop it repeating, or take a
 * one-off off their list. Stopping and removing ask first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KidTaskSheet(task: BountyAssignment, kid: User, parent: ParentViewModel, onDismiss: () -> Unit) {
    val colors = BribeBankTheme.colors
    val title = task.bounty?.title ?: "Task"
    var confirm by rememberSaveable { mutableStateOf<KidTaskActions.Action?>(null) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        contentColor = colors.ink,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(
                if (task.series?.paused == true) "Paused. Nothing new comes until you resume it."
                else HomeFormat.taskLine(task, Instant.now(), ZoneId.systemDefault()).first,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )
            KidTaskActions.of(task).forEach { action ->
                when (action) {
                    KidTaskActions.Action.PAUSE -> BrandButton(
                        "Pause it", icon = Icons.Rounded.Pause, style = BrandButtonStyle.Secondary,
                        onClick = { parent.pauseSeries(task); onDismiss() }, modifier = Modifier.fillMaxWidth(),
                    )
                    KidTaskActions.Action.RESUME -> BrandButton(
                        "Resume it", icon = Icons.Rounded.PlayArrow,
                        onClick = { parent.resumeSeries(task); onDismiss() }, modifier = Modifier.fillMaxWidth(),
                    )
                    KidTaskActions.Action.STOP -> BrandButton(
                        "Stop repeating", icon = Icons.Rounded.Stop, style = BrandButtonStyle.Outline,
                        onClick = { confirm = action }, modifier = Modifier.fillMaxWidth(),
                    )
                    KidTaskActions.Action.REMOVE -> BrandButton(
                        "Take it off ${kid.displayName}'s list", icon = Icons.Rounded.Delete, style = BrandButtonStyle.Outline,
                        onClick = { confirm = action }, modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
    when (confirm) {
        KidTaskActions.Action.STOP -> ConfirmDialog(
            title = "Stop repeating $title?",
            text = "Today's goes away too, and ${kid.displayName}'s streak ends. You can send it again from the Library.",
            confirm = "Stop it",
            onConfirm = { confirm = null; parent.stopSeries(task, kid.displayName); onDismiss() },
            onDismiss = { confirm = null },
        )
        KidTaskActions.Action.REMOVE -> ConfirmDialog(
            title = "Take $title off ${kid.displayName}'s list?",
            text = "No tickets are paid for it.",
            confirm = "Take it off",
            onConfirm = { confirm = null; parent.removeTask(task, kid.displayName); onDismiss() },
            onDismiss = { confirm = null },
        )
        else -> Unit
    }
}
