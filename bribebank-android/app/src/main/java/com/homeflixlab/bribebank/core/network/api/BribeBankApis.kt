package com.homeflixlab.bribebank.core.network.api

import com.homeflixlab.bribebank.core.network.model.AssignBountyRequest
import com.homeflixlab.bribebank.core.network.model.AssignPrizeRequest
import com.homeflixlab.bribebank.core.network.model.AssignedPrizeDto
import com.homeflixlab.bribebank.core.network.model.BountyAssignmentDto
import com.homeflixlab.bribebank.core.network.model.BountyDto
import com.homeflixlab.bribebank.core.network.model.BountyRequest
import com.homeflixlab.bribebank.core.network.model.CompleteBountyRequest
import com.homeflixlab.bribebank.core.network.model.RegenerateCodeRequest
import com.homeflixlab.bribebank.core.network.model.TransferOwnershipRequest
import com.homeflixlab.bribebank.core.network.model.ConversionRateDto
import com.homeflixlab.bribebank.core.network.model.CreateUserRequest
import com.homeflixlab.bribebank.core.network.model.DenyBountyRequest
import com.homeflixlab.bribebank.core.network.model.DeviceTokenCreateRequest
import com.homeflixlab.bribebank.core.network.model.DeviceTokenDto
import com.homeflixlab.bribebank.core.network.model.DeviceTokenLoginRequest
import com.homeflixlab.bribebank.core.network.model.DeviceTokenStatusDto
import com.homeflixlab.bribebank.core.network.model.ForgotPasswordRequest
import com.homeflixlab.bribebank.core.network.model.ForgotPasswordResponse
import com.homeflixlab.bribebank.core.network.model.GiveTicketsRequest
import com.homeflixlab.bribebank.core.network.model.HistoryEventDto
import com.homeflixlab.bribebank.core.network.model.JoinCodeResponse
import com.homeflixlab.bribebank.core.network.model.JoinFamilyRequest
import com.homeflixlab.bribebank.core.network.model.LoginRequest
import com.homeflixlab.bribebank.core.network.model.MeResponse
import com.homeflixlab.bribebank.core.network.model.NotificationDto
import com.homeflixlab.bribebank.core.network.model.PasswordChangeRequest
import com.homeflixlab.bribebank.core.network.model.PasswordChangeResponse
import com.homeflixlab.bribebank.core.network.model.PauseSeriesRequest
import com.homeflixlab.bribebank.core.network.model.PurchaseRequest
import com.homeflixlab.bribebank.core.network.model.PurchaseResultDto
import com.homeflixlab.bribebank.core.network.model.QuickLoginStatusDto
import com.homeflixlab.bribebank.core.network.model.RecoveryKeyDto
import com.homeflixlab.bribebank.core.network.model.RecoveryKeyStatusDto
import com.homeflixlab.bribebank.core.network.model.RegisterParentRequest
import com.homeflixlab.bribebank.core.network.model.RewardDto
import com.homeflixlab.bribebank.core.network.model.RewardRequest
import com.homeflixlab.bribebank.core.network.model.SpinRequest
import com.homeflixlab.bribebank.core.network.model.SpinResultDto
import com.homeflixlab.bribebank.core.network.model.StoreItemDto
import com.homeflixlab.bribebank.core.network.model.StoreItemRequest
import com.homeflixlab.bribebank.core.network.model.TemplateImportResultDto
import com.homeflixlab.bribebank.core.network.model.TicketBalanceDto
import com.homeflixlab.bribebank.core.network.model.TimezoneDto
import com.homeflixlab.bribebank.core.network.model.TimezoneRequest
import com.homeflixlab.bribebank.core.network.model.TokenResponse
import com.homeflixlab.bribebank.core.network.model.UpdateWheelRequest
import com.homeflixlab.bribebank.core.network.model.UpdateWheelResponse
import com.homeflixlab.bribebank.core.network.model.UserDto
import com.homeflixlab.bribebank.core.network.model.WheelConfigDto
import com.homeflixlab.bribebank.core.network.model.WheelSegmentDto
import com.homeflixlab.bribebank.core.network.model.FcmRegisterRequest
import com.homeflixlab.bribebank.core.network.model.FcmUnregisterRequest
import com.homeflixlab.bribebank.core.network.model.GoalResponseDto
import com.homeflixlab.bribebank.core.network.model.HomeDto
import com.homeflixlab.bribebank.core.network.model.InboxDto
import com.homeflixlab.bribebank.core.network.model.MediaUploadDto
import com.homeflixlab.bribebank.core.network.model.PreferencesDto
import com.homeflixlab.bribebank.core.network.model.ServerInviteResponse
import com.homeflixlab.bribebank.core.network.model.SetGoalRequest
import com.homeflixlab.bribebank.core.network.model.WeekDto
import kotlinx.serialization.json.JsonObject
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/*
 * Retrofit definitions for every route in bribebank-api/src/routes. Paths are relative:
 * BaseUrlInterceptor points them at the configured server. Mutations whose response body the
 * app does not need return Unit (the app refetches, as the web client does).
 */

/** `/auth/...` */
interface AuthApi {
    @POST("auth/register-parent")
    suspend fun registerParent(@Body body: RegisterParentRequest): TokenResponse

    @POST("auth/login")
    suspend fun login(@Body body: LoginRequest): TokenResponse

    @POST("auth/join-family")
    suspend fun joinFamily(@Body body: JoinFamilyRequest): TokenResponse

    @GET("auth/me")
    suspend fun me(): MeResponse

    /** Parent only (the parent code: owner only). New 6-character join code valid for 24h. */
    @POST("auth/regenerate-code")
    suspend fun regenerateJoinCode(@Body body: RegenerateCodeRequest): JoinCodeResponse

    /** Owner only: hands the family to another parent. */
    @POST("auth/family/owner")
    suspend fun transferOwnership(@Body body: TransferOwnershipRequest)

    /** Server owner only. */
    @GET("server/invite")
    suspend fun serverInvite(): ServerInviteResponse

    /** Server owner only: a new invite; the old one stops working. */
    @POST("server/invite")
    suspend fun renewServerInvite(): ServerInviteResponse

    @GET("auth/recovery-key/status")
    suspend fun recoveryKeyStatus(): RecoveryKeyStatusDto

    /** Parent only. The returned key is shown once and never retrievable again. */
    @POST("auth/recovery-key/regenerate")
    suspend fun regenerateRecoveryKey(): RecoveryKeyDto

    @POST("auth/forgot-password/reset")
    suspend fun resetForgottenPassword(@Body body: ForgotPasswordRequest): ForgotPasswordResponse

    /** Deletes the caller's whole family (parent only). */
    @DELETE("auth/family")
    suspend fun deleteFamily()

    @GET("auth/quick-login/status")
    suspend fun quickLoginStatus(): QuickLoginStatusDto

    @POST("auth/quick-login/prompt-seen")
    suspend fun markQuickLoginPromptSeen()

    @POST("auth/device-token/create")
    suspend fun createDeviceToken(@Body body: DeviceTokenCreateRequest): DeviceTokenDto

    @POST("auth/device-token/login")
    suspend fun loginWithDeviceToken(@Body body: DeviceTokenLoginRequest): TokenResponse

    @GET("auth/device-token/current/status")
    suspend fun deviceTokenStatus(@Header("x-device-key-id") deviceKeyId: String): DeviceTokenStatusDto

    @DELETE("auth/device-token/current")
    suspend fun revokeDeviceToken(@Header("x-device-key-id") deviceKeyId: String)
}

/** Family members. */
interface UserApi {
    @GET("families/{familyId}/users")
    suspend fun familyUsers(@Path("familyId") familyId: String): List<UserDto>

    @POST("families/{familyId}/users")
    suspend fun createUser(@Path("familyId") familyId: String, @Body body: CreateUserRequest): UserDto

    /**
     * Partial update. Body is a JSON object so callers control presence vs `null`
     * (e.g. `"avatarUrl": null` removes the picture). Keys: username, displayName, role,
     * avatarColor, avatarUrl.
     */
    @PATCH("users/{id}")
    suspend fun updateUser(@Path("id") userId: String, @Body body: JsonObject): UserDto

    @PATCH("users/{id}/password")
    suspend fun changePassword(@Path("id") userId: String, @Body body: PasswordChangeRequest): PasswordChangeResponse

    /** Self-delete or parent deleting a member; may tear down the family (see API rules). */
    @DELETE("users/{id}")
    suspend fun deleteUser(@Path("id") userId: String)
}

/** Reward templates and assigned prizes. */
interface RewardApi {
    /** The library; with [archived] true, only the archived ones. */
    @GET("families/{familyId}/rewards")
    suspend fun rewards(@Path("familyId") familyId: String, @Query("archived") archived: Boolean? = null): List<RewardDto>

    @POST("families/{familyId}/rewards")
    suspend fun createReward(@Path("familyId") familyId: String, @Body body: RewardRequest): RewardDto

    @PUT("rewards/{id}")
    suspend fun updateReward(@Path("id") id: String, @Body body: RewardRequest): RewardDto

    @DELETE("rewards/{id}")
    suspend fun deleteReward(@Path("id") id: String)

    @POST("rewards/{id}/archive")
    suspend fun archiveReward(@Path("id") id: String)

    @POST("rewards/{id}/restore")
    suspend fun restoreReward(@Path("id") id: String)

    @GET("families/{familyId}/assigned-prizes")
    suspend fun assignedPrizes(@Path("familyId") familyId: String): List<AssignedPrizeDto>

    @POST("families/{familyId}/assigned-prizes")
    suspend fun assignPrize(@Path("familyId") familyId: String, @Body body: AssignPrizeRequest): AssignedPrizeDto

    /** Child requests to use a prize → PENDING_APPROVAL. */
    @POST("assigned-prizes/{id}/claim")
    suspend fun claimPrize(@Path("id") id: String)

    /** Child withdraws a pending claim → AVAILABLE. */
    @POST("assigned-prizes/{id}/cancel")
    suspend fun cancelPrizeClaim(@Path("id") id: String)

    @POST("assigned-prizes/{id}/approve")
    suspend fun approvePrize(@Path("id") id: String)

    @POST("assigned-prizes/{id}/reject")
    suspend fun rejectPrize(@Path("id") id: String)

    @DELETE("assigned-prizes/{id}")
    suspend fun deleteAssignedPrize(@Path("id") id: String)
}

/** Bounty (task) templates, assignments and recurring series. */
interface BountyApi {
    /** The library; with [archived] true, only the archived ones. */
    @GET("families/{familyId}/bounties")
    suspend fun bounties(@Path("familyId") familyId: String, @Query("archived") archived: Boolean? = null): List<BountyDto>

    @POST("families/{familyId}/bounties")
    suspend fun createBounty(@Path("familyId") familyId: String, @Body body: BountyRequest): BountyDto

    @PUT("bounties/{id}")
    suspend fun updateBounty(@Path("id") id: String, @Body body: BountyRequest)

    @DELETE("bounties/{id}")
    suspend fun deleteBounty(@Path("id") id: String)

    @POST("bounties/{id}/archive")
    suspend fun archiveBounty(@Path("id") id: String)

    @POST("bounties/{id}/restore")
    suspend fun restoreBounty(@Path("id") id: String)

    @GET("families/{familyId}/bounty-assignments")
    suspend fun assignments(@Path("familyId") familyId: String): List<BountyAssignmentDto>

    @POST("families/{familyId}/bounty-assignments")
    suspend fun assignBounty(@Path("familyId") familyId: String, @Body body: AssignBountyRequest)

    /** Child accepts → IN_PROGRESS (starts the deadline timer if any). */
    @POST("bounty-assignments/{id}/accept")
    suspend fun accept(@Path("id") id: String)

    /** Child marks done → COMPLETED (awaiting verification). */
    @POST("bounty-assignments/{id}/complete")
    suspend fun complete(@Path("id") id: String, @Body body: CompleteBountyRequest)

    /** The kid takes back a task they sent, while no parent has checked it (409 ALREADY_CHECKED after). */
    @POST("bounty-assignments/{id}/unsubmit")
    suspend fun unsubmit(@Path("id") id: String)

    @POST("bounty-assignments/{id}/verify")
    suspend fun verify(@Path("id") id: String)

    @POST("bounty-assignments/{id}/deny")
    suspend fun deny(@Path("id") id: String, @Body body: DenyBountyRequest)

    @POST("bounty-assignments/{id}/cancel")
    suspend fun cancel(@Path("id") id: String)

    @DELETE("bounty-assignments/{id}")
    suspend fun deleteAssignment(@Path("id") id: String)

    @PUT("bounty-series/{seriesId}/pause")
    suspend fun pauseSeries(@Path("seriesId") seriesId: String, @Body body: PauseSeriesRequest)

    @PUT("bounty-series/{seriesId}/resume")
    suspend fun resumeSeries(@Path("seriesId") seriesId: String)

    @PUT("bounty-series/{seriesId}/stop")
    suspend fun stopSeries(@Path("seriesId") seriesId: String)
}

/** Tickets, store, wheel and family economy settings. */
interface EconomyApi {
    @POST("users/{userId}/tickets")
    suspend fun giveTickets(@Path("userId") userId: String, @Body body: GiveTicketsRequest): TicketBalanceDto

    @GET("users/{userId}/tickets")
    suspend fun ticketBalance(@Path("userId") userId: String): TicketBalanceDto

    @GET("families/{familyId}/store-items")
    suspend fun storeItems(@Path("familyId") familyId: String): List<StoreItemDto>

    @POST("families/{familyId}/store-items")
    suspend fun createStoreItem(@Path("familyId") familyId: String, @Body body: StoreItemRequest): StoreItemDto

    @PUT("store-items/{id}")
    suspend fun updateStoreItem(@Path("id") id: String, @Body body: StoreItemRequest): StoreItemDto

    @DELETE("store-items/{id}")
    suspend fun deleteStoreItem(@Path("id") id: String)

    @POST("store-items/{id}/purchase")
    suspend fun purchase(@Path("id") id: String, @Body body: PurchaseRequest): PurchaseResultDto

    @GET("families/{familyId}/wheel-segments")
    suspend fun wheelSegments(@Path("familyId") familyId: String): List<WheelSegmentDto>

    @GET("families/{familyId}/wheel-config")
    suspend fun wheelConfig(@Path("familyId") familyId: String): WheelConfigDto

    @PUT("families/{familyId}/wheel-segments")
    suspend fun updateWheel(@Path("familyId") familyId: String, @Body body: UpdateWheelRequest): UpdateWheelResponse

    @POST("families/{familyId}/wheel-segments/reset")
    suspend fun resetWheel(@Path("familyId") familyId: String): List<WheelSegmentDto>

    @POST("families/{familyId}/wheel-segments/spin")
    suspend fun spin(@Path("familyId") familyId: String, @Body body: SpinRequest): SpinResultDto

    @PUT("families/{familyId}/ticket-conversion-rate")
    suspend fun updateConversionRate(@Path("familyId") familyId: String, @Body body: ConversionRateDto): ConversionRateDto

    @PUT("families/{familyId}/timezone")
    suspend fun updateTimezone(@Path("familyId") familyId: String, @Body body: TimezoneRequest): TimezoneDto
}

/** History, notifications and template import/export. */
interface ActivityApi {
    /** Newest first, capped at 100 by the server. */
    @GET("families/{familyId}/history")
    suspend fun history(@Path("familyId") familyId: String, @Query("userId") userId: String? = null): List<HistoryEventDto>

    /** `include=read` returns the whole 7-day window (read and unread); without it, unread only. */
    @GET("users/{userId}/notifications")
    suspend fun notifications(@Path("userId") userId: String, @Query("include") include: String? = "read"): List<NotificationDto>

    @POST("notifications/{id}/read")
    suspend fun markNotificationRead(@Path("id") id: String)

    @POST("users/{userId}/notifications/read-all")
    suspend fun markAllNotificationsRead(@Path("userId") userId: String)

    /** `type` is `rewards` or `bounties`. The JSON document is saved as-is (M7). */
    @GET("templates/export")
    suspend fun exportTemplates(@Query("type") type: String): JsonObject

    @POST("templates/import")
    suspend fun importTemplates(@Body document: JsonObject): TemplateImportResultDto
}

/** API 2.0: one call per screen, preferences, goals, media and push tokens. */
interface AppApi {
    @GET("me/home")
    suspend fun home(): HomeDto

    /** Keys: `theme` (name or null = role default), `celebrations`. Only sent keys change. */
    @PATCH("me/preferences")
    suspend fun updatePreferences(@Body body: JsonObject): PreferencesDto

    /** Parent only: tasks waiting for a check and reward claims, oldest first. */
    @GET("families/{familyId}/inbox")
    suspend fun inbox(@Path("familyId") familyId: String): InboxDto

    /** Monday–Sunday week containing [start] (`YYYY-MM-DD`, default this week), family timezone. */
    @GET("users/{userId}/week")
    suspend fun week(@Path("userId") userId: String, @Query("start") start: String? = null): WeekDto

    @PUT("users/{userId}/goal")
    suspend fun setGoal(@Path("userId") userId: String, @Body body: SetGoalRequest): GoalResponseDto

    /** Raw image body; `kind` is `TASK_PHOTO`, `AVATAR` or `STORE_ITEM`. */
    @POST("media")
    suspend fun uploadMedia(@Query("kind") kind: String, @Body image: RequestBody): MediaUploadDto

    @POST("push/fcm/register")
    suspend fun registerFcmToken(@Body body: FcmRegisterRequest)

    @POST("push/fcm/unregister")
    suspend fun unregisterFcmToken(@Body body: FcmUnregisterRequest)
}
