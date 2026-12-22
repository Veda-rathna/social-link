package io.github.vedarathna.sociallink.ui.kit

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.ui.nav.LocalRules
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

/** The icon of a date or time box, or the button that empties it. */
@Composable
private fun ClearOr(icon: ImageVector, label: String, clear: (() -> Unit)?) =
    if (clear != null) IconButton(clear) { Icon(Icons.Rounded.Close, stringResource(R.string.clear_field, label)) } else Icon(icon, null)

/** A date near today, picked from a calendar. With [canClear] the date can be removed again. */
@Composable
fun DateBox(value: LocalDate?, onChange: (LocalDate?) -> Unit, label: String, modifier: Modifier = Modifier, canClear: Boolean = true, error: String? = null) {
    var open by rememberSaveable { mutableStateOf(false) }
    val clear = if (value != null && canClear) ({ onChange(null) }) else null
    PickBox(value?.let { longDate(it) } ?: "", label, { open = true }, modifier, error, clear != null) { ClearOr(Icons.Rounded.CalendarMonth, label, clear) }
    if (open) DayDialog(value, { open = false }) { onChange(it); open = false }
}

/** Android's calendar, without its typing mode: switching to that opens the keyboard and makes the window jump. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayDialog(value: LocalDate?, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState((value ?: LocalRules.current.today).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(onDismiss, confirmButton = {
        TextButton({ state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } }, enabled = state.selectedDateMillis != null) { Text(stringResource(R.string.ok)) }
    }, dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } }) {
        DatePicker(state, Modifier.verticalScroll(rememberScrollState()).padding(top = 12.dp), title = null, headline = null, showModeToggle = false)
    }
}

/** A time box. The value is "HH:mm", or empty for no time. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeBox(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, canClear: Boolean = true) {
    var open by rememberSaveable { mutableStateOf(false) }
    val t = runCatching { LocalTime.parse(value) }.getOrNull()
    val clear = if (t != null && canClear) ({ onChange("") }) else null
    PickBox(t?.let { clockTime(it) } ?: "", label, { open = true }, modifier, null, clear != null) { ClearOr(Icons.Rounded.Schedule, label, clear) }
    if (open) {
        val st = rememberTimePickerState(t?.hour ?: 18, t?.minute ?: 0, DateFormat.is24HourFormat(LocalContext.current))
        AlertDialog({ open = false }, title = { Text(label) }, text = { TimePicker(st, Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton({ onChange("%02d:%02d".format(Locale.ROOT, st.hour, st.minute)); open = false }) { Text(stringResource(R.string.ok)) } },
            dismissButton = { TextButton({ open = false }) { Text(stringResource(R.string.cancel)) } })
    }
}

/** A birthday or another date that comes back every year. A year that is not known is saved as 1900. */
@Composable
fun YearlyDateBox(value: LocalDate?, onChange: (LocalDate?) -> Unit, label: String, modifier: Modifier = Modifier, icon: ImageVector = Icons.Rounded.Cake) {
    var open by rememberSaveable { mutableStateOf(false) }
    val clear = if (value != null) ({ onChange(null) }) else null
    PickBox(value?.let { longDate(it) } ?: "", label, { open = true }, modifier, null, clear != null) { ClearOr(icon, label, clear) }
    if (open) YearlyDateDialog(label, value, { open = false }) { onChange(it); open = false }
}

private const val NO_YEAR = 1900

/** Day, month and year as three wheels. The window keeps its size and never needs the keyboard. */
@Composable
private fun YearlyDateDialog(label: String, value: LocalDate?, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val today = LocalRules.current.today
    val first = value ?: today.minusYears(30)
    var day by rememberSaveable { mutableIntStateOf(first.dayOfMonth) }
    var month by rememberSaveable { mutableIntStateOf(first.monthValue) }
    var year by rememberSaveable { mutableIntStateOf(if (first.year <= NO_YEAR) today.year - 30 else first.year) }
    var noYear by rememberSaveable { mutableStateOf(first.year <= NO_YEAR) }
    // Without a year, 29 February can be chosen.
    val length = if (noYear) Month.of(month).maxLength() else YearMonth.of(year, month).lengthOfMonth()
    val chosenDay = day.coerceAtMost(length)
    val years = remember(today) { ((NO_YEAR + 1)..today.year).toList() }
    val style = if (LocalDensity.current.fontScale > 1.3f) TextStyle.SHORT_STANDALONE else TextStyle.FULL_STANDALONE
    val months = remember(style) { Month.entries.map { it.getDisplayName(style, Locale.getDefault()) } }
    // 1900 was not a leap year, so 29 February without a year is kept in the year 1896, which also reads as "not known".
    val date = if (!noYear) LocalDate.of(year, month, chosenDay) else LocalDate.of(if (month == 2 && chosenDay == 29) 1896 else NO_YEAR, month, chosenDay)
    AlertDialog(
        onDismiss, title = { Text(label) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Box(contentAlignment = Alignment.Center) {
                    Spacer(Modifier.fillMaxWidth().height(wheelRow()).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.primaryContainer))
                    Row {
                        Wheel(stringResource(R.string.wheel_day), (1..length).map { it.toString() }, chosenDay - 1, { day = it + 1 }, Modifier.weight(0.8f))
                        Wheel(stringResource(R.string.wheel_month), months, month - 1, { month = it + 1 }, Modifier.weight(1.7f))
                        if (!noYear) Wheel(stringResource(R.string.wheel_year), years.map { it.toString() }, year - years.first(), { year = years[it] }, Modifier.weight(1f))
                    }
                }
                SwitchRow(stringResource(R.string.field_no_year), noYear, { noYear = it })
            }
        },
        confirmButton = { MainButton(stringResource(R.string.ok), { onPick(date) }) },
        dismissButton = { TextButton(onDismiss, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable private fun wheelRow() = 44.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)

/** A list that turns under the fingers and stops with one value in the middle. A tap on another value brings it there. */
@Composable
private fun Wheel(label: String, values: List<String>, index: Int, onIndex: (Int) -> Unit, modifier: Modifier) {
    val state = rememberLazyListState(index)
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    val row = wheelRow()
    val rowPx = with(LocalDensity.current) { row.toPx() }
    val report by rememberUpdatedState(onIndex)
    val middle by remember { derivedStateOf { state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > rowPx / 2) 1 else 0 } }
    LaunchedEffect(state) { snapshotFlow { middle }.drop(1).collect { buzz.tick(); report(it) } }
    val last = values.lastIndex
    LazyColumn(
        modifier.height(row * 5).clearAndSetSemantics {
            contentDescription = label
            stateDescription = values[index.coerceAtMost(last)]
            progressBarRangeInfo = ProgressBarRangeInfo(index.toFloat(), 0f..last.toFloat(), (last - 1).coerceAtLeast(0))
            setProgress { to -> val i = Math.round(to).coerceIn(0, last); scope.launch { state.scrollToItem(i) }; onIndex(i); true }
        },
        state, contentPadding = PaddingValues(vertical = row * 2), flingBehavior = rememberSnapFlingBehavior(state), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(values.size, { it }, { "value" }) { i ->
            val on = i == middle
            Box(
                Modifier.fillMaxWidth().height(row).clip(MaterialTheme.shapes.small).clickable { scope.launch { state.animateScrollToItem(i) } }
                    // Values fade towards the edges.
                    .graphicsLayer { alpha = 1f - 0.3f * abs(i - state.firstVisibleItemIndex - state.firstVisibleItemScrollOffset / rowPx).coerceAtMost(2.2f) },
                contentAlignment = Alignment.Center,
            ) {
                Text(values[i], style = MaterialTheme.typography.titleMedium, color = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
            }
        }
    }
}
