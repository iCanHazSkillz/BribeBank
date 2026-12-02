package com.homeflixlab.bribebank.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.homeflixlab.bribebank.feature.settings.SettingsRoute
import com.homeflixlab.bribebank.feature.setup.ServerSetupRoute
import com.homeflixlab.bribebank.feature.welcome.WelcomeRoute
import com.homeflixlab.bribebank.navigation.ServerSetupKey
import com.homeflixlab.bribebank.navigation.SettingsKey
import com.homeflixlab.bribebank.navigation.WelcomeKey

@Composable
fun BribeBankApp(hasServer: Boolean) {
    val backStack = rememberNavBackStack(
        if (hasServer) WelcomeKey else ServerSetupKey(initialSetup = true),
    )

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator<NavKey>(),
            rememberViewModelStoreNavEntryDecorator<NavKey>(),
        ),
        entryProvider = entryProvider {
            entry<ServerSetupKey> { key ->
                ServerSetupRoute(
                    initialSetup = key.initialSetup,
                    onConnected = {
                        if (key.initialSetup) {
                            backStack.clear()
                            backStack.add(WelcomeKey)
                        } else {
                            backStack.removeLastOrNull()
                        }
                    },
                    onBack = { backStack.removeLastOrNull() },
                )
            }
            entry<WelcomeKey> {
                WelcomeRoute(onOpenSettings = { backStack.add(SettingsKey) })
            }
            entry<SettingsKey> {
                SettingsRoute(
                    onBack = { backStack.removeLastOrNull() },
                    onChangeServer = { backStack.add(ServerSetupKey(initialSetup = false)) },
                )
            }
        },
    )
}
