package com.homeflixlab.bribebank.core.data.remote

import com.homeflixlab.bribebank.core.model.AppNotification
import com.homeflixlab.bribebank.core.model.AssignedReward
import com.homeflixlab.bribebank.core.model.BountyAssignment
import com.homeflixlab.bribebank.core.model.BountyTemplate
import com.homeflixlab.bribebank.core.model.BountyTemplateDraft
import com.homeflixlab.bribebank.core.model.CurrentUser
import com.homeflixlab.bribebank.core.model.DenialReason
import com.homeflixlab.bribebank.core.model.DeviceToken
import com.homeflixlab.bribebank.core.model.HistoryEvent
import com.homeflixlab.bribebank.core.model.JoinCode
import com.homeflixlab.bribebank.core.model.Passkey
import com.homeflixlab.bribebank.core.model.PurchaseResult
import com.homeflixlab.bribebank.core.model.QuickLoginStatus
import com.homeflixlab.bribebank.core.model.RecoveryKey
import com.homeflixlab.bribebank.core.model.RecoveryKeyStatus
import com.homeflixlab.bribebank.core.model.RewardTemplate
import com.homeflixlab.bribebank.core.model.RewardTemplateDraft
import com.homeflixlab.bribebank.core.model.Role
import com.homeflixlab.bribebank.core.model.SpinResult
import com.homeflixlab.bribebank.core.model.StoreItem
import com.homeflixlab.bribebank.core.model.StoreItemDraft
import com.homeflixlab.bribebank.core.model.TemplateImportResult
import com.homeflixlab.bribebank.core.model.User
import com.homeflixlab.bribebank.core.model.UserUpdate
import com.homeflixlab.bribebank.core.model.WheelConfig
import com.homeflixlab.bribebank.core.model.WheelSegment
import com.homeflixlab.bribebank.core.model.WheelSegmentDraft
import com.homeflixlab.bribebank.core.network.ApiCaller
import com.homeflixlab.bribebank.core.network.ApiResult
import com.homeflixlab.bribebank.core.network.api.ActivityApi
import com.homeflixlab.bribebank.core.network.api.AppApi
import com.homeflixlab.bribebank.core.network.api.AuthApi
import com.homeflixlab.bribebank.core.network.api.BountyApi
import com.homeflixlab.bribebank.core.network.api.EconomyApi
import com.homeflixlab.bribebank.core.network.api.RewardApi
import com.homeflixlab.bribebank.core.network.api.UserApi
import com.homeflixlab.bribebank.core.network.mapper.toApi
import com.homeflixlab.bribebank.core.network.mapper.toDomain
import com.homeflixlab.bribebank.core.network.mapper.toRequest
import com.homeflixlab.bribebank.core.network.mapper.toRequestBody
import com.homeflixlab.bribebank.core.network.model.AssignBountyRequest
import com.homeflixlab.bribebank.core.network.model.AssignPrizeRequest
import com.homeflixlab.bribebank.core.network.model.CompleteBountyRequest
import com.homeflixlab.bribebank.core.network.model.RegenerateCodeRequest
import com.homeflixlab.bribebank.core.network.model.TransferOwnershipRequest
import com.homeflixlab.bribebank.core.network.model.ConversionRateDto
import com.homeflixlab.bribebank.core.network.model.CreateUserRequest
import com.homeflixlab.bribebank.core.network.model.DenyBountyRequest
import com.homeflixlab.bribebank.core.network.model.DeviceTokenCreateRequest
import com.homeflixlab.bribebank.core.network.model.DeviceTokenLoginRequest
import com.homeflixlab.bribebank.core.network.model.ForgotPasswordRequest
import com.homeflixlab.bribebank.core.network.model.GiveTicketsRequest
import com.homeflixlab.bribebank.core.network.model.JoinFamilyRequest
import com.homeflixlab.bribebank.core.network.model.LoginRequest
import com.homeflixlab.bribebank.core.network.model.MeResponse
import com.homeflixlab.bribebank.core.network.model.PasswordChangeRequest
import com.homeflixlab.bribebank.core.network.model.PauseSeriesRequest
import com.homeflixlab.bribebank.core.network.model.PurchaseRequest
import com.homeflixlab.bribebank.core.network.model.RegisterParentRequest
import com.homeflixlab.bribebank.core.network.model.SpinRequest
import com.homeflixlab.bribebank.core.network.model.TimezoneRequest
import com.homeflixlab.bribebank.core.network.model.UpdateWheelRequest
import com.homeflixlab.bribebank.core.network.model.WheelSegmentInput
import com.homeflixlab.bribebank.core.model.AppTheme
import com.homeflixlab.bribebank.core.model.Home
import com.homeflixlab.bribebank.core.model.Inbox
import com.homeflixlab.bribebank.core.model.MediaKind
import com.homeflixlab.bribebank.core.model.Preferences
import com.homeflixlab.bribebank.core.model.UploadedMedia
import com.homeflixlab.bribebank.core.model.Week
import com.homeflixlab.bribebank.core.network.model.FcmRegisterRequest
import com.homeflixlab.bribebank.core.network.model.PasskeyVerifyRequest
import com.homeflixlab.bribebank.core.network.model.FcmUnregisterRequest
import com.homeflixlab.bribebank.core.network.model.SetGoalRequest
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/*
 * Thin, typed wrappers over the Retrofit APIs: every call returns ApiResult<domain model>.
 * Repositories (M3) build caching and realtime refresh on top of these.
 */

/** A session JWT returned by any login flow. */
@JvmInline
value class SessionToken(val value: String)

/** A WebAuthn ceremony from the server: its id, and the options JSON Credential Manager takes. */
data class PasskeyChallenge(val challengeId: String, val optionsJson: String)

@Singleton
class AuthRemoteDataSource @Inject constructor(
    private val api: AuthApi,
    private val call: ApiCaller,
) {
    suspend fun registerParent(
        familyName: String,
        displayName: String,
        username: String,
        password: String,
        timezone: String?,
    ): ApiResult<SessionToken> = call {
        SessionToken(api.registerParent(RegisterParentRequest(familyName, displayName, username, password, timezone)).token)
    }

    suspend fun login(username: String, password: String): ApiResult<SessionToken> =
        call { SessionToken(api.login(LoginRequest(username, password)).token) }

    suspend fun joinFamily(joinCode: String, username: String, password: String, displayName: String): ApiResult<SessionToken> =
        call { SessionToken(api.joinFamily(JoinFamilyRequest(joinCode, username, password, displayName)).token) }

    suspend fun me(): ApiResult<CurrentUser> = call { api.me().toDomain() }

    /** Raw `/auth/me` payload, for persisting the profile alongside the session. */
    suspend fun profile(): ApiResult<MeResponse> = call { api.me() }

    suspend fun regenerateJoinCode(role: Role = Role.CHILD): ApiResult<JoinCode> =
        call { api.regenerateJoinCode(RegenerateCodeRequest(role.name)).toDomain() }

    suspend fun transferOwnership(userId: String): ApiResult<Unit> = call { api.transferOwnership(TransferOwnershipRequest(userId)) }

    suspend fun recoveryKeyStatus(): ApiResult<RecoveryKeyStatus> = call { api.recoveryKeyStatus().toDomain() }

    suspend fun regenerateRecoveryKey(): ApiResult<RecoveryKey> = call { api.regenerateRecoveryKey().toDomain() }

    /** Normalizes input the same way as the web app (lower-case username, upper-case key). */
    suspend fun resetForgottenPassword(username: String, recoveryKey: String, newPassword: String): ApiResult<RecoveryKey> =
        call {
            val response = api.resetForgottenPassword(
                ForgotPasswordRequest(username.trim().lowercase(), recoveryKey.trim().uppercase(), newPassword),
            )
            RecoveryKey(response.newRecoveryKey, response.rotatedAt)
        }

    suspend fun deleteFamily(): ApiResult<Unit> = call { api.deleteFamily() }

    suspend fun quickLoginStatus(): ApiResult<QuickLoginStatus> = call { api.quickLoginStatus().toDomain() }

    suspend fun markQuickLoginPromptSeen(): ApiResult<Unit> = call { api.markQuickLoginPromptSeen() }

    suspend fun listPasskeys(): ApiResult<List<Passkey>> = call { api.listPasskeys().map { it.toDomain() } }

    suspend fun removePasskey(id: String): ApiResult<Unit> = call { api.removePasskey(id) }

    suspend fun passkeyRegisterOptions(): ApiResult<PasskeyChallenge> =
        call { api.passkeyRegisterOptions().let { PasskeyChallenge(it.challengeId, it.options.toString()) } }

    suspend fun verifyPasskeyRegistration(challengeId: String, responseJson: String): ApiResult<Unit> =
        call { api.verifyPasskeyRegistration(PasskeyVerifyRequest(challengeId, Json.parseToJsonElement(responseJson))) }

    suspend fun passkeyAuthOptions(): ApiResult<PasskeyChallenge> =
        call { api.passkeyAuthOptions().let { PasskeyChallenge(it.challengeId, it.options.toString()) } }

    suspend fun verifyPasskeyAuthentication(challengeId: String, responseJson: String): ApiResult<SessionToken> =
        call { SessionToken(api.verifyPasskeyAuthentication(PasskeyVerifyRequest(challengeId, Json.parseToJsonElement(responseJson))).token) }

    suspend fun createDeviceToken(deviceKeyId: String): ApiResult<DeviceToken> =
        call { api.createDeviceToken(DeviceTokenCreateRequest(deviceKeyId)).toDomain() }

    suspend fun loginWithDeviceToken(deviceToken: String): ApiResult<SessionToken> =
        call { SessionToken(api.loginWithDeviceToken(DeviceTokenLoginRequest(deviceToken)).token) }

    suspend fun hasActiveDeviceToken(deviceKeyId: String): ApiResult<Boolean> =
        call { api.deviceTokenStatus(deviceKeyId).hasActiveToken }

    suspend fun revokeDeviceToken(deviceKeyId: String): ApiResult<Unit> = call { api.revokeDeviceToken(deviceKeyId) }
}

@Singleton
class UserRemoteDataSource @Inject constructor(
    private val api: UserApi,
    private val call: ApiCaller,
) {
    suspend fun familyUsers(familyId: String): ApiResult<List<User>> =
        call { api.familyUsers(familyId).map { it.toDomain() } }

    suspend fun createUser(
        familyId: String,
        username: String,
        password: String,
        displayName: String,
        role: Role,
        avatarColor: String? = null,
        /** `url` of an AVATAR upload. */
        avatarUrl: String? = null,
    ): ApiResult<String> = call {
        api.createUser(familyId, CreateUserRequest(username, password, displayName, role.toApi(), avatarColor, avatarUrl)).id
    }

    suspend fun updateUser(userId: String, update: UserUpdate): ApiResult<User> =
        call { api.updateUser(userId, update.toRequestBody()).toDomain() }

    /**
     * Sets [userId]'s password. Your own needs [currentPassword] and returns a fresh session
     * token (every other device is signed out); a kid's, reset by a parent, returns null.
     */
    suspend fun changePassword(userId: String, newPassword: String, currentPassword: String? = null): ApiResult<String?> =
        call { api.changePassword(userId, PasswordChangeRequest(newPassword, currentPassword)).token }

    suspend fun deleteUser(userId: String): ApiResult<Unit> = call { api.deleteUser(userId) }
}

@Singleton
class RewardRemoteDataSource @Inject constructor(
    private val api: RewardApi,
    private val call: ApiCaller,
) {
    suspend fun templates(familyId: String): ApiResult<List<RewardTemplate>> =
        call { api.rewards(familyId).map { it.toDomain() } }

    suspend fun createTemplate(familyId: String, draft: RewardTemplateDraft): ApiResult<RewardTemplate> =
        call { api.createReward(familyId, draft.toRequest()).toDomain() }

    suspend fun updateTemplate(id: String, draft: RewardTemplateDraft): ApiResult<RewardTemplate> =
        call { api.updateReward(id, draft.toRequest()).toDomain() }

    suspend fun deleteTemplate(id: String): ApiResult<Unit> = call { api.deleteReward(id) }

    suspend fun assigned(familyId: String): ApiResult<List<AssignedReward>> =
        call { api.assignedPrizes(familyId).map { it.toDomain() } }

    suspend fun assign(familyId: String, templateId: String, userId: String): ApiResult<AssignedReward> =
        call { api.assignPrize(familyId, AssignPrizeRequest(templateId, userId)).toDomain() }

    suspend fun claim(assignmentId: String): ApiResult<Unit> = call { api.claimPrize(assignmentId) }
    suspend fun cancelClaim(assignmentId: String): ApiResult<Unit> = call { api.cancelPrizeClaim(assignmentId) }
    suspend fun approve(assignmentId: String): ApiResult<Unit> = call { api.approvePrize(assignmentId) }
    suspend fun reject(assignmentId: String): ApiResult<Unit> = call { api.rejectPrize(assignmentId) }
    suspend fun deleteAssigned(assignmentId: String): ApiResult<Unit> = call { api.deleteAssignedPrize(assignmentId) }
}

@Singleton
class BountyRemoteDataSource @Inject constructor(
    private val api: BountyApi,
    private val call: ApiCaller,
) {
    suspend fun templates(familyId: String): ApiResult<List<BountyTemplate>> =
        call { api.bounties(familyId).map { it.toDomain() } }

    suspend fun createTemplate(familyId: String, draft: BountyTemplateDraft): ApiResult<BountyTemplate> =
        call { api.createBounty(familyId, draft.toRequest()).toDomain() }

    suspend fun updateTemplate(id: String, draft: BountyTemplateDraft): ApiResult<Unit> =
        call { api.updateBounty(id, draft.toRequest()) }

    suspend fun deleteTemplate(id: String): ApiResult<Unit> = call { api.deleteBounty(id) }

    suspend fun assignments(familyId: String): ApiResult<List<BountyAssignment>> =
        call { api.assignments(familyId).map { it.toDomain() } }

    suspend fun assign(familyId: String, bountyId: String, userId: String): ApiResult<Unit> =
        call { api.assignBounty(familyId, AssignBountyRequest(bountyId, userId)) }

    suspend fun accept(assignmentId: String): ApiResult<Unit> = call { api.accept(assignmentId) }

    /**
     * [photoUrl] (the `url` of a TASK_PHOTO upload) is required when the template has
     * `requiresPhoto` (`PHOTO_REQUIRED`).
     */
    suspend fun complete(assignmentId: String, photoUrl: String? = null): ApiResult<Unit> =
        call { api.complete(assignmentId, CompleteBountyRequest(photoUrl)) }

    suspend fun unsubmit(assignmentId: String): ApiResult<Unit> = call { api.unsubmit(assignmentId) }

    suspend fun verify(assignmentId: String): ApiResult<Unit> = call { api.verify(assignmentId) }

    suspend fun deny(assignmentId: String, reason: DenialReason, notes: String?, allowResubmit: Boolean = true): ApiResult<Unit> =
        call { api.deny(assignmentId, DenyBountyRequest(reason.name, notes.orEmpty(), allowResubmit)) }

    suspend fun cancel(assignmentId: String): ApiResult<Unit> = call { api.cancel(assignmentId) }
    suspend fun delete(assignmentId: String): ApiResult<Unit> = call { api.deleteAssignment(assignmentId) }

    /** [autoResumeSkipNext] defaults to true, as in the web app. */
    suspend fun pauseSeries(seriesId: String, autoResumeSkipNext: Boolean = true): ApiResult<Unit> =
        call { api.pauseSeries(seriesId, PauseSeriesRequest(autoResumeSkipNext)) }

    suspend fun resumeSeries(seriesId: String): ApiResult<Unit> = call { api.resumeSeries(seriesId) }
    suspend fun stopSeries(seriesId: String): ApiResult<Unit> = call { api.stopSeries(seriesId) }
}

@Singleton
class EconomyRemoteDataSource @Inject constructor(
    private val api: EconomyApi,
    private val call: ApiCaller,
) {
    /** Returns the child's new balance. */
    suspend fun giveTickets(userId: String, amount: Int): ApiResult<Int> =
        call { api.giveTickets(userId, GiveTicketsRequest(amount)).ticketBalance }

    suspend fun ticketBalance(userId: String): ApiResult<Int> = call { api.ticketBalance(userId).ticketBalance }

    suspend fun storeItems(familyId: String): ApiResult<List<StoreItem>> =
        call { api.storeItems(familyId).map { it.toDomain() } }

    suspend fun createStoreItem(familyId: String, draft: StoreItemDraft, notifyUserIds: List<String> = emptyList()): ApiResult<StoreItem> =
        call { api.createStoreItem(familyId, draft.toRequest(notifyUserIds)).toDomain() }

    suspend fun updateStoreItem(id: String, draft: StoreItemDraft): ApiResult<StoreItem> =
        call { api.updateStoreItem(id, draft.toRequest()).toDomain() }

    suspend fun deleteStoreItem(id: String): ApiResult<Unit> = call { api.deleteStoreItem(id) }

    suspend fun purchase(itemId: String, userId: String): ApiResult<PurchaseResult> =
        call { api.purchase(itemId, PurchaseRequest(userId)).toDomain() }

    suspend fun wheelSegments(familyId: String): ApiResult<List<WheelSegment>> =
        call { api.wheelSegments(familyId).map { it.toDomain() } }

    suspend fun wheelConfig(familyId: String): ApiResult<WheelConfig> = call { api.wheelConfig(familyId).toDomain() }

    suspend fun updateWheel(familyId: String, segments: List<WheelSegmentDraft>, spinCost: Int): ApiResult<List<WheelSegment>> =
        call {
            api.updateWheel(familyId, UpdateWheelRequest(segments.map { WheelSegmentInput(it.label, it.color, it.probability) }, spinCost))
                .segments.map { it.toDomain() }
        }

    suspend fun resetWheel(familyId: String): ApiResult<List<WheelSegment>> =
        call { api.resetWheel(familyId).map { it.toDomain() } }

    suspend fun spin(familyId: String, userId: String): ApiResult<SpinResult> =
        call { api.spin(familyId, SpinRequest(userId)).toDomain() }

    suspend fun updateConversionRate(familyId: String, ticketsPerDollar: Int): ApiResult<Int> =
        call { api.updateConversionRate(familyId, ConversionRateDto(ticketsPerDollar)).conversionRate }

    suspend fun updateTimezone(familyId: String, timezone: String): ApiResult<String?> =
        call { api.updateTimezone(familyId, TimezoneRequest(timezone)).timezone }
}

@Singleton
class ActivityRemoteDataSource @Inject constructor(
    private val api: ActivityApi,
    private val call: ApiCaller,
) {
    /** Family-wide history, or one child's when [userId] is set. Newest first. */
    suspend fun history(familyId: String, userId: String? = null): ApiResult<List<HistoryEvent>> =
        call { api.history(familyId, userId).map { it.toDomain() }.sortedByDescending { it.timestamp } }

    suspend fun notifications(userId: String): ApiResult<List<AppNotification>> =
        call { api.notifications(userId).map { it.toDomain() }.sortedByDescending { it.timestamp } }

    suspend fun markRead(notificationId: String): ApiResult<Unit> = call { api.markNotificationRead(notificationId) }

    suspend fun markAllRead(userId: String): ApiResult<Unit> = call { api.markAllNotificationsRead(userId) }

    /** [type] is `rewards` or `bounties`; returns the raw export document. */
    suspend fun exportTemplates(type: String): ApiResult<JsonObject> = call { api.exportTemplates(type) }

    suspend fun importTemplates(document: JsonObject): ApiResult<TemplateImportResult> =
        call { api.importTemplates(document).toDomain() }
}

/** API 2.0: per-screen aggregates, preferences, goals, media uploads and push tokens. */
@Singleton
class AppRemoteDataSource @Inject constructor(
    private val api: AppApi,
    private val call: ApiCaller,
) {
    suspend fun home(): ApiResult<Home> = call { api.home().toDomain() }

    suspend fun inbox(familyId: String): ApiResult<Inbox> = call { api.inbox(familyId).toDomain() }

    /** The week containing [day] (default: this week in the family's timezone). */
    suspend fun week(userId: String, day: LocalDate? = null): ApiResult<Week> =
        call { api.week(userId, day?.toString()).toDomain() }

    /** Sends only the given settings; [clearTheme] sends `theme: null` (back to the role default). */
    suspend fun updatePreferences(
        theme: AppTheme? = null,
        clearTheme: Boolean = false,
        celebrations: Boolean? = null,
    ): ApiResult<Preferences> = call {
        val body = buildJsonObject {
            when {
                clearTheme -> put("theme", JsonNull)
                theme != null -> put("theme", JsonPrimitive(theme.name))
            }
            celebrations?.let { put("celebrations", JsonPrimitive(it)) }
        }
        api.updatePreferences(body).toDomain()
    }

    /** [storeItemId] null clears the goal. Returns the new goal item id. */
    suspend fun setGoal(userId: String, storeItemId: String?): ApiResult<String?> =
        call { api.setGoal(userId, SetGoalRequest(storeItemId)).goalStoreItemId }

    /** Uploads image bytes (JPEG/PNG/WebP/HEIC); the server re-encodes and strips metadata. */
    suspend fun uploadImage(kind: MediaKind, bytes: ByteArray, mimeType: String = "image/jpeg"): ApiResult<UploadedMedia> =
        call { api.uploadMedia(kind.name, bytes.toRequestBody(mimeType.toMediaType())).toDomain() }

    suspend fun registerPushToken(token: String, deviceName: String?): ApiResult<Unit> =
        call { api.registerFcmToken(FcmRegisterRequest(token, deviceName)) }

    suspend fun unregisterPushToken(token: String): ApiResult<Unit> =
        call { api.unregisterFcmToken(FcmUnregisterRequest(token)) }
}
