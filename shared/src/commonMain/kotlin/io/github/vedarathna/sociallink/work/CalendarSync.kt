package io.github.vedarathna.sociallink.work

import io.github.vedarathna.sociallink.platform.warn
import io.github.vedarathna.sociallink.AppContainer
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.rules.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** Adds birthdays and events to the calendar the user chose, and keeps them right. Nothing goes the other way. */
object CalendarSync {
    private const val NOTE = "calendar"
    /** [events] is entry key to the id of its event in the calendar and what was written. */
    @Serializable private class State(val calendar: String, val events: Map<String, Pair<String, String>>)
    private val lock = Mutex()

    suspend fun run(app: AppContainer) = work(app) { calendar ->
        val s = app.repo.ready()
        val phone = app.repo.phone.first()
        if (!phone.welcomeDone) return@work
        val target = phone.calendarTo.ifEmpty { null }
        var state = state(app)
        if (state != null && state.calendar != target) { forget(calendar, state); app.repo.prefs.setNote(NOTE, null); state = null }
        // The account of the calendar may have left the phone. Then wait until another one is chosen.
        if (target == null || calendar.calendars().none { it.id == target && it.canWrite }) return@work
        val today = app.today()
        val plan = planCalendar(calendarEntries(s, today, phone.calendarDates, phone.calendarEvents), state?.events.orEmpty().mapValues { Added(it.value.first, it.value.second) }, calendar.inside(target), today)
        // When this fails halfway, the next run finds what was added by the key in its notes.
        val added = if (plan.add.isEmpty() && plan.change.isEmpty() && plan.remove.isEmpty()) emptyMap() else calendar.write(target, plan.add, plan.change, plan.remove)
        val known = plan.known + plan.add.mapNotNull { e -> added[e.key]?.let { e.key to Added(it, e.hash) } }
        app.repo.prefs.setNote(NOTE, AppJson.encodeToString(State(target, known.mapValues { it.value.event to it.value.hash })))
    }

    /** Takes everything this phone added out of the calendar again, before the data leaves the phone. */
    suspend fun leave(app: AppContainer) = work(app) { calendar -> state(app)?.let { forget(calendar, it); app.repo.prefs.setNote(NOTE, null) } }

    private suspend fun state(app: AppContainer) = app.repo.prefs.note(NOTE).first()?.let { runCatching { AppJson.decodeFromString<State>(it) }.getOrNull() }
    private suspend fun forget(calendar: CalendarSource, state: State) { val inside = calendar.inside(state.calendar); calendar.write(state.calendar, remove = state.events.values.map { it.first }.filter { it in inside }) }

    /** The lock is taken in the background too, so that one run never waits for the screen while another waits for it. */
    private suspend fun work(app: AppContainer, block: suspend (CalendarSource) -> Unit) = withContext(Dispatchers.Default) { lock.withLock {
        val calendar = app.platform.calendar
        if (app.platform.features.calendar && calendar.allowed()) runCatching { block(calendar) }.onFailure { warn("Calendar not updated", it) }
    } }
}
