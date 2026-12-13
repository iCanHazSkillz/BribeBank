package com.homeflixlab.bribebank.feature.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.auth.SessionState
import com.homeflixlab.bribebank.core.data.family.FamilyDataRepository
import com.homeflixlab.bribebank.core.data.media.PhotoCompressor
import com.homeflixlab.bribebank.core.data.remote.AppRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.BountyRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.EconomyRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.RewardRemoteDataSource
import com.homeflixlab.bribebank.core.model.MediaKind
import com.homeflixlab.bribebank.core.network.ApiError
import com.homeflixlab.bribebank.core.network.ApiResult
import com.homeflixlab.bribebank.core.realtime.SyncTarget
import com.homeflixlab.bribebank.feature.parent.ParentViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class EditorUi(
    val saving: Boolean = false,
    val deleting: Boolean = false,
    val uploading: Boolean = false,
    val error: String? = null,
    /** Saved or deleted: the editor closes. */
    val done: Boolean = false,
    /** The id of the task or reward just saved (for a new one, its new id). */
    val savedId: String? = null,
)

/** Creates, changes and deletes library templates, store items and the wheel. */
@HiltViewModel
class LibraryEditorViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val repository: FamilyDataRepository,
    private val bounties: BountyRemoteDataSource,
    private val rewards: RewardRemoteDataSource,
    private val economy: EconomyRemoteDataSource,
    private val app: AppRemoteDataSource,
    private val photos: PhotoCompressor,
) : ViewModel() {
    private val _ui = MutableStateFlow(EditorUi())
    val ui: StateFlow<EditorUi> = _ui

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    private val familyId: String?
        get() = (sessionRepository.state.value as? SessionState.SignedIn)?.currentUser?.user?.familyId

    fun clearError() = _ui.update { it.copy(error = null) }

    // ---- Tasks --------------------------------------------------------------------------------

    fun saveTask(id: String?, form: TaskForm) {
        form.problem()?.let { return fail(it) }
        val draft = form.toDraft()
        save(setOf(SyncTarget.BOUNTY_TEMPLATES, SyncTarget.BOUNTY_ASSIGNMENTS), if (id == null) "${draft.title} is in the library" else "Saved") { family ->
            if (id == null) bounties.createTemplate(family, draft) else bounties.updateTemplate(id, draft)
        }
    }

    fun deleteTask(id: String, title: String) = delete(setOf(SyncTarget.BOUNTY_TEMPLATES, SyncTarget.BOUNTY_ASSIGNMENTS), "$title was deleted") {
        bounties.deleteTemplate(id)
    }

    // ---- Rewards ------------------------------------------------------------------------------

    fun saveReward(id: String?, form: RewardForm) {
        form.problem()?.let { return fail(it) }
        val draft = form.toDraft()
        save(setOf(SyncTarget.REWARD_TEMPLATES), if (id == null) "${draft.title} is in the library" else "Saved") { family ->
            if (id == null) rewards.createTemplate(family, draft) else rewards.updateTemplate(id, draft)
        }
    }

    fun deleteReward(id: String, title: String) = delete(setOf(SyncTarget.REWARD_TEMPLATES), "$title was deleted") {
        rewards.deleteTemplate(id)
    }

    // ---- Store --------------------------------------------------------------------------------

    /** [kidIds] hear about a new item when the form says to tell them. */
    fun saveItem(id: String?, form: StoreItemForm, kidIds: List<String>) {
        form.problem()?.let { return fail(it) }
        val draft = form.toDraft()
        save(setOf(SyncTarget.STORE_ITEMS, SyncTarget.HOME), if (id == null) "${draft.title} is in the shop" else "Saved") { family ->
            if (id == null) economy.createStoreItem(family, draft, if (form.tellKids) kidIds else emptyList())
            else economy.updateStoreItem(id, draft)
        }
    }

    fun deleteItem(id: String, title: String) = delete(setOf(SyncTarget.STORE_ITEMS, SyncTarget.HOME), "$title left the shop") {
        economy.deleteStoreItem(id)
    }

    /** Shrinks and uploads a store picture; [onUploaded] gets its `/media/…` address. */
    fun uploadPicture(uri: Uri, onUploaded: (String) -> Unit) {
        if (_ui.value.uploading) return
        _ui.update { it.copy(uploading = true, error = null) }
        viewModelScope.launch {
            val bytes = runCatching { photos.compress(uri) }.getOrNull()
            val result = bytes?.let { app.uploadImage(MediaKind.STORE_ITEM, it) }
            _ui.update { it.copy(uploading = false) }
            when (result) {
                null -> fail("That picture couldn't be opened. Try another.")
                is ApiResult.Success -> onUploaded(result.data.url)
                is ApiResult.Failure -> fail(errorText(result.error))
            }
        }
    }

    // ---- Wheel --------------------------------------------------------------------------------

    fun saveWheel(form: WheelForm) {
        form.problem()?.let { return fail(it) }
        save(setOf(SyncTarget.WHEEL), "The wheel is saved") { family ->
            economy.updateWheel(family, form.toDrafts(), form.spinCost.toInt())
        }
    }

    fun resetWheel() = save(setOf(SyncTarget.WHEEL), "The wheel is back to the starting prizes") { family -> economy.resetWheel(family) }

    // ---- Shared -------------------------------------------------------------------------------

    private fun save(targets: Set<SyncTarget>, done: String, block: suspend (familyId: String) -> ApiResult<*>) {
        val family = familyId ?: return
        if (_ui.value.saving || _ui.value.deleting) return
        _ui.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            val result = block(family)
            finish(result, targets, done) { copy(saving = false) }
        }
    }

    private fun delete(targets: Set<SyncTarget>, done: String, block: suspend () -> ApiResult<*>) {
        if (_ui.value.saving || _ui.value.deleting) return
        _ui.update { it.copy(deleting = true, error = null) }
        viewModelScope.launch {
            val result = block()
            finish(result, targets, done) { copy(deleting = false) }
        }
    }

    private suspend fun finish(result: ApiResult<*>, targets: Set<SyncTarget>, done: String, idle: EditorUi.() -> EditorUi) {
        if (result is ApiResult.Success) {
            repository.refresh(targets)
            _messages.trySend(done)
            val savedId = when (val saved = (result as ApiResult.Success).data) {
                is com.homeflixlab.bribebank.core.model.RewardTemplate -> saved.id
                is com.homeflixlab.bribebank.core.model.BountyTemplate -> saved.id
                else -> null
            }
            _ui.update { it.idle().copy(done = true, savedId = savedId) }
        } else {
            _ui.update { it.idle().copy(error = errorText((result as ApiResult.Failure).error)) }
        }
    }

    private fun fail(message: String) = _ui.update { it.copy(error = message) }

    companion object {
        fun errorText(error: ApiError): String =
            (error as? ApiError.Http)?.errorCode?.let(LibraryErrors::text) ?: ParentViewModel.errorText(error)
    }
}
