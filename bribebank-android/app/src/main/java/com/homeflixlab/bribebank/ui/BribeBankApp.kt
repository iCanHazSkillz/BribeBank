package com.homeflixlab.bribebank.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homeflixlab.bribebank.core.data.invite.InviteRepository
import com.homeflixlab.bribebank.feature.auth.InviteGate
import androidx.compose.runtime.key
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.homeflixlab.bribebank.feature.auth.ForgotPasswordRoute
import com.homeflixlab.bribebank.feature.auth.JoinFamilyRoute
import com.homeflixlab.bribebank.feature.auth.LoginRoute
import com.homeflixlab.bribebank.feature.auth.RegisterRoute
import com.homeflixlab.bribebank.feature.home.HomeRoute
import com.homeflixlab.bribebank.feature.onboarding.InviteEntryRoute
import com.homeflixlab.bribebank.feature.settings.SettingsRoute
import com.homeflixlab.bribebank.feature.setup.ServerSetupRoute
import com.homeflixlab.bribebank.navigation.ForgotPasswordKey
import com.homeflixlab.bribebank.navigation.HomeKey
import com.homeflixlab.bribebank.navigation.InviteEntryKey
import com.homeflixlab.bribebank.navigation.JoinFamilyKey
import com.homeflixlab.bribebank.navigation.LoginKey
import com.homeflixlab.bribebank.navigation.RegisterKey
import com.homeflixlab.bribebank.navigation.ServerSetupKey
import com.homeflixlab.bribebank.navigation.SettingsKey

/**
 * Shows the flow for the current state. Switching flow (e.g. signing in, or the server
 * rejecting the session) swaps in a fresh back stack, so Back never returns to a stale flow.
 */
@Composable
fun BribeBankApp(flow: AppFlow, invites: InviteRepository) {
    InviteGate(signedIn = flow is AppFlow.SignedIn)
    when (flow) {
        AppFlow.ServerSetup -> key("setup") {
            // An invite or a saved address changes the flow to SignedOut; nothing to navigate then.
            FlowNavDisplay(InviteEntryKey(firstRun = true)) { _ -> }
        }
        AppFlow.SignedOut -> key("signed-out") {
            FlowNavDisplay(
                LoginKey,
                effects = { backStack ->
                    // An accepted join link opens "Join your family" with the code filled in.
                    val prefill by invites.prefill.collectAsStateWithLifecycle()
                    LaunchedEffect(prefill) {
                        if (prefill != null && backStack.lastOrNull() != JoinFamilyKey) backStack.add(JoinFamilyKey)
                    }
                    // An accepted server invite opens "Create your family".
                    val createFamily by invites.createFamily.collectAsStateWithLifecycle()
                    LaunchedEffect(createFamily) {
                        if (createFamily) {
                            if (backStack.lastOrNull() != RegisterKey) backStack.add(RegisterKey)
                            invites.takeCreateFamily()
                        }
                    }
                },
            ) { backStack ->
                entry<LoginKey> {
                    LoginRoute(
                        onCreateFamily = { backStack.add(RegisterKey) },
                        onJoinFamily = { backStack.add(JoinFamilyKey) },
                        onHaveInvite = { backStack.add(InviteEntryKey(firstRun = false)) },
                        onForgotPassword = { backStack.add(ForgotPasswordKey) },
                        onOpenSettings = { backStack.add(SettingsKey) },
                    )
                }
                entry<RegisterKey> { RegisterRoute(onBack = { backStack.removeLastOrNull() }) }
                entry<JoinFamilyKey> { JoinFamilyRoute(onBack = { backStack.removeLastOrNull() }) }
                entry<ForgotPasswordKey> { ForgotPasswordRoute(onBack = { backStack.removeLastOrNull() }) }
            }
        }
        is AppFlow.SignedIn -> key("signed-in", flow.userId) {
            FlowNavDisplay(HomeKey) { backStack ->
                entry<HomeKey> { HomeRoute(onOpenSettings = { backStack.add(SettingsKey) }) }
            }
        }
    }
}

/** A NavDisplay with its own back stack plus the destinations every flow shares (settings, server). */
@Composable
private fun FlowNavDisplay(start: NavKey, entries: EntryProviderScope<NavKey>.(NavBackStack<NavKey>) -> Unit) {
    FlowNavDisplay(start, effects = {}, entries)
}

@Composable
private fun FlowNavDisplay(start: NavKey, effects: @Composable (NavBackStack<NavKey>) -> Unit, entries: EntryProviderScope<NavKey>.(NavBackStack<NavKey>) -> Unit) {
    val backStack = rememberNavBackStack(start)
    effects(backStack)
    NavDisplay(
        backStack = backStack,
        onBack = { if (backStack.size > 1) backStack.removeLastOrNull() },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator<NavKey>(),
            rememberViewModelStoreNavEntryDecorator<NavKey>(),
        ),
        entryProvider = entryProvider {
            entries(backStack)
            entry<SettingsKey> {
                SettingsRoute(
                    onBack = { backStack.removeLastOrNull() },
                    onChangeServer = { backStack.add(ServerSetupKey(initialSetup = false)) },
                )
            }
            entry<InviteEntryKey> { key ->
                InviteEntryRoute(
                    onOwnServer = if (key.firstRun) ({ backStack.add(ServerSetupKey(initialSetup = false)) }) else null,
                    onBack = if (key.firstRun) null else ({ backStack.removeLastOrNull() }),
                )
            }
            entry<ServerSetupKey> { key ->
                ServerSetupRoute(
                    initialSetup = key.initialSetup,
                    onConnected = { if (!key.initialSetup) backStack.removeLastOrNull() },
                    onBack = { backStack.removeLastOrNull() },
                )
            }
        },
    )
}
