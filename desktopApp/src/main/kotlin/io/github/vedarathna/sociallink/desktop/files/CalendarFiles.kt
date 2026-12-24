package io.github.vedarathna.sociallink.desktop.files

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

// Calendars as iCalendar files (RFC 5545), because a computer has no system calendar for the app.

/** One event, or one time of a repeating event. [end] is the last day it touches. [time] is "18:30", or empty for a whole day. */
class FileEvent(
    val uid: String, val title: String, val start: LocalDate, val end: LocalDate, val time: String, val endTime: String,
    val place: String, val emails: List<String>,
    /** Start and end in epoch milliseconds; whole days are counted in UTC. */
    val begin: Long, val finish: Long, val description: String,
)

private const val MAX_TEXT = 32 * 1024 * 1024
private const val MAX_COMPONENTS = 100_000
private const val MAX_EVENTS = 20_000
/** Steps of repeating rules, for one event and for the whole file. */
private const val MAX_STEPS = 200_000
private const val MAX_ALL_STEPS = 3_000_000

private class Component(val type: String) {
    val props = ArrayList<Property>(); val parts = ArrayList<Component>()
    fun first(name: String) = props.firstOrNull { it.name == name }
}

/** The components of the file, whatever else is in it. */
private fun components(text: String): List<Component> {
    val root = Component(""); val open = arrayListOf(root)
    val line = StringBuilder()
    var count = 0
    fun end() {
        if (line.isEmpty()) return
        val p = property(line); line.setLength(0)
        if (p == null) return
        val type = p.value.trim().uppercase()
        when (p.name) {
            "BEGIN" -> if (open.size < 8 && count++ < MAX_COMPONENTS) Component(type).also { open.last().parts += it; open += it }
            "END" -> open.indexOfLast { it.type == type }.let { i -> if (i > 0) while (open.size > i) open.removeAt(open.lastIndex) }
            else -> if (open.last().props.size < 2000) open.last().props += p
        }
    }
    for (l in text.removePrefix("\uFEFF").lineSequence()) {
        if (l.startsWith(" ") || l.startsWith("\t")) { if (line.length < 1_000_000) line.append(l, 1, l.length) }
        else { end(); line.append(l, 0, minOf(l.length, 1_000_000)) }
    }
    end()
    return root.parts.flatMap { if (it.type == "VCALENDAR") listOf(it) + it.parts else listOf(it) }
}

/** A DATE or DATE-TIME. [zone] turns the clock time into a moment; it is null for a whole day. */
private class Stamp(val local: LocalDateTime, val zone: ((LocalDateTime) -> Instant)?) {
    val date: LocalDate get() = local.toLocalDate()
    val whole get() = zone == null
    val instant: Instant get() = zone?.invoke(local) ?: local.toInstant(ZoneOffset.UTC)
}

private val STAMP = Regex("""(\d{4})(\d{2})(\d{2})(?:T(\d{2})(\d{2})(\d{2})?(Z)?)?""")

private class Zones(val user: ZoneId, defined: List<Component>) {
    private val own = defined.associateBy { it.first("TZID")?.value?.trim().orEmpty() }
    private val found = HashMap<String, (LocalDateTime) -> Instant>()

    private fun of(zone: ZoneId): (LocalDateTime) -> Instant = { it.atZone(zone).toInstant() }

    /** A known name first, then what the file itself says about the zone, else the user's own zone. */
    fun named(id: String): (LocalDateTime) -> Instant = found.getOrPut(id) {
        known(id)?.let(::of) ?: own[id]?.let(::fromFile) ?: of(user)
    }

    private fun known(id: String): ZoneId? {
        fun zone(s: String) = runCatching { ZoneId.of(s) }.getOrNull()
        val name = id.trim().removeSurrounding("\"")
        zone(WINDOWS_ZONES[name] ?: name)?.let { return it }
        // "/mozilla.org/20070129_1/Europe/Berlin"
        val parts = name.split('/')
        return (3 downTo 2).firstNotNullOfOrNull { n -> if (parts.size > n) zone(parts.takeLast(n).joinToString("/")) else null }
    }

    private class Change(val start: LocalDateTime, val from: ZoneOffset, val to: ZoneOffset, val rule: Rule?, val extra: List<LocalDateTime>) {
        /** The last time this change happened at or before [t]. */
        fun before(t: LocalDateTime): LocalDateTime? {
            var best = (extra + start).filter { it <= t }.maxOrNull()
            if (rule != null && rule.freq == "YEARLY") for (year in t.year - 1..t.year) {
                if (year < start.year) continue
                val days = rule.days(start.toLocalDate(), (year - start.year).toLong())
                for (d in days) { val at = d.atTime(start.toLocalTime()); if (at <= t && at >= start && rule.allows(d, at.toInstant(from)) && (best == null || at > best)) best = at }
                // A rule that has ended still holds after its last time.
                if (rule.until != null && rule.until.date.year < t.year - 1) {
                    val last = rule.days(start.toLocalDate(), (rule.until.date.year - start.year).toLong()).lastOrNull()?.atTime(start.toLocalTime())
                    if (last != null && last <= t && last >= start && (best == null || last > best)) best = last
                }
            }
            return best
        }
    }

    private fun fromFile(zone: Component): ((LocalDateTime) -> Instant)? {
        fun offset(p: Property?) = p?.value?.trim()?.let { runCatching { ZoneOffset.of(it) }.getOrNull() }
        val changes = zone.parts.take(200).mapNotNull { c ->
            val start = c.first("DTSTART")?.let { stamp(it, it.value) }?.local ?: return@mapNotNull null
            val to = offset(c.first("TZOFFSETTO")) ?: return@mapNotNull null
            val extra = c.props.filter { it.name == "RDATE" }.flatMap { p -> p.value.split(',').take(500).mapNotNull { stamp(p, it)?.local } }.take(500)
            Change(start, offset(c.first("TZOFFSETFROM")) ?: to, to, c.first("RRULE")?.let { rule(it.value) { v -> stamp(null, v) } }, extra)
        }
        if (changes.isEmpty()) return null
        // Kept by year, so that many events do not work the same rules out again.
        val cache = HashMap<LocalDateTime, ZoneOffset>()
        return { t ->
            val offset = cache[t] ?: (changes.mapNotNull { c -> c.before(t)?.let { it to c.to } }.maxByOrNull { it.first }?.second ?: changes.minBy { it.start }.from)
                .also { if (cache.size < 50_000) cache[t] = it }
            t.toInstant(offset)
        }
    }

    fun stamp(p: Property?, value: String): Stamp? {
        val m = STAMP.matchEntire(value.trim()) ?: return null
        val g = m.groupValues
        return runCatching {
            val date = LocalDate.of(g[1].toInt(), g[2].toInt(), g[3].toInt())
            require(date.year in 1..9999)
            if (g[4].isEmpty()) return Stamp(date.atStartOfDay(), null)
            val time = date.atTime(g[4].toInt(), g[5].toInt(), minOf(g[6].ifEmpty { "0" }.toInt(), 59))
            val tzid = p?.param("TZID")
            Stamp(time, if (g[7] == "Z") of(ZoneOffset.UTC) else if (tzid != null) named(tzid) else of(user))
        }.getOrNull()
    }
}

/** The names Outlook and Windows use for common zones. */
private val WINDOWS_ZONES = """
Dateline Standard Time=Etc/GMT+12;Hawaiian Standard Time=Pacific/Honolulu;Alaskan Standard Time=America/Anchorage;Pacific Standard Time=America/Los_Angeles
US Mountain Standard Time=America/Phoenix;Mountain Standard Time=America/Denver;Central America Standard Time=America/Guatemala;Central Standard Time=America/Chicago
Central Standard Time (Mexico)=America/Mexico_City;Canada Central Standard Time=America/Regina;SA Pacific Standard Time=America/Bogota;Eastern Standard Time=America/New_York
US Eastern Standard Time=America/Indiana/Indianapolis;Atlantic Standard Time=America/Halifax;Newfoundland Standard Time=America/St_Johns;E. South America Standard Time=America/Sao_Paulo
Argentina Standard Time=America/Argentina/Buenos_Aires;SA Eastern Standard Time=America/Cayenne;Pacific SA Standard Time=America/Santiago;UTC=UTC
GMT Standard Time=Europe/London;Greenwich Standard Time=Atlantic/Reykjavik;W. Europe Standard Time=Europe/Berlin;Central Europe Standard Time=Europe/Budapest
Romance Standard Time=Europe/Paris;Central European Standard Time=Europe/Warsaw;W. Central Africa Standard Time=Africa/Lagos;GTB Standard Time=Europe/Bucharest
FLE Standard Time=Europe/Kyiv;E. Europe Standard Time=Europe/Chisinau;South Africa Standard Time=Africa/Johannesburg;Israel Standard Time=Asia/Jerusalem
Egypt Standard Time=Africa/Cairo;Turkey Standard Time=Europe/Istanbul;Russian Standard Time=Europe/Moscow;Arab Standard Time=Asia/Riyadh
Arabic Standard Time=Asia/Baghdad;E. Africa Standard Time=Africa/Nairobi;Iran Standard Time=Asia/Tehran;Arabian Standard Time=Asia/Dubai
Afghanistan Standard Time=Asia/Kabul;Pakistan Standard Time=Asia/Karachi;West Asia Standard Time=Asia/Tashkent;India Standard Time=Asia/Kolkata
Sri Lanka Standard Time=Asia/Colombo;Nepal Standard Time=Asia/Kathmandu;Bangladesh Standard Time=Asia/Dhaka;Central Asia Standard Time=Asia/Almaty
Myanmar Standard Time=Asia/Yangon;SE Asia Standard Time=Asia/Bangkok;China Standard Time=Asia/Shanghai;Singapore Standard Time=Asia/Singapore
Taipei Standard Time=Asia/Taipei;W. Australia Standard Time=Australia/Perth;Tokyo Standard Time=Asia/Tokyo;Korea Standard Time=Asia/Seoul
Cen. Australia Standard Time=Australia/Adelaide;AUS Central Standard Time=Australia/Darwin;E. Australia Standard Time=Australia/Brisbane;AUS Eastern Standard Time=Australia/Sydney
Tasmania Standard Time=Australia/Hobart;West Pacific Standard Time=Pacific/Port_Moresby;New Zealand Standard Time=Pacific/Auckland;Fiji Standard Time=Pacific/Fiji
""".split(';', '\n').filter { '=' in it }.associate { it.substringBefore('=').trim() to it.substringAfter('=').trim() }

// Repeating rules

private val WEEKDAYS = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")

private class Rule(
    val freq: String, val interval: Int, val count: Int?, val until: Stamp?, val byDay: List<Pair<Int, DayOfWeek>>,
    val byMonthDay: List<Int>, val byMonth: List<Int>, val bySetPos: List<Int>, val weekStart: DayOfWeek,
) {
    fun allows(date: LocalDate, at: Instant) = until == null || if (until.whole) date <= until.date else at <= until.instant

    /** The first day of period [k] after [start]. */
    fun periodStart(start: LocalDate, k: Long): LocalDate = when (freq) {
        "DAILY" -> start.plusDays(k * interval)
        "WEEKLY" -> start.with(TemporalAdjusters.previousOrSame(weekStart)).plusWeeks(k * interval)
        "MONTHLY" -> start.withDayOfMonth(1).plusMonths(k * interval)
        else -> start.withDayOfYear(1).plusYears(k * interval)
    }

    /** The first period that can reach [day]. */
    fun periodAt(start: LocalDate, day: LocalDate): Long {
        val unit = when (freq) { "DAILY" -> ChronoUnit.DAYS; "WEEKLY" -> ChronoUnit.WEEKS; "MONTHLY" -> ChronoUnit.MONTHS; else -> ChronoUnit.YEARS }
        return maxOf(0, unit.between(periodStart(start, 0), day) / interval - 1)
    }

    /** The days of period [k], in order. */
    fun days(start: LocalDate, k: Long): List<LocalDate> {
        val first = periodStart(start, k)
        fun monthFits(d: LocalDate) = byMonth.isEmpty() || d.monthValue in byMonth
        fun monthDayFits(d: LocalDate) = byMonthDay.isEmpty() || byMonthDay.any { d.dayOfMonth == if (it > 0) it else d.lengthOfMonth() + 1 + it }
        fun inMonth(m: YearMonth): List<LocalDate> = when {
            byMonthDay.isNotEmpty() -> byMonthDay.mapNotNull { n -> (if (n > 0) n else m.lengthOfMonth() + 1 + n).takeIf { m.isValidDay(it) }?.let(m::atDay) }
                .filter { d -> byDay.isEmpty() || byDay.any { (nth, w) -> d.dayOfWeek == w && (nth == 0 || nth == if (nth > 0) (d.dayOfMonth - 1) / 7 + 1 else -((m.lengthOfMonth() - d.dayOfMonth) / 7 + 1)) } }
            byDay.isNotEmpty() -> weekdays(m.atDay(1), m.atEndOfMonth())
            else -> if (m.isValidDay(start.dayOfMonth)) listOf(m.atDay(start.dayOfMonth)) else emptyList()
        }
        val days = when (freq) {
            "DAILY" -> listOf(first).filter { d -> monthFits(d) && monthDayFits(d) && (byDay.isEmpty() || byDay.any { it.second == d.dayOfWeek }) }
            "WEEKLY" -> (if (byDay.isEmpty()) listOf(start.dayOfWeek) else byDay.map { it.second })
                .map { first.plusDays(((it.value - weekStart.value + 7) % 7).toLong()) }.filter(::monthFits)
            "MONTHLY" -> if (monthFits(first)) inMonth(YearMonth.from(first)) else emptyList()
            else -> when {
                byMonth.isNotEmpty() -> byMonth.flatMap { inMonth(YearMonth.of(first.year, it)) }
                byMonthDay.isNotEmpty() -> (1..12).flatMap { inMonth(YearMonth.of(first.year, it)) }
                byDay.isNotEmpty() -> weekdays(first, first.withDayOfYear(first.lengthOfYear()))
                else -> YearMonth.of(first.year, start.monthValue).let { if (it.isValidDay(start.dayOfMonth)) listOf(it.atDay(start.dayOfMonth)) else emptyList() }
            }
        }.distinct().sorted()
        if (bySetPos.isEmpty()) return days
        return bySetPos.mapNotNull { days.getOrNull(if (it > 0) it - 1 else days.size + it) }.distinct().sorted()
    }

    /** The BYDAY days from [from] to [to], where "2MO" is the second Monday of that stretch and "-1FR" its last Friday. */
    private fun weekdays(from: LocalDate, to: LocalDate): List<LocalDate> = byDay.flatMap { (nth, w) ->
        val a = from.with(TemporalAdjusters.nextOrSame(w)); val z = to.with(TemporalAdjusters.previousOrSame(w))
        when {
            nth == 0 -> generateSequence(a) { it.plusWeeks(1) }.takeWhile { it <= to }.toList()
            else -> listOf(if (nth > 0) a.plusWeeks(nth - 1L) else z.plusWeeks(nth + 1L)).filter { it in from..to }
        }
    }
}

/** Null for a rule this reader cannot follow: then only the first time is shown. */
private fun rule(value: String, stamp: (String) -> Stamp?): Rule? {
    val parts = value.take(2000).uppercase().split(';').filter { '=' in it }.associate { it.substringBefore('=').trim() to it.substringAfter('=').trim() }
    val freq = parts["FREQ"]?.takeIf { it in listOf("DAILY", "WEEKLY", "MONTHLY", "YEARLY") } ?: return null
    if ("BYWEEKNO" in parts || "BYYEARDAY" in parts) return null
    fun numbers(name: String, range: IntRange) = parts[name]?.split(',')?.mapNotNull { it.trim().toIntOrNull() }?.filter { it != 0 && it in range }?.distinct()
    val byDay = parts["BYDAY"]?.split(',')?.mapNotNull { d ->
        val t = d.trim(); val w = WEEKDAYS.indexOf(t.takeLast(2))
        val nth = t.dropLast(2).removePrefix("+").let { if (it.isEmpty()) 0 else it.toIntOrNull() }
        if (w < 0 || nth == null || nth !in -53..53) null else nth to DayOfWeek.of(w + 1)
    }?.distinct().orEmpty()
    val byMonthDay = numbers("BYMONTHDAY", -31..31).orEmpty(); val byMonth = numbers("BYMONTH", 1..12).orEmpty()
    // A part with nothing usable in it would otherwise repeat far more often than meant.
    if (("BYDAY" in parts && byDay.isEmpty()) || ("BYMONTHDAY" in parts && byMonthDay.isEmpty()) || ("BYMONTH" in parts && byMonth.isEmpty())) return null
    return Rule(
        freq, parts["INTERVAL"]?.toIntOrNull()?.coerceIn(1, 10_000) ?: 1, parts["COUNT"]?.toIntOrNull()?.coerceAtLeast(1), parts["UNTIL"]?.let(stamp),
        byDay, byMonthDay, byMonth, numbers("BYSETPOS", -366..366).orEmpty(), DayOfWeek.of(WEEKDAYS.indexOf(parts["WKST"]).coerceAtLeast(0) + 1),
    )
}

// Events

/** How long an event is: whole days on the calendar, then exact seconds. */
private class Length(val days: Long, val seconds: Long)

private fun duration(s: String): Length? {
    val m = Regex("""\+?P(?:(\d{1,6})W)?(?:(\d{1,6})D)?(?:T(?:(\d{1,9})H)?(?:(\d{1,9})M)?(?:(\d{1,9})S)?)?""").matchEntire(s.trim()) ?: return null
    val (w, d, h, min, sec) = m.destructured
    fun n(x: String) = x.toLongOrNull() ?: 0
    return Length(minOf(n(w) * 7 + n(d), 3660), minOf(n(h) * 3600 + n(min) * 60 + n(sec), 3660L * 86400))
}

/** The times that are taken out of a series: exact moments, or whole days. */
private class Gone {
    private val moments = HashSet<Instant>(); private val days = HashSet<LocalDate>()
    fun add(s: Stamp) { if (s.whole) days += s.date else moments += s.instant }
    fun has(s: Stamp) = s.date in days || !s.whole && s.instant in moments
}

private fun email(p: Property) = p.value.trim().let { if (it.startsWith("mailto:", true)) it.drop(7) else p.param("EMAIL") ?: "" }.trim().takeIf { '@' in it }?.take(200)

private fun clock(t: LocalTime) = "%02d:%02d".format(Locale.ROOT, t.hour, t.minute)

/**
 * Every event that touches a day from [from] to [to], seen in [zone], in order of start. Cancelled events are left out,
 * and declined ones: those where the user ([mine], and the calendar's own address if it names one) said no.
 * Broken events are skipped. Text over 32 million characters is refused with [IllegalArgumentException].
 */
fun readCalendar(text: String, from: LocalDate, to: LocalDate, zone: ZoneId, mine: Set<String> = emptySet()): List<FileEvent> {
    require(text.length <= MAX_TEXT) { "This calendar file is too large." }
    if (to < from) return emptyList()
    val all = components(text)
    val zones = Zones(zone, all.filter { it.type == "VTIMEZONE" })
    val me = mine.mapTo(HashSet()) { it.trim().lowercase() }
    for (c in all) if (c.type == "VCALENDAR") c.first("X-WR-CALNAME")?.value?.trim()?.lowercase()?.let { if ('@' in it) me += it }
    val events = all.filter { it.type == "VEVENT" }
    fun uid(e: Component) = e.first("UID")?.let { unescape(it.value).trim().take(500) }.orEmpty()

    // A changed time of a series replaces the time the rule gives.
    val changed = HashMap<String, Gone>()
    for (e in events) {
        val id = e.first("RECURRENCE-ID") ?: continue
        val at = zones.stamp(id, id.value) ?: continue
        changed.getOrPut(uid(e)) { Gone() }.add(at)
    }

    val out = ArrayList<FileEvent>()
    var steps = 0
    fun read(e: Component) {
        if (e.first("STATUS")?.value?.trim().equals("CANCELLED", true)) return
        val guests = e.props.filter { it.name == "ATTENDEE" }.take(200)
        if (guests.any { it.param("PARTSTAT").equals("DECLINED", true) && email(it)?.lowercase() in me }) return
        val startLine = e.first("DTSTART") ?: return
        val start = zones.stamp(startLine, startLine.value) ?: return
        val endStamp = e.first("DTEND")?.let { zones.stamp(it, it.value) }
        val length = when {
            endStamp != null && start.whole -> Length(ChronoUnit.DAYS.between(start.date, endStamp.date).coerceIn(1, 3660), 0)
            endStamp != null -> Length(0, ChronoUnit.SECONDS.between(start.instant, endStamp.instant).coerceIn(0, 3660L * 86400))
            else -> e.first("DURATION")?.let { duration(it.value) } ?: Length(if (start.whole) 1 else 0, 0)
        }
        fun words(name: String, max: Int) = e.first(name)?.let { unescape(it.value).trim().take(max) }.orEmpty()
        val title = words("SUMMARY", 500); val place = words("LOCATION", 500); val description = words("DESCRIPTION", 8000)
        val emails = if (guests.isEmpty()) emptyList() else (e.props.filter { it.name == "ORGANIZER" }.take(1) + guests).mapNotNull(::email).distinctBy { it.lowercase() }
        val id = uid(e).ifEmpty { "no-uid-" + (title + startLine.value).hashCode().toString(36) }

        fun emit(at: Stamp, own: Length = length) {
            if (out.size >= MAX_EVENTS) return
            val first: LocalDate; val last: LocalDate; val begin: Instant; val finish: Instant
            var time = ""; var endTime = ""
            if (at.whole) {
                val after = at.date.plusDays(maxOf(1, own.days + own.seconds / 86400))
                first = at.date; last = after.minusDays(1); begin = at.instant; finish = after.atStartOfDay(ZoneOffset.UTC).toInstant()
            } else {
                begin = at.instant
                finish = maxOf(begin, Stamp(at.local.plusDays(own.days), at.zone).instant.plusSeconds(own.seconds))
                val a = begin.atZone(zone); val b = finish.atZone(zone)
                first = a.toLocalDate()
                // An event that ends at midnight does not touch the next day.
                last = maxOf(first, if (b.toLocalTime() == LocalTime.MIDNIGHT) b.toLocalDate().minusDays(1) else b.toLocalDate())
                time = clock(a.toLocalTime()); endTime = clock(b.toLocalTime())
            }
            if (first <= to && last >= from) out += FileEvent(id, title, first, last, time, endTime, place, emails, begin.toEpochMilli(), finish.toEpochMilli(), description)
        }

        if (e.first("RECURRENCE-ID") != null) { emit(start); return }
        val gone = Gone()
        for (p in e.props) if (p.name == "EXDATE") for (v in p.value.split(',').take(5000)) zones.stamp(p, v)?.let(gone::add)
        val replaced = changed[uid(e)]
        val seen = HashSet<LocalDateTime>()
        fun occur(at: Stamp) {
            if (seen.add(at.local) && !gone.has(at) && replaced?.has(at) != true) emit(at)
        }

        val rule = e.first("RRULE")?.let { rule(it.value) { v -> zones.stamp(startLine, v) } }
        occur(start)
        if (rule != null) {
            // Instance days may differ by a zone from the days asked for.
            val stop = if (to.year < 9999) to.plusDays(2) else to
            val spanDays = length.days + length.seconds / 86400 + 3
            var k = if (rule.count == null && from.year > 0) rule.periodAt(start.date, from.minusDays(spanDays)) else 0L
            var left = (rule.count ?: Int.MAX_VALUE) - 1
            var own = 0
            loop@ while (left > 0 && own < MAX_STEPS && steps < MAX_ALL_STEPS && out.size < MAX_EVENTS) {
                val period = rule.periodStart(start.date, k)
                if (period > stop || period.year > 9999) break
                val days = rule.days(start.date, k++)
                own += 1 + days.size; steps += 1 + days.size
                for (day in days) {
                    if (day <= start.date) continue
                    val at = Stamp(day.atTime(start.local.toLocalTime()), start.zone)
                    if (day > stop || rule.until != null && !rule.allows(day, at.instant)) break@loop
                    if (left-- <= 0) break@loop
                    if (day >= from.minusDays(spanDays)) occur(at)
                }
            }
        }
        for (p in e.props) if (p.name == "RDATE") for (v in p.value.split(',').take(5000)) {
            val at = zones.stamp(p, v.substringBefore('/')) ?: continue
            occur(at)
        }
    }
    for (e in events) {
        if (out.size >= MAX_EVENTS) break
        try { read(e) } catch (_: RuntimeException) {} // A broken event is skipped.
    }
    return out.sortedWith(compareBy<FileEvent> { it.start }.thenBy { it.time }.thenBy { it.title })
}

// Writing

/** One thing to put in a calendar. [time] is "18:30", or empty for a whole day; [rule] is an RRULE, or empty. */
class CalendarItem(val key: String, val title: String, val day: LocalDate, val time: String, val place: String, val description: String, val rule: String)

private val UTC_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", Locale.ROOT).withZone(ZoneOffset.UTC)
private val DAY = DateTimeFormatter.BASIC_ISO_DATE

/** An .ics file for Google Calendar, Outlook and Apple Calendar. Clock times are meant in [zone] and written in UTC. */
fun writeCalendar(items: List<CalendarItem>, zone: ZoneId, stamp: Instant): String = buildString {
    folded("BEGIN:VCALENDAR"); folded("VERSION:2.0"); folded("PRODID:-//Social Link//Desktop//EN"); folded("CALSCALE:GREGORIAN"); folded("METHOD:PUBLISH")
    for (i in items) {
        folded("BEGIN:VEVENT")
        folded("UID:" + escape(i.key + "@sociallink"))
        folded("DTSTAMP:" + UTC_STAMP.format(stamp))
        val time = i.time.takeIf { it.isNotEmpty() }?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        if (time == null) {
            folded("DTSTART;VALUE=DATE:" + DAY.format(i.day))
            folded("DTEND;VALUE=DATE:" + DAY.format(i.day.plusDays(1)))
            folded("TRANSP:TRANSPARENT")
        } else {
            val start = i.day.atTime(time).atZone(zone).toInstant()
            folded("DTSTART:" + UTC_STAMP.format(start))
            folded("DTEND:" + UTC_STAMP.format(start.plusSeconds(3600)))
        }
        val rule = i.rule.removePrefix("RRULE:").filter { it.isLetterOrDigit() || it in "=;,+-" }
        if (rule.isNotEmpty()) folded("RRULE:$rule")
        folded("SUMMARY:" + escape(i.title))
        if (i.place.isNotEmpty()) folded("LOCATION:" + escape(i.place))
        if (i.description.isNotEmpty()) folded("DESCRIPTION:" + escape(i.description))
        folded("END:VEVENT")
    }
    folded("END:VCALENDAR")
}
