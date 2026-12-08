package com.homeflixlab.bribebank.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.auth.SessionState
import com.homeflixlab.bribebank.core.data.family.FamilyDataRepository
import com.homeflixlab.bribebank.core.data.remote.BountyRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.RewardRemoteDataSource
import com.homeflixlab.bribebank.core.designsystem.component.TagButton
import com.homeflixlab.bribebank.core.designsystem.theme.BrandTextStyles
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.designsystem.theme.MemberColors
import com.homeflixlab.bribebank.core.network.ApiResult
import com.homeflixlab.bribebank.core.realtime.SyncTarget
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material3.SwipeToDismissBoxState

/** One archived task or reward, as the Archived sheet lists it. */
data class ArchivedTemplate(val id: String, val title: String, val emoji: String, val themeColor: String?)

data class ArchivedUi(val loading: Boolean = false, val items: List<ArchivedTemplate> = emptyList())

/**
 * Archiving library tasks and rewards. A swiped-away card is hidden at once ([hidden]) while the
 * server catches up; Undo restores it. Archived ones can also be brought back from the sheet.
 */
@HiltViewModel
class LibraryArchiveViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val repository: FamilyDataRepository,
    private val bounties: BountyRemoteDataSource,
    private val rewards: RewardRemoteDataSource,
) : ViewModel() {
    private val _hidden = MutableStateFlow<Set<String>>(emptySet())
    /** Archived here, maybe not yet gone from the family data: keep them out of the list. */
    val hidden: StateFlow<Set<String>> = _hidden

    private val _restores = MutableStateFlow<Map<String, Int>>(emptyMap())
    /**
     * Bumped each time one comes back. The list keeps a card's swipe state by its id, and a
     * restored card would otherwise return still swiped away (and archive itself again).
     */
    val restores: StateFlow<Map<String, Int>> = _restores

    private val _archived = MutableStateFlow(ArchivedUi())
    val archived: StateFlow<ArchivedUi> = _archived

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    private val familyId: String?
        get() = (sessionRepository.state.value as? SessionState.SignedIn)?.currentUser?.user?.familyId

    fun archive(kind: TemplateKind, id: String) {
        _hidden.update { it + id }
        viewModelScope.launch {
            val result = if (kind == TemplateKind.TASKS) bounties.archiveTemplate(id) else rewards.archiveTemplate(id)
            if (result is ApiResult.Failure) {
                _hidden.update { it - id }
                _messages.trySend(LibraryEditorViewModel.errorText(result.error))
            } else {
                repository.refresh(targets(kind))
            }
        }
    }

    /** Undo, or Restore from the sheet. */
    fun restore(kind: TemplateKind, id: String, title: String? = null) {
        viewModelScope.launch {
            val result = if (kind == TemplateKind.TASKS) bounties.restoreTemplate(id) else rewards.restoreTemplate(id)
            if (result is ApiResult.Failure) {
                _messages.trySend(LibraryEditorViewModel.errorText(result.error))
                return@launch
            }
            repository.refresh(targets(kind))
            _restores.update { it + (id to (it[id] ?: 0) + 1) }
            _hidden.update { it - id }
            _archived.update { ui -> ui.copy(items = ui.items.filterNot { it.id == id }) }
            title?.let { _messages.trySend("$it is back in the library") }
        }
    }

    fun loadArchived(kind: TemplateKind) {
        val family = familyId ?: return
        _archived.value = ArchivedUi(loading = true)
        viewModelScope.launch {
            val result = if (kind == TemplateKind.TASKS) {
                when (val r = bounties.archivedTemplates(family)) {
                    is ApiResult.Success -> ApiResult.Success(r.data.map { ArchivedTemplate(it.id, it.title, it.emoji, it.themeColor) })
                    is ApiResult.Failure -> r
                }
            } else {
                when (val r = rewards.archivedTemplates(family)) {
                    is ApiResult.Success -> ApiResult.Success(r.data.map { ArchivedTemplate(it.id, it.title, it.emoji, it.themeColor) })
                    is ApiResult.Failure -> r
                }
            }
            _archived.value = when (result) {
                is ApiResult.Success -> ArchivedUi(items = result.data)
                is ApiResult.Failure -> ArchivedUi().also { _messages.trySend(LibraryEditorViewModel.errorText(result.error)) }
            }
        }
    }

    private fun targets(kind: TemplateKind) =
        if (kind == TemplateKind.TASKS) setOf(SyncTarget.BOUNTY_TEMPLATES, SyncTarget.BOUNTY_ASSIGNMENTS) else setOf(SyncTarget.REWARD_TEMPLATES)
}

/** How far (share of the card's width) a swipe must be dragged before letting go acts on it. */
internal const val SWIPE_COMMIT_FRACTION = 0.4f

/**
 * A library card that swipes: right (and let go) archives it, left opens its editor. Screen
 * readers get both as actions.
 *
 * Deliberately hard to trigger: the card has to be dragged [SWIPE_COMMIT_FRACTION] of its width,
 * and a quick flick that hasn't gone that far springs back (the stock box acts on any fast
 * flick, which made scrolling the list archive things by accident).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibrarySwipeRow(
    title: String,
    onArchive: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
    /** A new value starts the swipe afresh (see [LibraryArchiveViewModel.restores]). */
    generation: Int = 0,
    content: @Composable () -> Unit,
) = key(generation) {
    val colors = BribeBankTheme.colors
    var width by remember { mutableFloatStateOf(0f) }
    // The check below needs the state it belongs to.
    val holder = remember { arrayOfNulls<SwipeToDismissBoxState>(1) }
    @Suppress("DEPRECATION") // confirmValueChange is the only way to veto a fling-only swipe.
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { target ->
            val dragged = holder[0]?.let { runCatching { abs(it.requireOffset()) }.getOrNull() } ?: 0f
            target == SwipeToDismissBoxValue.Settled || (width > 0f && dragged >= width * SWIPE_COMMIT_FRACTION)
        },
        positionalThreshold = { total -> total * SWIPE_COMMIT_FRACTION },
    )
    holder[0] = state
    val scope = rememberCoroutineScope()
    SwipeToDismissBox(
        state = state,
        modifier = modifier.onSizeChanged { width = it.width.toFloat() }.semantics {
            customActions = listOf(
                CustomAccessibilityAction("Archive $title") { onArchive(); true },
                CustomAccessibilityAction("Edit $title") { onEdit(); true },
            )
        },
        backgroundContent = {
            val direction = state.dismissDirection
            // The colour only comes in once letting go would act, so a short drag stays neutral.
            val armed = width > 0f && runCatching { abs(state.requireOffset()) }.getOrDefault(0f) >= width * SWIPE_COMMIT_FRACTION
            val (accent, icon, label) = when (if (armed) direction else SwipeToDismissBoxValue.Settled) {
                SwipeToDismissBoxValue.StartToEnd -> Triple(colors.dangerContainer, Icons.Rounded.Archive, "Archive")
                SwipeToDismissBoxValue.EndToStart -> Triple(colors.action, Icons.Rounded.Edit, "Edit")
                SwipeToDismissBoxValue.Settled -> Triple(null, null, null)
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(24.dp))
                    .background(accent?.container ?: colors.surface)
                    .padding(horizontal = 24.dp),
                contentAlignment = if (direction == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                if (accent != null && icon != null && label != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(icon, contentDescription = null, tint = accent.content)
                        Text(label, style = MaterialTheme.typography.titleSmall, color = accent.content)
                    }
                }
            }
        },
        onDismiss = { value ->
            when (value) {
                // The card leaves the list; if the archive fails it comes back as a fresh row.
                SwipeToDismissBoxValue.StartToEnd -> onArchive()
                SwipeToDismissBoxValue.EndToStart -> {
                    onEdit()
                    // The card stays: slide it back for when the editor closes.
                    scope.launch { state.reset() }
                }
                SwipeToDismissBoxValue.Settled -> Unit
            }
        },
    ) {
        content()
    }
}

/** Archived tasks or rewards, each with Restore. Opened from the library's menu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchivedSheet(kind: TemplateKind, onMessage: (String) -> Unit, onDismiss: () -> Unit, viewModel: LibraryArchiveViewModel = hiltViewModel()) {
    val colors = BribeBankTheme.colors
    val ui by viewModel.archived.collectAsStateWithLifecycle()
    LaunchedEffect(kind) { viewModel.loadArchived(kind) }
    LaunchedEffect(viewModel) { viewModel.messages.collect(onMessage) }
    val noun = if (kind == TemplateKind.TASKS) "tasks" else "rewards"
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        contentColor = colors.ink,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp)) {
            Text("ARCHIVED $noun".uppercase(), style = BrandTextStyles.overline, color = colors.muted)
            Text(
                "Kids keep anything already given from these. Restore one to use it again.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
            when {
                ui.loading -> Text("Loading…", style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(bottom = 24.dp))
                ui.items.isEmpty() -> Text("Nothing archived.", style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(bottom = 24.dp))
                else -> LazyColumn(Modifier.heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ui.items, key = { it.id }) { item ->
                        val accent = MemberColors.accentForReward(item.themeColor, item.title)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(accent.container)
                                .padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(item.emoji, style = MaterialTheme.typography.titleLarge)
                            Text(
                                item.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = accent.content,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TagButton("Restore", colors.action, onClick = { viewModel.restore(kind, item.id, item.title) })
                        }
                    }
                }
            }
            androidx.compose.foundation.layout.Spacer(Modifier.padding(bottom = 16.dp))
        }
    }
}
