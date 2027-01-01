package io.github.vedarathna.sociallink.data

import io.github.vedarathna.sociallink.time.*
import io.github.vedarathna.sociallink.rules.Family
import io.github.vedarathna.sociallink.rules.ME
import io.github.vedarathna.sociallink.rules.TodayItem
import io.github.vedarathna.sociallink.rules.mergePeople
import io.github.vedarathna.sociallink.rules.newSeries
import io.github.vedarathna.sociallink.rules.pairKey
import io.github.vedarathna.sociallink.rules.seriesId
import io.github.vedarathna.sociallink.rules.topUp
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** What to do after a talk. [promise] is "me", "them" or empty, see [Event.promise]. */
class FollowUp(val text: String, val date: LocalDate, val promise: String = "")

/** What an action did, for the message at the bottom of the screen. [name] is who it was about, or how many for CLEARED, IMPORTED and PHOTOS_SAVED. */
class Done(val message: Message, val name: String = "", val undo: (suspend () -> Unit)? = null)
enum class Message { SAVED, SAMPLE_ADDED, SAMPLE_REMOVED, LOGGED, MISSED_LOGGED, DONE, SNOOZED_DAY, SNOOZED_WEEK, DELETED, CONFIRMED, DISMISSED, CALL_BACK_TOMORROW, NOTE_SAVED, CLEARED, IMPORTED, PHOTO_SAVED, PHOTOS_SAVED, PHOTO_REMOVED, STARRED, UNSTARRED, ALL_REMOVED, CONTACTS_SYNCED, RESTORED, MERGED }

/** The things a person can do, written once for screens, notifications and the widget. */
class Actions(private val repo: Repo, val today: () -> LocalDate = { dateToday() }, private val now: () -> LocalTime = { timeNow() }) {
    private val s get() = repo.snapshot.value!!
    private suspend fun saved(message: Message, name: String, vararg items: kotlinx.serialization.json.JsonObject) = Done(message, name, repo.change(items.toList()))
    private fun first(ids: List<String>) = ids.mapNotNull { s.contact(it)?.first }.joinToString(", ")

    /** The time now, as records keep it: "18:30". */
    fun clock() = now().clock()

    /** [time] null = now, or not known for another day. */
    suspend fun log(people: List<String>, type: String = "call", date: LocalDate = today(), note: String = "", missed: Boolean = false, time: String? = null, next: FollowUp? = null): Done =
        saved(if (missed) Message.MISSED_LOGGED else Message.LOGGED, first(people), *listOfNotNull(next?.let { followUp(it, people) }).toTypedArray(), newItem("inter", "i", "type" to type, "date" to date, "time" to (time ?: if (date == today()) clock() else ""), "people" to people, "note" to note, "status" to if (missed) "missed" else null))

    /** Stops asking to log a meeting that is in the phone's calendar. */
    suspend fun meetingDismiss(key: String): Done {
        // Old ones are never asked about again, so a few hundred are enough.
        repo.prefs.update { it.copy(calendarSkip = (it.calendarSkip.toList().takeLast(300) + key).toSet()) }
        return Done(Message.DISMISSED) { repo.prefs.update { it.copy(calendarSkip = it.calendarSkip - key) } }
    }

    /** Hides a date or event reminder for good. A finished birthday comes back next year. */
    suspend fun reminderDone(key: String): Done = saved(Message.DONE, "", state(key).edit("done" to nowMillis()))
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
        saved(Message.LOGGED, first(x.people), x.with("resolved" to nowMillis()), newItem("inter", "i", "type" to x.type, "date" to today(), "time" to clock(), "people" to x.people, "note" to ""))
    suspend fun callBackTomorrow(x: Interaction): Done =
        saved(Message.CALL_BACK_TOMORROW, first(x.people), x.with("resolved" to nowMillis()), newItem("event", "e", "title" to "Call back " + first(x.people), "date" to today().plusDays(1), "people" to x.people, "remind" to "0", "reminder" to true))
    suspend fun missedDismiss(x: Interaction): Done = saved(Message.DISMISSED, first(x.people), x.with("resolved" to nowMillis()))

    /** Sets or changes a reminder. [old] null = a new one. Changing the day makes a finished reminder open again. */
    suspend fun remind(text: String, date: LocalDate, time: String = "", people: List<String> = emptyList(), old: Event? = null): Done {
        val fields = arrayOf<Pair<String, Any?>>("title" to text, "date" to date, "time" to time, "people" to people)
        return saved(Message.SAVED, text, if (old == null) reminder(*fields) else old.with(*fields, "status" to if (old.date == date) old.status.ifEmpty { null } else null))
    }
    /** The reminder that [next] asks for, about [people]. */
    fun followUp(next: FollowUp, people: List<String>) =
        reminder("title" to next.text, "date" to next.date, "time" to "", "people" to people, "promise" to next.promise.ifEmpty { null })
    private fun reminder(vararg fields: Pair<String, Any?>) = newItem("event", "e", *fields, "remind" to "0", "reminder" to true)
    suspend fun remindDone(e: Event): Done = saved(Message.DONE, e.title, e.with("status" to "met"))
    suspend fun remindTomorrow(e: Event): Done = saved(Message.SNOOZED_DAY, e.title, e.with("date" to today().plusDays(1)))

    /** Adds a dated line to a person's notes, and with [remindOn] a reminder with the same text. */
    suspend fun addNote(c: Contact, text: String, remindOn: LocalDate? = null, time: String = ""): Done {
        val line = today().english() + ": " + text
        val items = listOfNotNull(
            c.with("notes" to listOf(c.notes.trim(), line).filter { it.isNotEmpty() }.joinToString("\n")),
            remindOn?.let { reminder("title" to text.lineSequence().first().take(120), "date" to it, "time" to time, "people" to listOf(c.id)) },
        )
        return saved(Message.NOTE_SAVED, c.first, *items.toTypedArray())
    }

    /** Clears several Today items at once, with one undo for all of them. Late people come back in a week. */
    suspend fun clearAll(items: List<TodayItem>): Done {
        val now = nowMillis()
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
        val person = if (id != null) null else newItem("contact", "c", "name" to name, "cats" to listOf("family"), "cat" to "family", "keep" to "0", "added" to nowMillis())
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
    suspend fun addSample(photo: suspend (String) -> String = { "" }): Done {
        val own = s.relations.any { it.type in Family.PLACING && ME in listOf(it.a, it.b) && !it.id.startsWith(SAMPLE) }
        val root = if (own) SAMPLE + "vikram" else ME
        val names = LinkedHashSet<String>()
        sampleItems(today(), root) { names += it; "" }
        val photos = names.associateWith { photo(it) }
        return saved(Message.SAMPLE_ADDED, "", *sampleItems(today(), root) { photos.getValue(it) }.toTypedArray())
    }

    /** Takes out every sample record, and whatever was added since that is only about sample people. */
    suspend fun removeSample(): Done {
        fun Item.sample() = SAMPLE in id
        fun List<String>.only() = isNotEmpty() && all { it.startsWith(SAMPLE) }
        val gone = s.contacts.filter { it.sample() } + s.circles.filter { it.sample() } + s.relations.filter { it.sample() || it.a.startsWith(SAMPLE) || it.b.startsWith(SAMPLE) } +
            s.interactions.filter { it.sample() || it.people.only() } + s.events.filter { it.sample() || it.people.only() } + s.gifts.filter { it.sample() || it.contact.startsWith(SAMPLE) } +
            s.memories.filter { it.sample() || it.contact.startsWith(SAMPLE) } + s.states.values.filter { it.sample() } + s.series.filter { it.sample() }
        val kept = s.circles.filter { g -> !g.sample() && g.members.any { it.startsWith(SAMPLE) } }.map { g -> g.with("members" to g.members.filterNot { it.startsWith(SAMPLE) }) }
        return Done(Message.SAMPLE_REMOVED, "", repo.change(kept, gone.map { it.id }.distinct()))
    }

    /** Deletes every person and record, on this phone and in Google Drive. The settings stay. */
    suspend fun removeEverything(): Done {
        val all = listOf(s.contacts, s.interactions, s.events, s.circles, s.relations, s.gifts, s.memories, s.states.values, s.series).flatten()
        repo.prefs.update { it.copy(recentSearches = emptyList(), askAbout = "") }
        repo.forgetHistory()
        // Lifora is told that the connection has ended.
        val tie = s.together?.takeIf { it.on }?.json?.edit("state" to "off", "told" to null)
        return Done(Message.ALL_REMOVED, "", repo.change(listOfNotNull(tie), all.map { it.id } + (s.requests + s.carried + s.joined).map { it.str("id") }))
    }

    /** Puts the records of a backup file back. What is in the app and not in the file stays. */
    suspend fun restore(records: Records): Done = Done(Message.RESTORED, records.values.count { it.str("kind") == "contact" }.toString(), repo.change(records.values.toList()))

    /** Makes [b] part of [a], see mergePeople. */
    suspend fun merge(a: Contact, b: Contact): Done = mergePeople(s, a, b).let { plan ->
        // Lifora learns that both are one now, and moves its links along.
        val joined = if (s.together?.on != true) emptyList() else listOf(kotlinx.serialization.json.JsonObject(emptyMap()).edit("id" to "tj_" + b.id, "kind" to "tjoin", "from" to b.id, "to" to a.id, "at" to nowMillis()))
        Done(Message.MERGED, a.name, repo.change(plan.save + joined, plan.delete))
    }
    /** Never offers these two as the same person again. */
    suspend fun tellApart(a: Contact, b: Contact): Done = saved(Message.DISMISSED, "", s.settings.with("notSame" to s.settings.notSame + pairKey(a.id, b.id)))

    /** Changes how often to talk to [c]. */
    suspend fun setGoal(c: Contact, days: Int): Done = saved(Message.SAVED, c.first, c.with("keep" to days.toString(), "goalKept" to null))
    /** Keeps the goal of [c], and stops offering another one until it changes. */
    suspend fun keepGoal(c: Contact, days: Int): Done = saved(Message.DISMISSED, "", c.with("goalKept" to days.toString()))

    /** No calls from [from] to [to]. Null ends the pause: days that were already free stay free. */
    suspend fun pause(from: LocalDate?, to: LocalDate?): Done {
        val now = s.settings
        if (from != null && to != null) return saved(Message.SAVED, "", now.with("pauseFrom" to from, "pauseTo" to to))
        val begun = now.pauseFrom?.takeIf { it < today() }
        return saved(Message.SAVED, "", now.with("pauseFrom" to begun, "pauseTo" to begun?.let { today().minusDays(1) }))
    }

    /** Adds a category, or with [old] renames it. */
    suspend fun saveCategory(name: String, days: Int, old: Cat? = null): Done {
        val now = s.settings
        val key = old?.key ?: newId(Cat.OWN.dropLast(1))
        fun own(k: String, label: String) = kotlinx.serialization.json.JsonObject(emptyMap()).edit("key" to k, "label" to label)
        val list = if (old == null) now.ownCats.map { own(it.key, it.label) } + own(key, name) else now.ownCats.map { own(it.key, if (it == old) name else it.label) }
        return saved(Message.SAVED, name, now.with("ownCats" to list, "keepDays" to keepDays(now) + (key to days)))
    }
    private fun keepDays(now: Settings): Map<String, Any?> = (now.json["keepDays"] as? kotlinx.serialization.json.JsonObject).orEmpty()

    /** Takes out a category of the user's own. Who was only in this one becomes "Known". */
    suspend fun removeCategory(cat: Cat): Done {
        val now = s.settings
        val people = s.contacts.filter { cat in it.cats }.map { c ->
            val left = c.cats.filter { it != cat }.map { it.key }.ifEmpty { listOf(Cat.KNOWN.key) }
            c.with("cats" to left, "cat" to left.first())
        }
        val settings = now.with("ownCats" to now.ownCats.filter { it != cat }.map { kotlinx.serialization.json.JsonObject(emptyMap()).edit("key" to it.key, "label" to it.label) },
            "catOrder" to now.json.strings("catOrder").filter { it != cat.key }, "keepDays" to keepDays(now) - cat.key)
        return Done(Message.DELETED, cat.label, repo.change(people + settings))
    }

    /** Stars a person, or takes the star away. */
    suspend fun star(c: Contact): Done = saved(if (c.star) Message.UNSTARRED else Message.STARRED, c.first, c.with("star" to if (c.star) null else true))

    /** Deletes a person with their gifts, memories and links, and takes them out of circles. Calls and events stay in history. */
    suspend fun deleteContact(c: Contact): Done {
        val gone = listOf(c.id) + s.relationsOf(c.id).map { it.id } + s.gifts.filter { it.contact == c.id }.map { it.id } + s.memories.filter { it.contact == c.id }.map { it.id }
        return Done(Message.DELETED, c.name, repo.change(s.circlesOf(c.id).map { g -> g.with("members" to g.members - c.id) }, gone))
    }

    /** Saves an event. A new repeating event also gets its rule, and the times of the coming year. */
    suspend fun saveEvent(event: kotlinx.serialization.json.JsonObject, isNew: Boolean): Done {
        val people = (event.strings("people") + s.circle(event.str("group"))?.members.orEmpty()).distinct()
        val e = event.edit("people" to people)
        val start = parseDate(e.str("date"))
        val repeat = e.str("repeat")
        if (!isNew || start == null || repeat !in listOf("weekly", "monthly", "yearly")) return saved(Message.SAVED, e.str("title"), e)
        val first = e.edit("series" to e.str("id"))
        return Done(Message.SAVED, e.str("title"), repo.change(listOf(first) + newSeries(first, repeat, start, today())))
    }

    /** The open times of the same series from [e] on. */
    private fun restOf(e: Event) = s.events.filter { it.series == e.series && it.id != e.id && it.date != null && e.date != null && it.date >= e.date && it.status.isEmpty() }

    /** Saves [event], a changed form of [old], and works out all later times again from it. */
    suspend fun saveEventAndLater(old: Event, event: kotlinx.serialization.json.JsonObject): Done {
        val start = parseDate(event.str("date")) ?: return saveEvent(event, false)
        val rule = s.series.find { it.id == seriesId(old.series) }
        val rest = restOf(old)
        // The earlier times keep their own rule, which ends here.
        val ended = rule?.with("ended" to true)
        val first = event.edit("series" to event.str("id"))
        val made = newSeries(first, rule?.every ?: old.repeat, start, today())
        val kept = made.map { it.str("id") }.toSet()
        return Done(Message.SAVED, event.str("title"), repo.change(listOf(first) + listOfNotNull(ended).filter { it.str("id") !in kept } + made, rest.map { it.id }.filter { it !in kept }))
    }

    /** Deletes [e] and every later time, and ends the series. */
    suspend fun deleteEventAndLater(e: Event): Done {
        val rule = s.series.find { it.id == seriesId(e.series) }
        return Done(Message.DELETED, e.title, repo.change(listOfNotNull(rule?.with("ended" to true)), (restOf(e) + e).map { it.id }))
    }

    /** Adds the times of repeating events that have come near enough. Called when the app starts and on a new day. */
    suspend fun topUp() {
        val items = topUp(repo.snapshot.value ?: return, today())
        if (items.isNotEmpty()) repo.change(items)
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

/** A line of the notes without the date that addNote puts before it. */
fun dated(line: String): String = line.replace(Regex("^\\d{1,2} \\p{L}+ \\d{4}: "), "")
