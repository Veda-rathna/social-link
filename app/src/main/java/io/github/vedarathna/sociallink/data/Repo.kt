package io.github.vedarathna.sociallink.data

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

/** What More shows about saving. [refused] = changes the server would not accept. */
data class SyncState(val running: Boolean = false, val waiting: Int = 0, val refused: Int = 0, val error: String? = null)

/**
 * The only place that changes data. Every change is saved on the phone first, then sent when there is a connection.
 * Screens read [snapshot] and never wait for the network.
 */
class Repo(private val dao: RecordDao, val prefs: Prefs, val api: Api, private val scope: CoroutineScope) {
    private val rows = LinkedHashMap<String, RecordRow>()
    private var parsed = HashMap<String, Pair<String, JsonObject>>()
    private var shares = JsonObject(emptyMap())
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
        shares = prefs.shares()?.let { runCatching { AppJson.parseToJsonElement(it).jsonObject }.getOrNull() } ?: shares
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
        _snapshot.value = Snapshot(next.values.map { it.second }, parseSharesIn(shares), parseSharesOut(shares))
        _sync.update { it.copy(waiting = rows.values.count { r -> r.dirty && r.error == null }, refused = rows.values.count { r -> r.error != null }) }
    }

    /**
     * Saves and deletes records together. Returns a function that undoes exactly this change.
     */
    suspend fun change(save: List<JsonObject> = emptyList(), delete: List<String> = emptyList()): suspend () -> Unit {
        val before = HashMap<String, JsonObject?>()
        locked {
            val now = System.currentTimeMillis()
            for (j in save) before[j.str("id")] = parsed[j.str("id")]?.second
            for (id in delete) before[id] = parsed[id]?.second
            val changed = save.map { j -> val d = j.edit("updated" to now); RecordRow(d.str("id"), d.toString(), rows[d.str("id")]?.base, dirty = true) }
            val marked = delete.mapNotNull { id -> rows[id]?.takeIf { it.base != null }?.copy(dirty = true, deleted = true, error = null) }
            val gone = delete.filter { rows[it]?.base == null }
            dao.apply(changed + marked, gone)
            (changed + marked).forEach { rows[it.id] = it }; gone.forEach { rows.remove(it) }
            publish()
        }
        onChange()
        return { change(save = before.values.filterNotNull(), delete = before.filterValues { it == null }.keys.toList()) }
    }

    private var soon: Job? = null

    /** Syncs after a short pause, so that quick edits are sent together. A sync that has started is never cut off. */
    fun syncSoon() {
        soon?.cancel()
        soon = scope.launch { delay(1500); scope.launch { runCatching { syncNow() } } }
    }

    /** Returns false when it should be tried again later. */
    suspend fun syncNow(): Boolean = syncing.withLock {
        load()
        if (!phone.first().hasSession) return@withLock true
        _sync.update { it.copy(running = true, error = null) }
        try {
            val remote = api.items().filter { it.str("id").isNotEmpty() }.associateBy { it.str("id") }
            val sh = runCatching { api.shares() }.getOrNull()
            locked {
                val m = mergeRemote(rows, remote)
                dao.apply(m.save, m.remove)
                m.save.forEach { rows[it.id] = it }; m.remove.forEach { rows.remove(it) }
                if (sh != null) { shares = sh; prefs.setShares(sh.toString()) }
                publish()
            }
            push()
            prefs.update { it.copy(lastSync = System.currentTimeMillis()) }
            _sync.update { it.copy(running = false) }
            onSynced()
            true
        } catch (e: ApiError) {
            if (e.status == 401) prefs.endSession()
            _sync.update { it.copy(running = false, error = e.message) }
            e.status == 401
        }
    }

    /** Reminders and the widget may need new data after a sync. */
    var onSynced: () -> Unit = {}

    private suspend fun push() {
        val waiting = locked { rows.values.filter { it.dirty && it.error == null } }
        val (gone, kept) = waiting.partition { it.deleted }
        // Many changes at once (an import, for example) go in a few larger requests.
        if (kept.size > 25) {
            var chunk = ArrayList<RecordRow>(); var size = 0
            suspend fun flush() { if (chunk.isEmpty()) return; api.putAll(chunk.map { AppJson.parseToJsonElement(it.data).jsonObject }); confirm(chunk); chunk = ArrayList(); size = 0 }
            for (r in kept) { if (size + r.data.length > 1_500_000 || chunk.size >= 500) flush(); chunk += r; size += r.data.length }
            flush()
        } else for (r in kept) sendOne(r) { api.put(AppJson.parseToJsonElement(r.data).jsonObject) }
        for (r in gone) sendOne(r) { api.delete(r.id) }
    }

    private suspend fun sendOne(r: RecordRow, send: suspend () -> Unit) {
        try { send() } catch (e: ApiError) {
            if (e.status !in listOf(400, 413, 415)) throw e
            locked { rows[r.id]?.takeIf { it.data == r.data }?.copy(error = e.message)?.let { dao.upsert(listOf(it)); rows[it.id] = it }; publish() }
            return
        }
        confirm(listOf(r))
    }

    /** The server has [sent]. A record edited again meanwhile stays dirty, now compared with what was sent. */
    private suspend fun confirm(sent: List<RecordRow>) = locked {
        val save = ArrayList<RecordRow>(); val remove = ArrayList<String>()
        for (r in sent) {
            val cur = rows[r.id]
            if (r.deleted) { if (cur != null && cur.deleted) remove += r.id else if (cur != null) save += cur.copy(base = null, dirty = true) }
            else if (cur != null) save += cur.copy(base = r.data, dirty = cur.deleted || cur.data != r.data)
        }
        dao.apply(save, remove); save.forEach { rows[it.id] = it }; remove.forEach { rows.remove(it) }
        publish()
    }

    /** Try refused changes again, or throw them away and take the server's version. */
    suspend fun retryRefused() { locked { val s = rows.values.filter { it.error != null }.map { it.copy(error = null) }; dao.upsert(s); s.forEach { rows[it.id] = it }; publish() }; onChange() }
    suspend fun discardRefused() {
        locked {
            val (known, new) = rows.values.filter { it.error != null }.partition { it.base != null }
            val s = known.map { it.copy(data = it.base!!, dirty = false, deleted = false, error = null) }
            dao.apply(s, new.map { it.id }); s.forEach { rows[it.id] = it }; new.forEach { rows.remove(it.id) }; publish()
        }
        onChange()
    }

    // ---- account ----

    class OtherAccount(val waiting: Int) : Exception("Another account's data is on this phone")

    /** Signs in, or signs in again after the session ended. Data of a different account is only replaced when [replace] is true. */
    suspend fun signIn(replace: Boolean = false, request: suspend (Api) -> SignIn) {
        load()
        val s = request(api)
        val old = phone.first().userId
        if (old.isNotEmpty() && old != s.user.id) { if (!replace) throw OtherAccount(_sync.value.waiting); signOut() }
        prefs.signIn(s)
        syncNow()
    }

    /** Called before the data of this account leaves the phone. */
    var beforeSignOut: suspend () -> Unit = {}

    /** Removes the sign-in key and all data from this phone. Ask first when changes are still waiting. */
    suspend fun signOut() {
        runCatching { beforeSignOut() }
        locked {
            prefs.clear(); dao.clear(); rows.clear(); shares = JsonObject(emptyMap()); publish(); onChange()
        }
    }

    suspend fun changePassword(current: String, next: String) { api.changePassword(current, next)?.let { prefs.setToken(it) } }
}

class Merge(val save: List<RecordRow>, val remove: List<String>)

/**
 * Brings the server's records into the phone's. Fields changed on the phone and not yet sent are kept,
 * other fields take the server's value. If something was deleted on either side, the deletion stands.
 */
fun mergeRemote(local: Map<String, RecordRow>, remote: Map<String, JsonObject>): Merge {
    val save = ArrayList<RecordRow>(); val remove = ArrayList<String>()
    for ((id, r) in remote) {
        val text = r.toString(); val row = local[id]
        when {
            row == null -> save += RecordRow(id, text, text, dirty = false)
            !row.dirty -> if (row.data != text) save += row.copy(data = text, base = text)
            row.deleted -> if (row.base != text) save += row.copy(base = text)
            row.base == text -> Unit
            else -> {
                val merged = mergeFields(row.base?.let { AppJson.parseToJsonElement(it).jsonObject }, AppJson.parseToJsonElement(row.data).jsonObject, r)
                save += row.copy(data = merged.toString(), base = text, dirty = merged != r, error = null)
            }
        }
    }
    for (row in local.values) if (row.id !in remote && row.base != null) remove += row.id
    return Merge(save, remove)
}

fun mergeFields(base: JsonObject?, mine: JsonObject, theirs: JsonObject): JsonObject {
    val out = theirs.toMutableMap()
    for (k in mine.keys + base?.keys.orEmpty()) if (mine[k] != base?.get(k)) { val v = mine[k]; if (v == null) out.remove(k) else out[k] = v }
    return JsonObject(out)
}
