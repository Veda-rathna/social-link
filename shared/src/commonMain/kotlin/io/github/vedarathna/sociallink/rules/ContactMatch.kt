package io.github.vedarathna.sociallink.rules

import io.github.vedarathna.sociallink.data.*
import kotlinx.serialization.Serializable

/**
 * How a person in the app belongs to one in the phone's contacts, and what the phone said when it was last read.
 * [key] empty = the user does not want this person to be kept up to date.
 */
@Serializable data class ContactLink(
    val key: String, val id: String = "", val name: String = "", val phones: List<String> = emptyList(), val email: String = "", val birthday: String = "", val photo: String = "",
    /** A short sum of the photo the app got from the phone, to see whether the user has chosen another one since. */
    val photoSum: String = "",
) { val off get() = key.isEmpty() }

/** Finds who belongs to whom. [links] that still hold are kept, and nobody is linked when it is not clear. */
fun matchContacts(people: List<Contact>, book: List<PhoneContact>, links: Map<String, ContactLink>): Map<String, PhoneContact> {
    val byKey = book.associateBy { it.key }; val byId = book.associateBy { it.id }
    val out = HashMap<String, PhoneContact>(); val taken = HashSet<String>()
    fun link(c: Contact, p: PhoneContact) { out[c.id] = p; taken += p.id }
    for (c in people) {
        val l = links[c.id]?.takeIf { !it.off } ?: continue
        // The key of a contact can change when it is renamed. The id then still finds it, if something else is the same too.
        val p = byKey[l.key] ?: byId[l.id]?.takeIf { p -> p.name == l.name || p.phones.any { n -> l.phones.any { samePhone(n, it) } } }
        if (p != null && p.id !in taken) link(c, p)
    }
    val open = people.filter { it.id !in out && links[it.id]?.off != true }
    fun String.plain() = trim().lowercase()
    fun hasNumber(p: PhoneContact, c: Contact) = p.phones.any { n -> c.phones.any { samePhone(n, it) } }
    val numbers = open.filter { it.phones.isNotEmpty() }.associateWith { c -> book.filter { it.id !in taken && hasNumber(it, c) } }
    for ((c, all) in numbers) {
        val p = all.filter { it.name.plain() == c.name.plain() }.singleOrNull() ?: all.singleOrNull()?.takeIf { p -> numbers.count { p in it.value } == 1 } ?: continue
        if (p.id !in taken) link(c, p)
    }
    for (c in open) {
        if (c.id in out) continue
        val p = book.filter { it.name.plain() == c.name.plain() }.singleOrNull() ?: continue
        // A single first name with another number may well be someone else.
        val sure = c.phone.isBlank() || p.phones.isEmpty() || c.name.trim().contains(' ')
        if (sure && p.id !in taken && people.count { it.name.plain() == c.name.plain() } == 1) link(c, p)
    }
    return out
}

/**
 * The fields of [c] that the phone knows better. Empty fields are filled in, and a field follows the phone when the phone's value changed
 * and nobody typed something else in the app. Nothing is ever emptied. [seen] null = the first time.
 */
fun contactChanges(c: Contact, now: PhoneContact, seen: ContactLink?): Map<String, String> = buildMap {
    fun follow(field: String, mine: String, before: String?, after: String) {
        if (after.isBlank() || after == mine) return
        if (if (before == null) mine.isBlank() else after != before && (mine.isBlank() || mine.trim() == before.trim())) put(field, after)
    }
    follow("name", c.name, seen?.name, now.name)
    follow("email", c.email, seen?.email, now.email)
    follow("birthday", c.json.str("birthday"), seen?.birthday, now.birthday)
    val old = seen?.phones.orEmpty()
    when {
        now.phones.isEmpty() || now.phones.any { samePhone(it, c.phone) } -> {}
        c.phone.isBlank() -> if (seen == null || old != now.phones) put("phone", now.phones.first())
        // The number came from the phone and is gone from there.
        old.any { samePhone(it, c.phone) } -> put("phone", now.phones.firstOrNull { n -> old.none { samePhone(it, n) } } ?: now.phones.first())
    }
}
