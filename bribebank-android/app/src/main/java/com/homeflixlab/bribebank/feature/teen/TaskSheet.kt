package com.homeflixlab.bribebank.feature.teen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.homeflixlab.bribebank.core.designsystem.component.BlockCard
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.BrandButtonStyle
import com.homeflixlab.bribebank.core.designsystem.component.StatusTag
import com.homeflixlab.bribebank.core.designsystem.theme.Accent
import com.homeflixlab.bribebank.core.designsystem.theme.BrandTextStyles
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.model.BountyAssignment
import com.homeflixlab.bribebank.core.model.BountyStatus
import com.homeflixlab.bribebank.core.model.RewardKind
import com.homeflixlab.bribebank.feature.home.HomeFormat
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId

/** What the main button of a task does, given its state. */
enum class TaskAction { GRAB, START, DONE, PHOTO, WAITING, PAUSED }

/**
 * - Waiting for a check, or paused by a parent: nothing to do.
 * - Offered first-come-first-served: grab it. Offered with a deadline: start (starts the timer).
 * - Otherwise done, with a photo when the task asks for one (offered tasks are accepted on the way).
 */
fun taskAction(task: BountyAssignment): TaskAction = when {
    task.status == BountyStatus.COMPLETED -> TaskAction.WAITING
    task.series?.paused == true -> TaskAction.PAUSED
    task.status == BountyStatus.OFFERED && task.bounty?.isFcfs == true -> TaskAction.GRAB
    task.status == BountyStatus.OFFERED && task.bounty?.deadlineHours != null -> TaskAction.START
    task.bounty?.requiresPhoto == true -> TaskAction.PHOTO
    else -> TaskAction.DONE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskSheet(
    task: BountyAssignment,
    busy: Boolean,
    uploading: Boolean,
    onStart: () -> Unit,
    onDone: () -> Unit,
    onTakeBack: () -> Unit,
    capture: PhotoCapture,
    onDismiss: () -> Unit,
) {
    val colors = BribeBankTheme.colors
    val zone = remember { ZoneId.systemDefault() }
    // Ticks so the deadline countdown stays current while the sheet is open.
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(task.deadlineExpiresAt) {
        while (task.deadlineExpiresAt != null) {
            delay(30_000)
            now = Instant.now()
        }
    }
    val bounty = task.bounty
    val (line, redo) = HomeFormat.taskLine(task, now, zone)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        contentColor = colors.ink,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (!bounty?.emoji.isNullOrBlank()) {
                    Box(Modifier.size(52.dp).background(colors.surfaceHigh, CircleShape), contentAlignment = Alignment.Center) {
                        Text(bounty!!.emoji, style = MaterialTheme.typography.headlineSmall)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        bounty?.title ?: "Task",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() },
                    )
                    task.assignerName?.let { Text("from $it", style = MaterialTheme.typography.bodySmall, color = colors.muted) }
                }
                HomeFormat.points(task)?.let { Text(it, style = BrandTextStyles.points) }
            }

            // The redo card and the waiting tag below already say this.
            if (!redo && task.status != BountyStatus.COMPLETED) {
                Text(line, style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            }

            task.denial?.takeIf { task.status == BountyStatus.DENIED }?.let { denial ->
                BlockCard(accent = colors.attention, modifier = Modifier.fillMaxWidth()) {
                    Text("SENT BACK", style = BrandTextStyles.overline)
                    Text(HomeFormat.denialReason(denial.reason), style = MaterialTheme.typography.titleMedium)
                    denial.notes?.let { Text("\"$it\"", style = MaterialTheme.typography.bodyMedium) }
                }
            }

            if (bounty != null && bounty.ticketReward == null && bounty.rewardValue.isNotBlank()) {
                Detail("reward", bounty.rewardValue)
            }
            task.deadlineExpiresAt?.let { Detail("deadline", HomeFormat.due(it, now, zone)) }
            if (task.status == BountyStatus.OFFERED && bounty?.deadlineHours != null) {
                Detail("deadline", "${bounty.deadlineHours} h once you start")
            }
            if (task.isRecurring) Detail("repeats", HomeFormat.cadence(bounty?.recurrence?.cadence))
            if (bounty?.requiresPhoto == true) Detail("proof", "needs a photo")
            if (bounty?.isFcfs == true && task.status == BountyStatus.OFFERED) Detail("heads up", "first to grab it gets it")

            if (task.streakEnabled && bounty != null && bounty.streakMilestones.isNotEmpty()) {
                val streak = task.series?.currentStreak ?: 0
                Text("STREAK BONUSES", style = BrandTextStyles.overline, color = colors.muted, modifier = Modifier.padding(top = 4.dp))
                bounty.streakMilestones.sortedBy { it.threshold }.forEach { milestone ->
                    val reached = streak >= milestone.threshold
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatusTag(
                            "${milestone.threshold} in a row",
                            if (reached) colors.streak else Accent(colors.surfaceHigh, colors.ink),
                        )
                        Text(
                            if (milestone.rewardType == RewardKind.TICKETS) "+${milestone.rewardValue} tickets" else milestone.rewardValue,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            when (taskAction(task)) {
                TaskAction.WAITING -> {
                    StatusTag("sent. waiting for a check", Accent(colors.surfaceHigh, colors.ink))
                    // Until a parent looks at it, the kid can still change their mind.
                    BrandButton(
                        "Take it back",
                        onTakeBack,
                        Modifier.fillMaxWidth(),
                        style = BrandButtonStyle.Outline,
                        icon = Icons.AutoMirrored.Rounded.Undo,
                        loading = busy,
                    )
                    if (bounty?.requiresPhoto == true) {
                        Text("you'll need a new photo when you send it again", style = MaterialTheme.typography.bodySmall, color = colors.muted)
                    }
                }
                TaskAction.PAUSED -> StatusTag("paused for now", Accent(colors.surfaceHigh, colors.muted))
                TaskAction.GRAB -> BrandButton("Grab it", onStart, Modifier.fillMaxWidth(), accent = colors.win, loading = busy)
                TaskAction.START -> BrandButton("Start · timer begins", onStart, Modifier.fillMaxWidth(), loading = busy)
                TaskAction.DONE -> BrandButton(
                    if (redo) "Send it again" else "Done",
                    onDone,
                    Modifier.fillMaxWidth(),
                    icon = Icons.Rounded.Check,
                    accent = if (redo) colors.attention else null,
                    loading = busy,
                )
                TaskAction.PHOTO -> {
                    BrandButton(
                        if (uploading) "Sending photo…" else "Take a photo",
                        capture.takePhoto,
                        Modifier.fillMaxWidth(),
                        icon = Icons.Rounded.PhotoCamera,
                        accent = if (redo) colors.attention else null,
                        loading = busy,
                    )
                    BrandButton(
                        "Choose from gallery",
                        capture.chooseFromGallery,
                        Modifier.fillMaxWidth(),
                        style = BrandButtonStyle.Outline,
                        icon = Icons.Rounded.PhotoLibrary,
                        enabled = !busy,
                    )
                }
            }
        }
    }
}

@Composable
private fun Detail(label: String, value: String) {
    val colors = BribeBankTheme.colors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
