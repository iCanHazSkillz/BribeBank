package com.homeflixlab.bribebank.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.UserAvatar
import com.homeflixlab.bribebank.core.designsystem.theme.BrandTextStyles
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.designsystem.theme.MemberColors
import com.homeflixlab.bribebank.core.model.Role
import com.homeflixlab.bribebank.feature.home.LocalHome
import com.homeflixlab.bribebank.feature.parent.AddMemberFormCard
import com.homeflixlab.bribebank.feature.parent.JoinCodeCard

/** One step of setting up a new family: who to add, and what to say about it. */
internal enum class SetupStep(val role: Role, val title: String, val body: String) {
    PARENTS(
        Role.PARENT,
        "who else is a parent?",
        "Another parent can give tasks and approve them too. You stay the owner.",
    ),
    KIDS(
        Role.CHILD,
        "now, the kids",
        "Each kid gets their own account, for their own phone.",
    ),
}

/**
 * Right after someone creates a family: add the other parents, then the kids. Every step can be
 * skipped, and all of it is on the Kids tab later. [onDone] starts the tour.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FamilySetup(snackbar: SnackbarHostState, onDone: () -> Unit) {
    val home = LocalHome.current
    val colors = BribeBankTheme.colors
    var index by rememberSaveable { mutableIntStateOf(0) }
    val step = SetupStep.entries[index]
    val added = home.data.members.filter { it.role == step.role && it.id != home.data.me?.id }
    BackHandler(enabled = index > 0) { index-- }
    // The keyboard can still be up from the sign-up form, or the last step's.
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(step) { keyboard?.hide() }

    Box(Modifier.fillMaxSize().background(colors.background).safeDrawingPadding().imePadding()) {
        Column(Modifier.align(Alignment.TopCenter).widthIn(max = 640.dp).fillMaxSize()) {
            // A fresh scroll position and form for each step.
            key(step) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 16.dp)) {
                    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("STEP ${index + 1} OF ${SetupStep.entries.size}", style = BrandTextStyles.overline, color = colors.muted)
                        Text(step.title, style = MaterialTheme.typography.headlineLarge, color = colors.ink, modifier = Modifier.semantics { heading() })
                        Text(step.body, style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                    }
                    if (added.isNotEmpty()) {
                        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            added.forEach { member ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    UserAvatar(member.displayName, member.avatarUrl, MemberColors.accentFor(member, home.data.members, colors))
                                    Text("${member.displayName} is in", style = MaterialTheme.typography.titleSmall, color = colors.ink)
                                }
                            }
                        }
                    }
                    JoinCodeCard(step.role)
                    var showForm by rememberSaveable { mutableStateOf(false) }
                    if (showForm) {
                        AddMemberFormCard(step.role)
                    } else {
                        TextButton(onClick = { showForm = true }, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text("Or set up their account on this phone")
                        }
                    }
                }
            }
            // Steps aside while typing, like the tabs do.
            if (!WindowInsets.isImeVisible) {
                HorizontalDivider(thickness = 2.dp, color = colors.line)
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (index > 0) TextButton(onClick = { index-- }) { Text("Back") }
                    Spacer(Modifier.weight(1f))
                    BrandButton(
                        if (added.isEmpty()) "Skip for now" else "Next",
                        onClick = { if (index < SetupStep.entries.lastIndex) index++ else onDone() },
                    )
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp))
    }
}
