package io.github.vedarathna.sociallink.ui.kit

import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandVertically
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.AnimatedVisibility
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.ui.nav.LocalData
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

@Composable fun Modifier.verticalScrollForm(): Modifier = verticalScroll(rememberScrollState())

/** A labelled text box. [error] replaces the helper text and marks the box. */
@Composable
fun TextBox(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, helper: String? = null, error: String? = null,
    keyboard: KeyboardType = KeyboardType.Text, capitalize: KeyboardCapitalization = KeyboardCapitalization.Sentences, lines: Int = 1, maxLength: Int = 200,
) = OutlinedTextField(
    value, { onChange(it.take(maxLength)) }, modifier.fillMaxWidth(), label = { Text(label) }, isError = error != null,
    supportingText = (error ?: helper)?.let { { Text(it) } }, singleLine = lines == 1, minLines = lines, maxLines = if (lines == 1) 1 else 8,
    keyboardOptions = KeyboardOptions(capitalization = if (keyboard == KeyboardType.Text) capitalize else KeyboardCapitalization.None, keyboardType = keyboard, imeAction = if (lines == 1) ImeAction.Next else ImeAction.Default),
    shape = MaterialTheme.shapes.medium, colors = boxColors(),
)

/** Text boxes are the colour of a card, so they stand out from the page. */
@Composable
fun boxColors() = MaterialTheme.colorScheme.surfaceContainerLow.let { OutlinedTextFieldDefaults.colors(focusedContainerColor = it, unfocusedContainerColor = it, errorContainerColor = it, unfocusedBorderColor = MaterialTheme.colorScheme.outline) }

@Composable
private fun PickBox(text: String, label: String, onOpen: () -> Unit, modifier: Modifier, error: String?, trailing: @Composable () -> Unit) {
    val taps = remember { MutableInteractionSource() }
    val open by rememberUpdatedState(onOpen)
    LaunchedEffect(taps) { taps.interactions.collect { if (it is PressInteraction.Release) open() } }
    OutlinedTextField(text, {}, modifier.fillMaxWidth(), readOnly = true, label = { Text(label) }, isError = error != null, supportingText = error?.let { { Text(it) } }, singleLine = true, trailingIcon = trailing, interactionSource = taps, shape = MaterialTheme.shapes.medium, colors = boxColors())
}

/** A date box that opens the Android calendar. With [canClear] the date can be removed again. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateBox(value: LocalDate?, onChange: (LocalDate?) -> Unit, label: String, modifier: Modifier = Modifier, canClear: Boolean = true, startTyping: Boolean = false, error: String? = null) {
    var open by rememberSaveable { mutableStateOf(false) }
    PickBox(value?.let { longDate(it) } ?: "", label, { open = true }, modifier, error) {
        if (value != null && canClear) IconButton({ onChange(null) }) { Icon(Icons.Rounded.Close, stringResource(R.string.clear_field, label)) } else Icon(Icons.Rounded.CalendarMonth, null)
    }
    if (open) {
        val st = rememberDatePickerState(value?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(), initialDisplayMode = if (startTyping) DisplayMode.Input else DisplayMode.Picker)
        DatePickerDialog({ open = false }, confirmButton = {
            TextButton({ st.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }; open = false }) { Text(stringResource(R.string.ok)) }
        }, dismissButton = { TextButton({ open = false }) { Text(stringResource(R.string.cancel)) } }) { DatePicker(st) }
    }
}

/** A time box. The value is "HH:mm", or empty for no time. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeBox(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, canClear: Boolean = true) {
    var open by rememberSaveable { mutableStateOf(false) }
    val t = runCatching { LocalTime.parse(value) }.getOrNull()
    PickBox(t?.let { clockTime(it) } ?: "", label, { open = true }, modifier, null) {
        if (t != null && canClear) IconButton({ onChange("") }) { Icon(Icons.Rounded.Close, stringResource(R.string.clear_field, label)) } else Icon(Icons.Rounded.Schedule, null)
    }
    if (open) {
        val st = rememberTimePickerState(t?.hour ?: 18, t?.minute ?: 0, DateFormat.is24HourFormat(LocalContext.current))
        AlertDialog({ open = false }, title = { Text(label) }, text = { TimePicker(st) },
            confirmButton = { TextButton({ onChange("%02d:%02d".format(java.util.Locale.ROOT, st.hour, st.minute)); open = false }) { Text(stringResource(R.string.ok)) } },
            dismissButton = { TextButton({ open = false }) { Text(stringResource(R.string.cancel)) } })
    }
}

/** One choice out of a few, as chips. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choices(options: List<T>, selected: T?, label: @Composable (T) -> String, onPick: (T) -> Unit, modifier: Modifier = Modifier) =
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> FilterChip(o == selected, { onPick(o) }, { Text(label(o)) }, Modifier.heightIn(min = 40.dp), colors = FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), leadingIcon = if (o == selected) { { Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)) } } else null) }
    }

/** A row that shows who is chosen and opens a searchable list to change it. [only] limits the list to some people. */
@Composable
fun PeopleBox(selected: List<String>, onChange: (List<String>) -> Unit, label: String, modifier: Modifier = Modifier, single: Boolean = false, error: String? = null, exclude: Set<String> = emptySet()) {
    var open by rememberSaveable { mutableStateOf(false) }
    PickBox(LocalData.current.names(selected), label, { open = true }, modifier, error) { Icon(Icons.Rounded.PersonSearch, null) }
    if (open) PeoplePicker(selected, single, exclude, { open = false }) { onChange(it); open = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeoplePicker(selected: List<String>, single: Boolean = false, exclude: Set<String> = emptySet(), onDismiss: () -> Unit, onPick: (List<String>) -> Unit) {
    val data = LocalData.current
    var q by rememberSaveable { mutableStateOf("") }
    var chosen by rememberSaveable { mutableStateOf(selected) }
    val list = remember(q, data) { data.contacts.filter { it.id !in exclude && (q.isBlank() || it.name.contains(q.trim(), true) || it.nick.contains(q.trim(), true)) } }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f).padding(horizontal = 16.dp).imePadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextBox(q, { q = it }, stringResource(R.string.search_people), Modifier.weight(1f))
                if (!single) { Spacer(Modifier.width(12.dp)); MainButton(if (chosen.isEmpty()) stringResource(R.string.done) else pluralStringResource(R.plurals.choose_n, chosen.size, chosen.size), { onPick(chosen) }) }
            }
            LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
                items(list, key = { it.id }) { c ->
                    val on = c.id in chosen
                    Row(Modifier.fillMaxWidth().then(if (single) Modifier.clickable { onPick(listOf(c.id)) } else Modifier.toggleable(on, role = Role.Checkbox) { chosen = if (it) chosen + c.id else chosen - c.id }).heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                        photoOf(c)?.let { it(); Spacer(Modifier.width(14.dp)) }
                        Text(c.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        if (!single) Checkbox(on, null)
                    }
                }
                item { Spacer(Modifier.navigationBarsPadding().height(16.dp)) }
            }
        }
    }
}

/** Hides less-used fields until asked for. */
@Composable
fun MoreDetails(open: Boolean, onOpen: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AnimatedVisibility(open, enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn()) { Column(verticalArrangement = Arrangement.spacedBy(16.dp), content = content) }
    if (!open) TextButton(onOpen, Modifier.heightIn(min = 48.dp)) { Icon(Icons.Rounded.ExpandMore, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.more_details)) }
}

/** A setting that is on or off. The whole row can be tapped. */
@Composable
fun SwitchRow(title: String, on: Boolean, onChange: (Boolean) -> Unit, detail: String? = null) =
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = 64.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp)); Switch(on, null)
    }
