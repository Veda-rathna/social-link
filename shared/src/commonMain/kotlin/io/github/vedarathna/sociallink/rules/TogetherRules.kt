package io.github.vedarathna.sociallink.rules

import io.github.vedarathna.sociallink.data.Contact
import io.github.vedarathna.sociallink.data.SAMPLE
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.data.edit
import io.github.vedarathna.sociallink.data.bool
import io.github.vedarathna.sociallink.data.long
import io.github.vedarathna.sociallink.data.str
import io.github.vedarathna.sociallink.time.plusDays
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

// What Social Link writes into the folder it shares with Lifora, and what it does with Lifora's wishes. See docs/together/FORMAT.md.

/** The connection, as it is saved with the person's own data. [mine] and [theirs] are the two files in Google Drive. */
class Connection(val json: JsonObject) {
    val pair = json.str("pair")
    val mine = json.str("mine")
    val theirs = json.str("theirs")
    val on = json.str("state") == "on"
    /** The other app was told that the connection has ended. */
    val told = json.bool("told")
    val birthdays = json.str("birthdays") != "false"
    val reminders = json.str("reminders") != "false"
    val events = json.str("events") != "false"
    companion object { const val ID = "together" }
}

private const val DAY = 86_400_000L

/** Social Link's file. Everything in it is a copy of the person's own data, so it can be written again at any time. */
fun socialLinkFile(s: Snapshot, c: Connection, test: Boolean, basis: Int, written: String, today: LocalDate, now: Long, theirs: LiforaFile?): JsonObject {
    val head = obj("format" to TOGETHER_FORMAT, "version" to TOGETHER_VERSION, "app" to "social-link", "pair" to c.pair, "state" to if (c.on) "on" else "off", "basis" to basis, "written" to written, "test" to true.takeIf { test })
    if (!c.on) return head
    fun own(id: String) = id.length <= MAX_ID && (test || !id.startsWith(SAMPLE))
    val people = s.contacts.filter { own(it.id) && it.name.isNotBlank() }.sortedBy { it.id }.take(MAX_PEOPLE)
    val known = people.mapTo(HashSet()) { it.id }
    val meetings = s.events.filter { e -> own(e.id) && e.date != null && e.title.isNotBlank() && e.people.any { it in known } }.sortedBy { it.id }
    val reminders = meetings.filter { it.reminder && (it.status.isEmpty() || it.date!! >= today.plusDays(-30)) }
    val events = meetings.filter { !it.reminder && it.status != "skipped" && it.date!! in today.plusDays(-30)..today.plusDays(180) }
    val joined = s.joined.associate { it.str("from") to it.str("to") }
    /** Who a person was joined into, past any sample person in between, who must not be named. */
    fun end(id: String): String { var p = id; repeat(20) { if (own(p)) return p; p = joined[p] ?: return p }; return p }
    return head.edit(
        "people" to people.map { p -> obj("id" to p.id, "name" to p.name.trim().take(MAX_NAME), "nick" to p.nick.trim().take(MAX_NAME).ifEmpty { null }, "birthday" to if (c.birthdays) p.birthday?.let(::birthdayText) else null) },
        "joined" to s.joined.filter { it.age("at", now) < 365 && own(it.str("from")) && own(end(it.str("to"))) }.sortedBy { it.str("id") }.map { obj("from" to it.str("from"), "to" to end(it.str("to"))) },
        "reminders" to if (!c.reminders) null else reminders.take(MAX_LIST).map { e -> obj("id" to e.id, "title" to e.title.trim().take(MAX_NAME), "people" to e.people.filter { it in known }, "date" to e.date, "time" to e.time.ifEmpty { null }, "done" to e.status.isNotEmpty()) },
        "events" to if (!c.events) null else events.take(MAX_LIST).map { e -> obj("id" to e.id, "title" to e.title.trim().take(MAX_NAME), "people" to e.people.filter { it in known }, "date" to e.date, "time" to e.time.ifEmpty { null }, "place" to e.place.trim().take(MAX_NAME).ifEmpty { null }) },
        "requests" to s.requests.sortedWith(compareBy({ it.str("at") }, { it.str("id") })).map { r -> obj("id" to r.str("id"), "at" to r.str("at"), "do" to r.str("do"), "of" to r.str("of"), "date" to r["date"], "person" to r["person"]) },
        // An answer stays until Lifora has taken the request away.
        "answers" to s.carried.filter { d -> theirs?.requests?.any { it.id == d.str("req") } == true }.sortedBy { it.str("req") }.map { obj("id" to it.str("req"), "ok" to it.bool("ok"), "why" to it.str("why").ifEmpty { null }) },
    )
}

private fun obj(vararg f: Pair<String, Any?>) = JsonObject(emptyMap()).edit(*f)
private fun JsonObject.age(k: String, now: Long) = (now - (long(k) ?: 0)) / DAY

/** The app keeps birthdays without a year in 1900 or 1896. Those years must not leave it. */
fun birthdayText(d: LocalDate): String = if (d.year == 1900 || d.year == 1896) "--" + d.toString().takeLast(5) else d.toString()

/** Makes the file small enough: places go first, then events that are over. */
fun fitting(file: JsonObject, today: LocalDate): JsonObject {
    fun JsonObject.fits() = toString().encodeToByteArray().size <= TOGETHER_MAX
    if (file.fits()) return file
    val events = (file["events"] as? JsonArray).orEmpty().map { (it as JsonObject).edit("place" to null) }
    return file.edit("events" to events.takeIf { "events" in file }).takeIf { it.fits() } ?: file.edit("events" to events.filter { it.str("date") >= today.toString() }.takeIf { "events" in file })
}

/** True when the files say the same. Two devices would otherwise write in turns for ever. */
fun sameFile(a: JsonObject, b: JsonObject) = a - setOf("basis", "written") == b - setOf("basis", "written")

/** Records to save and to delete. */
class Changes(val save: List<JsonObject>, val delete: List<String>, /** Why something the user did was not carried out. */ val refused: List<String> = emptyList()) { val any get() = save.isNotEmpty() || delete.isNotEmpty() }

/**
 * Does what Lifora asked for, each request only once, and clears the user's own requests that Lifora has answered.
 * The id of what is added comes from the request, so that two devices doing the same at once add it only once.
 */
fun carryOut(s: Snapshot, c: Connection, f: LiforaFile, now: Long): Changes {
    val done = s.carried.mapTo(HashSet()) { it.str("req") }
    val edited = LinkedHashMap<String, JsonObject>()
    val notes = ArrayList<JsonObject>()
    for (r in f.requests) {
        if (!done.add(r.id)) continue
        val e = s.event(r.of)?.takeIf { it.reminder }
        val why = when {
            r.verb != "tick" && r.verb != "untick" -> "unknown"
            !c.reminders -> "off"
            e == null -> "gone"
            e.date?.toString().orEmpty() != r.date -> "moved"
            else -> { val j = edited[e.id] ?: e.json; val status = if (r.verb == "tick") "met" else ""; if (j.str("status") != status) edited[e.id] = j.edit("status" to status); "" }
        }
        notes += obj("id" to "td_" + r.id, "kind" to "tdone", "req" to r.id, "ok" to why.isEmpty(), "why" to why.ifEmpty { null }, "at" to now)
    }
    val answers = f.answers.associateBy { it.id }
    val answered = s.requests.filter { it.str("id") in answers }
    val asked = f.requests.mapTo(HashSet()) { it.id }
    val old = s.carried.filter { it.str("req") !in asked && it.age("at", now) > 90 }.map { it.str("id") } + s.joined.filter { it.age("at", now) > 365 }.map { it.str("id") }
    return Changes(edited.values + notes, answered.map { it.str("id") } + old, answered.mapNotNull { r -> answers.getValue(r.str("id")).takeIf { !it.ok }?.why?.ifEmpty { "unknown" } })
}

/** What the screens show of Lifora: its file, with what the user did here and Lifora has not answered yet. */
class LiforaView(private val file: LiforaFile, s: Snapshot) {
    private val waiting = s.requests.sortedWith(compareBy({ it.str("at") }, { it.str("id") }))
    private val ticks = waiting.filter { it.str("do") == "tick" || it.str("do") == "untick" }.associate { it.str("of") to (it.str("do") == "tick") }
    /** Key in Lifora to person. "" = the link is being taken away. */
    private val links = waiting.filter { it.str("do") == "match" || it.str("do") == "unmatch" }.associate { it.str("of") to if (it.str("do") == "match") it.str("person") else "" }
    private val joined = s.joined.associate { it.str("from") to it.str("to") }
    private fun now(id: String): String { var p = id; repeat(20) { p = joined[p] ?: return p }; return p }

    /** True when Lifora shares how much is owed. */
    val sharesMoney get() = file.owed != null
    fun owed(person: String): List<LiforaOwed> = file.owed.orEmpty().filter { now(links[it.id] ?: it.person) == person }
    /** Open tasks, and those ticked here until Lifora has ticked them too. */
    fun tasks(person: String): List<LiforaTask> = file.tasks.orEmpty().filter { t -> !t.done && t.people.any { now(it) == person } }.sortedWith(compareBy({ it.date ?: LocalDate(9999, 12, 31) }, { it.time }, { it.title }))
    fun ticked(t: LiforaTask): Boolean = ticks[t.id] ?: t.done
    fun waits(t: LiforaTask): Boolean = t.id in ticks
    /** People in Lifora who belong to nobody here yet. */
    val open: List<LiforaName> = file.names.orEmpty().filter { links[it.key].isNullOrEmpty() }.sortedBy { it.name.lowercase() }
}

/** The one person here who is surely meant by each name: the same name, and only one with it on both sides. */
fun sameNames(names: List<LiforaName>, people: List<Contact>): Map<String, Contact> {
    val here = people.groupBy { plainLetters(it.name) }
    return names.groupBy { plainLetters(it.name) }.mapNotNull { (n, l) -> val p = here[n]?.singleOrNull(); if (n.isEmpty() || p == null || l.size != 1) null else l[0].key to p }.toMap()
}

/** A name without regard to capitals, accents and extra spaces. */
internal fun plainLetters(s: String): String = s.trim().lowercase().split(Regex("\\s+")).joinToString(" ").map { c ->
    when (c) { in "àáâãäåā" -> 'a'; in "çćč" -> 'c'; in "èéêëēę" -> 'e'; in "ìíîïī" -> 'i'; in "ñń" -> 'n'; in "òóôõöøō" -> 'o'; in "śš" -> 's'; in "ùúûüū" -> 'u'; in "ýÿ" -> 'y'; in "źżž" -> 'z'; else -> c }
}.filter { it !in '\u0300'..'\u036F' }.joinToString("")
