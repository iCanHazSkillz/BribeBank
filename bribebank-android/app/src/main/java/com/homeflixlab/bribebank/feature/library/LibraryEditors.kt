package com.homeflixlab.bribebank.feature.library

import com.homeflixlab.bribebank.navigation.GiveReturn
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homeflixlab.bribebank.core.designsystem.component.WholePicture
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.BrandButtonStyle
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.model.BountyTemplate
import com.homeflixlab.bribebank.core.model.PrizeType
import com.homeflixlab.bribebank.core.model.RewardTemplate
import com.homeflixlab.bribebank.core.network.MediaUrls
import com.homeflixlab.bribebank.feature.account.ConfirmDialog
import com.homeflixlab.bribebank.feature.home.LocalHome
import com.homeflixlab.bribebank.feature.home.TicketValue
import com.homeflixlab.bribebank.feature.parent.RewardTemplateCard
import com.homeflixlab.bribebank.feature.parent.TaskTemplateCard

private val TASK_EMOJI = listOf("🧹", "🛏️", "🍽️", "🧺", "🐶", "📚", "🪴", "🗑️", "🚿", "🦷", "🎹", "🏃")
private val REWARD_EMOJI = listOf("🎁", "🍦", "🍕", "🎬", "🎮", "📱", "🛍️", "💅", "🎨", "🌙", "🎢", "💸")
private val DAYS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
private val WEEKS = listOf(1 to "1st", 2 to "2nd", 3 to "3rd", 4 to "4th", 5 to "Last")
private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** Shared by every editor: say what happened, close when it's saved or deleted. */
@Composable
private fun EditorEffects(vm: LibraryEditorViewModel, done: Boolean) {
    val home = LocalHome.current
    LaunchedEffect(vm) { vm.messages.collect(home.actions.message) }
    LaunchedEffect(done) { if (done) home.actions.back() }
}

/** Started from the Give sheet: once the new one is saved, reopen the sheet with it picked. */
@Composable
private fun GiveAfterSave(kind: com.homeflixlab.bribebank.feature.parent.GiftKind, giveAfter: GiveReturn?, savedId: String?) {
    val parent = com.homeflixlab.bribebank.feature.parent.LocalParent.current
    LaunchedEffect(savedId) {
        if (giveAfter == null || savedId == null || parent == null) return@LaunchedEffect
        parent.openGive(
            com.homeflixlab.bribebank.feature.parent.GiveRequest(
                kind = kind,
                kidIds = giveAfter.kidIds.toSet(),
                templateIds = giveAfter.templateIds + savedId,
                fromLibrary = giveAfter.fromLibrary,
            ),
        )
    }
}

/** The thing being edited went away (another parent deleted it): close, unless this editor did it. */
@Composable
private fun Gone(ui: EditorUi) {
    val home = LocalHome.current
    if (!ui.deleting && !ui.done) LaunchedEffect(Unit) { home.actions.back() }
}

// ---- Task -------------------------------------------------------------------------------------

@Composable
fun TaskEditorScreen(templateId: String?, giveAfter: GiveReturn? = null) {
    val home = LocalHome.current
    val vm: LibraryEditorViewModel = hiltViewModel(key = "task-${templateId ?: "new"}")
    val ui by vm.ui.collectAsStateWithLifecycle()
    EditorEffects(vm, ui.done)
    GiveAfterSave(com.homeflixlab.bribebank.feature.parent.GiftKind.TASK, giveAfter, ui.savedId)
    val existing = templateId?.let { id -> home.data.taskTemplates.firstOrNull { it.id == id } }
    if (templateId != null && existing == null) return Gone(ui)
    var form by rememberSaveable(stateSaver = FormSaver.task) { mutableStateOf(existing?.let(TaskForm::from) ?: TaskForm()) }
    val set: (TaskForm) -> Unit = { form = it; vm.clearError() }

    EditorFrame(
        title = if (existing == null) "new task" else "edit task",
        ui = ui,
        saveLabel = if (existing == null) (if (giveAfter != null) "Add, then assign it" else "Add to the library") else "Save",
        onBack = home.actions.back,
        onSave = { vm.saveTask(templateId, form) },
        deleteQuestion = existing?.let { "Delete ${it.title}?" },
        deleteText = "It leaves the library and every kid's list. Repeating ones stop.",
        onDelete = existing?.let { { vm.deleteTask(it.id, it.title) } },
        preview = { TaskTemplateCard(form.toDraft().let(::previewTask)) },
    ) {
        item {
            EditorSection("What it is") {
                TextBox(form.title, { set(form.copy(title = it)) }, "Name", placeholder = "Empty the dishwasher")
                EmojiPicker(form.emoji, TASK_EMOJI) { set(form.copy(emoji = it)) }
                ColorPicker(form.color) { set(form.copy(color = it)) }
            }
        }
        item {
            EditorSection("What it pays") {
                Choices(listOf(true, false), form.paysTickets, { if (it) "Tickets" else "Something else" }) { set(form.copy(paysTickets = it)) }
                if (form.paysTickets) {
                    TextBox(form.tickets, { set(form.copy(tickets = it)) }, "Tickets", number = true, suffix = "tickets")
                    TicketValue.format(form.tickets.toIntOrNull() ?: 0, home.data.ticketRate)?.let { worth ->
                        Text(
                            "Worth $worth",
                            style = MaterialTheme.typography.bodySmall,
                            color = BribeBankTheme.colors.muted,
                        )
                    }
                } else {
                    TextBox(form.customReward, { set(form.copy(customReward = it)) }, "What they earn", placeholder = "30 minutes more screen time")
                }
            }
        }
        item {
            EditorSection("When it repeats", hint = "Repeating tasks come back on their own. They can't have a deadline or be first-come.") {
                val kinds = listOf(Repeat.NEVER, Repeat.DAILY, Repeat.WEEKLY, Repeat.MONTHLY_ON_DAY, Repeat.YEARLY)
                val shown = if (form.repeat == Repeat.MONTHLY_ON_WEEKDAY) Repeat.MONTHLY_ON_DAY else form.repeat
                Choices(kinds, shown, {
                    when (it) {
                        Repeat.NEVER -> "Just once"
                        Repeat.DAILY -> "Every day"
                        Repeat.WEEKLY -> "Every week"
                        Repeat.MONTHLY_ON_DAY, Repeat.MONTHLY_ON_WEEKDAY -> "Every month"
                        Repeat.YEARLY -> "Every year"
                    }
                }) { set(form.copy(repeat = it)) }
                when (form.repeat) {
                    Repeat.WEEKLY -> DayChoices(form.dayOfWeek) { set(form.copy(dayOfWeek = it)) }
                    Repeat.MONTHLY_ON_DAY, Repeat.MONTHLY_ON_WEEKDAY -> {
                        Choices(listOf(Repeat.MONTHLY_ON_DAY, Repeat.MONTHLY_ON_WEEKDAY), form.repeat, {
                            if (it == Repeat.MONTHLY_ON_DAY) "On a date" else "On a weekday"
                        }) { set(form.copy(repeat = it)) }
                        if (form.repeat == Repeat.MONTHLY_ON_DAY) {
                            Stepper("Day of the month", form.dayOfMonth, 1..31) { set(form.copy(dayOfMonth = it)) }
                        } else {
                            Choices(WEEKS.map { it.first }, form.weekOfMonth, { w -> WEEKS.first { it.first == w }.second }) { set(form.copy(weekOfMonth = it)) }
                            DayChoices(form.dayOfWeek) { set(form.copy(dayOfWeek = it)) }
                        }
                    }
                    Repeat.YEARLY -> {
                        Choices((1..12).toList(), form.monthOfYear, { MONTHS[it - 1] }) { set(form.copy(monthOfYear = it)) }
                        Stepper("Day", form.dayOfMonth, 1..31) { set(form.copy(dayOfMonth = it)) }
                    }
                    else -> Unit
                }
            }
        }
        item {
            EditorSection("Rules") {
                ToggleLine("Needs a photo", "They send a picture to show it's done.", form.requiresPhoto) { set(form.copy(requiresPhoto = it)) }
                if (!form.repeats) {
                    ToggleLine("Deadline", "The clock starts when you send it.", form.hasDeadline) { set(form.copy(hasDeadline = it)) }
                    if (form.hasDeadline) {
                        TextBox(form.deadlineHours, { set(form.copy(deadlineHours = it)) }, "Hours to finish", number = true, suffix = "hours")
                    }
                    ToggleLine("First come, first served", "Offer it to every kid you pick; the first to grab it gets it.", form.firstCome) {
                        set(form.copy(firstCome = it))
                    }
                } else {
                    ToggleLine("Streak bonuses", "Extra prizes for doing it so many times in a row.", form.streak) {
                        set(form.copy(streak = it, milestones = if (it && form.milestones.isEmpty()) listOf(TaskForm.nextMilestone(emptyList())) else form.milestones))
                    }
                }
            }
        }
        if (form.repeats && form.streak) {
            itemsIndexed(form.milestones) { index, m ->
                MilestoneRow(
                    m,
                    onChange = { changed -> set(form.copy(milestones = form.milestones.toMutableList().also { it[index] = changed })) },
                    onRemove = { set(form.copy(milestones = form.milestones.filterIndexed { i, _ -> i != index })) },
                )
            }
            item {
                BrandButton(
                    "Add a streak bonus",
                    icon = Icons.Rounded.Add,
                    style = BrandButtonStyle.Secondary,
                    onClick = { set(form.copy(milestones = form.milestones + TaskForm.nextMilestone(form.milestones))) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun MilestoneRow(m: MilestoneForm, onChange: (MilestoneForm) -> Unit, onRemove: () -> Unit) {
    EditorSection("After ${m.days.ifBlank { "?" }} in a row") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextBox(m.days, { onChange(m.copy(days = it)) }, "In a row", number = true, modifier = Modifier.weight(1f))
            TextBox(
                m.value, { onChange(m.copy(value = it)) }, if (m.paysTickets) "Bonus" else "Prize",
                number = m.paysTickets, suffix = if (m.paysTickets) "tickets" else null, modifier = Modifier.weight(1.4f),
            )
            IconButton(onClick = onRemove) { Icon(Icons.Rounded.Close, contentDescription = "Remove this bonus") }
        }
        Choices(listOf(true, false), m.paysTickets, { if (it) "Tickets" else "Something else" }) {
            onChange(m.copy(paysTickets = it, value = if (it) "10" else ""))
        }
    }
}

@Composable
private fun DayChoices(day: Int, onChange: (Int) -> Unit) = Choices((0..6).toList(), day, { DAYS[it] }, onChange)

@Composable
private fun Stepper(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    val colors = BribeBankTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.ink, modifier = Modifier.weight(1f))
        IconButton(onClick = { onChange((value - 1).coerceIn(range)) }, enabled = value > range.first) {
            Icon(Icons.Rounded.Remove, contentDescription = "Earlier")
        }
        Text(value.toString(), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.width(40.dp))
        IconButton(onClick = { onChange((value + 1).coerceIn(range)) }, enabled = value < range.last) {
            Icon(Icons.Rounded.Add, contentDescription = "Later")
        }
    }
}

private fun previewTask(d: com.homeflixlab.bribebank.core.model.BountyTemplateDraft) = BountyTemplate(
    id = "preview", familyId = "", title = d.title.ifBlank { "New task" }, emoji = d.emoji, rewardType = d.rewardType,
    rewardValue = d.rewardValue, rewardTemplateId = null, isFcfs = d.isFcfs, requiresPhoto = d.requiresPhoto,
    themeColor = d.themeColor, deadlineHours = d.deadlineHours, recurrence = d.recurrence,
    streakEnabled = d.streakEnabled, streakMilestones = d.streakMilestones,
)

// ---- Reward -----------------------------------------------------------------------------------

@Composable
fun RewardEditorScreen(templateId: String?, giveAfter: GiveReturn? = null) {
    val home = LocalHome.current
    val vm: LibraryEditorViewModel = hiltViewModel(key = "reward-${templateId ?: "new"}")
    val ui by vm.ui.collectAsStateWithLifecycle()
    EditorEffects(vm, ui.done)
    GiveAfterSave(com.homeflixlab.bribebank.feature.parent.GiftKind.REWARD, giveAfter, ui.savedId)
    val existing = templateId?.let { id -> home.data.rewardTemplates.firstOrNull { it.id == id } }
    if (templateId != null && existing == null) return Gone(ui)
    var form by rememberSaveable(stateSaver = FormSaver.reward) { mutableStateOf(existing?.let(RewardForm::from) ?: RewardForm()) }
    val set: (RewardForm) -> Unit = { form = it; vm.clearError() }

    EditorFrame(
        title = if (existing == null) "new reward" else "edit reward",
        ui = ui,
        saveLabel = if (existing == null) (if (giveAfter != null) "Add, then give it" else "Add to the library") else "Save",
        onBack = home.actions.back,
        onSave = { vm.saveReward(templateId, form) },
        deleteQuestion = existing?.let { "Delete ${it.title}?" },
        deleteText = "It leaves the library. Kids who already have one keep it.",
        onDelete = existing?.let { { vm.deleteReward(it.id, it.title) } },
        preview = {
            val d = form.toDraft()
            RewardTemplateCard(RewardTemplate("preview", "", d.title.ifBlank { "New reward" }, d.emoji, d.description.orEmpty(), d.type, d.themeColor))
        },
    ) {
        item {
            EditorSection("What it is") {
                TextBox(form.title, { set(form.copy(title = it)) }, "Name", placeholder = "Movie night pick")
                TextBox(form.description, { set(form.copy(description = it)) }, "Details (optional)", singleLine = false, placeholder = "You choose the movie and the snacks")
                Choices(listOf(PrizeType.PRIVILEGE, PrizeType.FOOD, PrizeType.ACTIVITY), form.type, {
                    when (it) {
                        PrizeType.FOOD -> "Treat"
                        PrizeType.ACTIVITY -> "Outing"
                        else -> "Privilege"
                    }
                }) { set(form.copy(type = it)) }
            }
        }
        item {
            EditorSection("How it looks") {
                EmojiPicker(form.emoji, REWARD_EMOJI) { set(form.copy(emoji = it)) }
                ColorPicker(form.color) { set(form.copy(color = it)) }
            }
        }
    }
}

// ---- Store item -------------------------------------------------------------------------------

@Composable
fun StoreItemEditorScreen(itemId: String?) {
    val home = LocalHome.current
    val colors = BribeBankTheme.colors
    val vm: LibraryEditorViewModel = hiltViewModel(key = "item-${itemId ?: "new"}")
    val ui by vm.ui.collectAsStateWithLifecycle()
    EditorEffects(vm, ui.done)
    val existing = itemId?.let { id -> home.data.storeItems.firstOrNull { it.id == id } }
    if (itemId != null && existing == null) return Gone(ui)
    var form by rememberSaveable(stateSaver = FormSaver.item) { mutableStateOf(existing?.let(StoreItemForm::from) ?: StoreItemForm()) }
    val set: (StoreItemForm) -> Unit = { form = it; vm.clearError() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.uploadPicture(uri) { url -> form = form.copy(imageUrl = url) }
    }
    val rate = home.data.ticketRate

    EditorFrame(
        title = if (existing == null) "new shop item" else "edit shop item",
        ui = ui,
        saveLabel = if (existing == null) "Put it in the shop" else "Save",
        onBack = home.actions.back,
        onSave = { vm.saveItem(itemId, form, home.data.kids.map { it.id }) },
        deleteQuestion = existing?.let { "Take ${it.title} out of the shop?" },
        deleteText = "Kids who already bought it keep it.",
        onDelete = existing?.let { { vm.deleteItem(it.id, it.title) } },
    ) {
        item {
            EditorSection("What it is") {
                TextBox(form.title, { set(form.copy(title = it)) }, "Name", placeholder = "New phone case")
                TextBox(form.cost, { set(form.copy(cost = it)) }, "Price", number = true, suffix = "tickets")
                TicketValue.format(form.cost.toIntOrNull() ?: 0, rate)?.let { worth ->
                    Text(
                        "Worth $worth at $rate tickets per ${TicketValue.oneUnit()}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
                TextBox(form.description, { set(form.copy(description = it)) }, "Details (optional)", singleLine = false)
                TextBox(form.productUrl, { set(form.copy(productUrl = it.trim())) }, "Link (optional)", placeholder = "https://", capitalize = false)
            }
        }
        item {
            EditorSection("Picture") {
                MediaUrls.model(form.imageUrl, thumb = true)?.let { model ->
                    WholePicture(
                        model = model,
                        shape = RoundedCornerShape(16.dp),
                        contentDescription = "The item's picture",
                        modifier = Modifier.width(160.dp).aspectRatio(4f / 3f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BrandButton(
                        if (form.imageUrl == null) "Add a picture" else "Change it",
                        icon = Icons.Rounded.Image,
                        style = BrandButtonStyle.Secondary,
                        loading = ui.uploading,
                        onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    )
                    if (form.imageUrl != null) {
                        BrandButton("Remove", style = BrandButtonStyle.Outline, onClick = { set(form.copy(imageUrl = null)) })
                    }
                }
            }
        }
        if (existing == null && home.data.kids.isNotEmpty()) {
            item {
                EditorSection("Tell the kids") {
                    ToggleLine("Let them know it's in the shop", null, form.tellKids) { set(form.copy(tellKids = it)) }
                }
            }
        }
    }
}

// ---- Wheel ------------------------------------------------------------------------------------

@Composable
fun WheelEditorScreen() {
    val home = LocalHome.current
    val colors = BribeBankTheme.colors
    val vm: LibraryEditorViewModel = hiltViewModel(key = "wheel")
    val ui by vm.ui.collectAsStateWithLifecycle()
    EditorEffects(vm, ui.done)
    val wheel = home.data.wheel
    var form by rememberSaveable(stateSaver = FormSaver.wheel) {
        mutableStateOf(wheel?.let { WheelForm.from(it.segments, it.config.spinCost) } ?: WheelForm())
    }
    val set: (WheelForm) -> Unit = { form = it; vm.clearError() }
    // The wheel can arrive after the editor opens (or come back after "start over").
    LaunchedEffect(wheel) { if (wheel != null && form.slices.isEmpty()) form = WheelForm.from(wheel.segments, wheel.config.spinCost) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }

    EditorFrame(
        title = "prize wheel",
        ui = ui,
        saveLabel = "Save the wheel",
        onBack = home.actions.back,
        onSave = { vm.saveWheel(form) },
        preview = { WheelPreview(form) },
    ) {
        item {
            EditorSection("A spin costs") {
                TextBox(form.spinCost, { set(form.copy(spinCost = it)) }, "Spin price", number = true, suffix = "tickets")
            }
        }
        item {
            val total = form.total
            EditorSection("Slices", hint = "Each slice's chance of winning. They need to add up to 100%.") {
                Text(
                    if (total == 100) "Adds up to 100%" else "Adds up to $total%",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (total == 100) colors.muted else MaterialTheme.colorScheme.error,
                )
            }
        }
        itemsIndexed(form.slices) { index, slice ->
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(20.dp).background(hexColor(slice.color), CircleShape))
                TextBox(
                    slice.label,
                    { label -> set(form.copy(slices = form.slices.toMutableList().also { it[index] = slice.copy(label = label) })) },
                    "Prize",
                    modifier = Modifier.weight(1f),
                )
                TextBox(
                    slice.weight.toString(),
                    { w -> set(form.copy(slices = form.slices.toMutableList().also { it[index] = slice.copy(weight = w.toIntOrNull()?.coerceAtMost(100) ?: 0) })) },
                    "Chance",
                    number = true,
                    suffix = "%",
                    modifier = Modifier.width(104.dp),
                )
                IconButton(onClick = { set(form.copy(slices = form.slices.filterIndexed { i, _ -> i != index })) }, enabled = form.slices.size > 2) {
                    Icon(Icons.Rounded.Close, contentDescription = "Remove ${slice.label}")
                }
            }
        }
        item {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BrandButton(
                    "Add a slice",
                    icon = Icons.Rounded.Add,
                    style = BrandButtonStyle.Secondary,
                    enabled = form.slices.size < 12,
                    onClick = { set(form.copy(slices = form.slices + SliceForm("", 0, WheelForm.nextColor(form.slices)))) },
                    modifier = Modifier.weight(1f),
                )
                BrandButton("Even out", icon = Icons.Rounded.Balance, style = BrandButtonStyle.Secondary, onClick = { set(form.evened()) }, modifier = Modifier.weight(1f))
            }
        }
        item {
            BrandButton(
                "Start over with the starting prizes",
                icon = Icons.Rounded.RestartAlt,
                style = BrandButtonStyle.Outline,
                onClick = { confirmReset = true },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth(),
            )
        }
    }
    if (confirmReset) {
        ConfirmDialog(
            title = "Start the wheel over?",
            text = "Your slices are replaced with the starting prizes.",
            confirm = "Start over",
            onConfirm = { confirmReset = false; vm.resetWheel() },
            onDismiss = { confirmReset = false },
        )
    }
}

@Composable
private fun WheelPreview(form: WheelForm) {
    val total = form.total.takeIf { it > 0 } ?: return
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(160.dp)) {
            var start = -90f
            form.slices.forEach { s ->
                val sweep = 360f * s.weight / total
                drawArc(hexColor(s.color), start, sweep, useCenter = true, size = Size(size.width, size.height))
                start += sweep
            }
        }
    }
}

private fun hexColor(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.Gray)
