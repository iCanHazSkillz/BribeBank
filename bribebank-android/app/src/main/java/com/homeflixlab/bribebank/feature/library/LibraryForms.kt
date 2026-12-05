package com.homeflixlab.bribebank.feature.library

import com.homeflixlab.bribebank.core.model.BountyTemplate
import com.homeflixlab.bribebank.core.model.BountyTemplateDraft
import com.homeflixlab.bribebank.core.model.PrizeType
import com.homeflixlab.bribebank.core.model.Recurrence
import com.homeflixlab.bribebank.core.model.RecurrenceCadence
import com.homeflixlab.bribebank.core.model.RecurrencePattern
import com.homeflixlab.bribebank.core.model.RewardKind
import com.homeflixlab.bribebank.core.model.RewardTemplate
import com.homeflixlab.bribebank.core.model.RewardTemplateDraft
import com.homeflixlab.bribebank.core.model.StoreItem
import com.homeflixlab.bribebank.core.model.StoreItemDraft
import com.homeflixlab.bribebank.core.model.StreakMilestone
import com.homeflixlab.bribebank.core.model.WheelSegment
import com.homeflixlab.bribebank.core.model.WheelSegmentDraft
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import androidx.compose.runtime.saveable.Saver

/**
 * The colors a parent can give a task or reward, one per pastel the app draws. They're stored
 * as the web app's Tailwind classes so 1.x still draws them.
 */
@Serializable
enum class TemplateColor(val label: String, val tailwind: String) {
    RED("Coral", "bg-red-100 text-red-800 border-red-200"),
    ORANGE("Peach", "bg-orange-100 text-orange-800 border-orange-200"),
    AMBER("Butter", "bg-amber-100 text-amber-800 border-amber-200"),
    GREEN("Mint", "bg-green-100 text-green-800 border-green-200"),
    BLUE("Sky", "bg-blue-100 text-blue-800 border-blue-200"),
    INDIGO("Lilac", "bg-indigo-100 text-indigo-800 border-indigo-200"),
    PINK("Pink", "bg-pink-100 text-pink-800 border-pink-200"),
    ;

    companion object {
        /** The stored color's family, e.g. `bg-red-100 …` → RED; null for none or unknown. */
        fun of(themeColor: String?): TemplateColor? {
            val family = themeColor.orEmpty().split(Regex("\\s+"))
                .firstNotNullOfOrNull { Regex("^bg-([a-z]+)-\\d{2,3}$").matchEntire(it)?.groupValues?.get(1) }
                ?: return null
            // Colors the app draws the same way pick the same swatch.
            val alias = when (family) {
                "rose" -> "red"
                "yellow" -> "amber"
                "teal", "emerald", "lime" -> "green"
                "sky", "cyan" -> "blue"
                "purple", "violet" -> "indigo"
                "fuchsia" -> "pink"
                else -> family
            }
            return entries.firstOrNull { it.name.equals(alias, ignoreCase = true) }
        }
    }
}

/** How often a task comes back. */
@Serializable
enum class Repeat { NEVER, DAILY, WEEKLY, MONTHLY_ON_DAY, MONTHLY_ON_WEEKDAY, YEARLY }

@Serializable
data class MilestoneForm(val days: String = "", val paysTickets: Boolean = true, val value: String = "")

/** The task editor's fields, as typed. [toDraft] turns them into what the server takes. */
@Serializable
data class TaskForm(
    val title: String = "",
    val emoji: String = "🧹",
    val color: TemplateColor? = TemplateColor.INDIGO,
    val paysTickets: Boolean = true,
    val tickets: String = "5",
    val customReward: String = "",
    val repeat: Repeat = Repeat.NEVER,
    /** 0 = Sunday … 6 = Saturday. */
    val dayOfWeek: Int = 1,
    val dayOfMonth: Int = 1,
    /** 1–4, 5 = last. */
    val weekOfMonth: Int = 1,
    val monthOfYear: Int = 1,
    val hasDeadline: Boolean = false,
    val deadlineHours: String = "24",
    val requiresPhoto: Boolean = false,
    val firstCome: Boolean = false,
    val streak: Boolean = false,
    val milestones: List<MilestoneForm> = emptyList(),
) {
    val repeats: Boolean get() = repeat != Repeat.NEVER

    fun recurrence(): Recurrence? = when (repeat) {
        Repeat.NEVER -> null
        Repeat.DAILY -> Recurrence(RecurrenceCadence.DAILY, null, null, null, null, null)
        Repeat.WEEKLY -> Recurrence(RecurrenceCadence.WEEKLY, null, dayOfWeek, null, null, null)
        Repeat.MONTHLY_ON_DAY -> Recurrence(RecurrenceCadence.MONTHLY, RecurrencePattern.DAY_OF_MONTH, null, dayOfMonth, null, null)
        Repeat.MONTHLY_ON_WEEKDAY -> Recurrence(RecurrenceCadence.MONTHLY, RecurrencePattern.DAY_OF_WEEK, dayOfWeek, null, weekOfMonth, null)
        Repeat.YEARLY -> Recurrence(RecurrenceCadence.YEARLY, RecurrencePattern.DAY_OF_MONTH, null, dayOfMonth, null, monthOfYear)
    }

    /**
     * The first thing to fix, in words, or null when it can be saved. Options that don't go
     * together (a repeating task with a deadline or first-come) are dropped by [toDraft] rather
     * than reported: the editor hides them.
     */
    fun problem(): String? {
        val milestoneDays = milestones.mapNotNull { it.days.toIntOrNull() }
        return when {
            title.isBlank() -> "Give it a name."
            emoji.isBlank() -> "Pick an emoji."
            paysTickets && (tickets.toIntOrNull() ?: 0) < 1 -> "It needs to pay at least 1 ticket."
            !paysTickets && customReward.isBlank() -> "Say what it earns."
            !repeats && hasDeadline && (deadlineHours.toIntOrNull() ?: 0) < 1 -> "The deadline needs at least 1 hour."
            repeats && streak && milestones.any { (it.days.toIntOrNull() ?: 0) < 1 } -> "Each streak bonus needs a number of days."
            repeats && streak && milestones.any { it.value.isBlank() || (it.paysTickets && (it.value.toIntOrNull() ?: 0) < 1) } ->
                "Each streak bonus needs a prize."
            repeats && streak && milestoneDays.size != milestoneDays.toSet().size -> "Two streak bonuses can't be on the same day."
            repeats && streak && milestones.isEmpty() -> "Add a streak bonus, or turn streaks off."
            else -> null
        }
    }

    fun toDraft(): BountyTemplateDraft = BountyTemplateDraft(
        title = title.trim(),
        emoji = emoji.trim(),
        rewardType = if (paysTickets) RewardKind.TICKETS else RewardKind.CUSTOM,
        rewardValue = if (paysTickets) tickets.trim() else customReward.trim(),
        isFcfs = !repeats && firstCome,
        requiresPhoto = requiresPhoto,
        themeColor = color?.tailwind,
        deadlineHours = if (!repeats && hasDeadline) deadlineHours.toIntOrNull() else null,
        recurrence = recurrence(),
        streakEnabled = repeats && streak,
        streakMilestones = if (repeats && streak) {
            milestones.map {
                StreakMilestone(
                    id = null,
                    threshold = it.days.toIntOrNull() ?: 0,
                    rewardType = if (it.paysTickets) RewardKind.TICKETS else RewardKind.CUSTOM,
                    rewardValue = it.value.trim(),
                )
            }.sortedBy { it.threshold }
        } else {
            emptyList()
        },
    )

    companion object {
        fun from(t: BountyTemplate): TaskForm {
            val r = t.recurrence
            val repeat = when (r?.cadence) {
                null -> Repeat.NEVER
                RecurrenceCadence.DAILY -> Repeat.DAILY
                RecurrenceCadence.WEEKLY -> Repeat.WEEKLY
                RecurrenceCadence.MONTHLY -> if (r.pattern == RecurrencePattern.DAY_OF_WEEK) Repeat.MONTHLY_ON_WEEKDAY else Repeat.MONTHLY_ON_DAY
                RecurrenceCadence.YEARLY -> Repeat.YEARLY
            }
            return TaskForm(
                title = t.title,
                emoji = t.emoji,
                color = TemplateColor.of(t.themeColor),
                paysTickets = t.rewardType == RewardKind.TICKETS,
                tickets = if (t.rewardType == RewardKind.TICKETS) t.rewardValue else "5",
                customReward = if (t.rewardType == RewardKind.CUSTOM) t.rewardValue else "",
                repeat = repeat,
                dayOfWeek = r?.dayOfWeek ?: 1,
                dayOfMonth = r?.dayOfMonth ?: 1,
                weekOfMonth = r?.weekOfMonth ?: 1,
                monthOfYear = r?.monthOfYear ?: 1,
                hasDeadline = t.deadlineHours != null,
                deadlineHours = (t.deadlineHours ?: 24).toString(),
                requiresPhoto = t.requiresPhoto,
                firstCome = t.isFcfs,
                streak = t.streakEnabled,
                milestones = t.streakMilestones.sortedBy { it.threshold }.map {
                    MilestoneForm(it.threshold.toString(), it.rewardType == RewardKind.TICKETS, it.rewardValue)
                },
            )
        }

        /** The next bonus to suggest: a week after the last one, 10 more tickets. */
        fun nextMilestone(existing: List<MilestoneForm>): MilestoneForm {
            val last = existing.mapNotNull { it.days.toIntOrNull() }.maxOrNull()
            return MilestoneForm(days = ((last ?: 0) + 7).toString(), paysTickets = true, value = "10")
        }
    }
}

@Serializable
data class RewardForm(
    val title: String = "",
    val emoji: String = "🎁",
    val description: String = "",
    val type: PrizeType = PrizeType.PRIVILEGE,
    val color: TemplateColor? = TemplateColor.PINK,
) {
    fun problem(): String? = when {
        title.isBlank() -> "Give it a name."
        emoji.isBlank() -> "Pick an emoji."
        else -> null
    }

    fun toDraft() = RewardTemplateDraft(
        title = title.trim(),
        emoji = emoji.trim(),
        description = description.trim(),
        type = type,
        themeColor = color?.tailwind,
    )

    companion object {
        fun from(r: RewardTemplate) = RewardForm(
            title = r.title,
            emoji = r.emoji,
            description = r.description,
            type = r.type.takeIf { it != PrizeType.UNKNOWN } ?: PrizeType.PRIVILEGE,
            color = TemplateColor.of(r.themeColor),
        )
    }
}

@Serializable
data class StoreItemForm(
    val title: String = "",
    val cost: String = "50",
    val description: String = "",
    val productUrl: String = "",
    /** Kept as it was: the app doesn't change store pictures yet. */
    val imageUrl: String? = null,
    /** New items only: tell the kids it's in the shop. */
    val tellKids: Boolean = true,
) {
    fun problem(): String? = when {
        title.isBlank() -> "Give it a name."
        (cost.toIntOrNull() ?: 0) < 1 -> "It needs to cost at least 1 ticket."
        productUrl.isNotBlank() && !productUrl.trim().let { it.startsWith("https://") || it.startsWith("http://") } ->
            "The link should start with https://"
        else -> null
    }

    fun toDraft() = StoreItemDraft(
        title = title.trim(),
        cost = cost.toIntOrNull() ?: 0,
        imageUrl = imageUrl,
        productUrl = productUrl.trim().ifEmpty { null },
        description = description.trim().ifEmpty { null },
    )

    companion object {
        fun from(s: StoreItem) = StoreItemForm(
            title = s.title,
            cost = s.cost.toString(),
            description = s.description.orEmpty(),
            productUrl = s.productUrl.orEmpty(),
            imageUrl = s.imageUrl,
            tellKids = false,
        )
    }
}

/** One slice of the prize wheel: [weight] is its share in whole percent. */
@Serializable
data class SliceForm(val label: String, val weight: Int, val color: String)

@Serializable
data class WheelForm(val slices: List<SliceForm> = emptyList(), val spinCost: String = "10") {
    val total: Int get() = slices.sumOf { it.weight }

    fun problem(): String? = when {
        slices.size < 2 -> "The wheel needs at least 2 slices."
        slices.any { it.label.isBlank() } -> "Every slice needs a prize."
        slices.any { it.weight < 1 } -> "Every slice needs at least 1%."
        total != 100 -> "The chances add up to $total%. Make them 100%."
        (spinCost.toIntOrNull() ?: -1) < 0 -> "A spin can't cost less than 0 tickets."
        else -> null
    }

    /** The server wants chances that sum to 1. */
    fun toDrafts(): List<WheelSegmentDraft> = slices.map { WheelSegmentDraft(it.label.trim(), it.color, it.weight / 100.0) }

    /** Shares every slice evenly (any remainder goes to the first ones). */
    fun evened(): WheelForm {
        if (slices.isEmpty()) return this
        val base = 100 / slices.size
        val extra = 100 % slices.size
        return copy(slices = slices.mapIndexed { i, s -> s.copy(weight = base + if (i < extra) 1 else 0) })
    }

    companion object {
        /** Slice colors, as the web app uses them. */
        val COLORS = listOf("#60A5FA", "#F472B6", "#34D399", "#FBBF24", "#A78BFA", "#F87171", "#2DD4BF", "#FB923C")

        fun from(segments: List<WheelSegment>, spinCost: Int): WheelForm {
            val total = segments.sumOf { it.probability }.takeIf { it > 0 } ?: 1.0
            val raw = segments.map { it.probability / total * 100 }
            // Largest remainder: whole percents that add up to exactly 100, each as close as can be.
            val rounded = raw.map { kotlin.math.floor(it).toInt() }.toMutableList()
            raw.indices.sortedByDescending { raw[it] - rounded[it] }.take(100 - rounded.sum()).forEach { rounded[it]++ }
            // A slice with a tiny chance still shows 1%, taken from the biggest.
            rounded.indices.filter { rounded[it] == 0 }.forEach { i ->
                rounded[i] = 1
                rounded[rounded.indices.maxBy { rounded[it] }]--
            }
            return WheelForm(
                slices = segments.mapIndexed { i, s -> SliceForm(s.label, rounded[i], s.color) },
                spinCost = spinCost.toString(),
            )
        }

        fun nextColor(slices: List<SliceForm>): String = COLORS.firstOrNull { c -> slices.none { it.color.equals(c, true) } } ?: COLORS[slices.size % COLORS.size]
    }
}

/** Server error codes from the library endpoints, in words. */
object LibraryErrors {
    fun text(code: String?): String? = when (code) {
        "MISSING_FIELDS" -> "Fill in the name, emoji and what it pays."
        "INVALID_DEADLINE_HOURS" -> "The deadline needs at least 1 hour."
        "RECURRING_NOT_ALLOWED_WITH_DEADLINE" -> "A repeating task can't have a deadline."
        "RECURRING_NOT_ALLOWED_WITH_FCFS" -> "A repeating task can't be first-come."
        "STREAK_REQUIRES_RECURRING" -> "Streaks need a repeating task."
        "DUPLICATE_STREAK_THRESHOLD" -> "Two streak bonuses can't be on the same day."
        "PROBABILITIES_MUST_SUM_TO_ONE" -> "The chances need to add up to 100%."
        "INVALID_TICKET_AMOUNT" -> "It needs to pay at least 1 ticket."
        else -> if (code != null && code.contains("REQUIRES")) "Check when it repeats." else null
    }
}

/** Keeps an editor's half-typed form across rotation and the app being put away. */
internal object FormSaver {
    private val json = Json { ignoreUnknownKeys = true }

    private inline fun <reified T : Any> saver(): Saver<T, String> =
        Saver(save = { json.encodeToString(it) }, restore = { runCatching { json.decodeFromString<T>(it) }.getOrNull() })

    val task: Saver<TaskForm, String> = saver()
    val reward: Saver<RewardForm, String> = saver()
    val item: Saver<StoreItemForm, String> = saver()
    val wheel: Saver<WheelForm, String> = saver()
}
