package io.github.vedarathna.sociallink.data

import io.github.vedarathna.sociallink.rules.TodayItem
import java.time.LocalDate

/** What an action did, for the message at the bottom of the screen. */
class Done(val message: Message, val name: String = "", val undo: (suspend () -> Unit)? = null)
enum class Message { SAVED, LOGGED, MISSED_LOGGED, DONE, SNOOZED_DAY, SNOOZED_WEEK, DELETED, CONFIRMED, DISMISSED, CALL_BACK_TOMORROW }

/** The things a person can do, written once for screens, notifications and the widget. */
class Actions(private val repo: Repo, private val today: () -> LocalDate = LocalDate::now) {
    private val s get() = repo.snapshot.value!!
    private suspend fun saved(message: Message, name: String, vararg items: kotlinx.serialization.json.JsonObject) = Done(message, name, repo.change(items.toList()))
    private fun first(ids: List<String>) = ids.mapNotNull { s.contact(it)?.first }.joinToString(", ")

    suspend fun log(people: List<String>, type: String = "call", date: LocalDate = today(), note: String = "", missed: Boolean = false): Done =
        saved(if (missed) Message.MISSED_LOGGED else Message.LOGGED, first(people), newItem("inter", "i", "type" to type, "date" to date, "people" to people, "note" to note, "status" to if (missed) "missed" else null))

    /** Hides a date or event reminder for good. A finished birthday comes back next year. */
    suspend fun reminderDone(key: String): Done = saved(Message.DONE, "", state(key).edit("done" to System.currentTimeMillis()))
    suspend fun reminderTomorrow(key: String): Done = saved(Message.SNOOZED_DAY, "", state(key).edit("snooze" to today().plusDays(1)))
    private fun state(key: String) = s.reminderState(key)?.json ?: kotlinx.serialization.json.JsonObject(emptyMap()).edit("id" to "rs_$key", "kind" to "rstate", "key" to key)

    /** "Later" on a person to call: back in a week. */
    suspend fun catchUpLater(contactId: String): Done =
        saved(Message.SNOOZED_WEEK, first(listOf(contactId)), kotlinx.serialization.json.JsonObject(emptyMap()).edit("id" to "kt_$contactId", "kind" to "kt", "snooze" to today().plusDays(7)))

    /** "It happened": confirms the event and logs a meeting with everyone who was there. */
    suspend fun eventHappened(e: Event): Done {
        val log = if (e.people.isEmpty()) emptyList() else listOf(newItem("inter", "i", "type" to "meeting", "date" to e.date, "people" to e.people, "note" to e.title))
        return Done(Message.CONFIRMED, e.title, repo.change(listOf(e.with("status" to "met")) + log))
    }
    suspend fun eventDismiss(e: Event): Done = saved(Message.DISMISSED, e.title, e.with("status" to "skipped"))

    suspend fun calledBack(x: Interaction): Done =
        saved(Message.LOGGED, first(x.people), x.with("resolved" to System.currentTimeMillis()), newItem("inter", "i", "type" to x.type, "date" to today(), "people" to x.people, "note" to ""))
    suspend fun callBackTomorrow(x: Interaction): Done =
        saved(Message.CALL_BACK_TOMORROW, first(x.people), x.with("resolved" to System.currentTimeMillis()), newItem("event", "e", "title" to "Call back " + first(x.people), "date" to today().plusDays(1), "people" to x.people, "remind" to "0"))
    suspend fun missedDismiss(x: Interaction): Done = saved(Message.DISMISSED, first(x.people), x.with("resolved" to System.currentTimeMillis()))

    suspend fun save(vararg items: kotlinx.serialization.json.JsonObject, name: String = ""): Done = saved(Message.SAVED, name, *items)
    suspend fun delete(item: Item, name: String = ""): Done = Done(Message.DELETED, name, repo.change(delete = listOf(item.id)))

    /** Deletes a person with their gifts, memories and links, and takes them out of circles. Calls and events stay in history. */
    suspend fun deleteContact(c: Contact): Done {
        val gone = listOf(c.id) + s.relationsOf(c.id).map { it.id } + s.gifts.filter { it.contact == c.id }.map { it.id } + s.memories.filter { it.contact == c.id }.map { it.id }
        return Done(Message.DELETED, c.name, repo.change(s.circlesOf(c.id).map { g -> g.with("members" to g.members - c.id) }, gone))
    }

    /**
     * Saves an event. A new repeating event is saved as separate copies (12, or 3 for yearly), the way the website does today,
     * so both show the same calendar.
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
        is TodayItem.MissedEvent -> eventHappened(item.event)
        is TodayItem.MissedCall -> calledBack(item.interaction)
        is TodayItem.CatchUp -> log(listOf(item.contact.id))
    }
}
