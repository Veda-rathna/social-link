package io.github.vedarathna.sociallink.data

import io.github.vedarathna.sociallink.time.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** What More shows about saving. [waiting] = changes that are not in Google Drive yet; always 0 while it is not connected. */
data class SyncState(val running: Boolean = false, val waiting: Int = 0, val error: String? = null)

/** The person's Google Drive. [device] names this phone there. */
class Cloud(val google: GoogleAccess, private val device: () -> String, private val http: Http) {
    private fun drive(token: suspend () -> String) = Drive(http, google::forget, token)
    suspend fun about(token: String): Pair<String, String> = drive { token }.about()
    /** For the files shared with Lifora. They have a permission of their own. */
    fun files(email: String) = drive { google.fileToken(email) }
    fun copy(token: suspend () -> String) = DriveCopy(drive(token), device())
}

/**
 * The only place that changes data. Every change is saved on the phone. When the person has connected Google, a copy also goes
 * to their own Google Drive, and changes from their other phones come in. Screens read [snapshot] and never wait for the network.
 */
class Repo(private val dao: RecordDao, val prefs: Prefs, val cloud: Cloud, private val old: OldAccount, private val scope: CoroutineScope) {
    private val rows = LinkedHashMap<String, RecordRow>()
    private var parsed = HashMap<String, Pair<String, JsonObject>>()
    /** Google Drive is connected. */
    private var connected = false
    /** The rows know what is in a Google Drive, also while it is disconnected for a time. */
    private var attached = false
    private val write = Mutex()
    private val syncing = Mutex()

    private val _snapshot = MutableStateFlow<Snapshot?>(null)
    /** Null only while the phone database is being opened. */
    val snapshot: StateFlow<Snapshot?> = _snapshot
    private val _sync = MutableStateFlow(SyncState())
    val sync: StateFlow<SyncState> = _sync
    val phone: Flow<PhoneSettings> = prefs.flow

    /** Called after every change. The app refreshes reminders and the widget, and asks for a background sync. */
    var onChange: () -> Unit = {}

    suspend fun load() = locked {
        if (_snapshot.value != null) return@locked
        dao.all().forEach { rows[it.id] = it }
        connected = phone.first().google.isNotEmpty(); attached = prefs.drive().account.isNotEmpty()
        publish()
    }

    /** Waits until the data is ready. For background work. */
    suspend fun ready(): Snapshot { load(); return _snapshot.value!! }

    private suspend fun <T> locked(block: suspend () -> T): T = withContext(Dispatchers.Default) { write.withLock { block() } }

    private fun publish() {
        val next = HashMap<String, Pair<String, JsonObject>>()
        // Only records whose text changed are read again.
        for (r in rows.values) if (!r.deleted) next[r.id] = parsed[r.id]?.takeIf { it.first === r.data } ?: (r.data to AppJson.parseToJsonElement(r.data).jsonObject)
        parsed = next
        _snapshot.value = Snapshot(next.values.map { it.second })
        _sync.update { it.copy(waiting = if (connected) rows.values.count { r -> r.dirty } else 0) }
    }

    /**
     * Saves and deletes records together. Returns a function that undoes exactly this change.
     */
    suspend fun change(save: List<JsonObject> = emptyList(), delete: List<String> = emptyList()): suspend () -> Unit {
        val before = HashMap<String, JsonObject?>()
        locked {
            val now = nowMillis()
            for (j in save) before[j.str("id")] = parsed[j.str("id")]?.second
            for (id in delete) before[id] = parsed[id]?.second
            val changed = save.map { j -> val d = j.edit("updated" to now); val row = rows[d.str("id")]; RecordRow(d.str("id"), d.toString(), row?.base?.takeIf { row.error != UNSURE }, dirty = true) }
            // A new record may already be in Drive although the answer never arrived, so it is remembered as deleted too.
            val marked = delete.mapNotNull { rows[it] }.mapNotNull { row -> if (row.base != null) row.copy(dirty = true, deleted = true) else if (attached) row.copy(base = row.data, dirty = true, deleted = true, error = UNSURE) else null }
            val gone = delete.filter { id -> marked.none { it.id == id } }
            dao.apply(changed + marked, gone)
            (changed + marked).forEach { rows[it.id] = it }; gone.forEach { rows.remove(it) }
            publish()
        }
        onChange()
        return { change(save = before.values.filterNotNull(), delete = before.filterValues { it == null }.keys.toList()) }
    }

    private var soon: Job? = null

    /** Syncs after a short pause, so that quick edits go together. A sync that has started is never cut off. */
    fun syncSoon() {
        if (!connected) return
        soon?.cancel()
        soon = scope.launch { delay(3000); scope.launch { runCatching { syncNow() } } }
    }

    /** Reminders and the widget may need new data after a sync. */
    var onSynced: () -> Unit = {}

    /** Runs after every sync that worked, as a part of it, so that background work waits for it too. It must not call [syncNow]. */
    var afterSync: suspend () -> Unit = {}
    /** The running number of the copy in Drive that this device knows. */
    suspend fun basis(): Int = prefs.drive().mark.substringBefore(':').toIntOrNull() ?: 0

    /** Brings the phone and Google Drive in step, when it is connected. Returns false when it should be tried again later. */
    suspend fun syncNow(): Boolean = syncing.withLock {
        load()
        val moved = leaveOldAccount()
        val p = phone.first()
        if (p.google.isEmpty() || p.signInAgain) return@withLock moved
        _sync.update { it.copy(running = true, error = null) }
        try {
            exchange(cloud.copy { cloud.google.token(p.google) })
            _sync.update { it.copy(running = false) }
            afterSync()
            onSynced()
            moved
        } catch (e: NetError) {
            if (e.status == NetError.SIGN_IN) prefs.askAgain(true)
            _sync.update { it.copy(running = false, error = e.message) }
            !e.later
        }
    }

    /** Fetches what is newer in Drive, then saves what is newer here. */
    private suspend fun exchange(copy: DriveCopy) {
        repeat(6) {
            when (val a = copy.read(prefs.drive().mark)) {
                DriveCopy.Answer.Same -> {}
                // Nothing is there yet, or the person deleted it in Drive's own settings: this phone's data goes there.
                DriveCopy.Answer.Empty -> { detach(); prefs.setMark("") }
                is DriveCopy.Answer.Newer -> { take { mergeRemote(rows, a.records) }; prefs.setMark(a.mark) }
            }
            val (waiting, all) = locked { rows.values.filter { it.dirty } to rows.values.filter { !it.deleted }.associate { it.id to parsed.getValue(it.id).second } }
            if (waiting.isNotEmpty()) { prefs.setMark(copy.write(all, prefs.drive().mark) ?: return@repeat); confirm(waiting) }
            if (prefs.drive().purge) { copy.forgetOld(prefs.drive().mark); prefs.setPurge(false) }
            prefs.update { it.copy(lastSync = nowMillis()) }
            return
        }
        throw NetError(429, "Another device is saving at the same time. It will be tried again.")
    }

    private suspend fun take(merge: () -> Merge) = locked {
        val m = merge()
        dao.apply(m.save, m.remove)
        m.save.forEach { rows[it.id] = it }; m.remove.forEach { rows.remove(it) }
        publish()
    }

    /** Forgets what is known about any copy elsewhere: every record counts as new. */
    private suspend fun detach() = locked {
        val (gone, kept) = rows.values.partition { it.deleted }
        val save = kept.map { it.copy(base = null, dirty = true, error = null) }
        dao.apply(save, gone.map { it.id }); save.forEach { rows[it.id] = it }; gone.forEach { rows.remove(it.id) }
        publish()
    }

    /** Drive has [sent]. A record edited again meanwhile stays dirty, now compared with what was sent. */
    private suspend fun confirm(sent: List<RecordRow>) = locked {
        val save = ArrayList<RecordRow>(); val remove = ArrayList<String>()
        for (r in sent) {
            val cur = rows[r.id]
            if (r.deleted) { if (cur != null && cur.deleted) remove += r.id else if (cur != null) save += cur.copy(base = null, dirty = true) }
            else if (cur != null) save += cur.copy(base = r.data, dirty = cur.deleted || cur.data != r.data, error = null)
        }
        dao.apply(save, remove); save.forEach { rows[it.id] = it }; remove.forEach { rows.remove(it) }
        publish()
    }

    // ---- Google Drive ----

    /**
     * Connects the Google account that [token] belongs to, or renews its permission. What is on this phone and what is in Drive are
     * put together, nothing is lost. Throws [NetError] when it did not work; the data on this phone is safe then too.
     */
    suspend fun connect(token: String) {
        syncing.withLock {
            load()
            val (name, email) = cloud.about(token)
            val now = phone.first().google
            if (now.isNotEmpty() && !now.equals(email, ignoreCase = true)) throw NetError(403, "Your data is in the Google Drive of $now. Pick that account, or disconnect it first to use another one.")
            leaveOldAccount(last = true)
            if (!prefs.drive().account.equals(email, ignoreCase = true)) { detach(); prefs.attach(email); attached = true }
            exchange(cloud.copy { token })
            prefs.connect(email, name); locked { connected = true; publish() }
            _sync.update { it.copy(error = null) }
        }
        onChange(); onSynced()
    }

    /** Stops using Google Drive. The data stays on this phone, and the copy stays in Drive. */
    suspend fun disconnect() { soon?.cancel(); prefs.disconnect(); runCatching { cloud.google.disconnected() }; syncing.withLock { locked { connected = false; publish() }; _sync.update { SyncState() } } }

    /** Older copies in Drive go as well, once everything is up to date there. */
    suspend fun forgetHistory() { if (attached) prefs.setPurge(true) }

    /** Updating from 0.10: fetches what the phone did not have yet, once, then deletes the old sign-in. Returns false when it has to be tried again. */
    private suspend fun leaveOldAccount(last: Boolean = false): Boolean {
        val since = prefs.oldAccountSince() ?: return true
        val key = prefs.oldKey()
        if (key != null) try {
            // Only additions and changes: something missing there may be missing for another reason than being deleted.
            val records = old.records(key)
            take { Merge(mergeRemote(rows, records).save, emptyList()) }
        } catch (e: NetError) {
            if (e.later && !last && nowMillis() - since < 14 * 86_400_000L) return false
        }
        detach()
        prefs.forgetOldAccount()
        return true
    }

    /** Called before the data leaves the phone. */
    var beforeClear: suspend () -> Unit = {}

    /** Removes all data and settings from this phone. The copy in Google Drive stays. Ask first when changes are still waiting. */
    suspend fun clearPhone() = syncing.withLock {
        soon?.cancel()
        runCatching { beforeClear() }
        runCatching { cloud.google.disconnected() }
        locked { prefs.clear(); dao.clear(); rows.clear(); connected = false; attached = false; publish() }
        _sync.update { SyncState() }
        onChange()
    }
}

/** In [RecordRow.error]: whether the record is in Drive is not known. */
private const val UNSURE = "unsure"

class Merge(val save: List<RecordRow>, val remove: List<String>)

/**
 * Brings the records of the copy in Drive into the phone's. Fields changed on the phone and not yet sent are kept,
 * other fields take the value from Drive. If something was deleted on either side, the deletion stands.
 */
fun mergeRemote(local: Map<String, RecordRow>, remote: Map<String, JsonObject>): Merge {
    val save = ArrayList<RecordRow>(); val remove = ArrayList<String>()
    for ((id, r) in remote) {
        val text = r.toString(); val row = local[id]
        when {
            row == null -> save += RecordRow(id, text, text, dirty = false)
            !row.dirty -> if (row.data != text) save += row.copy(data = text, base = text)
            row.deleted -> if (row.base != text || row.error != null) save += row.copy(base = text, error = null)
            row.base == text -> Unit
            else -> {
                val mine = AppJson.parseToJsonElement(row.data).jsonObject
                val merged = row.base?.let { mergeFields(AppJson.parseToJsonElement(it).jsonObject, mine, r) } ?: newest(mine, r)
                save += row.copy(data = merged.toString(), base = text, dirty = merged != r, error = null)
            }
        }
    }
    for (row in local.values) if (row.id !in remote && row.base != null) remove += row.id
    return Merge(save, remove)
}

/** Fields changed since [base] on this side win over [theirs]. */
fun mergeFields(base: JsonObject, mine: JsonObject, theirs: JsonObject): JsonObject {
    val out = theirs.toMutableMap()
    for (k in mine.keys + base.keys) if (mine[k] != base[k]) { val v = mine[k]; if (v == null) out.remove(k) else out[k] = v }
    return JsonObject(out)
}
