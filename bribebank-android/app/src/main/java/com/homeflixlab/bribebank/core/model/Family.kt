@file:UseSerializers(InstantSerializer::class)

package com.homeflixlab.bribebank.core.model

import com.homeflixlab.bribebank.core.network.InstantSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.Instant

@Serializable
enum class Role { PARENT, CHILD }

@Serializable
data class User(
    val id: String,
    val familyId: String,
    val username: String,
    val displayName: String,
    val role: Role,
    /** Legacy Tailwind class from the API, e.g. `bg-blue-500`; the app colors members with the brand kid palette instead. */
    val avatarColor: String,
    /** Base64 data URL, or null when the user has no picture. */
    val avatarUrl: String?,
    val ticketBalance: Int,
    val createdAt: Instant? = null,
) {
    val isParent: Boolean get() = role == Role.PARENT
}

@Serializable
data class Family(
    val id: String,
    val name: String,
    val joinCode: String?,
    val joinCodeExpiry: Instant?,
)

/** The signed-in user plus their family, from `GET /auth/me`. */
@Serializable
data class CurrentUser(val user: User, val family: Family?)

/** Fields of a partial user update; null means "leave unchanged". */
@Serializable
data class UserUpdate(
    val username: String? = null,
    val displayName: String? = null,
    val role: Role? = null,
    val avatarColor: String? = null,
    val avatar: AvatarChange = AvatarChange.Unchanged,
)

@Serializable
sealed interface AvatarChange {
    @Serializable
    data object Unchanged : AvatarChange
    @Serializable
    data object Remove : AvatarChange
    /** New picture as a `data:image/...;base64,` URL (the server re-encodes it). */
    @Serializable
    data class Set(val dataUrl: String) : AvatarChange
}

@Serializable
data class JoinCode(val code: String, val expiresAt: Instant?)

@Serializable
data class RecoveryKeyStatus(val configured: Boolean, val updatedAt: Instant?)

/** A freshly generated family recovery key: show it once, it cannot be fetched again. */
@Serializable
data class RecoveryKey(val key: String, val updatedAt: Instant?)

@Serializable
data class QuickLoginStatus(
    val hasPasskey: Boolean,
    val hasDeviceTokenMethod: Boolean,
    val setupPromptSeen: Boolean,
    val needsInitialSetupPrompt: Boolean,
)

@Serializable
data class Passkey(val id: String, val createdAt: Instant?, val lastUsedAt: Instant?, val transports: List<String>)

@Serializable
data class DeviceToken(val token: String, val deviceKeyId: String)
