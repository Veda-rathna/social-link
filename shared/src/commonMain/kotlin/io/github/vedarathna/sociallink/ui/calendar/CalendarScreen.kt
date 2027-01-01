package io.github.vedarathna.sociallink.ui.calendar

import kotlinx.datetime.number
import io.github.vedarathna.sociallink.time.*
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.data.PhoneEvent
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.rules.DateItem
import io.github.vedarathna.sociallink.rules.Rules
import io.github.vedarathna.sociallink.rules.nextOccurrence
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.today.ComingRow
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minusMonth
import kotlinx.datetime.onDay
import kotlinx.datetime.plus
import kotlinx.datetime.plusMonth
import kotlinx.datetime.YearMonth

private const val PAGES = 2400
private const val MIDDLE = PAGES / 2

/** What one day of the grid shows. */
private class Mark(var dates: Int = 0, var events: Int = 0, var open: Int = 0, var phone: Int = 0) {
    /** Short titles with their kind, for days large enough to write them in. */
    val names = mutableListOf<Title>()
    /** The colour of the group of whoever has a birthday or another day. */
    val color get() = names.firstOrNull { it.kind == Kind.DATE }?.color
}
private class Title(val kind: Kind, val text: String, val color: Color? = null)
private enum class Kind { DATE, EVENT, OPEN, PHONE }

private fun monthMarks(data: Snapshot, rules: Rules, phone: List<PhoneEvent>, month: YearMonth, today: LocalDate): Map<Int, Mark> {
    val out = HashMap<Int, Mark>()
    fun at(d: LocalDate) = out.getOrPut(d.day) { Mark() }
    val start = month.firstDay
    for (c in data.contacts) for (s in c.dates) {
        // 29 February is kept on 1 March in other years, so the month before counts too.
        val m = s.date.month.number
        if (m != month.month.number && !(m == 2 && month.month.number == 3)) continue
        val on = nextOccurrence(s.date, start)
        if (on.inMonth == month) at(on).apply { dates++; names += Title(Kind.DATE, c.first, rules.topCat(c).color) }
    }
    for (e in data.events.sortedBy { it.time }) {
        val d = e.date ?: continue
        if (d.inMonth != month) continue
        if (d < today && (e.status == "" || e.status == "missed")) at(d).apply { open++; names += Title(Kind.OPEN, e.title) }
        else at(d).apply { events++; names += Title(Kind.EVENT, e.title, e.people.firstNotNullOfOrNull { data.contact(it) }?.let { rules.topCat(it).color }) }
    }
    for (e in phone) {
        var d = maxOf(e.start, start)
        while (d <= e.end && d.inMonth == month) { at(d).apply { this.phone++; names += Title(Kind.PHONE, e.title) }; d = d.plusDays(1) }
    }
    return out
}

@Composable
fun CalendarScreen() {
    val rules = LocalRules.current
    val today = rules.today
    val base = remember(today) { today.inMonth }
    var picked by rememberSaveable { mutableStateOf(today.toString()) }
    val selected = LocalDate.parse(picked)
    val pager = rememberPagerState(MIDDLE) { PAGES }
    val scope = rememberCoroutineScope()
    fun monthOf(page: Int) = base.plus(page - MIDDLE, DateTimeUnit.MONTH)
    val month = monthOf(pager.currentPage)
    LaunchedEffect(pager.settledPage) {
        val m = monthOf(pager.settledPage)
        if (LocalDate.parse(picked).inMonth != m) picked = (if (m == base) today else m.firstDay).toString()
    }

    val shown = monthOf(pager.settledPage)
    // The months on both sides too, so that a swipe shows them at once.
    val phone = rememberPhoneEvents(shown.minusMonth().firstDay, shown.plusMonth().lastDay)
    var opened by remember { mutableStateOf<PhoneEvent?>(null) }
    opened?.let { PhoneEventSheet(it, { opened = null }) }

    val buzz = rememberBuzz()
    val large = roomy
    fun goToday() { picked = today.toString(); scope.launch { pager.animateScrollToPage(MIDDLE) } }
    fun move(by: Int) { scope.launch { pager.animateScrollToPage(pager.currentPage + by) } }
    val header: @Composable () -> Unit = {
        MonthHeader(month, month != base, onToday = ::goToday, onMove = ::move)
    }
    val grid: @Composable () -> Unit = {
        Panel(Modifier.padding(bottom = CardGap), PaddingValues(vertical = 12.dp)) {
            HorizontalPager(pager, Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = if (large) 12.dp else 8.dp), pageSpacing = 16.dp, verticalAlignment = Alignment.Top) { page ->
                MonthGrid(monthOf(page), phone, selected) { buzz.tick(); picked = it.toString() }
            }
        }
    }
    val data = LocalData.current
    val dates = remember(data, selected, today) { rules.datesOn(selected) }
    val events = remember(data, selected) { rules.eventsOn(selected) }
    val mine = remember(phone, selected) { phone.filter { it.on(selected) } }
    val day: LazyListScope.() -> Unit = { dayItems(selected, dates, events, mine, large) { opened = it } }

    // A large window is a page like the others: the month in the bar, then the grid and the day next to each other.
    val wide = pageRoom >= 1240
    val ahead = remember(rules) { rules.comingUp(30).take(6) }
    if (large) return Page(ThreeColumns) {
        Column(Modifier.fillMaxSize()) {
            ScreenBar(monthNames(false)[month.month.ordinal] + " " + month.year) {
                TextButton(::goToday, Modifier.heightIn(min = 48.dp)) { Text(stringResource(Res.string.today_word)) }
                IconButton({ move(-1) }) { Icon(Icons.Rounded.ChevronLeft, stringResource(Res.string.cal_previous)) }
                IconButton({ move(1) }) { Icon(Icons.Rounded.ChevronRight, stringResource(Res.string.cal_next)) }
            }
            // A narrower window gives the day a little more, so that its name stays on one line.
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { Lists({ item { grid() } }, {
                day()
                // What is next fills the room under the day.
                if (ahead.isNotEmpty()) cardItems("ahead", ahead, { it.key }, title = { CardTitle(stringResource(Res.string.filter_up)) }) { ComingRow(it) }
            }, firstShare = if (wide) 2.4f else if (windowWidth < 1080) 1.3f else 1.6f) }
        }
    }

    val side = windowWidth >= 600 || windowWidth > windowHeight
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
        val name = monthNames(false)[month.month.ordinal]
        Row(Modifier.semantics(mergeDescendants = true) { heading(); contentDescription = name + " " + month.year }, verticalAlignment = Alignment.CenterVertically) {
            Text(name + " " + month.year, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.displaySmall)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (away) TextButton(onToday, Modifier.heightIn(min = 48.dp)) { Text(stringResource(Res.string.today_word)) }
            IconButton({ onMove(-1) }) { Icon(Icons.Rounded.ChevronLeft, stringResource(Res.string.cal_previous)) }
            IconButton({ onMove(1) }) { Icon(Icons.Rounded.ChevronRight, stringResource(Res.string.cal_next)) }
        }
    }

@Composable
private fun MonthGrid(month: YearMonth, phone: List<PhoneEvent>, selected: LocalDate, onPick: (LocalDate) -> Unit) {
    val data = LocalData.current
    val rules = LocalRules.current
    val today = rules.today
    val marks = remember(rules, phone, month) { monthMarks(data, rules, phone, month, today) }
    val first = firstDayOfWeek()
    val lead = (month.firstDay.dayOfWeek.ordinal - first.ordinal + 7) % 7
    val weeks = (lead + month.numberOfDays + 6) / 7
    val large = roomy
    // In a large window the days fill the height, within limits.
    val high = ((windowHeight - titleBarHeight.value - AROUND_GRID) / weeks).coerceIn(72f, 220f).dp
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val written = large && maxWidth / 7 >= WRITTEN_DAY
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp).clearAndSetSemantics {}) {
                for (i in 0..6) Text(dayName(DayOfWeek.entries[(first.ordinal + i) % 7], narrow = false).take(2), Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1, softWrap = false)
            }
            for (w in 0 until weeks) Row(Modifier.fillMaxWidth()) {
                for (i in 0..6) {
                    val n = w * 7 + i - lead + 1
                    if (n < 1 || n > month.numberOfDays) Spacer(Modifier.weight(1f))
                    else {
                        val d = month.onDay(n)
                        if (large) LargeDay(d, marks[n], d == selected, d == today, written, if (written) high else 72.dp, { onPick(d) }, Modifier.weight(1f))
                        else DayCell(d, marks[n], d == selected, d == today, { onPick(d) }, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** What of the window's height is not the days. */
private const val AROUND_GRID = 212
/** A day at least this wide has its entries written in it, a narrower one has dots. */
private val WRITTEN_DAY = 72.dp

/** What a day is called for a screen reader. */
@Composable
private fun saidOf(day: LocalDate, mark: Mark?, today: Boolean): String {
    val count = mark?.let { it.dates + it.events + it.open + it.phone } ?: 0
    return buildList {
        add(formatDate(day, "d MMMM"))
        if (today) add(stringResource(Res.string.cal_day_today))
        if (count > 0) add(pluralStringResource(Res.plurals.cal_day_items, count, count))
        if (mark != null && mark.open > 0) add(pluralStringResource(Res.plurals.cal_day_open, mark.open, mark.open))
    }.joinToString(", ")
}

/** A day in a large window: today's number is in a filled circle, the chosen day is tinted and outlined. */
@Composable
private fun LargeDay(day: LocalDate, mark: Mark?, selected: Boolean, today: Boolean, written: Boolean, high: Dp, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val said = saidOf(day, mark, today)
    val shape = MaterialTheme.shapes.medium
    val fill by animateColorAsState(if (selected) colors.primaryContainer else colors.background.copy(alpha = 0.6f), tween(180), label = "day")
    val line by animateColorAsState(if (selected) colors.primary else colors.primary.copy(alpha = 0f), tween(180), label = "day line")
    Column(
        modifier.padding(2.dp).height(high).clip(shape).background(fill).border(2.dp, line, shape)
            .selectable(selected, onClick = onClick).padding(horizontal = 2.dp, vertical = 4.dp).semantics { contentDescription = said },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = if (written) Arrangement.spacedBy(2.dp) else Arrangement.Center,
    ) {
        // The circle grows with the text size.
        val round = with(LocalDensity.current) { 24.sp.toDp() }
        Box(Modifier.size(round).clip(CircleShape).background(if (today) colors.primary else Color.Transparent), contentAlignment = Alignment.Center) {
            Text(day.day.toString(), Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleSmall, color = if (today) colors.onPrimary else if (selected) colors.onPrimaryContainer else colors.onSurface, maxLines = 1, softWrap = false)
        }
        if (mark != null && written) Titles(mark.names, high - round - 10.dp)
        else if (mark != null) Row(Modifier.padding(top = 2.dp).height(6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            if (mark.dates > 0) Dot(mark.color ?: colorOf(Kind.DATE))
            if (mark.events > 0) Dot(colorOf(Kind.EVENT))
            if (mark.open > 0) Dot(colorOf(Kind.OPEN))
            if (mark.phone > 0) Dot(colorOf(Kind.PHONE))
        }
    }
}

/** As many titles as fit in [room], then how many more there are. */
@Composable
private fun Titles(names: List<Title>, room: Dp) {
    val style = MaterialTheme.typography.labelMedium
    val line = with(LocalDensity.current) { style.lineHeight.toDp() } + 2.dp
    val fit = (room / line).toInt().coerceAtLeast(1)
    val shown = if (names.size <= fit) names else names.take(fit - 1)
    val noTitle = stringResource(Res.string.gcal_no_title)
    val colors = MaterialTheme.colorScheme
    // In the colour of the person's group. What still waits for an answer is dark, as everywhere.
    for (t in shown) Text(t.text.ifEmpty { noTitle }, Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraSmall).background(if (t.kind == Kind.OPEN) colors.primary else t.color ?: colors.surfaceContainerHighest).padding(horizontal = 6.dp).clearAndSetSemantics {},
        style = style, color = if (t.kind == Kind.OPEN) colors.onPrimary else if (t.color != null) BlockInk else colors.onSurface, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    if (shown.size < names.size) Text("+" + (names.size - shown.size), Modifier.clearAndSetSemantics {}, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
}

@Composable
private fun colorOf(kind: Kind) = when (kind) {
    Kind.DATE -> MaterialTheme.colorScheme.tertiary; Kind.EVENT -> MaterialTheme.colorScheme.primary
    Kind.OPEN -> MaterialTheme.colorScheme.error; Kind.PHONE -> MaterialTheme.colorScheme.outline
}

@Composable
private fun DayCell(day: LocalDate, mark: Mark?, selected: Boolean, today: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val said = saidOf(day, mark, today)
    // A birthday gives its day the colour of the person's group.
    val block = mark?.color
    val fill by animateColorAsState(if (selected) colors.primary else block ?: if (today) colors.primaryContainer else colors.primaryContainer.copy(alpha = 0f), tween(180), label = "day")
    val ink by animateColorAsState(if (selected) colors.onPrimary else if (block != null) BlockInk else if (today) colors.onPrimaryContainer else colors.onBackground, tween(180), label = "day text")
    Column(
        modifier.padding(2.dp).clip(MaterialTheme.shapes.medium).background(fill).selectable(selected, onClick = onClick).heightIn(min = 48.dp).padding(vertical = 4.dp).semantics { contentDescription = said },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(day.day.toString(), Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleMedium, color = ink, maxLines = 1, softWrap = false)
        Row(Modifier.height(6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            if (mark != null) {
                if (mark.dates > 0 && selected) Dot(block ?: ink)
                if (mark.events > 0) Dot(if (selected || today || block != null) ink else colors.primary)
                if (mark.open > 0) Dot(if (selected || today || block != null) ink else colors.error)
                if (mark.phone > 0) Dot(if (selected || today || block != null) ink else colors.outline)
            }
        }
    }
}

@Composable
private fun Dot(color: androidx.compose.ui.graphics.Color) = Box(Modifier.size(6.dp).clip(CircleShape).background(color))

private fun timeOf(x: Any) = when (x) { is io.github.vedarathna.sociallink.data.Event -> x.time; is PhoneEvent -> x.time; else -> "" }

private fun LazyListScope.dayItems(day: LocalDate, dates: List<DateItem>, events: List<io.github.vedarathna.sociallink.data.Event>, phone: List<PhoneEvent>, alwaysAdd: Boolean, onOpen: (PhoneEvent) -> Unit) {
    // In the order of the day: birthdays, then what has no time, then the rest.
    val list: List<Any> = dates + (events + phone).sortedBy { timeOf(it) }
    cardItems("day", list, { when (it) { is DateItem -> "d" + it.key; is PhoneEvent -> "p" + it.key; else -> "e" + (it as io.github.vedarathna.sociallink.data.Event).id } }, title = { CardTitle(dayName(day)) }, end = if (list.isNotEmpty() && !alwaysAdd) null else { {
        val nav = LocalNav.current
        Column {
            if (list.isEmpty()) Text(stringResource(Res.string.cal_empty_day), CardPadding, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else rowDivider(CardPadding)
            TextButton({ nav.open(Route.EditEvent(date = day.toString())) }, Modifier.padding(start = 4.dp).heightIn(min = 48.dp)) { Text(stringResource(Res.string.cal_add_event)) }
        }
    } }) { d ->
        val nav = LocalNav.current
        if (d is io.github.vedarathna.sociallink.data.Event) return@cardItems EventRow(d)
        if (d is PhoneEvent) return@cardItems PhoneEventRow(d) { onOpen(d) }
        d as DateItem
        val years = d.years
        val detail = when {
            d.isBirthday -> if (years != null) pluralStringResource(Res.plurals.cal_turns, years, years) else stringResource(Res.string.cal_birthday)
            years != null -> pluralStringResource(Res.plurals.cal_years, years, d.date.label, years)
            else -> d.date.label
        }
        ItemRow(d.contact.name, detail = detail, onClick = { nav.open(Route.Person(d.contact.id)) }, leading = { IconTile(if (d.isBirthday) Icons.Rounded.Cake else Icons.Rounded.Celebration, color = LocalRules.current.topCat(d.contact).color) }, trailing = photoOf(d.contact))
    }
}

/** An event with time, place and people. Past events that have no answer ask for one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EventRow(e: io.github.vedarathna.sociallink.data.Event, showDate: Boolean = false) {
    val nav = LocalNav.current
    val app = LocalApp.current
    val data = LocalData.current
    val today = LocalRules.current.today
    val unanswered = !e.reminder && e.status.isEmpty() && e.date != null && e.date < today
    val status = when (e.status) {
        "met" -> stringResource(if (e.reminder) Res.string.done else Res.string.cal_status_met); "missed" -> stringResource(Res.string.cal_status_missed)
        "skipped" -> stringResource(Res.string.cal_status_skipped); else -> null
    }
    val line = listOfNotNull(if (showDate) e.date?.let { shortDate(it) } else null, e.time.takeIf { it.isNotEmpty() }?.let { clockTime(it) }, e.place.ifEmpty { null }, status).joinToString(" · ")
    val who = data.names(e.people)
    Column(Modifier.fillMaxWidth()) {
        ItemRow(
            e.title, detail = line.ifEmpty { who }, more = if (line.isEmpty()) "" else who, onClick = { nav.open(Route.EditEvent(e.id)) },
            leading = { IconTile(if (e.reminder) Icons.Rounded.Alarm else Icons.Rounded.Event, color = e.people.firstNotNullOfOrNull { data.contact(it) }?.let { LocalRules.current.topCat(it).color }) },
        )
        if (unanswered) FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.cal_did_it_happen), Modifier.fillMaxWidth().padding(bottom = 8.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.tertiary)
            MainButton(stringResource(Res.string.cal_happened), { app.run({ nav.say(it) }) { eventHappened(e) } })
            TextButton({ app.run({ nav.say(it) }) { eventDismiss(e) } }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(Res.string.cal_dismiss)) }
        }
    }
}
