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

/** Paste an invite: the app's first screen ([firstRun]), and from sign-in. */
@Serializable
data class InviteEntryKey(val firstRun: Boolean) : AppNavKey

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

// ---- Home tabs (each keeps its own back stack, see HomeShell) ----
@Serializable
sealed interface TabKey : AppNavKey

@Serializable
data object TeenTodayKey : TabKey

@Serializable
data object TeenShopKey : TabKey

@Serializable
data object TeenActivityKey : TabKey

@Serializable
data object TeenMeKey : TabKey

@Serializable
data object ParentInboxKey : TabKey

@Serializable
data object ParentKidsKey : TabKey

@Serializable
data object ParentLibraryKey : TabKey

/** A screen that closes when you switch tabs, so coming back shows the tab itself. */
sealed interface ClosesOnTabSwitch

/** Parent profile, theme and account (opened from the avatar on any parent tab). */
@Serializable
data object ParentProfileKey : AppNavKey, ClosesOnTabSwitch

/** One kid, from the parent Kids tab. */
@Serializable
data class ParentKidKey(val userId: String) : AppNavKey

/** One finished task to approve or send back, from the parent Inbox. */
@Serializable
data class ParentReviewKey(val assignmentId: String) : AppNavKey

/** Add a kid or (owner only) a parent: share a code or set the account up here. From the Kids tab. */
@Serializable
data object ParentAddMemberKey : AppNavKey

/** Server owner only: the link that lets other families start on this server. */
@Serializable
data object ServerInviteKey : AppNavKey, ClosesOnTabSwitch

/** One person's account (yourself, a kid, or for the owner another parent). Both shells. */
@Serializable
data class MemberKey(val userId: String) : AppNavKey, ClosesOnTabSwitch

// ---- Library editors (parent): null id = a new one ----
/**
 * A new task or reward started from the Give sheet: once it's saved, the sheet opens again with
 * these kids and templates picked, plus the new one.
 */
@Serializable
data class GiveReturn(val kidIds: List<String>, val templateIds: List<String>, val fromLibrary: Boolean)

@Serializable
data class TaskEditorKey(val templateId: String? = null, val giveAfter: GiveReturn? = null) : AppNavKey, ClosesOnTabSwitch

@Serializable
data class RewardEditorKey(val templateId: String? = null, val giveAfter: GiveReturn? = null) : AppNavKey, ClosesOnTabSwitch

@Serializable
data class StoreItemEditorKey(val itemId: String? = null) : AppNavKey, ClosesOnTabSwitch

@Serializable
data object WheelEditorKey : AppNavKey, ClosesOnTabSwitch
