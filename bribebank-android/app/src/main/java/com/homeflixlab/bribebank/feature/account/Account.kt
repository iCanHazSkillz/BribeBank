package com.homeflixlab.bribebank.feature.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.auth.SessionState
import com.homeflixlab.bribebank.core.data.family.FamilyDataRepository
import android.net.Uri
import com.homeflixlab.bribebank.core.data.media.PhotoCompressor
import com.homeflixlab.bribebank.core.data.remote.AppRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.AuthRemoteDataSource
import com.homeflixlab.bribebank.core.model.AvatarChange
import com.homeflixlab.bribebank.core.model.MediaKind
import com.homeflixlab.bribebank.core.data.remote.EconomyRemoteDataSource
import com.homeflixlab.bribebank.core.data.remote.UserRemoteDataSource
import com.homeflixlab.bribebank.core.model.Family
import com.homeflixlab.bribebank.core.model.Role
import com.homeflixlab.bribebank.core.model.User
import com.homeflixlab.bribebank.core.model.UserUpdate
import com.homeflixlab.bribebank.core.network.ApiError
import com.homeflixlab.bribebank.core.network.ApiResult
import com.homeflixlab.bribebank.core.realtime.SyncTarget
import com.homeflixlab.bribebank.feature.auth.MIN_PASSWORD_LENGTH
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

/**
 * Who may do what to whom, the same rules the server applies (it checks again):
 * everyone edits themselves, any parent a kid, and only the owner another parent.
 */
object FamilyPermissions {
    fun isOwner(user: User?, family: Family?): Boolean = user?.isParent == true && family?.isOwner(user.id) == true

    fun canManage(me: User?, target: User, family: Family?): Boolean = when {
        me == null || me.familyId != target.familyId -> false
        me.id == target.id -> true
        !me.isParent -> false
        !target.isParent -> true
        else -> isOwner(me, family)
    }

    /** The owner changes other people's roles, but never their own (they hand over first). */
    fun canChangeRole(me: User?, target: User, family: Family?): Boolean =
        isOwner(me, family) && me?.id != target.id && family?.ownerId != target.id

    fun canMakeOwner(me: User?, target: User, family: Family?): Boolean =
        isOwner(me, family) && target.isParent && me?.id != target.id
}

/** What a section of the account screen is doing. */
enum class AccountJob { PROFILE, PASSWORD, ROLE, OWNER, REMOVE, RECOVERY_KEY, DELETE_FAMILY, CONVERSION_RATE, TIMEZONE, AVATAR }

data class AccountUi(
    val busy: Set<AccountJob> = emptySet(),
    /** Inline problems, per section. */
    val errors: Map<AccountJob, String> = emptyMap(),
    /** A recovery key that was just made: shown once. */
    val newRecoveryKey: String? = null,
    /** Bumped when a section saved, so its fields can reset (e.g. the password boxes). */
    val saved: Map<AccountJob, Int> = emptyMap(),
    /** The person was removed: the screen closes. */
    val removed: Boolean = false,
)

/**
 * Account changes: name and username, passwords, roles, ownership, removing someone, and the
 * owner's family settings (recovery key, deleting the family).
 */
@HiltViewModel
class AccountViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val users: UserRemoteDataSource,
    private val auth: AuthRemoteDataSource,
    private val repository: FamilyDataRepository,
    private val economy: EconomyRemoteDataSource,
    private val app: AppRemoteDataSource,
    private val photos: PhotoCompressor,
    private val quickLogin: com.homeflixlab.bribebank.core.data.auth.QuickLoginRepository,
) : ViewModel() {
    private val _ui = MutableStateFlow(AccountUi())
    val ui: StateFlow<AccountUi> = _ui

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    private val me: User?
        get() = (sessionRepository.state.value as? SessionState.SignedIn)?.currentUser?.user

    fun saveProfile(target: User, displayName: String, username: String) {
        val name = displayName.trim()
        val handle = username.trim().lowercase()
        val problem = AccountRules.profile(name, handle)
        if (problem != null) return fail(AccountJob.PROFILE, problem)
        run(AccountJob.PROFILE) {
            users.updateUser(
                target.id,
                UserUpdate(
                    displayName = name.takeIf { it != target.displayName },
                    username = handle.takeIf { it != target.username },
                ),
            ).also { if (it is ApiResult.Success) say("Saved") }
        }
    }

    fun setPassword(target: User, newPassword: String, confirm: String, current: String?) {
        val self = target.id == me?.id
        val problem = AccountRules.password(newPassword, confirm, if (self) current.orEmpty() else null)
        if (problem != null) return fail(AccountJob.PASSWORD, problem)
        run(AccountJob.PASSWORD) {
            val result = users.changePassword(target.id, newPassword, current.takeIf { self })
            if (result is ApiResult.Success) {
                result.data?.let {
                    sessionRepository.replaceToken(it)
                    // The change ended fingerprint sign-in on the server; this phone keeps it.
                    quickLogin.renewAfterPasswordChange()
                }
                say(
                    if (self) "Password changed. Your other phones were signed out."
                    else "${target.displayName}'s password is set. They'll sign in again with it.",
                )
            }
            result
        }
    }

    /** A new picture for [target]: shrunk here, uploaded, then set on their account. */
    fun setAvatar(target: User, picture: Uri) = run(AccountJob.AVATAR) {
        val bytes = runCatching { photos.compress(picture) }.getOrNull()
            ?: return@run ApiResult.Failure(ApiError.Unexpected(IllegalArgumentException("unreadable picture")))
        when (val upload = app.uploadImage(MediaKind.AVATAR, bytes)) {
            is ApiResult.Failure -> upload
            is ApiResult.Success -> users.updateUser(target.id, UserUpdate(avatar = AvatarChange.Set(upload.data.url)))
                .also { if (it is ApiResult.Success) say("New picture saved") }
        }
    }

    fun removeAvatar(target: User) = run(AccountJob.AVATAR) {
        users.updateUser(target.id, UserUpdate(avatar = AvatarChange.Remove)).also { if (it is ApiResult.Success) say("Picture removed") }
    }

    fun changeRole(target: User, role: Role) = run(AccountJob.ROLE) {
        users.updateUser(target.id, UserUpdate(role = role)).also {
            if (it is ApiResult.Success) say("${target.displayName} is now a ${if (role == Role.PARENT) "parent" else "kid"}")
        }
    }

    fun makeOwner(target: User) = run(AccountJob.OWNER) {
        auth.transferOwnership(target.id).also {
            if (it is ApiResult.Success) say("${target.displayName} owns the family now")
        }
    }

    fun remove(target: User) {
        val self = target.id == me?.id
        run(AccountJob.REMOVE) {
            val result = users.deleteUser(target.id)
            if (result is ApiResult.Success) {
                if (self) {
                    sessionRepository.logout()
                } else {
                    say("${target.displayName} was removed")
                    _ui.update { it.copy(removed = true) }
                }
            }
            result
        }
    }

    fun newRecoveryKey() = run(AccountJob.RECOVERY_KEY) {
        auth.regenerateRecoveryKey().also { result ->
            if (result is ApiResult.Success) _ui.update { it.copy(newRecoveryKey = result.data.key) }
        }
    }

    fun recoveryKeyShown() = _ui.update { it.copy(newRecoveryKey = null) }

    fun deleteFamily() = run(AccountJob.DELETE_FAMILY) {
        auth.deleteFamily().also { if (it is ApiResult.Success) sessionRepository.logout() }
    }

    /** How many tickets make $1 (the shop shows prices in dollars with it). */
    fun setConversionRate(text: String) {
        val rate = text.trim().toIntOrNull()
        if (rate == null || rate < 1) return fail(AccountJob.CONVERSION_RATE, "Use a whole number, 1 or more.")
        val familyId = me?.familyId ?: return
        run(AccountJob.CONVERSION_RATE) {
            economy.updateConversionRate(familyId, rate).also { if (it is ApiResult.Success) say("$rate tickets make \$1 now") }
        }
    }

    /** The family's timezone: when days start for streaks, deadlines and the weekly recap. */
    fun setTimezone(zone: String) {
        val id = AccountRules.timezone(zone) ?: return fail(AccountJob.TIMEZONE, "That isn't a timezone. Try one like America/Toronto.")
        val familyId = me?.familyId ?: return
        run(AccountJob.TIMEZONE) {
            economy.updateTimezone(familyId, id).also { if (it is ApiResult.Success) say("The family's days now follow $id") }
        }
    }

    fun clearError(job: AccountJob) = _ui.update { it.copy(errors = it.errors - job) }

    private fun fail(job: AccountJob, message: String) = _ui.update { it.copy(errors = it.errors + (job to message)) }

    private fun run(job: AccountJob, block: suspend () -> ApiResult<*>) {
        if (job in _ui.value.busy) return
        _ui.update { it.copy(busy = it.busy + job, errors = it.errors - job) }
        viewModelScope.launch {
            val result = block()
            if (result is ApiResult.Success) {
                repository.refresh(setOf(SyncTarget.MEMBERS, SyncTarget.HOME, SyncTarget.PROFILE, SyncTarget.WHEEL))
                sessionRepository.refresh()
            }
            _ui.update {
                it.copy(
                    busy = it.busy - job,
                    errors = if (result is ApiResult.Failure) it.errors + (job to errorText(result.error)) else it.errors,
                    saved = if (result is ApiResult.Success) it.saved + (job to (it.saved[job] ?: 0) + 1) else it.saved,
                )
            }
        }
    }

    private fun say(text: String) {
        _messages.trySend(text)
    }

    companion object {
        fun errorText(error: ApiError): String = when {
            error is ApiError.Http && error.errorCode == "WRONG_PASSWORD" -> "That isn't your current password."
            error is ApiError.Http && error.errorCode == "CANNOT_DEMOTE_ONLY_PARENT" -> "A family needs at least one parent."
            error is ApiError.Http && error.errorCode == "OWNER_MUST_BE_PARENT" -> "The owner has to stay a parent. Hand the family over first."
            error is ApiError.Http && error.errorCode == "OWNER_CHANGED" -> "Someone else owns the family now."
            else -> ParentViewModel.errorText(error)
        }
    }
}

internal object AccountRules {
    /** A real IANA zone id ("America/Toronto"), as typed or with spaces for underscores; else null. */
    fun timezone(typed: String): String? {
        val id = typed.trim().replace(' ', '_')
        if (id.isEmpty() || !id.contains('/')) return if (id == "UTC") id else null
        return java.time.ZoneId.getAvailableZoneIds().firstOrNull { it.equals(id, ignoreCase = true) }
    }

    fun profile(name: String, username: String): String? = when {
        name.isBlank() -> "Add a name."
        username.isBlank() -> "Add a username."
        username.any(Char::isWhitespace) -> "Usernames can't have spaces."
        else -> null
    }

    /** [current] is null when a parent sets a kid's password (no current one needed). */
    fun password(newPassword: String, confirm: String, current: String?): String? = when {
        current != null && current.isEmpty() -> "Enter your current password."
        newPassword.length < MIN_PASSWORD_LENGTH -> "The new password needs at least $MIN_PASSWORD_LENGTH characters."
        newPassword != confirm -> "The passwords don't match."
        else -> null
    }
}
