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
import com.homeflixlab.bribebank.core.data.remote.ActivityRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.EconomyRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.UserRemoteDataSource
import com.homeflixlab.bribebank.core.data.family.WheelState
import com.homeflixlab.bribebank.core.model.AvatarChange
import com.homeflixlab.bribebank.core.model.SpinResult
import com.homeflixlab.bribebank.core.model.StoreItem
import com.homeflixlab.bribebank.core.model.UserUpdate
import com.homeflixlab.bribebank.core.model.WheelSegment
import com.homeflixlab.bribebank.core.data.remote.RewardRemoteDataSource
import com.homeflixlab.bribebank.core.data.settings.AppSettingsRepository
import com.homeflixlab.bribebank.core.data.win.SeenBalanceStore
import com.homeflixlab.bribebank.core.data.win.Win
import com.homeflixlab.bribebank.core.data.win.WinDetector
import com.homeflixlab.bribebank.core.data.win.GiftDetector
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
    /** Task, reward or store item ids with a request in flight (their buttons show progress). */
    val busy: Set<String> = emptySet(),
    /** The task whose photo is being shrunk and uploaded. */
    val uploadingPhotoFor: String? = null,
    /** The prize wheel while it's up: spinning until [SpinUi.result] arrives. */
    val spin: SpinUi? = null,
    val avatarBusy: Boolean = false,
    val deleting: Boolean = false,
)

/**
 * The wheel while it's up. [balance] drops by [cost] the moment a spin starts (then takes the
 * server's figure), and [spins] counts spins in this session so the "−cost" pop replays.
 */
data class SpinUi(
    val segments: List<WheelSegment>,
    val cost: Int,
    val balance: Int,
    val spins: Int = 1,
    val result: SpinResult? = null,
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
    private val seenRewards: com.homeflixlab.bribebank.core.data.win.SeenRewardsStore,
    private val notifier: com.homeflixlab.bribebank.core.push.PushNotifier,
    private val users: UserRemoteDataSource,
    private val activity: ActivityRemoteDataSource,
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

    private val givenRewards: Flow<List<AssignedReward>?> = repository.home.map { it.data?.rewards }

    /** Rewards given since the kid last looked: unwrapped together as one present, oldest first. */
    val gifts: StateFlow<List<AssignedReward>> = me.flatMapLatest { user ->
        if (user == null) return@flatMapLatest flowOf(emptyList())
        combine(seenRewards.seenRewards(user.id), givenRewards, celebrations) { seen, rewards, on ->
            if (!on || rewards == null) emptyList() else GiftDetector.unopened(seen, rewards)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The present was opened: remember everything in it, and clear their notifications. */
    fun unwrapped(opened: List<AssignedReward>) {
        opened.forEach { notifier.cancelNewReward(it.id) }
        viewModelScope.launch {
            val user = me.first() ?: return@launch
            val rewards = givenRewards.first().orEmpty()
            seenRewards.setSeenRewards(user.id, GiftDetector.remember(seenRewards.seenRewards(user.id).first(), rewards, opened.map { it.id }))
        }
    }

    init {
        // First sighting, or animations off: what's there is simply seen (the coupon just appears).
        viewModelScope.launch {
            me.flatMapLatest { user ->
                if (user == null) flowOf(null)
                else combine(seenRewards.seenRewards(user.id), givenRewards, celebrations) { seen, rewards, on -> Triple(user.id, seen, rewards to on) }
            }.collect { state ->
                val (userId, seen, rewardsOn) = state ?: return@collect
                val (rewards, on) = rewardsOn
                if (rewards == null) return@collect
                if (seen == null || (!on && GiftDetector.unopened(seen, rewards).isNotEmpty())) {
                    seenRewards.setSeenRewards(userId, seen.orEmpty() + GiftDetector.baseline(rewards))
                }
            }
        }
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

    /** Takes back a sent task while no parent has checked it; it goes back on the list as it was. */
    fun takeBack(task: BountyAssignment) = act(task.id) {
        val result = bounties.unsubmit(task.id)
        if (result is ApiResult.Success) say("taken back. it's on your list again")
        result
    }

    /** Drops a photo the kid decided not to send (camera shots only; gallery photos are theirs). */
    fun discardPhoto(photo: Uri) {
        viewModelScope.launch { photos.discardCapture(photo) }
    }

    // ---- Rewards ------------------------------------------------------------------------------

    fun useReward(reward: AssignedReward) = act(reward.id) {
        val result = rewards.claim(reward.id)
        if (result is ApiResult.Success) say("asked to use ${reward.title}")
        result
    }

    fun cancelReward(reward: AssignedReward) = act(reward.id) { rewards.cancelClaim(reward.id) }

    // ---- Shop ---------------------------------------------------------------------------------

    /** Buys a store item; a parent then hands it over (the purchase waits in their inbox). */
    fun buy(item: StoreItem) = act(item.id) {
        val user = me.first() ?: return@act null
        val result = economy.purchase(item.id, user.id)
        if (result is ApiResult.Success) say("${item.title} is yours. a parent will sort it out")
        repository.refresh(TICKET_TARGETS + SyncTarget.ASSIGNED_REWARDS)
        result
    }

    /** The heart: saves [item] as the goal, or clears it when it already is the goal. */
    fun toggleGoal(item: StoreItem) = act("goal-${item.id}") {
        val user = me.first() ?: return@act null
        val clearing = user.goalStoreItemId == item.id
        val result = app.setGoal(user.id, if (clearing) null else item.id)
        if (result is ApiResult.Success) say(if (clearing) "goal cleared" else "saving for ${item.title}")
        repository.refresh(setOf(SyncTarget.PROFILE, SyncTarget.HOME))
        result
    }

    /**
     * Starts a spin: the wheel turns right away and lands where the server says. "Spin again"
     * calls this with the wheel already up, which restarts it in place (no close and reopen).
     */
    fun spin(wheel: WheelState) {
        val open = _ui.value.spin
        if (open != null && open.result == null) return // already spinning
        viewModelScope.launch {
            val user = me.first() ?: return@launch
            val cost = wheel.config.spinCost
            _ui.update {
                val before = it.spin?.result?.newBalance ?: user.ticketBalance
                it.copy(
                    spin = SpinUi(
                        segments = it.spin?.segments ?: wheel.segments,
                        cost = cost,
                        balance = before - cost,
                        spins = (it.spin?.spins ?: 0) + 1,
                    ),
                )
            }
            when (val result = economy.spin(user.familyId, user.id)) {
                is ApiResult.Success -> {
                    _ui.update { it.copy(spin = it.spin?.copy(result = result.data, balance = result.data.newBalance)) }
                    // Leave the win baseline alone: setting it here, before the profile refreshes,
                    // made the old (higher) balance look like a +cost win for a moment. A lower
                    // balance moves the baseline down by itself (see init).
                }
                is ApiResult.Failure -> {
                    _ui.update { it.copy(spin = null) }
                    say(errorText(result.error))
                }
            }
            repository.refresh(TICKET_TARGETS + SyncTarget.ASSIGNED_REWARDS + SyncTarget.WHEEL)
        }
    }

    fun closeSpin() = _ui.update { it.copy(spin = null) }

    // ---- Activity -----------------------------------------------------------------------------

    fun markAllRead() {
        viewModelScope.launch {
            val user = me.first() ?: return@launch
            repository.mutate(setOf(SyncTarget.NOTIFICATIONS, SyncTarget.HOME)) { activity.markAllRead(user.id) }
        }
    }

    // ---- Me -----------------------------------------------------------------------------------

    /** New profile picture from the camera or gallery. */
    fun changeAvatar(photo: Uri) = updateAvatar {
        val bytes = runCatching { photos.compress(photo) }.getOrElse {
            say("couldn't read that photo. try another one")
            return@updateAvatar null
        }
        photos.discardCapture(photo)
        when (val upload = app.uploadImage(MediaKind.AVATAR, bytes)) {
            is ApiResult.Success -> AvatarChange.Set(upload.data.url)
            is ApiResult.Failure -> {
                say(errorText(upload.error))
                null
            }
        }
    }

    fun removeAvatar() = updateAvatar { AvatarChange.Remove }

    private fun updateAvatar(change: suspend () -> AvatarChange?) {
        if (_ui.value.avatarBusy) return
        _ui.update { it.copy(avatarBusy = true) }
        viewModelScope.launch {
            try {
                val user = me.first() ?: return@launch
                val avatar = change() ?: return@launch
                val result = repository.mutate(setOf(SyncTarget.PROFILE, SyncTarget.MEMBERS)) {
                    users.updateUser(user.id, UserUpdate(avatar = avatar))
                }
                if (result is ApiResult.Failure) say(errorText(result.error))
            } finally {
                _ui.update { it.copy(avatarBusy = false) }
            }
        }
    }

    /** Deletes this account for good, then signs out. The server may remove the family with it. */
    fun deleteAccount() {
        if (_ui.value.deleting) return
        _ui.update { it.copy(deleting = true) }
        viewModelScope.launch {
            val user = me.first()
            val result = if (user != null) users.deleteUser(user.id) else null
            when (result) {
                is ApiResult.Success -> sessionRepository.logout()
                is ApiResult.Failure -> say(errorText(result.error))
                null -> Unit
            }
            _ui.update { it.copy(deleting = false) }
        }
    }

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
                "ALREADY_CHECKED" -> "too late. a parent already checked it"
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
