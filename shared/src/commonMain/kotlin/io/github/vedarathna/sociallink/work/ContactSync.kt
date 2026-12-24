package io.github.vedarathna.sociallink.work

import io.github.vedarathna.sociallink.time.*
import io.github.vedarathna.sociallink.platform.warn
import io.github.vedarathna.sociallink.AppContainer
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.rules.*
import io.github.vedarathna.sociallink.ui.kit.PHOTO_ROOM
import io.github.vedarathna.sociallink.ui.kit.personPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

/** Keeps people who are already in the app up to date from the phone's contacts. It never adds anyone and never changes the contacts. */
object ContactSync {
    private const val NOTE = "contacts"
    private val lock = Mutex()
    /** In the background, so that no run holds the lock while it waits for the screen. */
    private suspend fun <T> locked(block: suspend () -> T): T = withContext(Dispatchers.Default) { lock.withLock { block() } }

    /** Person id to the contact they belong to. */
    fun links(app: AppContainer): Flow<Map<String, ContactLink>> = app.repo.prefs.note(NOTE).map { t -> t?.let { runCatching { AppJson.decodeFromString<Map<String, ContactLink>>(it) }.getOrNull() }.orEmpty() }
    private suspend fun save(app: AppContainer, links: Map<String, ContactLink>) = app.repo.prefs.setNote(NOTE, AppJson.encodeToString(links))

    /** Links a person to [contact], or with null leaves them alone from now on. */
    suspend fun choose(app: AppContainer, person: String, contact: PhoneContact?) = locked {
        val others = links(app).first().filter { (id, l) -> id != person && (contact == null || l.key != contact.key) }
        save(app, others + (person to ContactLink(contact?.key.orEmpty(), contact?.id.orEmpty())))
    }
    /** Goes back to finding the contact by itself. */
    suspend fun reset(app: AppContainer, person: String) = locked { save(app, links(app).first() - person) }

    /** Returns what changed, with an undo, or null when nothing did. */
    suspend fun run(app: AppContainer): Done? = locked {
        val phone = app.repo.phone.first()
        if (!phone.welcomeDone || !phone.contactSync || !app.platform.features.contacts || !app.platform.contacts.allowed()) return@locked null
        runCatching { withContext(Dispatchers.Default) { compare(app) } }.onFailure { warn("Contacts not read", it) }.getOrNull()
    }

    private suspend fun compare(app: AppContainer): Done? {
        val s = app.repo.ready()
        val book = app.platform.contacts.read()
        // An empty list is more likely a contacts app that is not ready than a phone without contacts.
        if (book.isEmpty()) return null
        val old = links(app).first()
        val people = s.contacts.filter { !it.id.startsWith(SAMPLE) }
        val links = HashMap(old.filterKeys { s.contact(it) != null })
        val fields = LinkedHashMap<String, Map<String, String>>()
        var size = s.photoSize
        for ((id, p) in matchContacts(people, book, old)) {
            val c = s.contact(id)!!
            // A contact that was only just chosen has no name yet, and one that was found anew is not the one seen before.
            val seen = old[id]?.takeIf { it.name.isNotEmpty() && (it.key == p.key || it.id == p.id) }
            val changes = HashMap(contactChanges(c, p, seen))
            var photo = seen?.photo.orEmpty(); var sum = seen?.photoSum.orEmpty()
            if (p.photo != null && p.photo != photo) personPhoto(app.platform.contacts.photo(p.photo), many = true)?.let { new ->
                if (new != c.photo && (c.photo.isEmpty() || sumOf(c.photo) == sum) && size - c.photo.length + new.length <= PHOTO_ROOM) { changes["photo"] = new; size += new.length - c.photo.length }
                photo = p.photo; sum = sumOf(new)
            }
            links[id] = ContactLink(p.key, p.id, p.name, p.phones, p.email, p.birthday, photo, sum)
            if (changes.isNotEmpty()) fields[id] = changes
        }
        // The people as they are now: reading photos can take a while.
        val now = app.repo.snapshot.value!!
        val records: List<JsonObject> = fields.mapNotNull { (id, f) -> now.contact(id)?.with(*f.toList().toTypedArray()) }
        val done = if (records.isEmpty()) null else app.actions.saveAll(Message.CONTACTS_SYNCED, records)
        if (links != old) save(app, links)
        val at = nowMillis()
        app.repo.prefs.update { if (done == null) it.copy(contactsAt = at) else it.copy(contactsAt = at, contactsChanged = records.size, contactsChangedAt = at) }
        return done
    }

    private fun sumOf(photo: String) = photo.length.toString(36) + "." + photo.hashCode().toString(36)
}
