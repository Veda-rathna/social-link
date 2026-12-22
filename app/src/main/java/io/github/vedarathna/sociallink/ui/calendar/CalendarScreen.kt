package io.github.vedarathna.sociallink.ui.calendar

import io.github.vedarathna.sociallink.ui.theme.Water
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
private class Mark(var dates: Int = 0, var events: Int = 0, var open: Int = 0)

private fun monthMarks(data: Snapshot, month: YearMonth, today: LocalDate): Map<Int, Mark> {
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

    val header: @Composable () -> Unit = {
        MonthHeader(month, month != base,
            onToday = { picked = today.toString(); scope.launch { pager.animateScrollToPage(MIDDLE) } },
            onMove = { scope.launch { pager.animateScrollToPage(pager.currentPage + it) } })
    }
    val grid: @Composable () -> Unit = {
        HorizontalPager(pager, Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) { page ->
            MonthGrid(monthOf(page), selected) { picked = it.toString() }
        }
    }
    val data = LocalData.current
    val dates = remember(data, selected, today) { rules.datesOn(selected) }
    val events = remember(data, selected) { rules.eventsOn(selected) }
    val day: LazyListScope.() -> Unit = { dayItems(selected, dates, events) }

    val config = LocalConfiguration.current
    val side = config.screenWidthDp >= 600 || config.screenWidthDp > config.screenHeightDp
    val inset = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)
    if (side) Row(inset.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        LazyColumn(Modifier.weight(1f).fillMaxHeight()) { item { header() }; item { grid() } }
        LazyColumn(Modifier.weight(1f).fillMaxHeight(), contentPadding = PaddingValues(top = 12.dp, bottom = FabSpace), content = day)
    } else LazyColumn(inset, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = FabSpace)) {
        item { header() }
        item { grid() }
        day()
    }
}

/** The large month number is the signature of this tab. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthHeader(month: YearMonth, away: Boolean, onToday: () -> Unit, onMove: (Int) -> Unit) =
    FlowRow(Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        val name = month.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault())
        Row(Modifier.semantics(mergeDescendants = true) { heading(); contentDescription = name + " " + month.year }, verticalAlignment = Alignment.CenterVertically) {
            AnimatedContent(month, Modifier.clearAndSetSemantics {}.padding(end = 4.dp), label = "month", transitionSpec = {
                val up = if (targetState > initialState) 1 else -1
                (slideInVertically(spring(Spring.DampingRatioMediumBouncy)) { it * up } + fadeIn()) togetherWith (slideOutVertically { -it * up } + fadeOut())
            }) { Text(it.monthValue.toString(), style = MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.primary) }
            Column(Modifier.padding(start = 8.dp).clearAndSetSemantics {}) {
                Text(name, style = MaterialTheme.typography.headlineSmall)
                Text(month.year.toString(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (away) TextButton(onToday, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.today_word)) }
            IconButton({ onMove(-1) }) { Icon(Icons.Rounded.ChevronLeft, stringResource(R.string.cal_previous)) }
            IconButton({ onMove(1) }) { Icon(Icons.Rounded.ChevronRight, stringResource(R.string.cal_next)) }
        }
    }

@Composable
private fun MonthGrid(month: YearMonth, selected: LocalDate, onPick: (LocalDate) -> Unit) {
    val data = LocalData.current
    val today = LocalRules.current.today
    val marks = remember(data, month, today) { monthMarks(data, month, today) }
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
    val count = mark?.let { it.dates + it.events + it.open } ?: 0
    val said = buildList {
        add(day.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault())))
        if (today) add(stringResource(R.string.cal_day_today))
        if (count > 0) add(pluralStringResource(R.plurals.cal_day_items, count, count))
        if (mark != null && mark.open > 0) add(pluralStringResource(R.plurals.cal_day_open, mark.open, mark.open))
    }.joinToString(", ")
    val shape = Slant(9.dp)
    val chosen by animateFloatAsState(if (selected) 1f else 0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "day")
    val fill = if (selected) Water.Paper else if (today) Water.Red else Color.Transparent
    Column(
        modifier.padding(2.dp).graphicsLayer { scaleX = 1 + chosen * .08f; scaleY = scaleX }.then(if (selected) Modifier.slab(Water.Pink, 9.dp, 3.dp, 3.dp) else Modifier).clip(shape).background(fill)
            .selectable(selected, onClick = onClick).heightIn(min = 48.dp).padding(vertical = 4.dp)
            .semantics { contentDescription = said },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(day.dayOfMonth.toString(), Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleMedium, color = if (selected) Water.Red else colors.onBackground, maxLines = 1, softWrap = false)
        Row(Modifier.height(6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            if (mark != null) {
                if (mark.dates > 0) Dot(if (selected) Water.Ink else if (today) Water.Paper else colors.tertiary)
                if (mark.events > 0) Dot(if (selected) Water.Ink else if (today) Water.Paper else colors.primary)
                if (mark.open > 0) Dot(if (selected) Water.Ink else if (today) Water.Paper else colors.error)
            }
        }
    }
}

@Composable
private fun Dot(color: androidx.compose.ui.graphics.Color) = Box(Modifier.size(6.dp).clip(CircleShape).background(color))

private fun LazyListScope.dayItems(day: LocalDate, dates: List<DateItem>, events: List<io.github.vedarathna.sociallink.data.Event>) {
    item { SectionTitle(dayName(day), Modifier.padding(horizontal = 4.dp)) }
    items(dates, key = { "d" + it.key }) { d ->
        val nav = LocalNav.current
        val years = d.years
        val flight = "date|" + d.key
        val detail = when {
            d.isBirthday -> if (years != null) pluralStringResource(R.plurals.cal_turns, years, years) else stringResource(R.string.cal_birthday)
            years != null -> pluralStringResource(R.plurals.cal_years, years, d.date.label, years)
            else -> d.date.label
        }
        ItemRow(d.contact.name, Modifier.padding(horizontal = 4.dp), detail, onClick = { nav.open(Route.Person(d.contact.id), flight) }, leading = { Avatar(d.contact, flight = flight) })
    }
    items(events, key = { "e" + it.id }) { EventRow(it) }
    if (dates.isEmpty() && events.isEmpty()) item {
        val nav = LocalNav.current
        Column(Modifier.padding(horizontal = 4.dp)) {
            Text(stringResource(R.string.cal_empty_day), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton({ nav.open(Route.EditEvent(date = day.toString())) }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.cal_add_event)) }
        }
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
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        ItemRow(
            e.title, detail = line.ifEmpty { who }, more = if (line.isEmpty()) "" else who, onClick = { nav.open(Route.EditEvent(e.id, ownerId = e.share?.ownerId, circleId = e.share?.group?.id)) },
            leading = { Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { Icon(eventIcon(e), null, tint = MaterialTheme.colorScheme.primary) } },
        )
        if (unanswered) FlowRow(Modifier.fillMaxWidth().padding(start = 58.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.cal_did_it_happen), Modifier.fillMaxWidth().padding(bottom = 8.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
            SoftButton(stringResource(R.string.cal_happened), { app.run({ nav.say(it) }) { eventHappened(e) } })
            TextButton({ app.run({ nav.say(it) }) { eventDismiss(e) } }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.cal_dismiss)) }
        }
    }
}
