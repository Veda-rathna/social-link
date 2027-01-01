package io.github.vedarathna.sociallink.rules

import io.github.vedarathna.sociallink.data.*
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** Why two people may be the same. */
enum class Likeness { PHONE, EMAIL, NAME }

class Twins(val a: Contact, val b: Contact, val why: Likeness)

/** Names a pair the same way whoever comes first. */
fun pairKey(a: String, b: String) = if (a < b) "$a|$b" else "$b|$a"

private fun plainName(s: String) = s.trim().lowercase().split(Regex("[\\s.]+")).filter { it.isNotEmpty() }.joinToString(" ")

/**
 * People who may have been added twice, each pair once. Two who are linked in the family tree, or whom the user has told apart, are left out.
 * The one with more talks comes first.
 */
fun findTwins(s: Snapshot): List<Twins> {
    val out = LinkedHashMap<String, Twins>()
    val linked = s.relations.map { pairKey(it.a, it.b) }.toSet()
    fun look(why: Likeness, keys: (Contact) -> List<String>) {
        val groups = LinkedHashMap<String, MutableList<Contact>>()
        for (c in s.contacts) if (!c.archived) for (k in keys(c).distinct()) groups.getOrPut(k) { ArrayList() } += c
        for (g in groups.values) for (i in g.indices) for (j in i + 1 until g.size) {
            val key = pairKey(g[i].id, g[j].id)
            if (key in linked || key in s.settings.notSame || key in out) continue
            val (a, b) = listOf(g[i], g[j]).sortedByDescending { s.interactionsWith(it.id).size }
            out[key] = Twins(a, b, why)
        }
    }
    look(Likeness.PHONE) { c -> c.phones.map { n -> n.filter { it.isDigit() }.takeLast(9) }.filter { it.length >= 7 } }
    look(Likeness.EMAIL) { c -> c.emails.map { it.trim().lowercase() } }
    // Two people can share a first name. A full name, or a first name of which one has no number, is more telling.
    look(Likeness.NAME) { c -> listOf(plainName(c.name)).filter { it.isNotEmpty() } }
    return out.values.filter { it.why != Likeness.NAME || ' ' in plainName(it.a.name) || it.a.phones.isEmpty() || it.b.phones.isEmpty() }
}

/** What to save and delete. */
class MergePlan(val save: List<JsonObject>, val delete: List<String>)

/** Makes [b] part of [a]: what [a] has stays, gaps are filled from [b], and everything that was about [b] is about [a]. */
fun mergePeople(s: Snapshot, a: Contact, b: Contact): MergePlan {
    fun more(mine: List<Labelled>, others: List<Labelled>, same: (String, String) -> Boolean): List<Labelled> =
        others.fold(mine) { l, o -> if (l.any { same(it.value, o.value) }) l else l + o }
    fun text(x: String, y: String) = x.trim().equals(y.trim(), true)
    val phone = a.phone.ifBlank { b.phone }
    val phones = more(listOf(Labelled("", phone)), a.morePhones + Labelled("", b.phone) + b.morePhones, ::samePhone).drop(1)
    val email = a.email.ifBlank { b.email }
    val emails = more(listOf(Labelled("", email)), a.moreEmails + Labelled("", b.email) + b.moreEmails, ::text).drop(1)
    fun dates(c: Contact) = (c.json["dates"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    fun words(x: String, y: String) = (x.split(',') + y.split(',')).map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.joinToString(", ")

    val fields = HashMap<String, Any?>()
    // Any field this app knows or not, when only the other one has it.
    for ((k, v) in b.json) if (k !in setOf("id", "kind", "updated", "cat", "wait") && a.json.str(k).isEmpty() && a.json[k] !is JsonArray) fields[k] = v
    fields["phone"] = phone; fields["phones"] = labelledJson(phones).ifEmpty { null }
    fields["email"] = email; fields["emails"] = labelledJson(emails).ifEmpty { null }
    fields["links"] = labelledJson(more(a.links, b.links, ::text)).ifEmpty { null }
    fields["custom"] = labelledJson((a.custom + b.custom).distinct()).ifEmpty { null }
    fields["cats"] = (a.json.strings("cats") + b.json.strings("cats")).distinct()
    fields["dates"] = (dates(a) + dates(b)).distinctBy { it.str("label").lowercase() + it.str("date") }.ifEmpty { null }
    fields["tags"] = words(a.tags, b.tags)
    fields["likes"] = if (text(a.likes, b.likes)) a.likes else words(a.likes, b.likes)
    fields["dislikes"] = if (text(a.dislikes, b.dislikes)) a.dislikes else words(a.dislikes, b.dislikes)
    fields["notes"] = listOf(a.notes.trim(), b.notes.trim()).filter { it.isNotEmpty() }.distinct().joinToString("\n")
    fields["star"] = if (a.star || b.star) true else null
    listOfNotNull(a.added, b.added).minOrNull()?.let { fields["added"] = it }

    val save = ArrayList<JsonObject>(); val delete = arrayListOf(b.id)
    save += a.with(*fields.toList().toTypedArray())
    fun swap(ids: List<String>) = ids.map { if (it == b.id) a.id else it }.distinct()
    for (x in s.interactionsWith(b.id)) save += x.with("people" to swap(x.people))
    for (e in s.eventsWith(b.id)) save += e.with("people" to swap(e.people))
    for (g in s.circlesOf(b.id)) save += g.with("members" to swap(g.members))
    for (r in s.series) if (b.id in r.event.strings("people")) save += r.with("event" to r.event.edit("people" to swap(r.event.strings("people"))))
    for (g in s.gifts) if (g.contact == b.id) save += g.with("contact" to a.id)
    for (m in s.memories) if (m.contact == b.id) save += m.with("contact" to a.id)
    val there = s.relationsOf(a.id).map { it.type + pairKey(it.a, it.b) }.toHashSet()
    for (r in s.relationsOf(b.id)) {
        val x = if (r.a == b.id) a.id else r.a; val y = if (r.b == b.id) a.id else r.b
        if (x == y || !there.add(r.type + pairKey(x, y))) delete += r.id else save += r.with("a" to x, "b" to y)
    }
    // A birthday that was marked as done stays done.
    for ((id, state) in s.states) if (id.startsWith("rs_${b.id}|")) {
        val key = state.json.str("key").replaceFirst(b.id, a.id)
        if (s.reminderState(key) == null) save += state.with("id" to "rs_$key", "key" to key)
        delete += id
    }
    if (s.catchUpState(b.id) != null) delete += "kt_${b.id}"
    return MergePlan(save, delete)
}
