package com.homeflixlab.bribebank.core.network.mapper

import com.homeflixlab.bribebank.core.model.AppNotification
import com.homeflixlab.bribebank.core.model.AppTheme
import com.homeflixlab.bribebank.core.model.CardStyleChange
import com.homeflixlab.bribebank.core.model.DayTotals
import com.homeflixlab.bribebank.core.model.Goal
import com.homeflixlab.bribebank.core.model.Home
import com.homeflixlab.bribebank.core.model.HandledItem
import com.homeflixlab.bribebank.core.model.HandledOutcome
import com.homeflixlab.bribebank.core.model.Inbox
import com.homeflixlab.bribebank.core.model.PreviousAttempt
import com.homeflixlab.bribebank.core.model.InboxClaim
import com.homeflixlab.bribebank.core.model.KidSummary
import com.homeflixlab.bribebank.core.model.Preferences
import com.homeflixlab.bribebank.core.model.Stats
import com.homeflixlab.bribebank.core.model.StreakSummary
import com.homeflixlab.bribebank.core.model.UploadedMedia
import com.homeflixlab.bribebank.core.model.Week
import com.homeflixlab.bribebank.core.model.AssignedReward
import com.homeflixlab.bribebank.core.model.AvatarChange
import com.homeflixlab.bribebank.core.model.BountyAssignment
import com.homeflixlab.bribebank.core.model.BountyStatus
import com.homeflixlab.bribebank.core.model.BountyTemplate
import com.homeflixlab.bribebank.core.model.BountyTemplateDraft
import com.homeflixlab.bribebank.core.model.CurrentUser
import com.homeflixlab.bribebank.core.model.Denial
import com.homeflixlab.bribebank.core.model.DenialReason
import com.homeflixlab.bribebank.core.model.DeviceToken
import com.homeflixlab.bribebank.core.model.Family
import com.homeflixlab.bribebank.core.model.HistoryEvent
import com.homeflixlab.bribebank.core.model.JoinCode
import com.homeflixlab.bribebank.core.model.PrizeStatus
import com.homeflixlab.bribebank.core.model.PrizeType
import com.homeflixlab.bribebank.core.model.PurchaseResult
import com.homeflixlab.bribebank.core.model.QuickLoginStatus
import com.homeflixlab.bribebank.core.model.RecoveryKey
import com.homeflixlab.bribebank.core.model.RecoveryKeyStatus
import com.homeflixlab.bribebank.core.model.Recurrence
import com.homeflixlab.bribebank.core.model.RecurrenceCadence
import com.homeflixlab.bribebank.core.model.RecurrencePattern
import com.homeflixlab.bribebank.core.model.RewardKind
import com.homeflixlab.bribebank.core.model.RewardTemplate
import com.homeflixlab.bribebank.core.model.RewardTemplateDraft
import com.homeflixlab.bribebank.core.model.Role
import com.homeflixlab.bribebank.core.model.SeriesInfo
import com.homeflixlab.bribebank.core.model.SpinResult
import com.homeflixlab.bribebank.core.model.StoreItem
import com.homeflixlab.bribebank.core.model.StoreItemDraft
import com.homeflixlab.bribebank.core.model.StreakMilestone
import com.homeflixlab.bribebank.core.model.TemplateImportResult
import com.homeflixlab.bribebank.core.model.TimezoneSource
import com.homeflixlab.bribebank.core.model.User
import com.homeflixlab.bribebank.core.model.UserUpdate
import com.homeflixlab.bribebank.core.model.WheelConfig
import com.homeflixlab.bribebank.core.model.WheelSegment
import com.homeflixlab.bribebank.core.network.model.AssignedPrizeDto
import com.homeflixlab.bribebank.core.network.model.BountyAssignmentDto
import com.homeflixlab.bribebank.core.network.model.BountyDto
import com.homeflixlab.bribebank.core.network.model.BountyRequest
import com.homeflixlab.bribebank.core.network.model.DayTotalsDto
import com.homeflixlab.bribebank.core.network.model.GoalDto
import com.homeflixlab.bribebank.core.network.model.HomeDto
import com.homeflixlab.bribebank.core.network.model.InboxDto
import com.homeflixlab.bribebank.core.network.model.KidSummaryDto
import com.homeflixlab.bribebank.core.network.model.MediaUploadDto
import com.homeflixlab.bribebank.core.network.model.PreferencesDto
import com.homeflixlab.bribebank.core.network.model.StreakDto
import com.homeflixlab.bribebank.core.network.model.WeekDto
import com.homeflixlab.bribebank.core.network.model.DeviceTokenDto
import com.homeflixlab.bribebank.core.network.model.FamilySummaryDto
import com.homeflixlab.bribebank.core.network.model.HistoryEventDto
import com.homeflixlab.bribebank.core.network.model.JoinCodeResponse
import com.homeflixlab.bribebank.core.network.model.MeResponse
import com.homeflixlab.bribebank.core.network.model.NotificationDto
import com.homeflixlab.bribebank.core.network.model.PurchaseResultDto
import com.homeflixlab.bribebank.core.network.model.QuickLoginStatusDto
import com.homeflixlab.bribebank.core.network.model.RecoveryKeyDto
import com.homeflixlab.bribebank.core.network.model.RecoveryKeyStatusDto
import com.homeflixlab.bribebank.core.network.model.RewardDto
import com.homeflixlab.bribebank.core.network.model.RewardRequest
import com.homeflixlab.bribebank.core.network.model.ServerInviteDto
import com.homeflixlab.bribebank.core.model.ServerInvite
import com.homeflixlab.bribebank.core.network.model.SpinResultDto
import com.homeflixlab.bribebank.core.network.model.StoreItemDto
import com.homeflixlab.bribebank.core.network.model.StoreItemRequest
import com.homeflixlab.bribebank.core.network.model.StreakMilestoneDto
import com.homeflixlab.bribebank.core.network.model.TemplateImportResultDto
import com.homeflixlab.bribebank.core.network.model.UserDto
import com.homeflixlab.bribebank.core.network.model.WheelConfigDto
import com.homeflixlab.bribebank.core.network.model.WheelSegmentDto
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.time.LocalDate

/*
 * DTO → domain mapping. Defaults mirror the web client's storageService.ts so both apps show
 * the same thing for the same data (e.g. avatar colour fallback, CUSTOM reward type).
 */

/** Same fallback the web app uses when a user has no avatar colour. */
const val DEFAULT_AVATAR_COLOR = "bg-blue-500"

internal inline fun <reified E : Enum<E>> String?.toEnumOr(fallback: E): E =
    this?.let { value -> enumValues<E>().firstOrNull { it.name == value } } ?: fallback

internal inline fun <reified E : Enum<E>> String?.toEnumOrNull(): E? =
    this?.let { value -> enumValues<E>().firstOrNull { it.name == value } }

private fun String?.toRole(): Role = if (this == "PARENT") Role.PARENT else Role.CHILD

// ---- Users / auth -------------------------------------------------------------------------

fun UserDto.toDomain() = User(
    id = id,
    familyId = familyId,
    username = username,
    displayName = displayName,
    role = role.toRole(),
    avatarColor = avatarColor?.takeIf { it.isNotBlank() } ?: DEFAULT_AVATAR_COLOR,
    avatarUrl = avatarUrl?.takeIf { it.isNotBlank() },
    ticketBalance = ticketBalance,
    createdAt = createdAt,
    theme = AppTheme.fromName(theme),
    celebrations = celebrations,
    goalStoreItemId = goalStoreItemId,
    cardStyle = cardStyle?.takeIf { it.isNotBlank() },
)

fun FamilySummaryDto.toDomain() = Family(
    id = id,
    name = name,
    joinCode = joinCode,
    joinCodeExpiry = joinCodeExpiry,
    ownerId = ownerId,
    parentJoinCode = parentJoinCode,
    parentJoinCodeExpiry = parentJoinCodeExpiry,
)

fun MeResponse.toDomain() = CurrentUser(
    user = User(
        id = id,
        familyId = familyId,
        username = username,
        displayName = displayName,
        role = role.toRole(),
        avatarColor = avatarColor?.takeIf { it.isNotBlank() } ?: DEFAULT_AVATAR_COLOR,
        avatarUrl = avatarUrl?.takeIf { it.isNotBlank() },
        ticketBalance = ticketBalance,
        createdAt = createdAt,
        theme = AppTheme.fromName(theme),
        celebrations = celebrations,
        goalStoreItemId = goalStoreItemId,
        cardStyle = cardStyle?.takeIf { it.isNotBlank() },
    ),
    family = family?.toDomain(),
    serverOwner = serverOwner,
)

fun ServerInviteDto.toDomain() = ServerInvite(code = code, expiresAt = expiresAt, uses = uses)

fun Role.toApi(): String = name

/** Builds the PATCH /users/:id body, sending only changed keys (and `null` to remove an avatar). */
fun UserUpdate.toRequestBody(): JsonObject = buildJsonObject {
    username?.let { put("username", JsonPrimitive(it)) }
    displayName?.let { put("displayName", JsonPrimitive(it)) }
    role?.let { put("role", JsonPrimitive(it.toApi())) }
    avatarColor?.let { put("avatarColor", JsonPrimitive(it)) }
    when (val change = avatar) {
        AvatarChange.Unchanged -> Unit
        AvatarChange.Remove -> put("avatarUrl", JsonNull)
        is AvatarChange.Set -> put("avatarUrl", JsonPrimitive(change.url))
    }
    when (val change = cardStyle) {
        CardStyleChange.Unchanged -> Unit
        CardStyleChange.Clear -> put("cardStyle", JsonNull)
        is CardStyleChange.Set -> put("cardStyle", JsonPrimitive(change.id))
    }
}

fun JoinCodeResponse.toDomain() = JoinCode(code = joinCode, expiresAt = expires, role = if (role == "PARENT") Role.PARENT else Role.CHILD)
fun RecoveryKeyStatusDto.toDomain() = RecoveryKeyStatus(configured = configured, updatedAt = updatedAt)
fun RecoveryKeyDto.toDomain() = RecoveryKey(key = recoveryKey, updatedAt = updatedAt)
fun QuickLoginStatusDto.toDomain() = QuickLoginStatus(hasDeviceTokenMethod, setupPromptSeen, needsInitialSetupPrompt)
fun DeviceTokenDto.toDomain() = DeviceToken(token = token, deviceKeyId = deviceKeyId)

// ---- Rewards ------------------------------------------------------------------------------

fun RewardDto.toDomain() = RewardTemplate(
    id = id,
    familyId = familyId,
    title = title,
    emoji = emoji,
    description = description.orEmpty(),
    type = type.toEnumOr(PrizeType.UNKNOWN),
    themeColor = themeColor,
)

fun RewardTemplateDraft.toRequest() = RewardRequest(
    title = title,
    emoji = emoji,
    description = description,
    type = (if (type == PrizeType.UNKNOWN) PrizeType.FOOD else type).name,
    themeColor = themeColor,
)

fun AssignedPrizeDto.toDomain() = AssignedReward(
    id = id,
    familyId = familyId,
    templateId = templateId,
    userId = userId,
    assignedBy = assignedBy,
    status = status.toEnumOr(PrizeStatus.UNKNOWN),
    assignedAt = assignedAt,
    claimedAt = claimedAt,
    redeemedAt = redeemedAt,
    title = title,
    emoji = emoji,
    description = description,
    type = type.toEnumOr(PrizeType.UNKNOWN),
    themeColor = themeColor,
)

// ---- Bounties -----------------------------------------------------------------------------

fun StreakMilestoneDto.toDomain() = StreakMilestone(
    id = id,
    threshold = threshold,
    rewardType = rewardType.toEnumOr(RewardKind.CUSTOM),
    rewardValue = rewardValue,
)

fun StreakMilestone.toDto() = StreakMilestoneDto(
    id = id,
    threshold = threshold,
    rewardType = rewardType.name,
    rewardValue = rewardValue,
)

fun BountyDto.toDomain() = BountyTemplate(
    id = id,
    familyId = familyId,
    title = title,
    emoji = emoji,
    rewardType = rewardType.toEnumOr(RewardKind.CUSTOM),
    rewardValue = rewardValue,
    rewardTemplateId = rewardTemplateId,
    isFcfs = isFCFS,
    requiresPhoto = requiresPhoto,
    themeColor = themeColor,
    deadlineHours = deadlineHours,
    recurrence = recurrenceCadence.toEnumOrNull<RecurrenceCadence>()
        ?.takeIf { recurrenceEnabled }
        ?.let { cadence ->
            Recurrence(
                cadence = cadence,
                pattern = recurrencePattern.toEnumOrNull<RecurrencePattern>(),
                dayOfWeek = recurrenceDayOfWeek,
                dayOfMonth = recurrenceDayOfMonth,
                weekOfMonth = recurrenceWeekOfMonth,
                monthOfYear = recurrenceMonthOfYear,
            )
        },
    streakEnabled = streakEnabled,
    streakMilestones = streakMilestones.map { it.toDomain() }.sortedBy { it.threshold },
)

fun BountyTemplateDraft.toRequest(): BountyRequest {
    val rec = recurrence
    return BountyRequest(
        title = title,
        emoji = emoji,
        rewardType = rewardType.name,
        rewardValue = rewardValue,
        isFCFS = isFcfs,
        requiresPhoto = requiresPhoto,
        themeColor = themeColor,
        deadlineHours = deadlineHours,
        recurrenceEnabled = rec != null,
        recurrenceCadence = rec?.cadence?.name,
        recurrencePattern = rec?.pattern?.name,
        recurrenceDayOfWeek = rec?.dayOfWeek,
        recurrenceDayOfMonth = rec?.dayOfMonth,
        recurrenceWeekOfMonth = rec?.weekOfMonth,
        recurrenceMonthOfYear = rec?.monthOfYear,
        // Streaks only exist on recurring tasks.
        streakEnabled = rec != null && streakEnabled,
        streakMilestones = if (rec != null && streakEnabled) streakMilestones.map { it.toDto() } else emptyList(),
    )
}

fun BountyAssignmentDto.toDomain() = BountyAssignment(
    id = id,
    familyId = familyId,
    bountyTemplateId = bountyId,
    userId = userId,
    assignedBy = assignedBy,
    assignerName = assignerName,
    status = status.toEnumOr(BountyStatus.UNKNOWN),
    assignedAt = assignedAt,
    completedAt = completedAt,
    denial = denialReason?.let { Denial(it.toEnumOr(DenialReason.UNKNOWN), denialNotes?.takeIf(String::isNotBlank), deniedAt) },
    deadlineStartedAt = deadlineStartedAt,
    deadlineExpiresAt = deadlineExpiresAt,
    photoUrl = photoUrl?.takeIf { it.isNotBlank() },
    photoThumbUrl = photoThumbUrl?.takeIf { it.isNotBlank() },
    bounty = bounty?.toDomain(),
    series = recurrenceSeriesId?.let { seriesId ->
        SeriesInfo(
            id = seriesId,
            active = seriesActive,
            paused = seriesPaused,
            pausedAt = seriesPausedAt,
            autoResumeSkipAt = seriesAutoResumeSkipAt,
            currentStreak = currentStreak,
            nextOccurrenceAt = nextOccurrenceAt,
            isCurrentOccurrence = isCurrentOccurrence,
        )
    },
    isRecurring = isRecurring,
    streakEnabled = streakEnabled,
)

// ---- Economy ------------------------------------------------------------------------------

fun StoreItemDto.toDomain() = StoreItem(
    id = id,
    familyId = familyId,
    title = title,
    cost = cost,
    imageUrl = imageUrl?.takeIf { it.isNotBlank() },
    productUrl = productUrl?.takeIf { it.isNotBlank() },
    description = description?.takeIf { it.isNotBlank() },
)

fun StoreItemDraft.toRequest(notifyUserIds: List<String>? = null) = StoreItemRequest(
    title = title,
    cost = cost,
    imageUrl = imageUrl,
    productUrl = productUrl,
    description = description,
    notifyUserIds = notifyUserIds,
)

fun PurchaseResultDto.toDomain() = PurchaseResult(newBalance = ticketBalance, assignmentId = assignmentId)

fun WheelSegmentDto.toDomain() = WheelSegment(id = id, label = label, color = color, probability = prob)

fun WheelConfigDto.toDomain() = WheelConfig(
    spinCost = spinCost,
    ticketConversionRate = ticketConversionRate,
    timezone = timezone,
    timezoneSource = timezoneSource.toEnumOr(TimezoneSource.UNKNOWN),
)

fun SpinResultDto.toDomain() = SpinResult(won, prize, emoji, newBalance, segmentIndex)

// ---- Activity -----------------------------------------------------------------------------

fun HistoryEventDto.toDomain() = HistoryEvent(
    id = id,
    familyId = familyId,
    userId = userId,
    userName = userName,
    title = title,
    emoji = emoji,
    action = action,
    actorName = assignerName,
    metadata = metadata,
    timestamp = createdAt,
)

fun NotificationDto.toDomain() = AppNotification(
    id = id,
    userId = userId,
    message = message,
    isRead = isRead,
    timestamp = createdAt,
)

fun TemplateImportResultDto.toDomain() = TemplateImportResult(imported = imported, errors = errors.orEmpty(), message = message, created = created)

// ---- API 2.0 aggregates -------------------------------------------------------------------

fun DayTotalsDto.toDomain() = DayTotals(LocalDate.parse(date), earned, spent, tasksDone)

fun GoalDto.toDomain() = Goal(
    storeItemId = storeItem.id,
    title = storeItem.title,
    cost = cost,
    imageUrl = storeItem.imageUrl?.takeIf { it.isNotBlank() },
    remaining = remaining,
    reached = reached,
)

fun StreakDto.toDomain() = StreakSummary(
    seriesId = seriesId,
    bountyId = bountyId,
    title = title,
    emoji = emoji,
    cadence = cadence.toEnumOrNull<RecurrenceCadence>(),
    currentStreak = currentStreak,
    paused = paused,
)

fun KidSummaryDto.toDomain() = KidSummary(
    id = id,
    displayName = displayName,
    avatarUrl = avatarUrl?.takeIf { it.isNotBlank() },
    ticketBalance = ticketBalance,
    today = today.toDomain(),
    openTasks = openTasks,
    waitingCount = waitingCount,
)

fun HomeDto.toDomain() = Home(
    timezone = family.timezone ?: "UTC",
    today = today.toDomain(),
    goal = goal?.toDomain(),
    tasks = tasks.map { it.toDomain() },
    rewards = rewards.map { it.toDomain() },
    streaks = streaks.map { it.toDomain() },
    unreadCount = unreadCount,
    inboxCount = inboxCount,
    kids = kids.map { it.toDomain() },
    stats = stats?.let { Stats(it.tasksDone, it.allTimeEarned) },
)

fun WeekDto.toDomain() = Week(
    start = LocalDate.parse(start),
    end = LocalDate.parse(end),
    earned = earned,
    spent = spent,
    tasksDone = tasksDone,
    days = days.map { it.toDomain() },
)

fun InboxDto.toDomain() = Inbox(
    tasks = tasks.map { it.toDomain() },
    claims = rewards.map { InboxClaim(it.toDomain(), it.isStorePurchase, it.ticketCost) },
    previousAttempts = tasks.mapNotNull { task ->
        task.previousAttempt?.let { a ->
            task.id to PreviousAttempt(
                reason = a.reason?.toEnumOr(DenialReason.UNKNOWN),
                notes = a.notes?.takeIf(String::isNotBlank),
                deniedAt = a.deniedAt,
                deniedBy = a.deniedBy,
                photoUrl = a.photoUrl?.takeIf(String::isNotBlank),
            )
        }
    }.toMap(),
    handledToday = handledToday.map {
        HandledItem(
            id = it.id,
            isTask = it.kind == "TASK",
            outcome = it.outcome.toEnumOr(HandledOutcome.UNKNOWN),
            title = it.title,
            emoji = it.emoji,
            userId = it.userId,
            kidName = it.kidName,
            parentName = it.parentName,
            tickets = it.tickets,
            at = it.at,
        )
    },
)

fun PreferencesDto.toDomain() = Preferences(theme.toEnumOrNull<AppTheme>(), celebrations)

fun MediaUploadDto.toDomain() = UploadedMedia(id, url, thumbUrl, width, height)
