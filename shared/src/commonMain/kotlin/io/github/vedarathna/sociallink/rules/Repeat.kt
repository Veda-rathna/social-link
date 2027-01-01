package io.github.vedarathna.sociallink.rules

import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.time.*
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonObject

// Repeating events. Every time is an event of its own, so that it can be answered, moved or deleted by itself.
// The rule behind them (kind "series") adds new ones as the days pass.

val REPEATS = listOf("weekly", "monthly", "yearly")

/** The id of the rule for the events whose "series" is [series]. */
fun seriesId(series: String) = "sr_$series"

/** The [n]th time after [start], always counted from there: monthly from 31 January gives 28 February and then 31 March. */
private fun nth(start: LocalDate, every: String, n: Int) = when (every) { "yearly" -> start.plusYears(n); "monthly" -> start.plusMonths(n); else -> start.plusWeeks(n) }

/** How far ahead times are added. */
private fun horizon(today: LocalDate, every: String) = when (every) { "yearly" -> today.plusYears(3); "monthly" -> today.plusMonths(12); else -> today.plusWeeks(12) }

/** What a new time takes over from the one before. */
private fun template(e: JsonObject) = e.edit("id" to null, "kind" to null, "date" to null, "status" to null, "series" to null, "updated" to null)

/**
 * The rule for [first], which starts on [start], and its coming times. The ids are made from the rule and the day,
 * so two phones that add the same time make one event and not two.
 */
fun newSeries(first: JsonObject, every: String, start: LocalDate, today: LocalDate): List<JsonObject> {
    val key = first.str("id")
    val rule = Series(JsonObject(emptyMap()).edit("id" to seriesId(key), "kind" to "series", "every" to every, "start" to start, "through" to start, "event" to template(first).edit("repeat" to every)))
    return more(rule, today, past = start)
}

/** The times of [rule] up to the horizon that were not worked out yet, then the rule itself with the new last day. Those before [past] are left out. */
private fun more(rule: Series, today: LocalDate, past: LocalDate = today): List<JsonObject> {
    val start = rule.start ?: return emptyList()
    val through = rule.through ?: start
    val end = maxOf(horizon(today, rule.every), horizon(start, rule.every))
    if (rule.ended || rule.every !in REPEATS) return emptyList()
    val key = rule.id.removePrefix("sr_")
    val days = generateSequence(1) { it + 1 }.map { nth(start, rule.every, it) }.takeWhile { it <= end }.filter { it > through }.toList()
    if (days.isEmpty()) return emptyList()
    return days.filter { it >= past }.map { d -> rule.event.edit("id" to "${key}_$d", "kind" to "event", "date" to d, "series" to key) } + rule.with("through" to days.last())
}

/** What to save so that every repeating event goes on. Empty when nothing has to be added. */
fun topUp(s: Snapshot, today: LocalDate): List<JsonObject> {
    val known = s.series.map { it.id }.toSet()
    // Events from before there were rules: while times are still ahead, the last one says how it goes on. One that is over stays over.
    val old = s.events.filter { it.series.isNotEmpty() && it.repeat in REPEATS && seriesId(it.series) !in known && it.date != null }.groupBy { it.series }.mapNotNull { (key, list) ->
        val last = list.last()
        if (last.date!! < today) return@mapNotNull null
        Series(JsonObject(emptyMap()).edit("id" to seriesId(key), "kind" to "series", "every" to last.repeat, "start" to list.first().date, "through" to last.date, "event" to template(last.json)))
    }
    return s.series.flatMap { more(it, today) } + old.flatMap { rule -> more(rule, today).ifEmpty { listOf(rule.json) } }
}
