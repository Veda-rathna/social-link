package io.github.vedarathna.sociallink.rules

import io.github.vedarathna.sociallink.data.AppJson
import io.github.vedarathna.sociallink.data.str
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

// What Lifora writes into the folder both apps share, see docs/together/FORMAT.md. It is read like a file from a stranger.

const val TOGETHER_FORMAT = "social-link-lifora"
const val TOGETHER_VERSION = 1
/** No file may be larger, in bytes. */
const val TOGETHER_MAX = 2_000_000
internal const val MAX_PEOPLE = 5_000
internal const val MAX_LIST = 2_000
internal const val MAX_NAME = 200
internal const val MAX_ID = 120

/** A task in Lifora about one or more people. [tick] is false when Lifora has to ask something before it is done. */
class LiforaTask(val id: String, val title: String, val people: List<String>, val date: LocalDate?, val time: String, val done: Boolean, val tick: Boolean)
/** Money lent to or borrowed from someone. [balance] is a plain number as text: above zero they owe the user. */
class LiforaOwed(val id: String, val name: String, val person: String, val balance: String, val currency: String, val due: LocalDate?, val last: List<LiforaEntry>)
/** [kind] is lent, repaid, borrowed or paid. */
class LiforaEntry(val date: LocalDate, val kind: String, val amount: String, val note: String)
/** Someone Lifora knows who is not linked to a person here yet. */
class LiforaName(val key: String, val name: String)
class AppRequest(val id: String, val at: String, val verb: String, val of: String, val date: String)
class AppAnswer(val id: String, val ok: Boolean, val why: String)

enum class TieState { NEW, ON, OFF }

/** A list that is null is not shared. An empty one is shared, and there is nothing in it. */
class LiforaFile(
    val state: TieState, val written: String, val tasks: List<LiforaTask>?, val owed: List<LiforaOwed>?, val names: List<LiforaName>?,
    val requests: List<AppRequest>, val answers: List<AppAnswer>,
)

sealed interface LiforaRead {
    class Good(val file: LiforaFile) : LiforaRead
    /** Not a file this app can trust. What was there before stays. */
    data object Bad : LiforaRead
    /** Made by a newer Lifora, this app has to be updated first. */
    data object Newer : LiforaRead
}

/** [pair] is the connection the file must belong to. Test versions and normal ones never read each other's files. */
fun readLifora(text: String, pair: String, test: Boolean): LiforaRead {
    if (text.length > TOGETHER_MAX) return LiforaRead.Bad
    val o = runCatching { AppJson.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return LiforaRead.Bad
    if (o.str("format") != TOGETHER_FORMAT || o.str("app") != "lifora" || o.str("pair") != pair || pair.isEmpty() || o.flag("test") != test) return LiforaRead.Bad
    val version = (o["version"] as? JsonPrimitive)?.longOrNull ?: return LiforaRead.Bad
    if (version > TOGETHER_VERSION) return LiforaRead.Newer
    // A cut list would look as if the rest had been deleted.
    if (listOf("tasks", "owed", "names", "requests", "answers").any { ((o[it] as? JsonArray)?.size ?: 0) > MAX_LIST }) return LiforaRead.Bad
    val state = when (o.str("state")) { "new" -> TieState.NEW; "on" -> TieState.ON; "off" -> TieState.OFF; else -> return LiforaRead.Bad }
    return LiforaRead.Good(LiforaFile(
        state, o.line("written", 40),
        o.items("tasks") { t -> LiforaTask(t.id("id") ?: return@items null, t.name("title") ?: return@items null, t.ids("people").ifEmpty { return@items null }, t.date("date"), t.time("time"), t.flag("done"), t.flag("tick")) },
        o.items("owed") { m ->
            LiforaOwed(m.id("id") ?: return@items null, m.name("name") ?: return@items null, m.id("person").orEmpty(), m.amount("balance") ?: return@items null,
                m.str("currency").takeIf { Regex("[A-Z]{3}").matches(it) } ?: return@items null, m.date("due"),
                m.items("last", 5) { e -> LiforaEntry(e.date("date") ?: return@items null, e.str("kind").takeIf { it in KINDS } ?: return@items null, e.amount("amount") ?: return@items null, e.line("note", MAX_NAME)) }.orEmpty())
        },
        o.items("names") { n -> LiforaName(n.id("key") ?: return@items null, n.name("name") ?: return@items null) }?.distinctBy { it.key },
        o.items("requests") { r -> AppRequest(r.id("id") ?: return@items null, r.line("at", 40), r.line("do", 20), r.id("of").orEmpty(), r.line("date", 10)) }.orEmpty().sortedWith(compareBy({ it.at }, { it.id })),
        o.items("answers") { a -> AppAnswer(a.id("id") ?: return@items null, a.flag("ok"), a.line("why", 20)) }.orEmpty(),
    ))
}

private val KINDS = setOf("lent", "repaid", "borrowed", "paid")
private fun JsonObject.flag(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull == true
/** One line of text: nothing in it can break the layout or pretend to be something else. */
private fun JsonObject.line(k: String, max: Int): String = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull.orEmpty()
    .map { if (it.isISOControl() || it in HIDDEN) ' ' else it }.joinToString("").trim().take(max)
/** Signs that turn the direction of writing around or break a line. */
private val HIDDEN = ('\u202A'..'\u202E') + ('\u2066'..'\u2069') + '\u2028' + '\u2029'
private fun JsonObject.name(k: String) = line(k, MAX_NAME).ifEmpty { null }
private fun JsonObject.id(k: String) = str(k).takeIf { it.length in 1..MAX_ID && it.none { c -> c.isISOControl() } }
private fun JsonObject.ids(k: String) = (this[k] as? JsonArray).orEmpty().take(MAX_LIST).mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf { s -> s.length in 1..MAX_ID } }.distinct()
private fun JsonObject.date(k: String): LocalDate? = runCatching { LocalDate.parse(str(k)) }.getOrNull()
private fun JsonObject.time(k: String) = str(k).takeIf { Regex("([01]\\d|2[0-3]):[0-5]\\d").matches(it) }.orEmpty()
private fun JsonObject.amount(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { Regex("-?\\d{1,15}(\\.\\d{1,6})?").matches(it) }
private inline fun <T> JsonObject.items(k: String, max: Int = MAX_LIST, read: (JsonObject) -> T?): List<T>? = (this[k] as? JsonArray)?.let { a -> val out = ArrayList<T>(); for (e in a) { if (out.size >= max) break; (e as? JsonObject)?.let(read)?.let { out += it } }; out }

/** "-1234.5" and "INR" to "₹1,234.50", without the minus. Whole numbers stay whole. */
fun money(amount: String, currency: String): String {
    val n = amount.removePrefix("-")
    val whole = n.substringBefore('.').trimStart('0').ifEmpty { "0" }
    val part = n.substringAfter('.', "").trimEnd('0')
    // India groups by two after the first thousand: 1,50,000.
    val head = whole.dropLast(3); val tail = whole.takeLast(3)
    val step = if (currency == "INR") 2 else 3
    val grouped = if (head.isEmpty()) tail else head.reversed().chunked(step).joinToString(",").reversed() + "," + tail
    val number = if (part.isEmpty()) grouped else grouped + "." + part.padEnd(2, '0')
    val sign = mapOf("INR" to "₹", "USD" to "$", "EUR" to "€", "GBP" to "£", "JPY" to "¥")[currency]
    return if (sign != null) sign + number else "$currency $number"
}
fun isZero(amount: String) = amount.none { it in '1'..'9' }
