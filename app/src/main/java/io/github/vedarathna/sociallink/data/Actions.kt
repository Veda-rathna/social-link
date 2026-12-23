package io.github.vedarathna.sociallink.data

import io.github.vedarathna.sociallink.rules.Family
import io.github.vedarathna.sociallink.rules.ME
import io.github.vedarathna.sociallink.rules.TodayItem
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What an action did, for the message at the bottom of the screen. [name] is who it was about, or how many for CLEARED, IMPORTED and PHOTOS_SAVED. */
class Done(val message: Message, val name: String = "", val undo: (suspend () -> Unit)? = null)
enum class Message { SAVED, SAMPLE_ADDED, SAMPLE_REMOVED, LOGGED, MISSED_LOGGED, DONE, SNOOZED_DAY, SNOOZED_WEEK, DELETED, CONFIRMED, DISMISSED, CALL_BACK_TOMORROW, NOTE_SAVED, CLEARED, IMPORTED, PHOTO_SAVED, PHOTOS_SAVED, PHOTO_REMOVED, STARRED, UNSTARRED, ALL_REMOVED, CONTACTS_SYNCED, RESTORED }

/** The things a person can do, written once for screens, notifications and the widget. */
class Actions(private val repo: Repo, private val today: () -> LocalDate = LocalDate::now, private val now: () -> LocalTime = LocalTime::now) {
    private val s get() = repo.snapshot.value!!
    private suspend fun saved(message: Message, name: String, vararg items: kotlinx.serialization.json.JsonObject) = Done(message, name, repo.change(items.toList()))
    private fun first(ids: List<String>) = ids.mapNotNull { s.contact(it)?.first }.joinToString(", ")

    /** The time now, as records keep it: "18:30". */
    fun clock() = now().let { "%02d:%02d".format(Locale.ROOT, it.hour, it.minute) }

    /** [time] null = now, or not known for another day. */
    suspend fun log(people: List<String>, type: String = "call", date: LocalDate = today(), note: String = "", missed: Boolean = false, time: String? = null): Done =
        saved(if (missed) Message.MISSED_LOGGED else Message.LOGGED, first(people), newItem("inter", "i", "type" to type, "date" to date, "time" to (time ?: if (date == today()) clock() else ""), "people" to people, "note" to note, "status" to if (missed) "missed" else null))

    /** Stops asking to log a meeting that is in the phone's calendar. */
    suspend fun meetingDismiss(key: String): Done {
        // Old ones are never asked about again, so a few hundred are enough.
        repo.prefs.update { it.copy(calendarSkip = (it.calendarSkip.toList().takeLast(300) + key).toSet()) }
        return Done(Message.DISMISSED) { repo.prefs.update { it.copy(calendarSkip = it.calendarSkip - key) } }
    }

    /** Hides a date or event reminder for good. A finished birthday comes back next year. */
    suspend fun reminderDone(key: String): Done = saved(Message.DONE, "", state(key).edit("done" to System.currentTimeMillis()))
    suspend fun reminderTomorrow(key: String): Done = saved(Message.SNOOZED_DAY, "", state(key).edit("snooze" to today().plusDays(1)))
    private fun state(key: String) = s.reminderState(key)?.json ?: kotlinx.serialization.json.JsonObject(emptyMap()).edit("id" to "rs_$key", "kind" to "rstate", "key" to key)

    /** "Later" on a person to call: back in a week. */
    suspend fun catchUpLater(contactId: String): Done =
        saved(Message.SNOOZED_WEEK, first(listOf(contactId)), later(contactId))
    private fun later(contactId: String) = kotlinx.serialization.json.JsonObject(emptyMap()).edit("id" to "kt_$contactId", "kind" to "kt", "snooze" to today().plusDays(7))

    /** "It happened": confirms the event and logs a meeting with everyone who was there. */
    suspend fun eventHappened(e: Event): Done {
        val log = if (e.people.isEmpty()) emptyList() else listOf(newItem("inter", "i", "type" to "meeting", "date" to e.date, "time" to e.time, "people" to e.people, "note" to e.title))
        return Done(Message.CONFIRMED, e.title, repo.change(listOf(e.with("status" to "met")) + log))
    }
    suspend fun eventDismiss(e: Event): Done = saved(Message.DISMISSED, e.title, e.with("status" to "skipped"))

    suspend fun calledBack(x: Interaction): Done =
        saved(Message.LOGGED, first(x.people), x.with("resolved" to System.currentTimeMillis()), newItem("inter", "i", "type" to x.type, "date" to today(), "time" to clock(), "people" to x.people, "note" to ""))
    suspend fun callBackTomorrow(x: Interaction): Done =
        saved(Message.CALL_BACK_TOMORROW, first(x.people), x.with("resolved" to System.currentTimeMillis()), newItem("event", "e", "title" to "Call back " + first(x.people), "date" to today().plusDays(1), "people" to x.people, "remind" to "0", "reminder" to true))
    suspend fun missedDismiss(x: Interaction): Done = saved(Message.DISMISSED, first(x.people), x.with("resolved" to System.currentTimeMillis()))

    /** Sets or changes a reminder. [old] null = a new one. Changing the day makes a finished reminder open again. */
    suspend fun remind(text: String, date: LocalDate, time: String = "", people: List<String> = emptyList(), old: Event? = null): Done {
        val fields = arrayOf<Pair<String, Any?>>("title" to text, "date" to date, "time" to time, "people" to people)
        return saved(Message.SAVED, text, if (old == null) reminder(*fields) else old.with(*fields, "status" to if (old.date == date) old.status.ifEmpty { null } else null))
    }
    private fun reminder(vararg fields: Pair<String, Any?>) = newItem("event", "e", *fields, "remind" to "0", "reminder" to true)
    suspend fun remindDone(e: Event): Done = saved(Message.DONE, e.title, e.with("status" to "met"))
    suspend fun remindTomorrow(e: Event): Done = saved(Message.SNOOZED_DAY, e.title, e.with("date" to today().plusDays(1)))

    /** Adds a dated line to a person's notes, and with [remindOn] a reminder with the same text. */
    suspend fun addNote(c: Contact, text: String, remindOn: LocalDate? = null, time: String = ""): Done {
        val line = today().format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)) + ": " + text
        val items = listOfNotNull(
            c.with("notes" to listOf(c.notes.trim(), line).filter { it.isNotEmpty() }.joinToString("\n")),
            remindOn?.let { reminder("title" to text.lineSequence().first().take(120), "date" to it, "time" to time, "people" to listOf(c.id)) },
        )
        return saved(Message.NOTE_SAVED, c.first, *items.toTypedArray())
    }

    /** Clears several Today items at once, with one undo for all of them. Late people come back in a week. */
    suspend fun clearAll(items: List<TodayItem>): Done {
        val now = System.currentTimeMillis()
        val changed = items.map {
            when (it) {
                is TodayItem.Date, is TodayItem.Upcoming -> state(it.key).edit("done" to now)
                is TodayItem.Reminder -> it.event.with("status" to "met")
                is TodayItem.MissedEvent -> it.event.with("status" to "skipped")
                is TodayItem.MissedCall -> it.interaction.with("resolved" to now)
                is TodayItem.CatchUp -> later(it.contact.id)
            }
        }
        return saved(Message.CLEARED, items.size.toString(), *changed.toTypedArray())
    }

    /** Saves [items] as one action that one undo takes back. */
    suspend fun saveAll(message: Message, items: List<kotlinx.serialization.json.JsonObject>): Done = saved(message, items.size.toString(), *items.toTypedArray())
    /** Sets a person's photo, or removes it when [photo] is empty. */
    suspend fun setPhoto(c: Contact, photo: String): Done = saved(if (photo.isEmpty()) Message.PHOTO_REMOVED else Message.PHOTO_SAVED, c.first, c.with("photo" to photo))

    suspend fun save(vararg items: kotlinx.serialization.json.JsonObject, name: String = ""): Done = saved(Message.SAVED, name, *items)
    suspend fun delete(item: Item, name: String = ""): Done = Done(Message.DELETED, name, repo.change(delete = listOf(item.id)))

    /**
     * Puts someone in the family tree as the [link] of [of]: "parent", "spouse", "sibling" or "child". [id] null = a new person called [name].
     * A new person gets no call reminders, because a family tree also holds people nobody can call.
     */
    suspend fun addRelative(of: String, link: String, id: String?, name: String): Done {
        val person = if (id != null) null else newItem("contact", "c", "name" to name, "cats" to listOf("family"), "cat" to "family", "keep" to "0", "added" to System.currentTimeMillis())
        val who = id ?: person!!.str("id")
        fun rel(a: String, b: String, type: String) = newItem("rel", "r", "a" to a, "b" to b, "type" to type, "since" to "", "note" to "")
        val family = Family.of(s)
        val links = when (link) {
            "parent" -> listOf(rel(who, of, "parent"))
            // With one partner, the child belongs to both.
            "child" -> (listOf(of) + (family.partnersOf(of).singleOrNull()?.takeIf { it != who && who !in family.childrenOf(it) && !family.isAncestor(who, it) }?.let { listOf(it) }.orEmpty())).map { rel(it, who, "parent") }
            else -> listOf(rel(of, who, link))
        }
        return saved(Message.SAVED, name, *(listOfNotNull(person) + links).toTypedArray())
    }

    /** Adds the sample people. When the person already has a family tree of their own, the sample family stands next to it. */
    suspend fun addSample(photo: (String) -> String = { "" }): Done {
        val own = s.relations.any { it.type in Family.PLACING && ME in listOf(it.a, it.b) && !it.id.startsWith(SAMPLE) }
        return saved(Message.SAMPLE_ADDED, "", *sampleItems(today(), if (own) SAMPLE + "vikram" else ME, photo).toTypedArray())
    }

    /** Takes out every sample record, and whatever was added since that is only about sample people. */
    suspend fun removeSample(): Done {
        fun Item.sample() = SAMPLE in id
        fun List<String>.only() = isNotEmpty() && all { it.startsWith(SAMPLE) }
        val gone = s.contacts.filter { it.sample() } + s.circles.filter { it.sample() } + s.relations.filter { it.sample() || it.a.startsWith(SAMPLE) || it.b.startsWith(SAMPLE) } +
            s.interactions.filter { it.sample() || it.people.only() } + s.events.filter { it.sample() || it.people.only() } + s.gifts.filter { it.sample() || it.contact.startsWith(SAMPLE) } +
            s.memories.filter { it.sample() || it.contact.startsWith(SAMPLE) } + s.states.values.filter { it.sample() }
        val kept = s.circles.filter { g -> !g.sample() && g.members.any { it.startsWith(SAMPLE) } }.map { g -> g.with("members" to g.members.filterNot { it.startsWith(SAMPLE) }) }
        return Done(Message.SAMPLE_REMOVED, "", repo.change(kept, gone.map { it.id }.distinct()))
    }

    /** Deletes every person and record, on this phone and in Google Drive. The settings stay. */
    suspend fun removeEverything(): Done {
        val all = listOf(s.contacts, s.interactions, s.events, s.circles, s.relations, s.gifts, s.memories, s.states.values).flatten()
        repo.prefs.update { it.copy(recentSearches = emptyList(), askAbout = "") }
        repo.forgetHistory()
        return Done(Message.ALL_REMOVED, "", repo.change(delete = all.map { it.id }))
    }

    /** Puts the records of a backup file back. What is in the app and not in the file stays. */
    suspend fun restore(records: Records): Done = Done(Message.RESTORED, records.values.count { it.str("kind") == "contact" }.toString(), repo.change(records.values.toList()))

    /** Stars a person, or takes the star away. */
    suspend fun star(c: Contact): Done = saved(if (c.star) Message.UNSTARRED else Message.STARRED, c.first, c.with("star" to if (c.star) null else true))

    /** Deletes a person with their gifts, memories and links, and takes them out of circles. Calls and events stay in history. */
    suspend fun deleteContact(c: Contact): Done {
        val gone = listOf(c.id) + s.relationsOf(c.id).map { it.id } + s.gifts.filter { it.contact == c.id }.map { it.id } + s.memories.filter { it.contact == c.id }.map { it.id }
        return Done(Message.DELETED, c.name, repo.change(s.circlesOf(c.id).map { g -> g.with("members" to g.members - c.id) }, gone))
    }

    /**
     * Saves an event. A new repeating event is saved as separate copies (12, or 3 for yearly).
     */
    suspend fun saveEvent(event: kotlinx.serialization.json.JsonObject, isNew: Boolean): Done {
        val people = (event.strings("people") + s.circle(event.str("group"))?.members.orEmpty()).distinct()
        val e = event.edit("people" to people)
        val start = parseDate(e.str("date"))
        val repeat = e.str("repeat")
        if (!isNew || start == null || repeat !in listOf("weekly", "monthly", "yearly")) return saved(Message.SAVED, e.str("title"), e)
        val copies = (1 until if (repeat == "yearly") 3 else 12).map { i ->
            val d = when (repeat) { "yearly" -> start.plusYears(i.toLong()); "monthly" -> start.plusMonths(i.toLong()); else -> start.plusWeeks(i.toLong()) }
            e.edit("id" to newId("e") + i, "date" to d, "series" to e.str("id"))
        }
        return Done(Message.SAVED, e.str("title"), repo.change(listOf(e) + copies))
    }

    /** Marks a Today item as answered, whatever kind it is. */
    suspend fun finish(item: TodayItem): Done = when (item) {
        is TodayItem.Date -> reminderDone(item.key)
        is TodayItem.Upcoming -> reminderDone(item.key)
        is TodayItem.Reminder -> remindDone(item.event)
        is TodayItem.MissedEvent -> eventHappened(item.event)
        is TodayItem.MissedCall -> calledBack(item.interaction)
        is TodayItem.CatchUp -> log(listOf(item.contact.id))
    }
}
