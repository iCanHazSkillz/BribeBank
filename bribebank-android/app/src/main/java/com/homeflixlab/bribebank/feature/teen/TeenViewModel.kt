package com.homeflixlab.bribebank.feature.teen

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
import com.homeflixlab.bribebank.core.data.settings.AppSettingsRepository
import com.homeflixlab.bribebank.core.data.win.SeenBalanceStore
import com.homeflixlab.bribebank.core.data.win.Win
import com.homeflixlab.bribebank.core.data.win.WinDetector
import com.homeflixlab.bribebank.core.model.AssignedReward
import com.homeflixlab.bribebank.core.model.BountyAssignment
import com.homeflixlab.bribebank.core.model.BountyStatus
import com.homeflixlab.bribebank.core.model.Goal
import com.homeflixlab.bribebank.core.model.MediaKind
import com.homeflixlab.bribebank.core.model.User
import com.homeflixlab.bribebank.core.network.ApiError
import com.homeflixlab.bribebank.core.network.ApiResult
import com.homeflixlab.bribebank.core.realtime.SyncTarget
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the kid's screens need beyond the family data: in-flight actions. */
data class TeenUiState(
    /** Task or reward ids with a request in flight (their buttons show progress). */
    val busy: Set<String> = emptySet(),
    /** The task whose photo is being shrunk and uploaded. */
    val uploadingPhotoFor: String? = null,
)

/**
 * Kid actions: start/grab, done (with photo proof), use and cancel rewards, and the win moment.
 * Each change goes through [FamilyDataRepository.mutate], so the lists refresh right after; the
 * parent's phone hears about it through realtime.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TeenViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val repository: FamilyDataRepository,
    private val bounties: BountyRemoteDataSource,
    private val rewards: RewardRemoteDataSource,
    private val economy: EconomyRemoteDataSource,
    private val app: AppRemoteDataSource,
    private val photos: PhotoCompressor,
    private val seenBalances: SeenBalanceStore,
    settings: AppSettingsRepository,
) : ViewModel() {

    private val _ui = MutableStateFlow(TeenUiState())
    val ui: StateFlow<TeenUiState> = _ui

    private val _messages = Channel<String>(Channel.BUFFERED)
    /** One-off messages for the snackbar. */
    val messages: Flow<String> = _messages.receiveAsFlow()

    private val me: Flow<User?> = sessionRepository.state
        .map { (it as? SessionState.SignedIn)?.currentUser?.user?.takeUnless(User::isParent) }

    private val celebrations: Flow<Boolean> = settings.settings.map { it.celebrations }.distinctUntilChanged()

    /** The pending win moment, if tickets came in since the kid last looked. */
    val win: StateFlow<Win?> = me.flatMapLatest { user ->
        if (user == null) return@flatMapLatest flowOf(null)
        combine(
            seenBalances.seenBalance(user.id),
            repository.home.map { it.data?.goal },
            repository.history.map { it.data.orEmpty() },
            celebrations,
        ) { seen, goal, history, on ->
            if (on) WinDetector.detect(seen, user.ticketBalance, goal, history) else null
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // Keep the "seen" baseline in step whenever there is nothing to celebrate: the first
        // sighting, spending, or win animations turned off.
        viewModelScope.launch {
            me.flatMapLatest { user ->
                if (user == null) flowOf(null)
                else combine(seenBalances.seenBalance(user.id), celebrations) { seen, on -> Triple(user, seen, on) }
            }.collect { triple ->
                val (user, seen, on) = triple ?: return@collect
                val balance = user.ticketBalance
                if (seen == null || balance < seen || (!on && balance != seen)) {
                    seenBalances.setSeenBalance(user.id, balance)
                }
            }
        }
    }

    // ---- Tasks -------------------------------------------------------------------------------

    /** Accept an offered task: starts its deadline, or claims a first-come-first-served one. */
    fun start(task: BountyAssignment) = act(task.id) {
        val result = bounties.accept(task.id)
        if (result is ApiResult.Success && task.bounty?.isFcfs == true) say("it's yours. go get it")
        result
    }

    /**
     * Marks a task done. An offered task is accepted first, so simple chores take one tap.
     * With [photo], the picture is shrunk on the phone and uploaded before submitting.
     */
    fun done(task: BountyAssignment, photo: Uri? = null) = act(task.id) {
        if (task.status == BountyStatus.OFFERED) {
            val accepted = bounties.accept(task.id)
            if (accepted is ApiResult.Failure) return@act accepted
        }
        val photoUrl = if (photo != null) {
            _ui.update { it.copy(uploadingPhotoFor = task.id) }
            val upload = try {
                val bytes = runCatching { photos.compress(photo) }.getOrElse {
                    say("couldn't read that photo. try another one")
                    return@act null
                }
                app.uploadImage(MediaKind.TASK_PHOTO, bytes)
            } finally {
                _ui.update { it.copy(uploadingPhotoFor = null) }
                photos.discardCapture(photo)
            }
            when (upload) {
                is ApiResult.Success -> upload.data.url
                is ApiResult.Failure -> return@act upload
            }
        } else {
            null
        }
        val result = bounties.complete(task.id, photoUrl)
        if (result is ApiResult.Success) say("sent. waiting for a check")
        result
    }

    // ---- Rewards ------------------------------------------------------------------------------

    fun useReward(reward: AssignedReward) = act(reward.id) {
        val result = rewards.claim(reward.id)
        if (result is ApiResult.Success) say("asked to use ${reward.title}")
        result
    }

    fun cancelReward(reward: AssignedReward) = act(reward.id) { rewards.cancelClaim(reward.id) }

    // ---- Win moment ---------------------------------------------------------------------------

    /** Closes the win moment: this balance has now been seen. */
    fun dismissWin() {
        viewModelScope.launch { markSeen() }
    }

    /** "Get it" on a goal-unlocked win: buys the goal item (a parent then hands it over). */
    fun buyGoal(goal: Goal) {
        viewModelScope.launch {
            markSeen()
            val user = me.first() ?: return@launch
            val result = repository.mutate(TICKET_TARGETS + SyncTarget.ASSIGNED_REWARDS) {
                economy.purchase(goal.storeItemId, user.id)
            }
            when (result) {
                is ApiResult.Success -> say("${goal.title} is yours. a parent will sort it out")
                is ApiResult.Failure -> say(errorText(result.error))
            }
        }
    }

    private suspend fun markSeen() {
        val user = me.first() ?: return
        seenBalances.setSeenBalance(user.id, user.ticketBalance)
    }

    // ---- Helpers ------------------------------------------------------------------------------

    /** Runs one action for [id] (ignored while one is in flight), then refreshes the lists. */
    private fun act(id: String, block: suspend () -> ApiResult<*>?) {
        if (id in _ui.value.busy) return
        _ui.update { it.copy(busy = it.busy + id) }
        viewModelScope.launch {
            try {
                val result = block()
                if (result is ApiResult.Failure) say(errorText(result.error))
                // Refresh either way: a failure often means the task changed under us.
                repository.refresh(TASK_TARGETS)
            } finally {
                _ui.update { it.copy(busy = it.busy - id) }
            }
        }
    }

    private fun say(text: String) {
        _messages.trySend(text)
    }

    companion object {
        private val TASK_TARGETS = setOf(
            SyncTarget.BOUNTY_ASSIGNMENTS, SyncTarget.ASSIGNED_REWARDS, SyncTarget.HOME,
            SyncTarget.HISTORY, SyncTarget.NOTIFICATIONS,
        )
        private val TICKET_TARGETS = setOf(SyncTarget.PROFILE, SyncTarget.HOME, SyncTarget.WEEK, SyncTarget.HISTORY)

        /** Kid-friendly text for a failed action. */
        fun errorText(error: ApiError): String = when (error) {
            is ApiError.Http -> when (error.errorCode) {
                "SERIES_PAUSED" -> "this one's paused for now"
                "PHOTO_REQUIRED" -> "this one needs a photo"
                "INVALID_STATUS" -> "that already changed. here's the latest"
                "TASK_TAKEN" -> "too slow. someone else grabbed it"
                "NOT_FOUND" -> "that's gone. someone else may have grabbed it"
                "INSUFFICIENT_TICKETS" -> "not enough tickets yet"
                "INVALID_IMAGE" -> "that photo didn't work. try another one"
                else -> "something went wrong. try again"
            }
            is ApiError.Network, ApiError.NoServer -> "you're offline. try again when you're back"
            is ApiError.Unauthorized -> "please sign in again"
            is ApiError.Unexpected -> "something went wrong. try again"
        }
    }
}
