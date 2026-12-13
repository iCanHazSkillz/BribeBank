package com.homeflixlab.bribebank.feature.parent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.auth.SessionState
import com.homeflixlab.bribebank.core.data.family.FamilyDataRepository
import com.homeflixlab.bribebank.core.data.remote.AuthRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.BountyRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.EconomyRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.RewardRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.UserRemoteDataSource
import com.homeflixlab.bribebank.core.designsystem.theme.CardStyle
import com.homeflixlab.bribebank.core.model.CardStyleChange
import com.homeflixlab.bribebank.core.model.UserUpdate
import com.homeflixlab.bribebank.core.model.AssignedReward
import com.homeflixlab.bribebank.core.model.BountyAssignment
import com.homeflixlab.bribebank.core.model.BountyTemplate
import com.homeflixlab.bribebank.core.model.DenialReason
import com.homeflixlab.bribebank.core.model.FamilyLimits
import com.homeflixlab.bribebank.feature.auth.MIN_PASSWORD_LENGTH
import com.homeflixlab.bribebank.core.model.RewardTemplate
import com.homeflixlab.bribebank.core.model.Role
import com.homeflixlab.bribebank.core.model.User
import com.homeflixlab.bribebank.core.network.ApiError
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

/** What a parent hands out from the Give sheet. */
sealed interface Gift {
    data class Tickets(val amount: Int) : Gift
    data class Reward(val template: RewardTemplate) : Gift
    data class Task(val template: BountyTemplate) : Gift
}

/**
 * Where the Give sheet starts: kids or templates may already be chosen. [fromLibrary] opens the
 * Library's own sheet: just that kind of template, no tickets.
 */
data class GiveRequest(
    val kind: GiftKind = GiftKind.TICKETS,
    val kidIds: Set<String> = emptySet(),
    val templateIds: List<String> = emptyList(),
    val fromLibrary: Boolean = false,
)

enum class GiftKind { TICKETS, REWARD, TASK }

/** What the parent screens show in the snackbar. */
sealed interface ParentMessage {
    data class Text(val text: String) : ParentMessage
    /** With an Undo button: [onUndo] if it's tapped, otherwise [onDone] once it goes away. */
    class Undoable(val text: String, val onUndo: () -> Unit, val onDone: () -> Unit) : ParentMessage
}

data class ParentUiState(
    /** Inbox items with a request in flight (their buttons show progress). */
    val busy: Set<String> = emptySet(),
    /** Handled inbox items, hidden until the refreshed list drops them (back on failure). */
    val hidden: Set<String> = emptySet(),
    /** The Give sheet while it's open. */
    val give: GiveRequest? = null,
    /** Roles whose new join code is on its way. */
    val renewingCodes: Set<Role> = emptySet(),
)

/**
 * Parent actions: approve or send back finished tasks, approve or decline reward claims, and
 * give tickets, rewards or tasks. The kid's phone hears about each through realtime.
 */
@HiltViewModel
class ParentViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val repository: FamilyDataRepository,
    private val bounties: BountyRemoteDataSource,
    private val rewards: RewardRemoteDataSource,
    private val economy: EconomyRemoteDataSource,
    private val auth: AuthRemoteDataSource,
    private val users: UserRemoteDataSource,
    private val pendingGives: PendingGives,
    private val serverCompatibility: com.homeflixlab.bribebank.core.network.ServerCompatibility,
) : ViewModel() {

    private val _ui = MutableStateFlow(ParentUiState())
    val ui: StateFlow<ParentUiState> = _ui

    private val _messages = Channel<ParentMessage>(Channel.BUFFERED)
    /** One-off messages for the snackbar. */
    val messages: Flow<ParentMessage> = _messages.receiveAsFlow()

    private val me: User?
        get() = (sessionRepository.state.value as? SessionState.SignedIn)?.currentUser?.user

    // ---- Inbox --------------------------------------------------------------------------------

    fun approveTask(task: BountyAssignment, kidName: String) {
        val points = task.bounty?.ticketReward
        handle(task.id, if (points != null) "+$points to $kidName" else "approved for $kidName") { bounties.verify(task.id) }
    }

    fun sendBack(task: BountyAssignment, kidName: String, reason: DenialReason, notes: String?) {
        // "Not needed anymore" takes the task away instead of asking for a redo.
        val redo = reason != DenialReason.TOO_OLD_NO_LONGER_REQUIRED
        handle(task.id, if (redo) "sent back to $kidName" else "taken off $kidName's list") {
            bounties.deny(task.id, reason, notes?.trim()?.takeIf(String::isNotEmpty), allowResubmit = redo)
        }
    }

    fun approveClaim(claim: AssignedReward, kidName: String) {
        handle(claim.id, "$kidName can use ${claim.displayTitle}") { rewards.approve(claim.id) }
    }

    fun declineClaim(claim: AssignedReward, kidName: String) {
        val refund = if (claim.isStorePurchase) ". tickets went back" else ""
        handle(claim.id, "not now for $kidName$refund") { rewards.reject(claim.id) }
    }

    // ---- A kid's tasks ------------------------------------------------------------------------

    /** Pause a repeating task: no new ones come until it's resumed (the next one is skipped). */
    fun pauseSeries(task: BountyAssignment) {
        val series = task.series ?: return
        handle(task.id, "${task.bounty?.title ?: "Task"} is paused", hide = false) { bounties.pauseSeries(series.id) }
    }

    fun resumeSeries(task: BountyAssignment) {
        val series = task.series ?: return
        handle(task.id, "${task.bounty?.title ?: "Task"} is back on", hide = false) { bounties.resumeSeries(series.id) }
    }

    /** Stop repeating: today's one goes too. */
    fun stopSeries(task: BountyAssignment, kidName: String) {
        val series = task.series ?: return
        handle(task.id, "${task.bounty?.title ?: "Task"} won't repeat for $kidName anymore") { bounties.stopSeries(series.id) }
    }

    fun removeTask(task: BountyAssignment, kidName: String) {
        handle(task.id, "${task.bounty?.title ?: "Task"} taken off $kidName's list") { bounties.delete(task.id) }
    }

    /**
     * Hides the item at once (unless [hide] is false), runs [block], then refreshes. On failure
     * the item comes back with a message. Ignored while the same item is in flight (a double
     * tap, or swipe then button).
     */
    private fun handle(id: String, done: String, hide: Boolean = true, block: suspend () -> ApiResult<*>) {
        if (id in _ui.value.busy) return
        _ui.update { it.copy(busy = it.busy + id, hidden = if (hide) it.hidden + id else it.hidden) }
        viewModelScope.launch {
            val result = block()
            if (result is ApiResult.Failure) {
                _ui.update { it.copy(hidden = it.hidden - id) }
                say(errorText(result.error))
            } else {
                say(done)
            }
            // Refresh either way: a failure usually means another parent got there first.
            repository.refresh(INBOX_TARGETS)
            _ui.update { it.copy(busy = it.busy - id, hidden = if (result is ApiResult.Failure) it.hidden else it.hidden - id) }
        }
    }

    // ---- A kid's card -------------------------------------------------------------------------

    /**
     * Sets [kid]'s card style (M14), or back to the default look for null. A server from before
     * card styles answers "OK" but drops the change: that's caught here and the parent is told
     * the server needs an update instead.
     */
    fun setCardStyle(kid: User, style: CardStyle?) {
        if (style?.id == kid.cardStyle) return
        val id = "card:${kid.id}"
        if (id in _ui.value.busy) return
        val change = style?.let { CardStyleChange.Set(it.id) } ?: CardStyleChange.Clear
        _ui.update { it.copy(busy = it.busy + id) }
        viewModelScope.launch {
            when (val result = users.updateUser(kid.id, UserUpdate(cardStyle = change))) {
                is ApiResult.Failure -> say(errorText(result.error))
                is ApiResult.Success -> if (cardStyleSaved(style?.id, result.data)) {
                    say("${kid.displayName}'s card is ${style?.label ?: "back to its colour"}")
                } else {
                    serverCompatibility.reportOutdated()
                    say(com.homeflixlab.bribebank.feature.home.ServerOutdatedCopy.CARD_STYLE)
                }
            }
            repository.refresh(INBOX_TARGETS)
            _ui.update { it.copy(busy = it.busy - id) }
        }
    }

    // ---- Give ---------------------------------------------------------------------------------

    fun openGive(request: GiveRequest = GiveRequest()) {
        _ui.update { it.copy(give = request) }
    }

    fun closeGive() {
        _ui.update { it.copy(give = null) }
    }

    fun give(gift: Gift, kids: List<User>) = give(listOf(gift), kids)

    /**
     * Gives every one of [gifts] to each of [kids], after a few seconds in which the parent can
     * undo it (see [PendingGives]). The sheet closes at once; the snackbar says what's going
     * and offers Undo. Some can fail when sent (a task was deleted meanwhile); the rest still go
     * and a message says so.
     */
    fun give(gifts: List<Gift>, kids: List<User>) {
        val familyId = me?.familyId ?: return
        if (kids.isEmpty() || gifts.isEmpty()) return
        _ui.update { it.copy(give = null) }
        // An earlier give's Undo is about to be replaced by this one's: send that one now.
        pendingGives.releaseAll()
        val id = pendingGives.hold { send(familyId, gifts, kids) }
        _messages.trySend(
            ParentMessage.Undoable(
                text = ParentCopy.gave(gifts, kids.map(User::displayName)),
                onUndo = { say(if (pendingGives.cancel(id)) "Undone. Nothing was sent." else "Too late to undo: it was already sent.") },
                onDone = { pendingGives.release(id) },
            ),
        )
    }

    /** One request per gift and kid; only failures are reported (the give was already announced). */
    private suspend fun send(familyId: String, gifts: List<Gift>, kids: List<User>) {
        val failed = mutableListOf<ApiError>()
        var sent = 0
        for (gift in gifts) for (kid in kids) {
            val result = when (gift) {
                is Gift.Tickets -> economy.giveTickets(kid.id, gift.amount)
                is Gift.Reward -> rewards.assign(familyId, gift.template.id, kid.id)
                is Gift.Task -> bounties.assign(familyId, gift.template.id, kid.id)
            }
            if (result is ApiResult.Success) sent++ else failed += (result as ApiResult.Failure).error
        }
        repository.refresh(GIVE_TARGETS)
        when {
            failed.isEmpty() -> Unit
            sent > 0 -> say("${failed.size} of ${sent + failed.size} didn't go through")
            else -> say(errorText(failed.first()))
        }
    }

    // ---- Join code ----------------------------------------------------------------------------

    /**
     * Gets the family a fresh join code for [role] (codes last 24 hours; the parent code is the
     * owner's) and reloads the profile so every screen shows it. [quiet] skips the error message,
     * for the automatic renewal.
     */
    fun renewJoinCode(role: Role = Role.CHILD, quiet: Boolean = false) {
        if (role in _ui.value.renewingCodes) return
        _ui.update { it.copy(renewingCodes = it.renewingCodes + role) }
        viewModelScope.launch {
            val result = auth.regenerateJoinCode(role)
            if (result is ApiResult.Success) sessionRepository.refresh()
            else if (!quiet) say(errorText((result as ApiResult.Failure).error))
            _ui.update { it.copy(renewingCodes = it.renewingCodes - role) }
        }
    }

    private fun say(text: String) {
        _messages.trySend(ParentMessage.Text(text))
    }

    companion object {
        private val INBOX_TARGETS = setOf(
            SyncTarget.BOUNTY_ASSIGNMENTS, SyncTarget.ASSIGNED_REWARDS, SyncTarget.MEMBERS,
            SyncTarget.HISTORY, SyncTarget.HOME, SyncTarget.INBOX,
        )
        private val GIVE_TARGETS = INBOX_TARGETS

        /** Whether the server kept the card style it was sent (older servers drop it silently). */
        fun cardStyleSaved(requested: String?, returned: User): Boolean = returned.cardStyle == requested

        fun errorText(error: ApiError): String = when (error) {
            is ApiError.Http -> when (error.errorCode) {
                "INVALID_STATUS", "NOT_FOUND" -> "That was already handled. Here's the latest."
                "CANNOT_DENY_OWN_TASK", "CANNOT_VERIFY_OWN_TASK" -> "You can't check your own task."
                "SERIES_PAUSED" -> "That task is paused."
                "SERIES_INACTIVE" -> "That task doesn't repeat anymore."
                "OWNER_ONLY" -> "Only the family's owner can do that."
                "FAMILY_FULL_KIDS" -> "Your family already has ${FamilyLimits.MAX_KIDS} kids, the most it can have."
                "FAMILY_FULL_PARENTS" -> "Your family already has ${FamilyLimits.MAX_PARENTS} parents, the most it can have."
                "USERNAME_TAKEN" -> "That username is taken. Try another."
                "PASSWORD_TOO_SHORT" -> "The password needs at least $MIN_PASSWORD_LENGTH characters."
                else -> "Something went wrong. Try again."
            }
            is ApiError.Network, ApiError.NoServer -> "You're offline. Try again when you're back."
            is ApiError.Unauthorized -> "Please sign in again."
            is ApiError.Unexpected -> "Something went wrong. Try again."
        }
    }
}

/** Parent-facing wording, kept here so it can be unit tested. */
object ParentCopy {
    fun names(names: List<String>): String = when (names.size) {
        0 -> ""
        1 -> names[0]
        2 -> "${names[0]} and ${names[1]}"
        else -> names.dropLast(1).joinToString(", ") + " and " + names.last()
    }

    fun gift(gift: Gift): String = when (gift) {
        is Gift.Tickets -> if (gift.amount == 1) "1 ticket" else "${gift.amount} tickets"
        is Gift.Reward -> gift.template.title
        is Gift.Task -> gift.template.title
    }

    fun gave(gift: Gift, names: List<String>): String = gave(listOf(gift), names)

    /** "Dishes sent to Ava", "3 rewards for Ava and Leo". */
    fun gave(gifts: List<Gift>, names: List<String>): String = when {
        gifts.size == 1 && gifts[0] is Gift.Task -> "${gift(gifts[0])} sent to ${names(names)}"
        gifts.size == 1 -> "${gift(gifts[0])} for ${names(names)}"
        gifts.all { it is Gift.Task } -> "${gifts.size} tasks sent to ${names(names)}"
        gifts.all { it is Gift.Reward } -> "${gifts.size} rewards for ${names(names)}"
        else -> "${gifts.size} things for ${names(names)}"
    }

    /** The give button: "Give Movie night to Ava", "Send 3 tasks to Ava and Leo". */
    fun giveButton(gifts: List<Gift>, names: List<String>): String {
        val what = if (gifts.size == 1) gift(gifts[0]) else "${gifts.size} ${if (gifts.all { it is Gift.Task }) "tasks" else "rewards"}"
        val verb = if (gifts.all { it is Gift.Task }) "Send" else "Give"
        return "$verb $what to ${names(names)}"
    }

    /** "Not done well enough", etc.: short chip labels for the send-back reasons. */
    fun reason(reason: DenialReason): String = when (reason) {
        DenialReason.NOT_COMPLETED -> "Not done"
        DenialReason.NOT_COMPLETED_ADEQUATELY -> "Not done well enough"
        DenialReason.LOW_EFFORT -> "Rushed"
        DenialReason.INSTRUCTIONS_NOT_FOLLOWED -> "Didn't follow the steps"
        DenialReason.COMPLETED_AFTER_DEADLINE -> "Too late"
        DenialReason.TOO_OLD_NO_LONGER_REQUIRED -> "Not needed anymore"
        DenialReason.UNKNOWN -> "Other"
    }

    /** The reasons a parent can pick, most common first. */
    val REASONS = listOf(
        DenialReason.NOT_COMPLETED_ADEQUATELY,
        DenialReason.NOT_COMPLETED,
        DenialReason.LOW_EFFORT,
        DenialReason.INSTRUCTIONS_NOT_FOLLOWED,
        DenialReason.COMPLETED_AFTER_DEADLINE,
        DenialReason.TOO_OLD_NO_LONGER_REQUIRED,
    )
}
