package io.github.vedarathna.sociallink.ui.kit

import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.ui.nav.LocalData

@Composable fun Modifier.verticalScrollForm(): Modifier = verticalScroll(rememberScrollState())

/** A labelled text box. [error] replaces the helper text and marks the box. */
@Composable
fun TextBox(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, helper: String? = null, error: String? = null,
    keyboard: KeyboardType = KeyboardType.Text, capitalize: KeyboardCapitalization = KeyboardCapitalization.Sentences, lines: Int = 1, maxLength: Int = 200,
) = InputBox(
    value, { onChange(it.take(maxLength)) }, label, modifier, helper, error, lines = lines,
    keyboard = KeyboardOptions(capitalization = if (keyboard == KeyboardType.Text) capitalize else KeyboardCapitalization.None, keyboardType = keyboard, imeAction = if (lines == 1) ImeAction.Next else ImeAction.Default),
)

/** The text box behind every form: the label inside, a border all around, the same as the boxes that open a picker. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InputBox(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, helper: String? = null, error: String? = null, lines: Int = 1,
    keyboard: KeyboardOptions = KeyboardOptions.Default, actions: KeyboardActions = KeyboardActions.Default, hide: VisualTransformation = VisualTransformation.None,
    enabled: Boolean = true, trailing: (@Composable () -> Unit)? = null,
) {
    val taps = remember { MutableInteractionSource() }
    val colors = boxColors()
    BasicTextField(
        value, onChange, modifier.fillMaxWidth().semantics { if (error != null) error(error) }.defaultMinSize(minHeight = 56.dp), enabled,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface), cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = keyboard, keyboardActions = actions, singleLine = lines == 1, minLines = lines, maxLines = if (lines == 1) 1 else 8, visualTransformation = hide, interactionSource = taps,
    ) { inner -> BoxFrame(value, label, inner, taps, helper, error, lines == 1, hide, enabled, colors, trailing) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BoxFrame(
    value: String, label: String, inner: @Composable () -> Unit, taps: MutableInteractionSource, helper: String?, error: String?, single: Boolean, hide: VisualTransformation, enabled: Boolean,
    colors: TextFieldColors, trailing: (@Composable () -> Unit)?,
) = TextFieldDefaults.DecorationBox(
    value, inner, enabled, single, hide, taps, isError = error != null, label = { Text(label) }, trailingIcon = trailing, supportingText = (error ?: helper)?.let { { Text(it) } },
    shape = MaterialTheme.shapes.medium, colors = colors,
    container = { OutlinedTextFieldDefaults.Container(enabled, error != null, taps, colors = colors, shape = MaterialTheme.shapes.medium) },
)

/** Boxes are the colour of a card, so they stand out from the page. */
@Composable
private fun boxColors() = MaterialTheme.colorScheme.surfaceContainerLow.let { OutlinedTextFieldDefaults.colors(focusedContainerColor = it, unfocusedContainerColor = it, errorContainerColor = it, unfocusedBorderColor = MaterialTheme.colorScheme.outline) }

/** Looks like a text box and opens something to pick from. It never takes the keyboard, and closes it when it was open. */
@Composable
internal fun PickBox(text: String, label: String, onOpen: () -> Unit, modifier: Modifier, error: String?, button: Boolean = false, trailing: @Composable () -> Unit) {
    val taps = remember { MutableInteractionSource() }
    val focus = LocalFocusManager.current
    Box(modifier.fillMaxWidth()) {
        Box(Modifier.pressed(taps, 0.985f).clip(MaterialTheme.shapes.medium).clickable(taps, ripple(), role = Role.Button) { focus.clearFocus(); onOpen() }.semantics { if (error != null) error(error) }) {
            BoxFrame(
                text, label, { Text(text, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }, taps, null, error, true, VisualTransformation.None, true, boxColors(),
                if (button) { { Spacer(Modifier.size(48.dp)) } } else trailing,
            )
        }
        // A button inside the box is on top of it, so that TalkBack finds both.
        if (button) Box(Modifier.align(Alignment.TopEnd).height(56.dp).padding(end = 4.dp), contentAlignment = Alignment.Center) { trailing() }
    }
}

/** A chip that is on or off. The tick opens beside the text. Chosen, it is dark, or has [color] when it stands for a group. */
@Composable
fun PickChip(on: Boolean, text: String, modifier: Modifier = Modifier, color: Color? = null, onClick: () -> Unit) {
    val taps = remember { MutableInteractionSource() }
    val ink = if (color == null) MaterialTheme.colorScheme.onPrimary else BlockInk
    val buzz = rememberBuzz()
    FilterChip(
        on, { buzz.tick(); onClick() }, {
            AnimatedVisibility(on, enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) { Icon(Icons.Rounded.Check, null, Modifier.padding(end = 8.dp).size(18.dp)) }
            Text(text, style = MaterialTheme.typography.titleSmall)
        }, modifier.pressed(taps).heightIn(min = 40.dp), colors = FilterChipDefaults.filterChipColors(containerColor = color?.quiet() ?: MaterialTheme.colorScheme.surfaceContainerLow, labelColor = MaterialTheme.colorScheme.onSurface, selectedContainerColor = color ?: MaterialTheme.colorScheme.primary, selectedLabelColor = ink, selectedLeadingIconColor = ink), interactionSource = taps,
    )
}

/** One choice out of a few, as chips. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choices(options: List<T>, selected: T?, label: @Composable (T) -> String, onPick: (T) -> Unit, modifier: Modifier = Modifier) =
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) { options.forEach { o -> PickChip(o == selected, label(o)) { onPick(o) } } }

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
    Overlay(onDismiss) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f).padding(horizontal = 16.dp).imePadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextBox(q, { q = it }, stringResource(Res.string.search_people), Modifier.weight(1f))
                if (!single) { Spacer(Modifier.width(12.dp)); MainButton(if (chosen.isEmpty()) stringResource(Res.string.done) else pluralStringResource(Res.plurals.choose_n, chosen.size, chosen.size), { onPick(chosen) }) }
            }
            LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
                items(list, key = { it.id }) { c ->
                    val on = c.id in chosen
                    Row(Modifier.fillMaxWidth().then(if (single) Modifier.clickable { onPick(listOf(c.id)) } else Modifier.toggleable(on, role = Role.Checkbox) { chosen = if (it) chosen + c.id else chosen - c.id }).heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(c.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        photoOf(c)?.let { Spacer(Modifier.width(12.dp)); it() }
                        if (!single) Checkbox(on, null, Modifier.padding(start = 12.dp))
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
    if (!open) TextButton(onOpen, Modifier.heightIn(min = 48.dp)) { Icon(Icons.Rounded.ExpandMore, null); Spacer(Modifier.width(8.dp)); Text(stringResource(Res.string.more_details)) }
}

/** A setting that is on or off. The whole row can be tapped. */
@Composable
fun SwitchRow(title: String, on: Boolean, onChange: (Boolean) -> Unit, detail: String? = null) {
    val buzz = rememberBuzz()
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch) { buzz.switch(it); onChange(it) }.heightIn(min = 64.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp)); Switch(on, null)
    }
}
