package io.github.vedarathna.sociallink

import kotlinx.serialization.json.JsonObject
import io.github.vedarathna.sociallink.data.edit
import io.github.vedarathna.sociallink.data.str
import java.time.LocalDate
import java.time.ZoneId

/** Made-up people used by the tests and the screen pictures. */
object Sample {
    internal fun item(id: String, kind: String, vararg f: Pair<String, Any?>) = JsonObject(emptyMap()).edit("id" to id, "kind" to kind, *f)
    private fun d(n: Int): LocalDate = TODAY.plusDays(n.toLong())
    private fun bd(n: Int, year: Int) = d(n).withYear(year)
    private val added = TODAY.minusDays(400).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun person(id: String, name: String, cats: List<String>, vararg f: Pair<String, Any?>) =
        item(id, "contact", "name" to name, "cats" to cats, "cat" to cats[0], "added" to added, *f)

    fun items(): LinkedHashMap<String, JsonObject> = (listOf(
        person("selvi", "Selvi Raman", listOf("family"), "birthday" to bd(0, 1994), "phone" to "98400 11111", "city" to "Chennai", "nick" to "Selvi akka", "likes" to "Filter coffee, old songs", "keep" to "7"),
        person("arun", "Arun Kumar", listOf("college", "friend"), "birthday" to bd(40, 1996), "phone" to "+91 98400 22222", "email" to "arun@example.com", "city" to "Chennai", "work" to "Site engineer", "edu" to "Anna University", "tags" to "cricket, trekking", "notes" to "Moving to a new flat in March."),
        person("meena", "Meena Lakshmi", listOf("close"), "birthday" to bd(5, 1995), "phone" to "98400 33333", "city" to "Madurai", "work" to "Doctor"),
        person("john", "John Peter", listOf("office"), "anniv" to bd(9, 2015), "phone" to "98400 44444", "city" to "Coimbatore", "work" to "Architect"),
        person("fathima", "Fathima Begum", listOf("school"), "birthday" to bd(120, 1996), "phone" to "98400 55555", "city" to "Trichy"),
        person("karthik", "Karthik Subramanian Venkataraman", listOf("mentor"), "phone" to "98400 66666", "city" to "Chennai", "work" to "Professor"),
        person("divya", "Divya", listOf("friend"), "birthday" to "1900-07-14", "city" to "Bengaluru"),
        person("ravi", "Ravi Shankar", listOf("family", "close"), "phone" to "98400 77777", "city" to "Salem", "keep" to "0"),
        person("priya", "Priya Dharshini", listOf("college"), "birthday" to bd(12, 1996), "city" to "Chennai", "phone" to "12"),
        person("mohan", "Mohan Raj", listOf("acquaintance"), "city" to "Erode"),
        item("i1", "inter", "type" to "call", "date" to d(-34), "people" to listOf("arun"), "note" to "Talked about the new flat"),
        item("i2", "inter", "type" to "meeting", "date" to d(-81), "people" to listOf("arun", "priya"), "note" to "Lunch near the college"),
        item("i3", "inter", "type" to "call", "date" to d(-3), "people" to listOf("selvi")),
        item("i4", "inter", "type" to "video call", "date" to d(-12), "people" to listOf("meena"), "note" to "Birthday plans"),
        item("i5", "inter", "type" to "call", "status" to "missed", "date" to d(-1), "people" to listOf("john"), "note" to "In a meeting"),
        item("i6", "inter", "type" to "visit", "date" to d(-20), "people" to listOf("fathima")),
        item("i7", "inter", "type" to "message", "date" to d(-2), "people" to listOf("divya")),
        item("i8", "inter", "type" to "call", "date" to d(-9), "people" to listOf("karthik")),
        item("i9", "inter", "type" to "call", "date" to d(-5), "people" to listOf("mohan", "ravi")),
        item("e1", "event", "title" to "Dinner with friends", "date" to d(0), "time" to "18:30", "place" to "Besant Nagar", "people" to listOf("arun", "meena")),
        item("e2", "event", "title" to "College reunion", "date" to d(6), "time" to "11:00", "place" to "Anna University", "people" to listOf("arun", "priya"), "group" to "g1"),
        item("e3", "event", "title" to "Tea with John", "date" to d(-2), "time" to "16:00", "people" to listOf("john")),
        item("e4", "event", "title" to "Family lunch", "date" to d(-40), "people" to listOf("selvi", "ravi"), "status" to "met"),
        item("g1", "group", "name" to "College friends", "color" to "#8C5CFF", "members" to listOf("arun", "priya"), "desc" to "Batch of 2018"),
        item("g2", "group", "name" to "Family", "color" to "#E5173F", "members" to listOf("selvi", "ravi")),
        item("r1", "rel", "a" to "arun", "b" to "priya", "type" to "classmate"),
        item("r2", "rel", "a" to "selvi", "b" to "ravi", "type" to "sibling"),
        item("gi1", "gift", "contact" to "arun", "text" to "Kindle", "given" to "", "created" to 1),
        item("gi2", "gift", "contact" to "meena", "text" to "Silver earrings", "given" to "", "created" to 2),
        item("gi3", "gift", "contact" to "arun", "text" to "Trekking bag", "given" to d(-325), "created" to 0),
        item("m1", "memory", "contact" to "arun", "date" to d(-200), "text" to "Trek to Kodaikanal", "photo" to ""),
        item("settings", "settings", "offsets" to listOf(7, 3, 1, 0), "eventOffsets" to listOf(1, 0), "keepDays" to mapOf("family" to 7, "close" to 10)),
    )).associateByTo(LinkedHashMap()) { it.str("id") }
}
