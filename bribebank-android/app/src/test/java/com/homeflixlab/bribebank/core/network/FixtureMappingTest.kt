package com.homeflixlab.bribebank.core.network

import com.homeflixlab.bribebank.core.model.AppTheme
import com.homeflixlab.bribebank.core.model.BountyStatus
import com.homeflixlab.bribebank.core.model.Preferences
import com.homeflixlab.bribebank.core.network.model.GoalResponseDto
import com.homeflixlab.bribebank.core.network.model.HomeDto
import com.homeflixlab.bribebank.core.network.model.InboxDto
import com.homeflixlab.bribebank.core.network.model.MediaUploadDto
import com.homeflixlab.bribebank.core.network.model.PreferencesDto
import com.homeflixlab.bribebank.core.network.model.WeekDto
import java.time.DayOfWeek
import java.time.LocalDate
import com.homeflixlab.bribebank.core.model.DenialReason
import com.homeflixlab.bribebank.core.model.HandledOutcome
import com.homeflixlab.bribebank.core.model.PrizeStatus
import com.homeflixlab.bribebank.core.model.PrizeType
import com.homeflixlab.bribebank.core.model.RecurrenceCadence
import com.homeflixlab.bribebank.core.model.RecurrencePattern
import com.homeflixlab.bribebank.core.model.RewardKind
import com.homeflixlab.bribebank.core.model.Role
import com.homeflixlab.bribebank.core.model.TimezoneSource
import com.homeflixlab.bribebank.core.network.mapper.toDomain
import com.homeflixlab.bribebank.core.network.model.AssignedPrizeDto
import com.homeflixlab.bribebank.core.network.model.BountyAssignmentDto
import com.homeflixlab.bribebank.core.network.model.BountyDto
import com.homeflixlab.bribebank.core.network.model.HistoryEventDto
import com.homeflixlab.bribebank.core.network.model.JoinCodeResponse
import com.homeflixlab.bribebank.core.network.model.MeResponse
import com.homeflixlab.bribebank.core.network.model.NotificationDto
import com.homeflixlab.bribebank.core.network.model.PurchaseResultDto
import com.homeflixlab.bribebank.core.network.model.QuickLoginStatusDto
import com.homeflixlab.bribebank.core.network.model.RecoveryKeyStatusDto
import com.homeflixlab.bribebank.core.network.model.RewardDto
import com.homeflixlab.bribebank.core.network.model.SpinResultDto
import com.homeflixlab.bribebank.core.network.model.StoreItemDto
import com.homeflixlab.bribebank.core.network.model.TemplateImportResultDto
import com.homeflixlab.bribebank.core.network.model.TicketBalanceDto
import com.homeflixlab.bribebank.core.network.model.TokenResponse
import com.homeflixlab.bribebank.core.network.model.UpdateWheelResponse
import com.homeflixlab.bribebank.core.network.model.UserDto
import com.homeflixlab.bribebank.core.network.model.WheelConfigDto
import com.homeflixlab.bribebank.core.network.model.WheelSegmentDto
import com.homeflixlab.bribebank.testing.Fixtures
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Decodes every recorded API response with the production Json config and maps it to domain models. */
class FixtureMappingTest {

    private val json = NetworkFactory.createJson()
    private inline fun <reified T> decode(name: String): T = json.decodeFromString(Fixtures.read(name))

    @Test fun `auth token responses`() {
        listOf("auth_register_parent", "auth_login").forEach { name ->
            assertEquals("<token>", decode<TokenResponse>(name).token)
        }
        assertNotNull(decode<TokenResponse>("auth_register_parent").joinCode)
    }

    @Test fun `me maps role, family and defaults`() {
        val parent = decode<MeResponse>("auth_me_parent").toDomain()
        assertEquals(Role.PARENT, parent.user.role)
        assertTrue(parent.user.isParent)
        assertEquals("Pat Parent", parent.user.displayName)
        assertEquals("Fixture Family", parent.family?.name)
        assertNotNull(parent.family?.joinCodeExpiry)
        assertNull(parent.user.avatarUrl)

        val child = decode<MeResponse>("auth_me_child").toDomain()
        assertEquals(Role.CHILD, child.user.role)
        assertEquals("bg-teal-400", child.user.avatarColor)
        // New accounts: role-default theme, win animations on, no goal.
        assertNull(child.user.theme)
        assertTrue(child.user.celebrations)
        assertNull(child.user.goalStoreItemId)

        // After setting preferences, an avatar and a goal (API 2.0).
        // Recorded before M14 with the retired MATCHA: it reads as its replacement, Deep Sea.
        val later = decode<MeResponse>("auth_me_child_v2").toDomain().user
        assertEquals(AppTheme.DEEP_SEA, later.theme)
        assertFalse(later.celebrations)
        assertNotNull(later.goalStoreItemId)
        assertTrue(MediaUrls.isServerMedia(later.avatarUrl))
    }

    @Test
    fun `the owner sees both join codes and that they own the family`() {
        val owner = decode<MeResponse>("auth_me_owner").toDomain()
        val family = owner.family!!
        assertTrue(family.isOwner(owner.user.id))
        assertEquals(6, family.parentJoinCode!!.length)
        assertNotNull(family.parentJoinCodeExpiry)
        assertNotNull(family.joinCode)
    }

    @Test fun `kid home`() {
        val home = decode<HomeDto>("home_child").toDomain()
        assertEquals("America/Edmonton", home.timezone)
        assertEquals(50, home.today.earned)
        assertEquals(22, home.today.spent)
        assertEquals(LocalDate.parse("2026-12-03"), home.today.date)
        val goal = home.goal!!
        assertEquals("Headphones", goal.title)
        assertEquals(120, goal.cost)
        assertEquals(goal.cost - 28, goal.remaining)
        assertTrue(home.tasks.isNotEmpty())
        assertTrue(home.tasks.none { it.status == BountyStatus.VERIFIED })
        assertEquals(BountyStatus.DENIED, home.tasks.first().status) // redos first
        assertTrue(home.rewards.isNotEmpty())
        assertEquals(RecurrenceCadence.WEEKLY, home.streaks.single().cadence)
        assertTrue(home.kids.isEmpty())
    }

    @Test fun `parent home, inbox and week`() {
        val home = decode<HomeDto>("home_parent").toDomain()
        assertEquals(3, home.inboxCount)
        val kid = home.kids.single()
        assertEquals("Casey Child", kid.displayName)
        assertEquals(3, kid.waitingCount)
        assertTrue(MediaUrls.isServerMedia(kid.avatarUrl))
        assertNull(home.goal)

        val inbox = decode<InboxDto>("inbox").toDomain()
        assertEquals(3, inbox.count)
        val task = inbox.tasks.single()
        assertEquals(BountyStatus.COMPLETED, task.status)
        assertEquals(task.photoUrl + "?size=thumb", task.photoThumbUrl)
        val store = inbox.claims.single { it.isStorePurchase }
        assertEquals(20, store.ticketCost)
        assertNull(inbox.claims.single { !it.isStorePurchase }.ticketCost)
        val attempt = inbox.previousAttempts.getValue(task.id)
        assertEquals(DenialReason.LOW_EFFORT, attempt.reason)
        assertEquals("Show the whole page", attempt.notes)
        assertEquals("Pat Parent", attempt.deniedBy)
        assertTrue(MediaUrls.isServerMedia(attempt.photoUrl))
        assertEquals(listOf(HandledOutcome.APPROVED, HandledOutcome.DECLINED), inbox.handledToday.map { it.outcome })
        assertEquals(listOf(true, false), inbox.handledToday.map { it.isTask })
        assertEquals(5, inbox.handledToday.first().tickets)

        val week = decode<WeekDto>("week").toDomain()
        assertEquals(DayOfWeek.MONDAY, week.start.dayOfWeek)
        assertEquals(7, week.days.size)
        assertEquals(week.earned, week.days.sumOf { it.earned })
        assertEquals(50, week.earned)
    }

    @Test fun `preferences, goal and media`() {
        assertEquals(Preferences(AppTheme.DEEP_SEA, celebrations = false), decode<PreferencesDto>("preferences").toDomain())
        assertNotNull(decode<GoalResponseDto>("goal_set").goal)
        val upload = decode<MediaUploadDto>("media_upload").toDomain()
        assertTrue(MediaUrls.isServerMedia(upload.url))
        assertEquals(upload.url + "?size=thumb", upload.thumbUrl)
    }

    @Test fun `family users`() {
        val users = decode<List<UserDto>>("family_users").map { it.toDomain() }
        assertEquals(listOf(Role.PARENT, Role.CHILD), users.map { it.role })
        assertTrue(users.all { it.createdAt != null })
        // Captured before any tickets were granted.
        assertEquals(0, users.single { it.role == Role.CHILD }.ticketBalance)
        // Partial user payloads from create/update decode too.
        assertEquals(Role.CHILD, decode<UserDto>("user_created").toDomain().role)
        assertEquals("bg-teal-400", decode<UserDto>("user_updated").toDomain().avatarColor)
    }

    @Test fun `account endpoints`() {
        assertEquals(6, decode<JoinCodeResponse>("auth_regenerate_code").toDomain().code.length)
        val parentCode = decode<JoinCodeResponse>("auth_regenerate_parent_code").toDomain()
        assertEquals(com.homeflixlab.bribebank.core.model.Role.PARENT, parentCode.role)
        assertEquals(com.homeflixlab.bribebank.core.model.Role.CHILD, decode<JoinCodeResponse>("auth_regenerate_code").toDomain().role)
        assertFalse(decode<RecoveryKeyStatusDto>("auth_recovery_key_status").toDomain().configured)
        assertTrue(decode<QuickLoginStatusDto>("auth_quick_login_status").toDomain().needsInitialSetupPrompt)
    }

    @Test fun `rewards and assigned prizes`() {
        val rewards = decode<List<RewardDto>>("rewards").map { it.toDomain() }
        val pizza = rewards.single { it.title == "Pick dinner" }
        assertEquals(PrizeType.FOOD, pizza.type)
        assertEquals("bg-amber-100 text-amber-800 border-amber-200", pizza.themeColor)
        assertTrue("new families are seeded with template rewards", rewards.size > 1)

        val prize = decode<List<AssignedPrizeDto>>("assigned_prizes").map { it.toDomain() }.single()
        assertEquals(PrizeStatus.PENDING_APPROVAL, prize.status)
        assertNotNull(prize.claimedAt)
        assertNull(prize.redeemedAt)
        assertEquals("Pat Parent", prize.assignedBy) // reward assignments store the parent's name
        assertTrue(prize.claimedAt!! >= prize.assignedAt)
    }

    @Test fun `bounty templates with recurrence and streaks`() {
        val bounties = decode<List<BountyDto>>("bounties").map { it.toDomain() }
        val bed = bounties.single { it.title == "Make your bed" }
        assertEquals(RewardKind.TICKETS, bed.rewardType)
        assertEquals(5, bed.ticketReward)
        assertTrue(bed.requiresPhoto)
        val recurrence = requireNotNull(bed.recurrence)
        assertEquals(RecurrenceCadence.WEEKLY, recurrence.cadence)
        assertEquals(RecurrencePattern.DAY_OF_WEEK, recurrence.pattern)
        assertEquals(1, recurrence.dayOfWeek)
        assertTrue(bed.streakEnabled)
        assertEquals(listOf(3), bed.streakMilestones.map { it.threshold })

        val homework = bounties.single { it.title == "Homework" }
        assertEquals(4, homework.deadlineHours)
        assertTrue(homework.isFcfs)
        assertNull(homework.recurrence)
        assertNull(homework.ticketReward)

        val trash = bounties.single { it.title == "Take out trash" }
        assertEquals(RewardKind.CUSTOM, trash.rewardType)
        assertEquals("Extra screen time", trash.rewardValue)
    }

    @Test fun `bounty assignments carry denial, deadline and series state`() {
        val assignments = decode<List<BountyAssignmentDto>>("bounty_assignments").map { it.toDomain() }

        val denied = assignments.single { it.status == BountyStatus.DENIED }
        assertEquals(DenialReason.LOW_EFFORT, denied.denial?.reason)
        assertEquals("Bag still in the kitchen", denied.denial?.notes)
        assertEquals("Pat Parent", denied.assignerName)
        assertNull(denied.series)
        assertEquals("Take out trash", denied.bounty?.title)

        val recurring = assignments.single { it.isRecurring }
        val series = requireNotNull(recurring.series)
        assertTrue(series.active)
        assertFalse(series.paused)
        assertTrue(series.isCurrentOccurrence)
        assertNotNull(series.nextOccurrenceAt)
        assertTrue(recurring.streakEnabled)

        val timed = assignments.single { it.bounty?.title == "Homework" }
        assertEquals(BountyStatus.IN_PROGRESS, timed.status)
        assertNotNull(timed.deadlineStartedAt)
        assertEquals(4L * 3600, timed.deadlineExpiresAt!!.epochSecond - timed.deadlineStartedAt!!.epochSecond)
    }

    @Test fun `tickets, store and wheel`() {
        assertEquals(50, decode<TicketBalanceDto>("tickets_given").ticketBalance)
        assertEquals(50, decode<TicketBalanceDto>("ticket_balance").ticketBalance)

        val item = decode<List<StoreItemDto>>("store_items").map { it.toDomain() }.single()
        assertEquals(20, item.cost)
        assertNull(item.imageUrl)
        assertEquals("https://example.com/lego", item.productUrl)

        val purchase = decode<PurchaseResultDto>("store_purchase").toDomain()
        assertEquals(30, purchase.newBalance)
        assertNotNull(purchase.assignmentId)

        assertEquals(6, decode<List<WheelSegmentDto>>("wheel_segments").size)
        val config = decode<WheelConfigDto>("wheel_config").toDomain()
        assertEquals(TimezoneSource.FAMILY, config.timezoneSource)
        assertEquals("America/Edmonton", config.timezone)
        val updated = decode<UpdateWheelResponse>("wheel_segments_updated")
        assertEquals(listOf("Ice cream", "Try again"), updated.segments.map { it.toDomain().label })
        assertEquals(2, updated.spinCost)

        val spin = decode<SpinResultDto>("wheel_spin").toDomain()
        assertTrue(spin.segmentIndex in 0..1)
        assertEquals(28, spin.newBalance)
    }

    @Test fun `history and notifications`() {
        val history = decode<List<HistoryEventDto>>("history").map { it.toDomain() }
        assertTrue(history.isNotEmpty())
        assertTrue("TASK_ASSIGNED" in history.map { it.action })
        assertEquals(history.sortedByDescending { it.timestamp }, history) // server returns newest first

        val notifications = decode<List<NotificationDto>>("notifications").map { it.toDomain() }
        assertTrue(notifications.isNotEmpty())
        assertTrue(decode<NotificationDto>("notification_read").toDomain().isRead)
    }

    @Test fun `template export and import`() {
        val export = decode<JsonObject>("templates_export_bounties")
        assertEquals("bounties", export["type"].toString().trim('"'))
        val result = decode<TemplateImportResultDto>("templates_import_result").toDomain()
        assertTrue(result.imported > 0)
        assertTrue(result.errors.isEmpty())
    }
}
