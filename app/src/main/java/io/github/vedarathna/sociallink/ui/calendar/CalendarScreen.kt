package io.github.vedarathna.sociallink.ui.calendar

import androidx.compose.ui.graphics.Color
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.PhoneEvent
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.rules.DateItem
import io.github.vedarathna.sociallink.rules.nextOccurrence
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

private const val PAGES = 2400
private const val MIDDLE = PAGES / 2

/** What one day of the grid shows. */
private class Mark(var dates: Int = 0, var events: Int = 0, var open: Int = 0, var phone: Int = 0)

private fun monthMarks(data: Snapshot, phone: List<PhoneEvent>, month: YearMonth, today: LocalDate): Map<Int, Mark> {
    val out = HashMap<Int, Mark>()
    fun at(d: LocalDate) = out.getOrPut(d.dayOfMonth) { Mark() }
    val start = month.atDay(1)
    for (c in data.contacts) for (s in c.dates) {
        // 29 February is kept on 1 March in other years, so the month before counts too.
        val m = s.date.monthValue
        if (m != month.monthValue && !(m == 2 && month.monthValue == 3)) continue
        val on = nextOccurrence(s.date, start)
        if (YearMonth.from(on) == month) at(on).dates++
    }
    for (e in data.allEvents) {
        val d = e.date ?: continue
        if (YearMonth.from(d) != month) continue
        if (e.share == null && d < today && (e.status == "" || e.status == "missed")) at(d).open++ else at(d).events++
    }
    for (e in phone) {
        var d = maxOf(e.start, start)
        while (d <= e.end && YearMonth.from(d) == month) { at(d).phone++; d = d.plusDays(1) }
    }
    return out
}

@Composable
fun CalendarScreen() {
    val rules = LocalRules.current
    val today = rules.today
    val base = remember(today) { YearMonth.from(today) }
    var picked by rememberSaveable { mutableStateOf(today.toString()) }
    val selected = LocalDate.parse(picked)
    val pager = rememberPagerState(MIDDLE) { PAGES }
    val scope = rememberCoroutineScope()
    fun monthOf(page: Int) = base.plusMonths((page - MIDDLE).toLong())
    val month = monthOf(pager.currentPage)
    LaunchedEffect(pager.settledPage) {
        val m = monthOf(pager.settledPage)
        if (YearMonth.from(LocalDate.parse(picked)) != m) picked = (if (m == base) today else m.atDay(1)).toString()
    }

    val shown = monthOf(pager.settledPage)
    // The months on both sides too, so that a swipe shows them at once.
    val phone = rememberPhoneEvents(shown.minusMonths(1).atDay(1), shown.plusMonths(1).atEndOfMonth())
    var opened by remember { mutableStateOf<PhoneEvent?>(null) }
    opened?.let { PhoneEventSheet(it, { opened = null }) }

    val buzz = rememberBuzz()
    val header: @Composable () -> Unit = {
        MonthHeader(month, month != base,
            onToday = { picked = today.toString(); scope.launch { pager.animateScrollToPage(MIDDLE) } },
            onMove = { scope.launch { pager.animateScrollToPage(pager.currentPage + it) } })
    }
    val grid: @Composable () -> Unit = {
        Panel(Modifier.padding(bottom = CardGap), PaddingValues(vertical = 12.dp)) {
            HorizontalPager(pager, Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 8.dp), pageSpacing = 16.dp, verticalAlignment = Alignment.Top) { page ->
                MonthGrid(monthOf(page), phone, selected) { buzz.tick(); picked = it.toString() }
            }
        }
    }
    val data = LocalData.current
    val dates = remember(data, selected, today) { rules.datesOn(selected) }
    val events = remember(data, selected) { rules.eventsOn(selected) }
    val mine = remember(phone, selected) { phone.filter { it.on(selected) } }
    val day: LazyListScope.() -> Unit = { dayItems(selected, dates, events, mine) { opened = it } }

    val config = LocalConfiguration.current
    val side = config.screenWidthDp >= 600 || config.screenWidthDp > config.screenHeightDp
    val inset = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)
    if (side) Row(inset.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        LazyColumn(Modifier.weight(1f).fillMaxHeight()) { item { header() }; item { grid() } }
        LazyColumn(Modifier.weight(1f).fillMaxHeight(), contentPadding = PaddingValues(top = 12.dp, bottom = EndSpace), content = day)
    } else LazyColumn(inset, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = EndSpace)) {
        item { header() }
        item { grid() }
        day()
    }
}

/** The month in words, and the way to the months around it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthHeader(month: YearMonth, away: Boolean, onToday: () -> Unit, onMove: (Int) -> Unit) =
    FlowRow(Modifier.fillMaxWidth().padding(start = 8.dp, top = 12.dp, bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        val name = month.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault())
        Row(Modifier.semantics(mergeDescendants = true) { heading(); contentDescription = name + " " + month.year }, verticalAlignment = Alignment.CenterVertically) {
            Text(name + " " + month.year, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.displaySmall)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (away) TextButton(onToday, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.today_word)) }
            IconButton({ onMove(-1) }) { Icon(Icons.Rounded.ChevronLeft, stringResource(R.string.cal_previous)) }
            IconButton({ onMove(1) }) { Icon(Icons.Rounded.ChevronRight, stringResource(R.string.cal_next)) }
        }
    }

@Composable
private fun MonthGrid(month: YearMonth, phone: List<PhoneEvent>, selected: LocalDate, onPick: (LocalDate) -> Unit) {
    val data = LocalData.current
    val today = LocalRules.current.today
    val marks = remember(data, phone, month, today) { monthMarks(data, phone, month, today) }
    val first = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    val lead = (month.atDay(1).dayOfWeek.value - first.value + 7) % 7
    val weeks = (lead + month.lengthOfMonth() + 6) / 7
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp).clearAndSetSemantics {}) {
            for (i in 0L..6L) Text(first.plus(i).getDisplayName(TextStyle.SHORT_STANDALONE, Locale.getDefault()).take(2), Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1, softWrap = false)
        }
        for (w in 0 until weeks) Row(Modifier.fillMaxWidth()) {
            for (i in 0..6) {
                val n = w * 7 + i - lead + 1
                if (n < 1 || n > month.lengthOfMonth()) Spacer(Modifier.weight(1f))
                else { val d = month.atDay(n); DayCell(d, marks[n], d == selected, d == today, { onPick(d) }, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DayCell(day: LocalDate, mark: Mark?, selected: Boolean, today: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val count = mark?.let { it.dates + it.events + it.open + it.phone } ?: 0
    val said = buildList {
        add(day.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault())))
        if (today) add(stringResource(R.string.cal_day_today))
        if (count > 0) add(pluralStringResource(R.plurals.cal_day_items, count, count))
        if (mark != null && mark.open > 0) add(pluralStringResource(R.plurals.cal_day_open, mark.open, mark.open))
    }.joinToString(", ")
    val fill by animateColorAsState(if (selected) colors.primary else if (today) colors.primaryContainer else colors.primaryContainer.copy(alpha = 0f), tween(180), label = "day")
    val ink by animateColorAsState(if (selected) colors.onPrimary else if (today) colors.onPrimaryContainer else colors.onBackground, tween(180), label = "day text")
    Column(
        modifier.padding(2.dp).clip(MaterialTheme.shapes.medium).background(fill).selectable(selected, onClick = onClick).heightIn(min = 48.dp).padding(vertical = 4.dp).semantics { contentDescription = said },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(day.dayOfMonth.toString(), Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleMedium, color = ink, maxLines = 1, softWrap = false)
        Row(Modifier.height(6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            if (mark != null) {
                if (mark.dates > 0) Dot(if (selected || today) ink else colors.tertiary)
                if (mark.events > 0) Dot(if (selected || today) ink else colors.primary)
                if (mark.open > 0) Dot(if (selected || today) ink else colors.error)
                if (mark.phone > 0) Dot(if (selected || today) ink else colors.outline)
            }
        }
    }
}

@Composable
private fun Dot(color: androidx.compose.ui.graphics.Color) = Box(Modifier.size(6.dp).clip(CircleShape).background(color))

private fun timeOf(x: Any) = when (x) { is io.github.vedarathna.sociallink.data.Event -> x.time; is PhoneEvent -> x.time; else -> "" }

private fun LazyListScope.dayItems(day: LocalDate, dates: List<DateItem>, events: List<io.github.vedarathna.sociallink.data.Event>, phone: List<PhoneEvent>, onOpen: (PhoneEvent) -> Unit) {
    // In the order of the day: birthdays, then what has no time, then the rest.
    val list: List<Any> = dates + (events + phone).sortedBy { timeOf(it) }
    cardItems("day", list, { when (it) { is DateItem -> "d" + it.key; is PhoneEvent -> "p" + it.key; else -> "e" + (it as io.github.vedarathna.sociallink.data.Event).id } }, title = { CardTitle(dayName(day)) }, end = if (list.isNotEmpty()) null else { {
        val nav = LocalNav.current
        Column {
            Text(stringResource(R.string.cal_empty_day), CardPadding, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton({ nav.open(Route.EditEvent(date = day.toString())) }, Modifier.padding(start = 4.dp).heightIn(min = 48.dp)) { Text(stringResource(R.string.cal_add_event)) }
        }
    } }) { d ->
        val nav = LocalNav.current
        if (d is io.github.vedarathna.sociallink.data.Event) return@cardItems EventRow(d)
        if (d is PhoneEvent) return@cardItems PhoneEventRow(d) { onOpen(d) }
        d as DateItem
        val years = d.years
        val detail = when {
            d.isBirthday -> if (years != null) pluralStringResource(R.plurals.cal_turns, years, years) else stringResource(R.string.cal_birthday)
            years != null -> pluralStringResource(R.plurals.cal_years, years, d.date.label, years)
            else -> d.date.label
        }
        ItemRow(d.contact.name, detail = detail, onClick = { nav.open(Route.Person(d.contact.id)) }, trailing = photoOf(d.contact))
    }
}

/** An event with time, place and people. Past own events that have no answer ask for one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EventRow(e: io.github.vedarathna.sociallink.data.Event, showDate: Boolean = false, inShared: Boolean = false) {
    val nav = LocalNav.current
    val app = LocalApp.current
    val data = LocalData.current
    val today = LocalRules.current.today
    val unanswered = !e.reminder && e.share == null && e.status.isEmpty() && e.date != null && e.date < today
    val status = when (e.status) {
        "met" -> stringResource(if (e.reminder) R.string.done else R.string.cal_status_met); "missed" -> stringResource(R.string.cal_status_missed)
        "skipped" -> stringResource(R.string.cal_status_skipped); else -> null
    }
    val line = listOfNotNull(if (showDate) e.date?.let { shortDate(it) } else null, e.time.takeIf { it.isNotEmpty() }?.let { clockTime(it) }, e.place.ifEmpty { null }, status).joinToString(" · ")
    val who = e.share?.let { if (inShared) "" else stringResource(R.string.cal_shared_circle, it.group.name) } ?: data.names(e.people)
    Column(Modifier.fillMaxWidth()) {
        ItemRow(
            e.title, detail = line.ifEmpty { who }, more = if (line.isEmpty()) "" else who, onClick = { nav.open(Route.EditEvent(e.id, ownerId = e.share?.ownerId, circleId = e.share?.group?.id)) },
        )
        if (unanswered) FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.cal_did_it_happen), Modifier.fillMaxWidth().padding(bottom = 8.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.tertiary)
            MainButton(stringResource(R.string.cal_happened), { app.run({ nav.say(it) }) { eventHappened(e) } })
            TextButton({ app.run({ nav.say(it) }) { eventDismiss(e) } }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.cal_dismiss)) }
        }
    }
}
