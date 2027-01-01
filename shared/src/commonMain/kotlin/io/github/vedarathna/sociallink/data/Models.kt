package io.github.vedarathna.sociallink.data

import io.github.vedarathna.sociallink.time.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.datetime.LocalDate

val AppJson = Json { ignoreUnknownKeys = true; isLenient = true }

/** Turns plain Kotlin values into JSON, so records can be edited with `item.with("name" to "Arun")`. */
fun toJson(v: Any?): JsonElement = when (v) {
    null -> JsonNull
    is JsonElement -> v
    is String -> JsonPrimitive(v)
    is Number -> JsonPrimitive(v)
    is Boolean -> JsonPrimitive(v)
    is LocalDate -> JsonPrimitive(v.toString())
    is Map<*, *> -> JsonObject(v.entries.associate { it.key.toString() to toJson(it.value) })
    is Iterable<*> -> JsonArray(v.map(::toJson))
    else -> error("Cannot store ${v::class}")
}

fun JsonObject.str(k: String): String = (this[k] as? JsonPrimitive)?.contentOrNull ?: ""
fun JsonObject.long(k: String): Long? = (this[k] as? JsonPrimitive)?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }
fun JsonObject.bool(k: String): Boolean = when (val s = str(k)) { "", "false", "0" -> false; else -> s.isNotEmpty() }
fun JsonObject.strings(k: String): List<String> = (this[k] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()
fun JsonObject.ints(k: String): List<Int> = strings(k).mapNotNull { it.toDoubleOrNull()?.toInt() }

/** "2026-12-22" to a date, or null for anything else. */
fun parseDate(s: String?): LocalDate? = if (s.isNullOrEmpty()) null else runCatching {
    val (y, m, d) = s.split("-").map { it.toInt() }
    if (m == 2 && d == 29 && !isLeapYear(y)) LocalDate(y, 3, 1) else LocalDate(y, m, d)
}.getOrNull()

/**
 * One record. [json] is the full record, including fields this app does not know,
 * so saving from the phone never erases something a newer version added on another phone.
 */
sealed class Item(val json: JsonObject) {
    val id: String = json.str("id")
    val kind: String get() = json.str("kind")
    override fun equals(other: Any?) = other is Item && other.json == json
    override fun hashCode() = id.hashCode()

    /** The same record with some fields changed. A null value removes the field. */
    fun with(vararg fields: Pair<String, Any?>): JsonObject = json.edit(*fields)
}

fun JsonObject.edit(vararg fields: Pair<String, Any?>): JsonObject {
    val m = toMutableMap()
    for ((k, v) in fields) if (v == null) m.remove(k) else m[k] = toJson(v)
    return JsonObject(m)
}

/** A new record. Ids are made on the phone, so the same record on two phones cannot become a duplicate. */
fun newItem(kind: String, prefix: String, vararg fields: Pair<String, Any?>): JsonObject =
    JsonObject(emptyMap()).edit("id" to newId(prefix), "kind" to kind, *fields)

fun newId(prefix: String): String =
    prefix + "_" + nowMillis().toString(36) + (1..5).map { "0123456789abcdefghijklmnopqrstuvwxyz".random() }.joinToString("")

/** When a record was made. Its id starts with it. */
fun madeAt(id: String): kotlinx.datetime.LocalDateTime? {
    val millis = Regex("[a-z]+_([0-9a-z]{8})[0-9a-z]{4,6}").matchEntire(id)?.groupValues?.get(1)?.toLongOrNull(36) ?: return null
    if (millis !in 1_500_000_000_000..4_000_000_000_000) return null
    return localTimeOf(millis)
}

class SpecialDate(val key: String, val label: String, val date: LocalDate)

/** One more number, email, profile or detail of a person, with a name such as "Office". The name may be empty. */
@kotlinx.serialization.Serializable
data class Labelled(val label: String, val value: String)

private fun JsonObject.labelled(k: String): List<Labelled> = (this[k] as? JsonArray)?.mapNotNull { e ->
    (e as? JsonObject)?.let { Labelled(it.str("label"), it.str("value")) }?.takeIf { it.value.isNotBlank() }
}.orEmpty()
/** [Labelled] things as a record keeps them. Empty ones are left out. */
fun labelledJson(list: List<Labelled>): List<JsonObject> =
    list.filter { it.value.isNotBlank() }.map { JsonObject(emptyMap()).edit("label" to it.label.trim(), "value" to it.value.trim()) }

/** [known] finds a category by its key, also one the person made. */
class Contact(json: JsonObject, known: (String) -> Cat? = Cat::of) : Item(json) {
    val name = json.str("name")
    val nick = json.str("nick")
    val phone = json.str("phone")
    val email = json.str("email")
    /** More numbers and emails than [phone] and [email], which calls and messages use. */
    val morePhones = json.labelled("phones")
    val moreEmails = json.labelled("emails")
    val phones: List<String> get() = (listOf(phone) + morePhones.map { it.value }).filter { it.isNotBlank() }
    val emails: List<String> get() = (listOf(email) + moreEmails.map { it.value }).filter { it.isNotBlank() }
    val company = json.str("company")
    val job = json.str("job")
    /** Profiles and web pages: "LinkedIn" and an address or a name there. */
    val links = json.labelled("links")
    /** Whatever else the person wants to keep, under their own names. */
    val custom = json.labelled("custom")
    val city = json.str("city")
    val home = json.str("home")
    val work = json.str("work")
    val edu = json.str("edu")
    val tags = json.str("tags")
    val likes = json.str("likes")
    val dislikes = json.str("dislikes")
    val notes = json.str("notes")
    val birthday = parseDate(json.str("birthday"))
    val anniv = parseDate(json.str("anniv"))
    val met = parseDate(json.str("met"))
    val metWhere = json.str("metWhere")
    val metHow = json.str("metHow")
    /** Base64 "data:image/..." text, or empty. Show it with the Avatar component. */
    val photo = json.str("photo")
    /** Keep-in-touch days typed for this person: "" = use the category, "0" = off. */
    val keep = json.str("keep")
    val offsets: List<Int> = json.ints("offsets")
    val archived = json.bool("archived")
    /** Starred people come first in People. */
    val star = json.bool("star")
    val added: Long? = json.long("added")
    /** Days that the first "time to call" comes later than the goal says, or earlier when negative. Set when many people are added at once. */
    val wait: Int = json.long("wait")?.toInt() ?: 0
    val cats: List<Cat> = (json.strings("cats").ifEmpty { listOf(json.str("cat")) }).mapNotNull(known).distinct()
    val first: String get() = name.trim().substringBefore(' ')
    val dates: List<SpecialDate> = buildList {
        birthday?.let { add(SpecialDate("bday", "Birthday", it)) }
        anniv?.let { add(SpecialDate("anniv", "Anniversary", it)) }
        (json["dates"] as? JsonArray)?.forEachIndexed { i, e ->
            val o = e as? JsonObject ?: return@forEachIndexed
            parseDate(o.str("date"))?.let { add(SpecialDate("d$i", o.str("label").ifEmpty { "Special day" }, it)) }
        }
    }
}

/** A call, meeting, message, visit or video call. type is one of [Interaction.TYPES]. */
class Interaction(json: JsonObject) : Item(json) {
    val type = json.str("type").ifEmpty { "call" }
    val date = parseDate(json.str("date"))
    val people = json.strings("people")
    val note = json.str("note")
    val missed = json.str("status") == "missed"
    val resolved = json.bool("resolved")
    /** "18:30", or empty when it is not known. Older entries fall back to when they were logged, if that was the same day. */
    val time: String = if ("time" in json) json.str("time") else madeAt(id)?.takeIf { it.date == date }?.let { clock(it.hour, it.minute) } ?: ""
    companion object { val TYPES = listOf("call", "meeting", "message", "visit", "video call") }
}

class Event(json: JsonObject) : Item(json) {
    val title = json.str("title")
    val date = parseDate(json.str("date"))
    /** "18:30" or empty. */
    val time = json.str("time")
    val place = json.str("place")
    val notes = json.str("notes")
    val group = json.str("group")
    val people = json.strings("people")
    /** "" = not answered yet, or met, missed, skipped. */
    val status = json.str("status")
    val remind: Int? = json.str("remind").toDoubleOrNull()?.toInt()
    val repeat = json.str("repeat").ifEmpty { "none" }
    val addedBy = json.str("by")
    /** A reminder is saved as an event with this mark. */
    val reminder = json.bool("reminder")
    /** A reminder about a promise: "me" = the user promised something, "them" = the other person did. Otherwise empty. */
    val promise = json.str("promise")
    /** The [Series] this is one time of, or empty. */
    val series = json.str("series")
}

/**
 * The rule behind a repeating event. Its times are events of their own, added some time ahead by topUp in rules/Repeat.kt.
 * [through] is the last day that was worked out, so a time the user deletes stays deleted.
 */
class Series(json: JsonObject) : Item(json) {
    val every = json.str("every")
    val start = parseDate(json.str("start"))
    val through = parseDate(json.str("through"))
    val ended = json.bool("ended")
    /** What every new time says: title, time, people and so on. */
    val event: JsonObject = json["event"] as? JsonObject ?: JsonObject(emptyMap())
}

class Circle(json: JsonObject) : Item(json) {
    val name = json.str("name")
    val desc = json.str("desc")
    val color = json.str("color")
    /** The form of the badge, and what is in it: "" = the first letter, "none", "emoji:..." or "icon:...". See CircleBadge. */
    val shape = json.str("shape")
    val mark = json.str("mark")
    val members = json.strings("members")
}

/** A link between two people. */
class Relation(json: JsonObject) : Item(json) {
    val a = json.str("a")
    val b = json.str("b")
    val type = json.str("type")
    val since = json.str("since")
    val note = json.str("note")
    companion object { val TYPES = listOf("friend", "close", "family", "spouse", "sibling", "colleague", "classmate", "mentor", "introduced") }
}

class Gift(json: JsonObject) : Item(json) {
    val contact = json.str("contact")
    val text = json.str("text")
    val given = json.str("given")
    val created = json.long("created") ?: 0
}

class Memory(json: JsonObject) : Item(json) {
    val contact = json.str("contact")
    val date = parseDate(json.str("date"))
    val text = json.str("text")
    val photo = json.str("photo")
}

/** Done or snoozed state of one reminder (id "rs_" + key) or of a catch-up (id "kt_" + contact id). */
class ReminderState(json: JsonObject) : Item(json) {
    val done = json.bool("done")
    val snooze = parseDate(json.str("snooze"))
}

class Settings(json: JsonObject) : Item(json) {
    val offsets = json.ints("offsets").ifEmpty { listOf(7, 3, 1, 0) }
    val eventOffsets = json.ints("eventOffsets").ifEmpty { listOf(1, 0) }
    val digest = json.str("digest") != "false"
    /** Categories the user made. */
    val ownCats: List<Cat> = (json["ownCats"] as? JsonArray)?.mapNotNull { e ->
        (e as? JsonObject)?.let { Cat(it.str("key"), it.str("label"), Cat.ownColor(it.str("key")), 30) }?.takeIf { it.key.startsWith(Cat.OWN) && it.label.isNotBlank() }
    }.orEmpty()
    fun cat(key: String?): Cat? = Cat.of(key) ?: ownCats.find { it.key == key }
    val catOrder: List<Cat> = (json.strings("catOrder").mapNotNull(::cat) + Cat.entries + ownCats).distinct()
    /** No "time to call" from the first to the last of these days, and they do not count as days without a talk. */
    val pauseFrom = parseDate(json.str("pauseFrom"))
    val pauseTo = parseDate(json.str("pauseTo"))
    /** Pairs of people the user said are not the same, see pairKey in rules/Duplicates.kt. */
    val notSame: Set<String> = json.strings("notSame").toSet()
    private val keep = json["keepDays"] as? JsonObject
    fun keepDays(c: Cat): Int = keep?.str(c.key)?.toDoubleOrNull()?.toInt() ?: c.defaultKeep
    companion object { fun default() = Settings(JsonObject(emptyMap()).edit("id" to "settings", "kind" to "settings", "offsets" to listOf(7, 3, 1, 0), "eventOffsets" to listOf(1, 0))) }
}

/** What a person is to the user. Eight are built in, and the user can add their own ([Settings.ownCats]). Two with the same key are the same. */
/** [argb] is the colour of the group in the whole app. It is always light enough for dark text on it. */
class Cat(val key: String, val label: String, val argb: Long, val defaultKeep: Int) {
    override fun equals(other: Any?) = other is Cat && other.key == key
    override fun hashCode() = key.hashCode()
    override fun toString() = key
    companion object {
        /** What the keys of the user's own categories start with. */
        const val OWN = "own_"
        /** The colours of the user's own categories. The key chooses one, so a category keeps its colour. */
        private val ownColors = listOf(0xFF7ADCE0, 0xFFFFBE94, 0xFFB5E08A, 0xFFE3B5F5, 0xFFF2D5A0, 0xFF9FD3C7)
        fun ownColor(key: String) = ownColors[key.sumOf { it.code } % ownColors.size]
        val FAMILY = Cat("family", "Family", 0xFFFF9C8F, 2)
        val CLOSE = Cat("close", "Close", 0xFFFFCB52, 3)
        val FRIEND = Cat("friend", "Friend", 0xFF86C0FF, 5)
        val COLLEGE = Cat("college", "College", 0xFFC3ACFF, 7)
        val SCHOOL = Cat("school", "School", 0xFF7FDFB4, 10)
        val OFFICE = Cat("office", "Office", 0xFFD9E368, 7)
        val MENTOR = Cat("mentor", "Mentor", 0xFFFFB0DC, 14)
        val KNOWN = Cat("acquaintance", "Known", 0xFFC4CADB, 30)
        val entries = listOf(FAMILY, CLOSE, FRIEND, COLLEGE, SCHOOL, OFFICE, MENTOR, KNOWN)
        fun of(key: String?): Cat? = entries.find { it.key == key }
    }
}
