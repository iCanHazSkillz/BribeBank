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
    /** `/media/<id>` path (load through MediaUrls), or null when the user has no picture. */
    val avatarUrl: String?,
    val ticketBalance: Int,
    val createdAt: Instant? = null,
    /** Synced app preferences; only known for the signed-in user (null theme = role default). */
    val theme: AppTheme? = null,
    val celebrations: Boolean = true,
    /** The store item this kid is saving for. */
    val goalStoreItemId: String? = null,
    /** A kid's card style id, picked by a parent (see CardStyle); null = the default look. */
    val cardStyle: String? = null,
) {
    val isParent: Boolean get() = role == Role.PARENT
}

@Serializable
data class Family(
    val id: String,
    val name: String,
    /** The code that adds a kid; only parents get it. */
    val joinCode: String?,
    val joinCodeExpiry: Instant?,
    /** The family's owner: its creator, or whoever they handed it to. */
    val ownerId: String? = null,
    /** The code that adds a parent; only the owner gets it. */
    val parentJoinCode: String? = null,
    val parentJoinCodeExpiry: Instant? = null,
) {
    fun isOwner(userId: String?): Boolean = ownerId != null && ownerId == userId
}

/** Most kids and most parents one family can have (the server enforces it too). */
object FamilyLimits {
    const val MAX_KIDS = 10
    const val MAX_PARENTS = 10
}

/** The signed-in user plus their family, from `GET /auth/me`. */
@Serializable
data class CurrentUser(
    val user: User,
    val family: Family?,
    /** Runs the server, so they can invite other families. Null when the server is too old to say. */
    val serverOwner: Boolean? = null,
)

/** The link a server's owner shares so new families can start there. */
data class ServerInvite(val code: String, val expiresAt: Instant, val uses: Int)

/** Fields of a partial user update; null means "leave unchanged". */
@Serializable
data class UserUpdate(
    val username: String? = null,
    val displayName: String? = null,
    val role: Role? = null,
    val avatarColor: String? = null,
    val avatar: AvatarChange = AvatarChange.Unchanged,
    val cardStyle: CardStyleChange = CardStyleChange.Unchanged,
)

@Serializable
sealed interface CardStyleChange {
    @Serializable
    data object Unchanged : CardStyleChange
    /** Back to the default look. */
    @Serializable
    data object Clear : CardStyleChange
    @Serializable
    data class Set(val id: String) : CardStyleChange
}

@Serializable
sealed interface AvatarChange {
    @Serializable
    data object Unchanged : AvatarChange
    @Serializable
    data object Remove : AvatarChange
    /** New picture: the `url` of an AVATAR upload (UploadedMedia). */
    @Serializable
    data class Set(val url: String) : AvatarChange
}

@Serializable
data class JoinCode(val code: String, val expiresAt: Instant?, val role: Role = Role.CHILD)

@Serializable
data class RecoveryKeyStatus(val configured: Boolean, val updatedAt: Instant?)

/** A freshly generated family recovery key: show it once, it cannot be fetched again. */
@Serializable
data class RecoveryKey(val key: String, val updatedAt: Instant?)

@Serializable
data class QuickLoginStatus(
    val hasDeviceTokenMethod: Boolean,
    val setupPromptSeen: Boolean,
    val needsInitialSetupPrompt: Boolean,
)

@Serializable
data class DeviceToken(val token: String, val deviceKeyId: String)
