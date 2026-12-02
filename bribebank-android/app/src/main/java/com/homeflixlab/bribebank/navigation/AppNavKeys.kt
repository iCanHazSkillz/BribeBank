package com.homeflixlab.bribebank.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Top-level destinations. Feature milestones add their own keys here. */
@Serializable
sealed interface AppNavKey : NavKey

/** Enter / change the API server address. [initialSetup] is true on first launch. */
@Serializable
data class ServerSetupKey(val initialSetup: Boolean) : AppNavKey

/** Landing screen once a server is configured. Replaced by sign-in in M2. */
@Serializable
data object WelcomeKey : AppNavKey

@Serializable
data object SettingsKey : AppNavKey
