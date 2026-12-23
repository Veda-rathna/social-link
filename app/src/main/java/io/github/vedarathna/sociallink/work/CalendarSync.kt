package io.github.vedarathna.sociallink.work

import android.content.Context
import android.util.Log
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
    /** [events] is entry key to the number of its event in the calendar and what was written. */
    @Serializable private class State(val calendar: Long, val events: Map<String, Pair<Long, String>>)
    private val lock = Mutex()

    suspend fun run(context: Context, app: AppContainer) = work(context) { calendar ->
        val s = app.repo.ready()
        val phone = app.repo.phone.first()
        if (!phone.welcomeDone) return@work
        val target = phone.calendarTo.toLongOrNull()
        var state = state(app)
        if (state != null && state.calendar != target) { forget(calendar, state); app.repo.prefs.setNote(NOTE, null); state = null }
        // The account of the calendar may have left the phone. Then wait until another one is chosen.
        if (target == null || calendar.calendars().none { it.id == target && it.canWrite }) return@work
        val today = app.today()
        val plan = planCalendar(calendarEntries(s, today, phone.calendarDates, phone.calendarEvents), state?.events.orEmpty().mapValues { Added(it.value.first, it.value.second) }, calendar.inside(target), today)
        val known = HashMap(plan.known)
        for (id in plan.remove) calendar.remove(id)
        for ((id, e) in plan.change) calendar.change(id, e)
        try { for (e in plan.add) calendar.add(target, e)?.let { known[e.key] = Added(it, e.hash) } }
        finally { app.repo.prefs.setNote(NOTE, AppJson.encodeToString(State(target, known.mapValues { it.value.event to it.value.hash }))) }
    }

    /** Takes everything this phone added out of the calendar again, before the data leaves the phone. */
    suspend fun leave(context: Context, app: AppContainer) = work(context) { calendar -> state(app)?.let { forget(calendar, it); app.repo.prefs.setNote(NOTE, null) } }

    private suspend fun state(app: AppContainer) = app.repo.prefs.note(NOTE).first()?.let { runCatching { AppJson.decodeFromString<State>(it) }.getOrNull() }
    private fun forget(calendar: CalendarSource, state: State) { val inside = calendar.inside(state.calendar); state.events.values.forEach { (id, _) -> if (id in inside) calendar.remove(id) } }

    private suspend fun work(context: Context, block: suspend (CalendarSource) -> Unit) = lock.withLock {
        if (PhoneCalendar.allowed(context)) withContext(Dispatchers.IO) { runCatching { block(PhoneCalendar.source(context)) }.onFailure { Log.w("SocialLink", "Calendar not updated", it) } }
    }
}
