package io.github.vedarathna.sociallink.desktop

import io.github.vedarathna.sociallink.AppContainer
import io.github.vedarathna.sociallink.desktop.system.*
import io.github.vedarathna.sociallink.platform.Reminders
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.rules.Rules
import io.github.vedarathna.sociallink.time.dateToday
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.today.wishText
import io.github.vedarathna.sociallink.work.buildSummary
import io.github.vedarathna.sociallink.work.reminderTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

/** Notifications while the program runs: the morning summary, and reminders with a time. */
class DesktopReminders(private val scope: CoroutineScope, private val notes: Notifier, private val memory: File, private val app: () -> AppContainer) : Reminders, ClockJobs {
    private var clock: Job? = null

    override fun start() { if (clock == null) clock = Clock(scope).start(FileClockMemory(memory), this) }
    /** Clearing this computer must not leave names behind. */
    override fun dataChanged() { scope.launch { if (!app().repo.phone.first().welcomeDone) notes.cancelAll() } }
    override fun synced() {}
    override fun settingsChanged() {}
    override fun test() = notes.show(Note("test", text(Res.string.test_title), text(Res.string.test_text), "open/today"))

    override suspend fun summaryMinute(): Int? = app().repo.phone.first().takeIf { it.remindersOn && it.welcomeDone }?.summaryMinute

    override suspend fun summary(day: LocalDate) {
        val s = buildSummary(Rules(app().repo.ready(), dateToday())) ?: return
        if (s.lines.isNotEmpty()) {
            val n = s.lines.size
            notes.show(if (n == 1) Note("today", s.lines[0], null, "open/today") else Note("today", text(Res.plurals.things_today, n, n), s.lines.joinToString("\n"), "open/today"))
        }
        // A computer shows each as a pop-up of its own, so only a few.
        for (d in s.birthdays.take(3)) {
            val c = d.contact
            notes.show(Note("birthday-" + c.id, text(Res.string.notify_birthday, c.name), null, "open/person/" + c.id, buildList {
                if (c.phone.isNotBlank()) add(NoteAction(text(Res.string.send_wish), "wish/${c.id}/${d.date.key}"))
                add(NoteAction(text(Res.string.done), "done/" + d.key))
            }))
        }
        s.person?.let { p ->
            val c = p.contact
            notes.show(Note("person", text(Res.string.notify_catchup, c.name), p.daysSince?.let { text(Res.plurals.last_talked, it, it) } ?: text(Res.string.no_talk), "open/person/" + c.id, buildList {
                if (c.phone.isNotBlank()) add(NoteAction(text(Res.string.call), "call/" + c.id))
                add(NoteAction(text(Res.string.later), "later/" + c.id))
            }))
        }
    }

    override suspend fun reminders(span: Span): Boolean {
        val phone = app().repo.phone.first()
        if (!phone.welcomeDone || !phone.remindersOn) return false
        val data = app().repo.ready()
        val due = data.events.filter { e -> reminderTime(e)?.let { it in span } == true }
        for (e in due) notes.show(Note("reminder-" + e.id, e.title, data.names(e.people).ifEmpty { null }, "open/event/" + e.id,
            listOf(NoteAction(text(Res.string.done), "remindDone/" + e.id), NoteAction(text(Res.string.tomorrow), "remindTomorrow/" + e.id))))
        return due.isNotEmpty()
    }

    /** What a button on a notification asked for, unless it only opens a screen. */
    suspend fun act(link: AppLink) {
        val app = app()
        val data = app.repo.ready()
        val id = link.rest
        when (link.verb) {
            Verb.OPEN -> {}
            Verb.DONE -> { app.actions.reminderDone(id); notes.cancel("birthday-" + id.substringBefore('|')) }
            Verb.LATER -> { app.actions.catchUpLater(id); notes.cancel("person") }
            Verb.REMIND_DONE -> { data.event(id)?.let { app.actions.remindDone(it) }; notes.cancel("reminder-$id") }
            Verb.REMIND_TOMORROW -> { data.event(id)?.let { app.actions.remindTomorrow(it) }; notes.cancel("reminder-$id") }
            Verb.CALL -> data.contact(id)?.let { callPerson(app, it) }
            Verb.WISH -> data.contact(id.substringBefore('/'))?.let { whatsApp(app, it, wishText(id.substringAfter('/'), it.first, app.repo.phone.first())) }
        }
    }
}
