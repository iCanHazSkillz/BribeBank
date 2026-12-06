package com.homeflixlab.bribebank.feature.library

import com.homeflixlab.bribebank.core.model.BountyTemplate
import com.homeflixlab.bribebank.core.model.PrizeType
import com.homeflixlab.bribebank.core.model.RecurrenceCadence
import com.homeflixlab.bribebank.core.model.RecurrencePattern
import com.homeflixlab.bribebank.core.model.RewardKind
import com.homeflixlab.bribebank.core.model.RewardTemplate
import com.homeflixlab.bribebank.core.model.StreakMilestone
import com.homeflixlab.bribebank.core.model.WheelSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryFormsTest {

    @Test fun `a plain task becomes a ticket draft the server accepts`() {
        val draft = TaskForm(title = " Dishes ", emoji = "🍽️", tickets = "5").toDraft()
        assertEquals("Dishes", draft.title)
        assertEquals(RewardKind.TICKETS, draft.rewardType)
        assertEquals("5", draft.rewardValue)
        assertEquals("bg-indigo-100 text-indigo-800 border-indigo-200", draft.themeColor)
        assertTrue(draft.validate().isEmpty())
    }

    @Test fun `options that don't go with repeating are dropped, not sent`() {
        val form = TaskForm(title = "Bed", repeat = Repeat.DAILY, hasDeadline = true, firstCome = true)
        val draft = form.toDraft()
        assertNull(draft.deadlineHours)
        assertFalse(draft.isFcfs)
        assertEquals(RecurrenceCadence.DAILY, draft.recurrence?.cadence)
        assertTrue(draft.validate().isEmpty())
        // Streaks only travel with a repeating task.
        assertFalse(TaskForm(title = "x", streak = true, milestones = listOf(MilestoneForm("7", true, "10"))).toDraft().streakEnabled)
    }

    @Test fun `every repeat kind fills exactly the fields the server checks`() {
        fun r(repeat: Repeat) = TaskForm(title = "x", repeat = repeat, dayOfWeek = 3, dayOfMonth = 15, weekOfMonth = 5, monthOfYear = 6).recurrence()!!
        assertEquals(3, r(Repeat.WEEKLY).dayOfWeek)
        r(Repeat.MONTHLY_ON_DAY).let { assertEquals(RecurrencePattern.DAY_OF_MONTH, it.pattern); assertEquals(15, it.dayOfMonth) }
        r(Repeat.MONTHLY_ON_WEEKDAY).let { assertEquals(RecurrencePattern.DAY_OF_WEEK, it.pattern); assertEquals(5, it.weekOfMonth); assertEquals(3, it.dayOfWeek) }
        r(Repeat.YEARLY).let { assertEquals(6, it.monthOfYear); assertEquals(15, it.dayOfMonth); assertEquals(RecurrencePattern.DAY_OF_MONTH, it.pattern) }
    }

    @Test fun `problems come back in words, one at a time`() {
        assertEquals("Give it a name.", TaskForm(title = " ").problem())
        assertEquals("It needs to pay at least 1 ticket.", TaskForm(title = "x", tickets = "0").problem())
        assertEquals("Say what it earns.", TaskForm(title = "x", paysTickets = false).problem())
        assertEquals("The deadline needs at least 1 hour.", TaskForm(title = "x", hasDeadline = true, deadlineHours = "").problem())
        val streak = TaskForm(title = "x", repeat = Repeat.DAILY, streak = true)
        assertEquals("Add a streak bonus, or turn streaks off.", streak.problem())
        assertEquals(
            "Two streak bonuses can't be on the same day.",
            streak.copy(milestones = listOf(MilestoneForm("7", true, "10"), MilestoneForm("7", true, "20"))).problem(),
        )
        assertNull(streak.copy(milestones = listOf(MilestoneForm("7", true, "10"))).problem())
        // A deadline that's switched off doesn't matter.
        assertNull(TaskForm(title = "x", hasDeadline = false, deadlineHours = "").problem())
    }

    @Test fun `editing a task starts from what it is, and saves it back unchanged`() {
        val template = BountyTemplate(
            "t", "f", "Walk the dog", "🐶", RewardKind.TICKETS, "8", null, false, true, "bg-teal-100 text-teal-800 border-teal-200", null,
            com.homeflixlab.bribebank.core.model.Recurrence(RecurrenceCadence.MONTHLY, RecurrencePattern.DAY_OF_WEEK, 2, null, 1, null),
            true, listOf(StreakMilestone("m2", 14, RewardKind.CUSTOM, "Pizza"), StreakMilestone("m1", 7, RewardKind.TICKETS, "10")),
        )
        val form = TaskForm.from(template)
        assertEquals(Repeat.MONTHLY_ON_WEEKDAY, form.repeat)
        assertEquals(TemplateColor.GREEN, form.color)
        assertEquals(listOf("7", "14"), form.milestones.map { it.days })
        val draft = form.toDraft()
        assertEquals(template.recurrence, draft.recurrence)
        assertEquals(listOf(7, 14), draft.streakMilestones.map { it.threshold })
        assertEquals(RewardKind.CUSTOM, draft.streakMilestones[1].rewardType)
        assertTrue(draft.requiresPhoto)
    }

    @Test fun `the next streak bonus is a week after the last`() {
        assertEquals("7", TaskForm.nextMilestone(emptyList()).days)
        assertEquals("21", TaskForm.nextMilestone(listOf(MilestoneForm("14", true, "5"))).days)
    }

    @Test fun `stored colors map back to the picker, unknown ones to none`() {
        assertEquals(TemplateColor.RED, TemplateColor.of("bg-red-100 text-red-800 border-red-200"))
        assertEquals(TemplateColor.BLUE, TemplateColor.of("bg-blue-500"))
        assertEquals(TemplateColor.INDIGO, TemplateColor.of("bg-purple-100 text-purple-800"))
        assertNull(TemplateColor.of("prize-wheel-gradient"))
        assertNull(TemplateColor.of(null))
    }

    @Test fun `a reward keeps its type, and an unknown type becomes a privilege`() {
        val form = RewardForm.from(RewardTemplate("r", "f", "Pizza", "🍕", "Fri", PrizeType.UNKNOWN, null))
        assertEquals(PrizeType.PRIVILEGE, form.type)
        assertNull(form.color)
        assertEquals("Pick an emoji.", form.copy(emoji = "").problem())
    }

    @Test fun `shop items need a price and a real link`() {
        assertEquals("It needs to cost at least 1 ticket.", StoreItemForm(title = "Case", cost = "0").problem())
        assertEquals("The link should start with https://", StoreItemForm(title = "Case", productUrl = "javascript:alert(1)").problem())
        val draft = StoreItemForm(title = "Case", cost = "40", productUrl = " https://shop.example/case ").toDraft()
        assertEquals("https://shop.example/case", draft.productUrl)
        assertNull(draft.description)
        assertEquals("\$4.00", StoreMoney.dollars(40, 10))
        assertEquals("\$0.33", StoreMoney.dollars(1, 3))
    }

    @Test fun `wheel chances read as whole percents that add up to 100`() {
        val segments = listOf(
            WheelSegment("a", "Pizza", "#60A5FA", 1.0 / 3),
            WheelSegment("b", "Movie", "#F472B6", 1.0 / 3),
            WheelSegment("c", "Try again", "#9CA3AF", 1.0 / 3),
        )
        val form = WheelForm.from(segments, spinCost = 10)
        assertEquals(100, form.total)
        assertNull(form.problem())
        assertEquals(1.0, form.toDrafts().sumOf { it.probability }, 0.0001)
        val six = WheelForm.from((1..6).map { WheelSegment("$it", "s$it", "#000000", 1.0 / 6) }, 1)
        assertEquals(listOf(17, 17, 17, 17, 16, 16), six.slices.map { it.weight })
        val tiny = WheelForm.from(listOf(WheelSegment("a", "Jackpot", "#000000", 0.001), WheelSegment("b", "Try again", "#111111", 0.999)), 1)
        assertEquals(listOf(1, 99), tiny.slices.map { it.weight })
    }

    @Test fun `the wheel tells what's wrong, and can even itself out`() {
        val form = WheelForm(listOf(SliceForm("A", 50, "#000000"), SliceForm("B", 30, "#111111"), SliceForm("C", 10, "#222222")))
        assertEquals("The chances add up to 90%. Make them 100%.", form.problem())
        val even = form.evened()
        assertEquals(listOf(34, 33, 33), even.slices.map { it.weight })
        assertNull(even.problem())
        assertEquals("Every slice needs a prize.", even.copy(slices = even.slices + SliceForm(" ", 0, "#333333")).problem())
        assertEquals("The wheel needs at least 2 slices.", WheelForm(listOf(SliceForm("A", 100, "#000000"))).problem())
        assertNotNull(WheelForm.nextColor(even.slices))
    }

    @Test fun `typing a new emoji replaces the old one, whole`() {
        assertEquals("🐶", EmojiInput.lastSymbol("🧹🐶"))
        assertEquals("👍🏽", EmojiInput.lastSymbol("🧹👍🏽"))
        assertEquals("👨‍👩‍👧", EmojiInput.lastSymbol("x👨‍👩‍👧"))
        assertEquals("", EmojiInput.lastSymbol(""))
    }

    @Test fun `server codes from the library read as words`() {
        assertEquals("A repeating task can't have a deadline.", LibraryErrors.text("RECURRING_NOT_ALLOWED_WITH_DEADLINE"))
        assertEquals("Check when it repeats.", LibraryErrors.text("WEEKLY_REQUIRES_DAY_OF_WEEK"))
        assertNull(LibraryErrors.text("SOMETHING_ELSE"))
    }

    @Test fun `library files are checked before they're sent`() {
        val ok = TemplateFile.check("""{"type":"bounties","items":[{"name":"Dishes","cost":5}]}""")
        assertTrue(ok is TemplateFile.Check.Ok)
        assertEquals(TemplateKind.TASKS, (ok as TemplateFile.Check.Ok).kind)
        assertEquals(1, ok.items)
        assertEquals(
            TemplateFile.Check.Bad("That file isn't a BribeBank library file."),
            TemplateFile.check("""{"type":"photos","items":[]}"""),
        )
        assertEquals(TemplateFile.Check.Bad("That file isn't a BribeBank library file."), TemplateFile.check("not json"))
        assertEquals(TemplateFile.Check.Bad("That file has no rewards in it."), TemplateFile.check("""{"type":"rewards","items":[]}"""))
        assertEquals(
            TemplateFile.Check.Bad("Some rewards in that file have no name."),
            TemplateFile.check("""{"type":"rewards","items":[{"name":""}]}"""),
        )
        assertEquals("bribebank-tasks-2026-12-05.json", TemplateFile.fileName(TemplateKind.TASKS, java.time.LocalDate.of(2026, 12, 5)))
    }

    @Test fun `forms survive being saved and restored`() {
        val form = TaskForm(title = "Bed", repeat = Repeat.WEEKLY, streak = true, milestones = listOf(MilestoneForm("7", true, "10")))
        val restored = with(FormSaver.task) {
            val saved = androidx.compose.runtime.saveable.SaverScope { true }.save(form)!!
            restore(saved)
        }
        assertEquals(form, restored)
    }

    @Test fun `the import message says what was new`() {
        fun r(imported: Int, created: Int?, errors: Int = 0) =
            com.homeflixlab.bribebank.core.model.TemplateImportResult(imported, List(errors) { "x" }, null, created)
        assertEquals("Added 3 tasks", TemplateFile.importMessage(TemplateKind.TASKS, r(3, 3)))
        assertEquals("Added 1 reward. 2 were already there", TemplateFile.importMessage(TemplateKind.REWARDS, r(3, 1)))
        assertEquals("No new tasks. 1 was already there. 2 couldn't be added", TemplateFile.importMessage(TemplateKind.TASKS, r(1, 0, errors = 2)))
        // An older server doesn't say: count them all as added.
        assertEquals("Added 4 tasks", TemplateFile.importMessage(TemplateKind.TASKS, r(4, null)))
    }
}
