package com.homeflixlab.bribebank.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/*
 * Destinations. The app shows one of three flows depending on state (see BribeBankApp):
 * server setup → signed out (auth screens) → signed in (home shell). Each flow has its own
 * back stack, so signing in/out replaces the whole stack.
 */
@Serializable
sealed interface AppNavKey : NavKey

/** Enter / change the API server address. [initialSetup] is true on first launch. */
@Serializable
data class ServerSetupKey(val initialSetup: Boolean) : AppNavKey

@Serializable
data object SettingsKey : AppNavKey

// ---- Signed out ----
@Serializable
data object LoginKey : AppNavKey

@Serializable
data object RegisterKey : AppNavKey

@Serializable
data object JoinFamilyKey : AppNavKey

@Serializable
data object ForgotPasswordKey : AppNavKey

// ---- Signed in ----
/** Role-specific shell: parent (admin) tabs or child (wallet) tabs. */
@Serializable
data object HomeKey : AppNavKey
