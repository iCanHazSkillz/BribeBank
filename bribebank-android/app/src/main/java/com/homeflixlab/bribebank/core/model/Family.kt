package com.homeflixlab.bribebank.core.model

import java.time.Instant

enum class Role { PARENT, CHILD }

data class User(
    val id: String,
    val familyId: String,
    val username: String,
    val displayName: String,
    val role: Role,
    /** Tailwind class, e.g. `bg-blue-500` (resolve with `TailwindPalette`). */
    val avatarColor: String,
    /** Base64 data URL, or null when the user has no picture. */
    val avatarUrl: String?,
    val ticketBalance: Int,
    val createdAt: Instant? = null,
) {
    val isParent: Boolean get() = role == Role.PARENT
}

data class Family(
    val id: String,
    val name: String,
    val joinCode: String?,
    val joinCodeExpiry: Instant?,
)

/** The signed-in user plus their family, from `GET /auth/me`. */
data class CurrentUser(val user: User, val family: Family?)

/** Fields of a partial user update; null means "leave unchanged". */
data class UserUpdate(
    val username: String? = null,
    val displayName: String? = null,
    val role: Role? = null,
    val avatarColor: String? = null,
    val avatar: AvatarChange = AvatarChange.Unchanged,
)

sealed interface AvatarChange {
    data object Unchanged : AvatarChange
    data object Remove : AvatarChange
    /** New picture as a `data:image/...;base64,` URL (the server re-encodes it). */
    data class Set(val dataUrl: String) : AvatarChange
}

data class JoinCode(val code: String, val expiresAt: Instant?)

data class RecoveryKeyStatus(val configured: Boolean, val updatedAt: Instant?)

/** A freshly generated family recovery key: show it once, it cannot be fetched again. */
data class RecoveryKey(val key: String, val updatedAt: Instant?)

data class QuickLoginStatus(
    val hasPasskey: Boolean,
    val hasDeviceTokenMethod: Boolean,
    val setupPromptSeen: Boolean,
    val needsInitialSetupPrompt: Boolean,
)

data class Passkey(val id: String, val createdAt: Instant?, val lastUsedAt: Instant?, val transports: List<String>)

data class DeviceToken(val token: String, val deviceKeyId: String)
