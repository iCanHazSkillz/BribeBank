@file:UseSerializers(InstantSerializer::class)

package com.homeflixlab.bribebank.core.network.model

import com.homeflixlab.bribebank.core.network.InstantSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.time.Instant

// ---- Requests ---------------------------------------------------------------------------

@Serializable
data class RegisterParentRequest(
    val familyName: String,
    val displayName: String,
    val username: String,
    val password: String,
    /** IANA zone (e.g. `America/Edmonton`) used for recurring-task scheduling. */
    val timezone: String?,
)

@Serializable
data class LoginRequest(val username: String, val password: String)

@Serializable
data class JoinFamilyRequest(
    val joinCode: String,
    val username: String,
    val password: String,
    val displayName: String,
)

@Serializable
data class ForgotPasswordRequest(
    val username: String,
    val recoveryKey: String,
    val newPassword: String,
)

@Serializable
data class PasskeyVerifyRequest(val challengeId: String, val response: JsonElement)

@Serializable
data class DeviceTokenCreateRequest(val deviceKeyId: String)

@Serializable
data class DeviceTokenLoginRequest(val token: String)

// ---- Responses --------------------------------------------------------------------------

/** register-parent, login, join-family, passkey and device-token logins all return a JWT. */
@Serializable
data class TokenResponse(
    val token: String,
    val message: String? = null,
    val joinCode: String? = null,
    val familyName: String? = null,
)

@Serializable
data class FamilySummaryDto(
    val id: String,
    val name: String,
    val joinCode: String? = null,
    val joinCodeExpiry: Instant? = null,
    val ownerId: String? = null,
    val parentJoinCode: String? = null,
    val parentJoinCodeExpiry: Instant? = null,
)

/** `GET /auth/me`. */
@Serializable
data class MeResponse(
    val id: String,
    val familyId: String,
    val username: String,
    val displayName: String,
    val role: String,
    val avatarColor: String? = null,
    val avatarUrl: String? = null,
    val ticketBalance: Int = 0,
    val createdAt: Instant? = null,
    val theme: String? = null,
    val celebrations: Boolean = true,
    val goalStoreItemId: String? = null,
    val family: FamilySummaryDto? = null,
)

@Serializable
data class JoinCodeResponse(val joinCode: String, val expires: Instant? = null, val role: String? = null)

/** `POST /auth/regenerate-code`: `PARENT` renews the owner's parent code. */
@Serializable
data class RegenerateCodeRequest(val role: String)

@Serializable
data class TransferOwnershipRequest(val userId: String)

@Serializable
data class RecoveryKeyStatusDto(val configured: Boolean = false, val updatedAt: Instant? = null)

@Serializable
data class RecoveryKeyDto(val recoveryKey: String, val updatedAt: Instant? = null)

@Serializable
data class ForgotPasswordResponse(
    val message: String? = null,
    val newRecoveryKey: String,
    val rotatedAt: Instant? = null,
)

@Serializable
data class QuickLoginStatusDto(
    val hasPasskey: Boolean = false,
    val hasDeviceTokenMethod: Boolean = false,
    val setupPromptSeen: Boolean = false,
    val needsInitialSetupPrompt: Boolean = false,
)

/** WebAuthn options are passed through untouched to Credential Manager (M10). */
@Serializable
data class PasskeyChallengeDto(val challengeId: String, val options: JsonObject)

@Serializable
data class PasskeyDto(
    val id: String,
    val createdAt: Instant? = null,
    val lastUsedAt: Instant? = null,
    val transports: List<String> = emptyList(),
)

@Serializable
data class DeviceTokenDto(val token: String, val deviceKeyId: String)

@Serializable
data class DeviceTokenStatusDto(val hasActiveToken: Boolean = false)
