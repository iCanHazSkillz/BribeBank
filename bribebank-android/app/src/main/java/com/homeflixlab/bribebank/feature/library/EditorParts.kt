package com.homeflixlab.bribebank.feature.library

import com.homeflixlab.bribebank.core.designsystem.component.readableWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.homeflixlab.bribebank.core.designsystem.component.BrandButton
import com.homeflixlab.bribebank.core.designsystem.component.BrandButtonStyle
import com.homeflixlab.bribebank.core.designsystem.component.BrandTopBar
import com.homeflixlab.bribebank.core.designsystem.component.TileIconButton
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.core.designsystem.theme.MemberColors
import com.homeflixlab.bribebank.feature.account.ConfirmDialog
import com.homeflixlab.bribebank.feature.auth.AuthErrorBanner

/**
 * An editor page: back, title, a live preview, the form's sections, and a Save bar that stays
 * above the keyboard. [onDelete] (editing only) asks before it deletes.
 */
@Composable
internal fun EditorFrame(
    title: String,
    ui: EditorUi,
    saveLabel: String,
    onBack: () -> Unit,
    onSave: () -> Unit,
    deleteQuestion: String? = null,
    deleteText: String = "",
    onDelete: (() -> Unit)? = null,
    preview: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val colors = BribeBankTheme.colors
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().imePadding().readableWidth()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            item {
                Row(Modifier.padding(start = 12.dp, top = 12.dp)) {
                    TileIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
                }
                BrandTopBar(title = title)
            }
            if (preview != null) item { Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { preview() } }
            content()
            if (onDelete != null) {
                item {
                    BrandButton(
                        "Delete",
                        icon = Icons.Rounded.Delete,
                        style = BrandButtonStyle.Outline,
                        loading = ui.deleting,
                        onClick = { confirmDelete = true },
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    )
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
        Surface(color = colors.surface) {
            Column {
                HorizontalDivider(thickness = 2.dp, color = colors.line)
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AuthErrorBanner(ui.error)
                    BrandButton(saveLabel, icon = Icons.Rounded.Check, loading = ui.saving, onClick = onSave, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
    if (confirmDelete && onDelete != null && deleteQuestion != null) {
        ConfirmDialog(
            title = deleteQuestion,
            text = deleteText,
            confirm = "Delete",
            onConfirm = { confirmDelete = false; onDelete() },
            onDismiss = { confirmDelete = false },
        )
    }
}

/** A bordered group of fields with a heading. */
@Composable
internal fun EditorSection(title: String, hint: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = BribeBankTheme.colors
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth()
            .border(2.dp, colors.line, MaterialTheme.shapes.large)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = colors.ink)
        if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = colors.muted)
        content()
    }
}

@Composable
internal fun TextBox(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    number: Boolean = false,
    singleLine: Boolean = true,
    capitalize: Boolean = true,
    suffix: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(if (number) it.filter(Char::isDigit).take(6) else it) },
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        suffix = suffix?.let { { Text(it) } },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 2,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (number) KeyboardType.Number else KeyboardType.Text,
            capitalization = if (capitalize && !number) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Pills to pick one of; they wrap onto more lines when there are many. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> Choices(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    val colors = BribeBankTheme.colors
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { option ->
            val on = option == selected
            Box(
                Modifier
                    .defaultMinSize(minHeight = 40.dp)
                    .clip(CircleShape)
                    .background(if (on) colors.action.container else colors.background)
                    .border(2.dp, if (on) colors.action.container else colors.line, CircleShape)
                    .selectable(selected = on, onClick = { onSelect(option) }, role = Role.RadioButton)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label(option), style = MaterialTheme.typography.labelLarge, color = if (on) colors.action.content else colors.ink)
            }
        }
    }
}

/** A switch with a title and a line saying what it does. */
@Composable
internal fun ToggleLine(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = BribeBankTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.ink)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = colors.action.container, checkedThumbColor = colors.action.content),
        )
    }
}

/** Common emoji to tap, plus the field for any other (the keyboard's emoji tab). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EmojiPicker(value: String, suggestions: List<String>, onChange: (String) -> Unit) {
    val colors = BribeBankTheme.colors
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        suggestions.forEach { e ->
            val on = e == value
            Box(
                Modifier
                    .size(44.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(if (on) colors.action.container else colors.background)
                    .border(2.dp, if (on) colors.action.container else colors.line, MaterialTheme.shapes.medium)
                    .selectable(selected = on, onClick = { onChange(e) }, role = Role.RadioButton),
                contentAlignment = Alignment.Center,
            ) { Text(e, fontSize = 22.sp) }
        }
    }
    OutlinedTextField(
        value = value,
        onValueChange = { typed -> onChange(EmojiInput.lastSymbol(typed)) },
        label = { Text("Or any emoji") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** The colors to pick from, as their swatches; "None" lets the app choose. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColorPicker(selected: TemplateColor?, onSelect: (TemplateColor?) -> Unit) {
    val colors = BribeBankTheme.colors
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TemplateColor.entries.forEach { c ->
            val accent = MemberColors.accentForReward(c.tailwind, c.name)
            val on = c == selected
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(accent.container)
                    .border(if (on) 3.dp else 2.dp, if (on) colors.ink else colors.line, CircleShape)
                    .selectable(selected = on, onClick = { onSelect(c) }, role = Role.RadioButton)
                    .semantics { contentDescription = c.label },
                contentAlignment = Alignment.Center,
            ) {
                if (on) Icon(Icons.Rounded.Check, contentDescription = null, tint = accent.content, modifier = Modifier.size(20.dp))
            }
        }
        Box(
            Modifier
                .height(44.dp)
                .clip(CircleShape)
                .border(if (selected == null) 3.dp else 2.dp, if (selected == null) colors.ink else colors.line, CircleShape)
                .clickable(role = Role.RadioButton) { onSelect(null) }
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Any", style = MaterialTheme.typography.labelLarge, color = colors.ink) }
    }
}

internal object EmojiInput {
    /**
     * Keeps the last whole emoji (or character) typed, so typing a new one replaces the old
     * instead of piling up. Emoji with skin tones or joiners stay whole.
     */
    fun lastSymbol(typed: String): String {
        if (typed.isEmpty()) return ""
        val it = java.text.BreakIterator.getCharacterInstance()
        it.setText(typed)
        val end = it.last()
        val start = it.previous()
        return if (start == java.text.BreakIterator.DONE) typed else typed.substring(start, end)
    }
}
