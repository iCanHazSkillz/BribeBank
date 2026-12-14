package com.homeflixlab.bribebank.feature.parent

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentWidth
import com.homeflixlab.bribebank.core.designsystem.component.readableWidth
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.homeflixlab.bribebank.core.designsystem.component.BlockCard
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.BrandButtonStyle
import com.homeflixlab.bribebank.core.designsystem.component.TileIconButton
import com.homeflixlab.bribebank.core.designsystem.component.UserAvatar
import com.homeflixlab.bribebank.core.designsystem.theme.BrandTextStyles
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.designsystem.theme.MemberColors
import com.homeflixlab.bribebank.core.model.BountyStatus
import com.homeflixlab.bribebank.core.model.DenialReason
import com.homeflixlab.bribebank.core.model.PreviousAttempt
import com.homeflixlab.bribebank.core.network.MediaUrls
import com.homeflixlab.bribebank.feature.home.HomeFormat
import com.homeflixlab.bribebank.feature.home.LocalHome
import com.homeflixlab.bribebank.feature.home.homeContentPadding
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.ZoneId

/**
 * One finished task, full size: the photo (tap to zoom), the earlier attempt and your note if
 * it was sent back before, then Approve or Send back with a reason.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReviewScreen(assignmentId: String) {
    val home = LocalHome.current
    val parent = LocalParent.current ?: return
    val ui by parent.ui.collectAsStateWithLifecycle()
    val data = home.data
    val colors = BribeBankTheme.colors
    val zone = remember { ZoneId.systemDefault() }
    val now = remember(data) { Instant.now() }
    val task = data.inbox?.tasks?.firstOrNull { it.id == assignmentId }
        ?: data.allAssignments.firstOrNull { it.id == assignmentId }
    val waiting = task != null && task.status == BountyStatus.COMPLETED && assignmentId !in ui.hidden
    var sendingBack by rememberSaveable { mutableStateOf(false) }
    var reason by rememberSaveable { mutableStateOf<DenialReason?>(null) }
    var notes by rememberSaveable { mutableStateOf("") }
    var zoomed by remember { mutableStateOf<String?>(null) }
    var acted by rememberSaveable { mutableStateOf(false) }

    // Done here, or handled elsewhere (another parent, a notification): back to the inbox.
    LaunchedEffect(waiting) { if (!waiting && (acted || task != null)) home.actions.back() }

    val scroll = rememberScrollState()
    // Opening the reasons scrolls them into view above the buttons.
    LaunchedEffect(sendingBack) {
        // Follow the section while it expands, then let the parent scroll freely.
        if (sendingBack) withTimeoutOrNull(700) { snapshotFlow { scroll.maxValue }.collect { scroll.scrollTo(it) } }
    }
    val navBottom = homeContentPadding().calculateBottomPadding()
    val kid = task?.let { t -> data.members.firstOrNull { it.id == t.userId } }
    val kidName = kid?.displayName ?: "your kid"
    val points = task?.let(HomeFormat::points)

    // The buttons sit under the scroll area (not over it), and the keyboard shrinks both, so a
    // focused note field always scrolls into view above them.
    Column(Modifier.fillMaxSize().imePadding().readableWidth()) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scroll)
                .padding(16.dp)
                .padding(bottom = if (waiting || WindowInsets.isImeVisible) 0.dp else navBottom),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TileIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = home.actions.back)
            }
            if (task == null) {
                Text("That one's already been handled.", style = MaterialTheme.typography.bodyLarge, color = colors.muted)
                return@Column
            }
            val attempt = data.inbox?.previousAttempts?.get(task.id)

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (kid != null) UserAvatar(kid.displayName, kid.avatarUrl, MemberColors.accentFor(kid, data.members, colors), size = 52.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        "${task.bounty?.emoji.orEmpty()} ${task.bounty?.title ?: "Task"}".trim(),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        listOfNotNull(kidName, task.completedAt?.let { "sent ${HomeFormat.timeAgo(it, now, zone)}" }, if (attempt != null) "2nd try" else null)
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
                if (points != null) Text(points, style = BrandTextStyles.points)
            }

            if (task.bounty?.requiresPhoto == true || task.photoUrl != null) {
                Photo(
                    task.photoUrl,
                    "Photo proof",
                    // Short windows (a phone on its side) keep the whole photo in view.
                    Modifier.fillMaxWidth().wrapContentWidth().heightIn(max = 520.dp).aspectRatio(3f / 4f, matchHeightConstraintsFirst = true),
                ) { zoomed = task.photoUrl }
            }
            if (attempt != null) PreviousAttemptCard(attempt, now, zone) { zoomed = attempt.photoUrl }

            AnimatedVisibility(sendingBack && waiting) {
                SendBackForm(kidName, reason, notes, { reason = it }, { notes = it })
            }
        }

        if (waiting && task != null) {
            // Above the floating nav bar, or the keyboard while typing a note.
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 6.dp, bottom = if (WindowInsets.isImeVisible) 10.dp else navBottom),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!sendingBack) {
                    BrandButton("Send back", { sendingBack = true }, Modifier.weight(1f), style = BrandButtonStyle.Outline, enabled = assignmentId !in ui.busy)
                    BrandButton(
                        points?.let { "Approve · $it" } ?: "Approve",
                        { acted = true; parent.approveTask(task, kidName) },
                        Modifier.weight(1.3f),
                        accent = colors.win,
                        loading = assignmentId in ui.busy,
                    )
                } else {
                    BrandButton("Cancel", { sendingBack = false }, Modifier.weight(1f), style = BrandButtonStyle.Outline)
                    BrandButton(
                        if (reason == null) "Pick a reason" else "Send back",
                        { reason?.let { acted = true; parent.sendBack(task, kidName, it, notes) } },
                        Modifier.weight(1.3f),
                        accent = colors.attention,
                        enabled = reason != null,
                        loading = assignmentId in ui.busy,
                    )
                }
            }
        }
    }

    zoomed?.let { url -> PhotoViewer(url) { zoomed = null } }
}

@Composable
private fun PreviousAttemptCard(attempt: PreviousAttempt, now: Instant, zone: ZoneId, onPhoto: () -> Unit) {
    val colors = BribeBankTheme.colors
    BlockCard(modifier = Modifier.fillMaxWidth(), accent = colors.attention) {
        Text("LAST TRY", style = BrandTextStyles.overline)
        Text(
            "${attempt.deniedBy} sent it back ${HomeFormat.timeAgo(attempt.deniedAt, now, zone)}",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 2.dp),
        )
        Text(
            attempt.reason?.let(ParentCopy::reason) ?: "Sent back",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
        attempt.notes?.let { Text("\"$it\"", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp)) }
        attempt.photoUrl?.let { url ->
            Photo(url, "Photo from the last try", Modifier.padding(top = 12.dp).fillMaxWidth().height(140.dp), thumb = true, onClick = onPhoto)
        }
    }
}

@Composable
private fun Photo(url: String?, description: String, modifier: Modifier, thumb: Boolean = false, onClick: () -> Unit) {
    val colors = BribeBankTheme.colors
    val model = MediaUrls.model(url, thumb = thumb)
    Box(
        modifier
            .clip(MaterialTheme.shapes.large)
            .background(colors.surfaceHigh)
            .then(if (model != null) Modifier.clickable(onClickLabel = "Zoom in", role = Role.Image, onClick = onClick) else Modifier)
            .semantics { contentDescription = if (model != null) description else "No photo" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Image, contentDescription = null, tint = colors.muted, modifier = Modifier.size(40.dp))
        if (model != null) {
            AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

/** Full-screen photo: pinch to zoom, drag to pan, double-tap to zoom in or back out. */
@Composable
private fun PhotoViewer(url: String, onClose: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    fun clamp(o: Offset, s: Float): Offset {
        val maxX = size.width * (s - 1) / 2
        val maxY = size.height * (s - 1) / 2
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AsyncImage(
                model = MediaUrls.model(url),
                contentDescription = "Photo proof, zoomable",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { size = it }
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = { tap ->
                            if (scale > 1f) {
                                scale = 1f; offset = Offset.Zero
                            } else {
                                scale = 2.5f
                                offset = clamp((Offset(size.width / 2f, size.height / 2f) - tap) * 1.5f, 2.5f)
                            }
                        })
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 5f)
                            offset = if (scale == 1f) Offset.Zero else clamp(offset + pan, scale)
                        }
                    }
                    .graphicsLayer {
                        scaleX = scale; scaleY = scale
                        translationX = offset.x; translationY = offset.y
                    },
            )
            Box(Modifier.safeDrawingPadding().padding(12.dp)) {
                TileIconButton(Icons.Rounded.Close, "Close photo", onClick = onClose)
            }
        }
    }
}
