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
    /** `/media/<id>` path (see MediaUrls) or null. */
    val avatarUrl: String? = null,
    val ticketBalance: Int = 0,
    val createdAt: Instant? = null,
    /** `MIDNIGHT`, `SORBET`, `DEEP_SEA`, `LEMONADE` or null (role default). Only on the signed-in user. */
    val theme: String? = null,
    val celebrations: Boolean = true,
    val goalStoreItemId: String? = null,
    val cardStyle: String? = null,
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
data class PasswordChangeRequest(val newPassword: String, val currentPassword: String? = null)

/** A fresh session token when you changed your own password (the old one is now stale). */
@Serializable
data class PasswordChangeResponse(val token: String? = null)
