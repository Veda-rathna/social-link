package io.github.vedarathna.sociallink.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.time.LocalDate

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
    if (m == 2 && d == 29 && !java.time.Year.isLeap(y.toLong())) LocalDate.of(y, 3, 1) else LocalDate.of(y, m, d)
}.getOrNull()

/**
 * One record. [json] is the full server record, including fields this app does not know,
 * so saving from the phone never erases something the website added.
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

/** A new record. Ids are made on the phone, like on the website, so a repeated upload cannot make a duplicate. */
fun newItem(kind: String, prefix: String, vararg fields: Pair<String, Any?>): JsonObject =
    JsonObject(emptyMap()).edit("id" to newId(prefix), "kind" to kind, *fields)

fun newId(prefix: String): String =
    prefix + "_" + System.currentTimeMillis().toString(36) + (1..5).map { "0123456789abcdefghijklmnopqrstuvwxyz".random() }.joinToString("")

/** When a record was made. Ids of the app and of the website both start with it. */
fun madeAt(id: String): java.time.LocalDateTime? {
    val millis = Regex("[a-z]+_([0-9a-z]{8})[0-9a-z]{4,6}").matchEntire(id)?.groupValues?.get(1)?.toLongOrNull(36) ?: return null
    if (millis !in 1_500_000_000_000..4_000_000_000_000) return null
    return java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()
}

class SpecialDate(val key: String, val label: String, val date: LocalDate)

class Contact(json: JsonObject) : Item(json) {
    val name = json.str("name")
    val nick = json.str("nick")
    val phone = json.str("phone")
    val email = json.str("email")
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
    val cats: List<Cat> = (json.strings("cats").ifEmpty { listOf(json.str("cat")) }).mapNotNull(Cat::of).distinct()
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
    val time: String = if ("time" in json) json.str("time") else madeAt(id)?.takeIf { it.toLocalDate() == date }?.let { "%02d:%02d".format(java.util.Locale.ROOT, it.hour, it.minute) } ?: ""
    companion object { val TYPES = listOf("call", "meeting", "message", "visit", "video call") }
}

class Event(json: JsonObject, val share: SharedCircle? = null) : Item(json) {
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
    /** A reminder is saved as an event with this mark, so the website can show it too. */
    val reminder = json.bool("reminder")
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
    val catOrder: List<Cat> = (json.strings("catOrder").mapNotNull(Cat::of) + Cat.entries).distinct()
    private val keep = json["keepDays"] as? JsonObject
    fun keepDays(c: Cat): Int = keep?.str(c.key)?.toDoubleOrNull()?.toInt() ?: c.defaultKeep
    companion object { fun default() = Settings(JsonObject(emptyMap()).edit("id" to "settings", "kind" to "settings", "offsets" to listOf(7, 3, 1, 0), "eventOffsets" to listOf(1, 0))) }
}

/** The eight categories. Colours match the website. */
enum class Cat(val key: String, val label: String, val argb: Long, val defaultKeep: Int) {
    FAMILY("family", "Family", 0xFFFF5C7A, 2),
    CLOSE("close", "Close", 0xFF3FD8FF, 3),
    FRIEND("friend", "Friend", 0xFF7FA6FF, 5),
    COLLEGE("college", "College", 0xFFB095FF, 7),
    SCHOOL("school", "School", 0xFFFF9D4D, 10),
    OFFICE("office", "Office", 0xFFF5C842, 7),
    MENTOR("mentor", "Mentor", 0xFF33D69F, 14),
    KNOWN("acquaintance", "Known", 0xFFB4BDD0, 30);
    companion object { fun of(key: String?): Cat? = entries.find { it.key == key } }
}

/** A circle another account shares with this one. Its events can be edited by every member, online only. */
class SharedCircle(val ownerId: String, val ownerName: String, val group: Circle, contacts: List<JsonObject>, events: List<JsonObject>) {
    val contacts = contacts.map(::Contact)
    val events: List<Event> = events.map { Event(it, this) }
}

/** Someone this account shares a circle with. */
class ShareOut(val groupId: String, val userId: String, val name: String, val email: String)
