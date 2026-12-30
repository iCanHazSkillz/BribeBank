package com.homeflixlab.bribebank.feature.parent

import android.content.ClipData
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.auth.SessionState
import com.homeflixlab.bribebank.core.data.family.FamilyDataRepository
import com.homeflixlab.bribebank.core.data.remote.UserRemoteDataSource
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.BrandButtonStyle
import com.homeflixlab.bribebank.core.designsystem.component.BrandTopBar
import com.homeflixlab.bribebank.core.designsystem.component.PillTabs
import com.homeflixlab.bribebank.core.designsystem.component.TileIconButton
import com.homeflixlab.bribebank.core.designsystem.theme.BrandTextStyles
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.model.Family
import com.homeflixlab.bribebank.core.model.FamilyLimits
import com.homeflixlab.bribebank.core.data.invite.JoinInvite
import com.homeflixlab.bribebank.core.model.Role
import com.homeflixlab.bribebank.core.model.User
import com.homeflixlab.bribebank.core.network.ApiResult
import com.homeflixlab.bribebank.core.realtime.SyncTarget
import com.homeflixlab.bribebank.feature.auth.AuthErrorBanner
import com.homeflixlab.bribebank.feature.auth.AuthTextField
import com.homeflixlab.bribebank.feature.auth.MIN_PASSWORD_LENGTH
import com.homeflixlab.bribebank.feature.auth.PasswordField
import com.homeflixlab.bribebank.feature.home.LocalHome
import com.homeflixlab.bribebank.feature.home.homeContentPadding
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

/** How full the family is, and what the signed-in parent may add. */
data class FamilyRoom(val kids: Int, val parents: Int, val owner: Boolean) {
    val kidsFull: Boolean get() = kids >= FamilyLimits.MAX_KIDS
    val parentsFull: Boolean get() = parents >= FamilyLimits.MAX_PARENTS

    /** The roles this parent can add: kids for everyone, parents for the owner. */
    val roles: List<Role> get() = if (owner) listOf(Role.CHILD, Role.PARENT) else listOf(Role.CHILD)

    fun full(role: Role): Boolean = if (role == Role.PARENT) parentsFull else kidsFull

    /** Only worth mentioning once the family is close to a limit (two places or fewer left). */
    fun near(role: Role): Boolean = if (role == Role.PARENT) parents >= FamilyLimits.MAX_PARENTS - 2 else kids >= FamilyLimits.MAX_KIDS - 2

    /** "9 of 10 kids", for the roles close to their limit; null when neither is. */
    val nearNote: String?
        get() = listOf(Role.CHILD, Role.PARENT).filter(::near).map(::count).ifEmpty { null }?.joinToString(" · ")

    fun count(role: Role): String = when (role) {
        Role.PARENT -> "$parents of ${FamilyLimits.MAX_PARENTS} parents"
        Role.CHILD -> "$kids of ${FamilyLimits.MAX_KIDS} kids"
    }

    companion object {
        fun of(members: List<User>, family: Family?, me: User?) = FamilyRoom(
            kids = members.count { !it.isParent },
            parents = members.count { it.isParent },
            owner = family?.isOwner(me?.id) == true,
        )
    }
}

data class AddMemberForm(
    val role: Role = Role.CHILD,
    val displayName: String = "",
    val username: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val submitting: Boolean = false,
    val error: String? = null,
    /** The name of the account just made, for the "done" message. */
    val created: String? = null,
)

/** Sets up a kid's or parent's account on this phone (the other way is a join code). */
@HiltViewModel
class AddMemberViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val users: UserRemoteDataSource,
    private val repository: FamilyDataRepository,
) : ViewModel() {
    private val _form = MutableStateFlow(AddMemberForm())
    val form: StateFlow<AddMemberForm> = _form

    fun update(change: (AddMemberForm) -> AddMemberForm) = _form.update { change(it).copy(error = null, created = null) }

    fun submit() {
        val f = _form.value
        if (f.submitting) return
        val error = AddMemberRules.check(f)
        if (error != null) {
            _form.update { it.copy(error = error) }
            return
        }
        val familyId = (sessionRepository.state.value as? SessionState.SignedIn)?.currentUser?.user?.familyId ?: return
        _form.update { it.copy(submitting = true, error = null) }
        viewModelScope.launch {
            val result = users.createUser(familyId, f.username.trim().lowercase(), f.password, f.displayName.trim(), f.role)
            if (result is ApiResult.Success) repository.refresh(setOf(SyncTarget.MEMBERS, SyncTarget.HOME))
            _form.update {
                when (result) {
                    // A clean form for the next one, on the same tab.
                    is ApiResult.Success -> AddMemberForm(role = it.role, created = f.displayName.trim())
                    is ApiResult.Failure -> it.copy(submitting = false, error = ParentViewModel.errorText(result.error))
                }
            }
        }
    }
}

internal object AddMemberRules {
    /** The first problem with the form, in the order the fields appear, or null. */
    fun check(f: AddMemberForm): String? = when {
        f.displayName.isBlank() -> "Add their name."
        f.username.isBlank() -> "Pick a username for them."
        f.username.trim().any(Char::isWhitespace) -> "Usernames can't have spaces."
        f.password.length < MIN_PASSWORD_LENGTH -> "The password needs at least $MIN_PASSWORD_LENGTH characters."
        f.password != f.confirmPassword -> "The passwords don't match."
        else -> null
    }
}

/**
 * Add a kid, or (the owner only) a parent. The easy way is a join code they type on their own
 * phone; the other is making their account right here. Shows how full the family is.
 */
@Composable
fun AddMemberScreen(viewModel: AddMemberViewModel = hiltViewModel()) {
    val home = LocalHome.current
    val colors = BribeBankTheme.colors
    val form by viewModel.form.collectAsStateWithLifecycle()
    val room = FamilyRoom.of(home.data.members, home.ui.currentUser?.family, home.data.me)
    val role = form.role.takeIf { it in room.roles } ?: Role.CHILD
    val full = room.full(role)

    // imePadding: the list ends above the keyboard, so the focused field scrolls into view.
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = homeContentPadding()) {
        item {
            Row(Modifier.padding(start = 12.dp, top = 12.dp)) {
                TileIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = home.actions.back)
            }
            BrandTopBar(title = "add someone", overline = room.nearNote)
        }
        item {
            if (room.roles.size > 1) {
                PillTabs(
                    listOf("A kid", "A parent"),
                    room.roles.indexOf(role),
                    { i -> viewModel.update { it.copy(role = room.roles[i]) } },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            } else {
                Text(
                    "Only the family's owner can add parents.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }
        if (full) {
            item {
                Text(
                    "Your family has ${room.count(role)}, the most it can have. Remove someone first to add another.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.ink,
                    modifier = Modifier.padding(20.dp),
                )
            }
            return@LazyColumn
        }
        item { JoinCodeCard(role) }
        item {
            AddMemberFormCard(role, viewModel)
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

/** Makes the account on this phone: name, username and password for a new [role]. */
@Composable
fun AddMemberFormCard(role: Role, viewModel: AddMemberViewModel = hiltViewModel(key = "add-${role.name}")) {
    val colors = BribeBankTheme.colors
    val form by viewModel.form.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val who = if (role == Role.PARENT) "parent" else "kid"
    Column(
        Modifier
            .padding(16.dp)
            .fillMaxWidth()
            .border(2.dp, colors.line, MaterialTheme.shapes.large)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Or set up their account here", style = MaterialTheme.typography.titleMedium, color = colors.ink)
        Text(
            "Then tell them their username and password. They can change the password later.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
        )
        form.created?.let {
            Text("$it is in. You can add someone else.", style = MaterialTheme.typography.bodyMedium, color = colors.success)
        }
        AuthErrorBanner(form.error)
        AuthTextField(
            form.displayName, { v -> viewModel.update { it.copy(displayName = v) } }, "Their name", Icons.Filled.Badge,
            enabled = !form.submitting, capitalization = KeyboardCapitalization.Words,
        )
        AuthTextField(
            form.username, { v -> viewModel.update { it.copy(username = v) } }, "Their username", Icons.Filled.Person,
            enabled = !form.submitting, autofill = ContentType.NewUsername,
        )
        PasswordField(
            form.password, { v -> viewModel.update { it.copy(password = v) } }, "Password",
            placeholder = "At least $MIN_PASSWORD_LENGTH characters", enabled = !form.submitting,
            isNewPassword = true, imeAction = ImeAction.Next,
        )
        PasswordField(
            form.confirmPassword, { v -> viewModel.update { it.copy(confirmPassword = v) } }, "Confirm password",
            enabled = !form.submitting, isNewPassword = true, imeAction = ImeAction.Go,
            onImeAction = { focus.clearFocus(); viewModel.update { it.copy(role = role) }; viewModel.submit() },
        )
        BrandButton(
            "Add this $who",
            icon = Icons.Rounded.PersonAdd,
            loading = form.submitting,
            modifier = Modifier.fillMaxWidth(),
            onClick = { focus.clearFocus(); viewModel.update { it.copy(role = role) }; viewModel.submit() },
        )
    }
}

/**
 * A join code big enough to read out, with Copy (just the code) and Share. The kid code is for
 * every parent; the parent code only the owner sees. Codes last 24 hours; a missing or expired
 * one is renewed as soon as this card shows.
 */
@Composable
fun JoinCodeCard(role: Role, modifier: Modifier = Modifier) {
    val home = LocalHome.current
    val parent = LocalParent.current ?: return
    val ui by parent.ui.collectAsStateWithLifecycle()
    val colors = BribeBankTheme.colors
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val family = home.ui.currentUser?.family
    val now = remember(family) { Instant.now() }
    val (rawCode, expiry) = when (role) {
        Role.PARENT -> family?.parentJoinCode to family?.parentJoinCodeExpiry
        Role.CHILD -> family?.joinCode to family?.joinCodeExpiry
    }
    val code = rawCode?.takeIf { expiry?.isAfter(now) ?: true }
    val renewing = role in ui.renewingCodes
    LaunchedEffect(role, code == null, home.ui.offline) {
        if (code == null && !home.ui.offline) parent.renewJoinCode(role, quiet = true)
    }
    val who = if (role == Role.PARENT) "parent" else "kid"
    Column(
        modifier
            .padding(16.dp)
            .fillMaxWidth()
            .border(2.dp, colors.line, MaterialTheme.shapes.large)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Share a $who code", style = MaterialTheme.typography.titleMedium, color = colors.ink)
        Text(
            if (role == Role.PARENT) {
                "Tap Share to send a link that sets up their phone. If their phone is already connected, they can type the code instead. It makes them a parent, so only share it with another parent."
            } else {
                "Tap Share to send a link that sets up their phone. If their phone is already connected, they can type the code instead."
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
        )
        Text(
            code?.chunked(3)?.joinToString(" ") ?: "······",
            style = BrandTextStyles.points.copy(fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = 0.12.em),
            color = if (code != null) colors.ink else colors.muted,
            modifier = Modifier.semantics { contentDescription = code?.let { "Join code ${it.toList().joinToString(" ")}" } ?: "Getting a join code" },
        )
        Text(
            when {
                code == null && renewing -> "Getting a fresh code…"
                code == null -> "No code right now"
                else -> expiry?.let { "Works until ${JoinCodeFormat.until(it, now)}" } ?: "Works for 24 hours"
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (code != null) {
                BrandButton(
                    "Copy",
                    icon = Icons.Rounded.ContentCopy,
                    style = BrandButtonStyle.Secondary,
                    onClick = { scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Join code", code))) } },
                )
                BrandButton(
                    "Share",
                    icon = Icons.Rounded.Share,
                    onClick = {
                        home.actions.share(JoinShare.text(role, code, home.ui.settings.serverUrl))
                    },
                )
            } else {
                BrandButton("New code", loading = renewing, onClick = { parent.renewJoinCode(role) })
            }
        }
    }
}

/** What Share sends: the code, and the server's join link that opens the app with it filled in. */
internal object JoinShare {
    fun text(role: Role, code: String, serverUrl: String?): String {
        val intro = if (role == Role.PARENT) {
            "Join our family on BribeBank as a parent! Our code is $code (it works for 24 hours)."
        } else {
            "Join our family on BribeBank! Our join code is $code (it works for 24 hours)."
        }
        return if (serverUrl == null) intro else "$intro\n\nOpen this on your phone to join: ${JoinInvite.link(serverUrl, code)}"
    }
}
