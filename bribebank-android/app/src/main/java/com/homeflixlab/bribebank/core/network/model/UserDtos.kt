@file:UseSerializers(InstantSerializer::class)

package com.homeflixlab.bribebank.core.network.model

import com.homeflixlab.bribebank.core.network.InstantSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.Instant

/** Family member as returned by `GET /families/:id/users`, create and update endpoints. */
@Serializable
data class UserDto(
    val id: String,
    val familyId: String,
    val username: String,
    val displayName: String,
    /** `PARENT` or `CHILD`. */
    val role: String,
    val avatarColor: String? = null,
    /** Base64 data URL (server-processed) or null. */
    val avatarUrl: String? = null,
    val ticketBalance: Int = 0,
    val createdAt: Instant? = null,
)

@Serializable
data class CreateUserRequest(
    val username: String,
    val password: String,
    val displayName: String,
    val role: String,
    val avatarColor: String?,
    val avatarUrl: String?,
)

@Serializable
data class PasswordChangeRequest(val newPassword: String)

@Serializable
data class AvatarInfoDto(
    val hasAvatar: Boolean = false,
    val sizeInBytes: Long? = null,
    val sizeInKB: String? = null,
    val sizeInMB: String? = null,
    val message: String? = null,
)
