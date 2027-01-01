package io.github.vedarathna.sociallink.work

import io.github.vedarathna.sociallink.AppContainer
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.platform.Tie
import io.github.vedarathna.sociallink.platform.warn
import io.github.vedarathna.sociallink.rules.*
import io.github.vedarathna.sociallink.time.nowMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** What is wrong with the connection. The app goes on with what it knew before. */
enum class TieProblem {
    /** Google asks for the permission again. */
    SIGN_IN,
    /** The shared files are no longer there, or were never opened for this app. */
    GONE,
    /** Lifora's file cannot be read. */
    BAD,
    /** Lifora is newer than this app understands. */
    UPDATE,
    /** Google did not answer. It is tried again by itself. */
    LATER,
}

/** [busy] = connecting or disconnecting. [error] says why that did not work. */
data class TogetherState(val busy: Boolean = false, val error: String? = null, val problem: TieProblem? = null)

/** Something from Lifora to tell in one line. */
enum class TieNews { MOVED, GONE, ASK, REFUSED, LEFT, CONNECTED }

/**
 * Keeps Social Link and Lifora in step, for people who use both and have connected them. Each app writes one file in a folder of the
 * person's own Google Drive and reads the other's. docs/together/FORMAT.md says exactly how.
 *
 * What came from Lifora stays apart from the person's records: it is a note on this device, never in a backup or a calendar.
 */
@OptIn(ExperimentalUuidApi::class)
class Together(private val app: AppContainer, val tie: Tie) {
    private val repo = app.repo
    private val lock = Mutex()
    private val _state = MutableStateFlow(TogetherState())
    val state: StateFlow<TogetherState> = _state
    private val _file = MutableStateFlow<LiforaFile?>(null)
    /** What Lifora last shared. Null while nothing is connected, and until the first file came. */
    val file: StateFlow<LiforaFile?> = _file
    /** The next thing to tell the person. The screen sets it back to null. */
    val news = MutableStateFlow<TieNews?>(null)

    /** The pair and the mark of what is in [_file], and the same for our own file. */
    private var seen: Pair<String, String>? = null
    private var mine: Pair<String, JsonObject>? = null
    /** The ids of requests that are in our file, so Lifora may have read them already. */
    private val sent = HashSet<String>()
    /** Our file was made from a newer copy than this device has. Once is a delay at Google, twice means the copy was put back to an older one. */
    private var behind = false

    private val connection get() = repo.snapshot.value?.together

    /** Called after each sync of the app's own data. */
    suspend fun run() = lock.withLock { withContext(Dispatchers.Default) {
        try {
            val c = connection
            val email = repo.phone.first().google
            when {
                c == null || !c.on -> { if (c != null && !c.told && email.isNotEmpty()) leave(c, email); forget() }
                email.isNotEmpty() -> { restore(c); exchange(c, email); }
            }
        } catch (e: CancellationException) { throw e
        } catch (e: NetError) {
            problem(when (e.status) { NetError.SIGN_IN -> TieProblem.SIGN_IN; 404 -> TieProblem.GONE; else -> TieProblem.LATER })
        } catch (e: Exception) { warn("Lifora not in step", e); problem(TieProblem.LATER) }
    } }

    private fun problem(p: TieProblem?) = _state.update { it.copy(problem = p) }

    /** What Lifora shared last time, from this device. Call once the data is ready, so that it shows without a connection too. */
    suspend fun open() = lock.withLock { withContext(Dispatchers.Default) { connection?.takeIf { it.on }?.let { restore(it) } } }

    private suspend fun restore(c: Connection) {
        if (seen?.first == c.pair) return
        val kept = repo.prefs.note(NOTE).first() ?: return
        val (pair, sum) = kept.substringBefore('\n').split(' ').let { it[0] to it.getOrElse(1) { "" } }
        if (pair != c.pair) return
        (readLifora(kept.substringAfter('\n'), c.pair, tie.test) as? LiforaRead.Good)?.let { _file.value = it.file; seen = pair to sum }
    }
    private suspend fun forget() {
        if (_file.value != null || repo.prefs.note(NOTE).first() != null) repo.prefs.setNote(NOTE, null)
        _file.value = null; seen = null; mine = null; sent.clear(); problem(null)
    }

    private suspend fun exchange(c: Connection, email: String) {
        val drive = repo.cloud.files(email)
        val problem = read(drive, c)
        val f = _file.value
        if (f != null && problem == null) {
            if (f.state == TieState.OFF) { repo.change(listOf(c.json.edit("state" to "off")), (repo.snapshot.value!!.requests).map { it.str("id") }); news.value = TieNews.LEFT; return }
            val changes = carryOut(repo.snapshot.value!!, c, f, nowMillis())
            changes.refused.lastOrNull()?.let { why -> news.value = when (why) { "moved" -> TieNews.MOVED; "gone" -> TieNews.GONE; "ask" -> TieNews.ASK; else -> TieNews.REFUSED } }
            if (changes.any) repo.change(changes.save, changes.delete)
        }
        // Only what is safe in the app's own copy goes into the shared file. The sync after a change comes back here.
        if (repo.sync.value.waiting == 0) write(drive, c)
        problem(problem)
    }

    /** Reads Lifora's file when it changed. What cannot be trusted never takes the place of what was there. */
    private suspend fun read(drive: Drive, c: Connection): TieProblem? {
        val info = drive.info(c.theirs)
        if (info.trashed) return TieProblem.GONE
        if (info.size > TOGETHER_MAX) return TieProblem.BAD
        if (seen == c.pair to info.sum && info.sum.isNotEmpty()) return null
        val text = drive.download(c.theirs).also { if (it.size > TOGETHER_MAX) return TieProblem.BAD }.decodeToString()
        return when (val r = readLifora(text, c.pair, tie.test)) {
            is LiforaRead.Good -> {
                if (r.file.state == TieState.ON && _file.value?.state != TieState.ON && seen != null) news.value = TieNews.CONNECTED
                _file.value = r.file; seen = c.pair to info.sum
                repo.prefs.setNote(NOTE, "${c.pair} ${info.sum}\n$text"); null
            }
            LiforaRead.Bad -> TieProblem.BAD
            LiforaRead.Newer -> TieProblem.UPDATE
        }
    }

    private suspend fun write(drive: Drive, c: Connection) {
        val info = drive.info(c.mine)
        if (info.trashed) throw NetError(404, "")
        val there = mine?.takeIf { it.first == info.sum && info.sum.isNotEmpty() }?.second
            ?: if (info.size > TOGETHER_MAX) null else runCatching { AppJson.parseToJsonElement(drive.download(c.mine).decodeToString()) as? JsonObject }.onFailure { if (it is NetError || it is CancellationException) throw it }.getOrNull()
        val basis = repo.basis()
        val next = fitting(socialLinkFile(repo.snapshot.value!!, c, tie.test, basis, stamp(), app.today(), nowMillis(), _file.value), app.today())
        if (there != null && sameFile(there, next)) { behind = false; mine = info.sum to there; remember(next); return }
        if (there != null && there.str("pair") == c.pair && (there.long("basis") ?: 0) > basis && !behind) { behind = true; return }
        behind = false
        remember(next)
        mine = drive.replace(c.mine, next.toString()) to next
    }
    private fun remember(file: JsonObject) { sent.clear(); (file["requests"] as? kotlinx.serialization.json.JsonArray)?.forEach { sent += (it as JsonObject).str("id") } }

    private suspend fun leave(c: Connection, email: String) {
        val drive = repo.cloud.files(email)
        try { drive.replace(c.mine, socialLinkFile(repo.snapshot.value!!, c, tie.test, repo.basis(), stamp(), app.today(), nowMillis(), null).toString()) } catch (e: NetError) { if (e.status != 404) throw e }
        repo.change(listOf(c.json.edit("told" to true)))
    }

    private fun stamp() = Instant.fromEpochSeconds(nowMillis() / 1000).toString()

    // ---- What the person does ----

    /** Runs until it is done, even if the screen closes. */
    private fun work(block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null) }
        app.scope.launch {
            try { block() }
            catch (e: NetError) { if (e.status != NetError.CANCELLED) _state.update { it.copy(error = if (e.status == 404) text404 else e.message) } }
            finally { _state.update { it.copy(busy = false) } }
        }
    }
    private val text404 = "The shared files could not be opened. Use the same Google account in both apps."

    /**
     * Starts the connection. Without [files] this app makes the folder and both files. With [files], Lifora has made them
     * and the person picks both on Google's page.
     */
    fun connect(files: List<String> = emptyList()) = work {
        val email = repo.phone.first().google.ifEmpty { throw NetError(NetError.SIGN_IN, "Connect Google Drive first.") }
        // Another device of the person may have connected already.
        if (!repo.syncNow() || repo.sync.value.error != null) throw NetError(NetError.OFFLINE, repo.sync.value.error ?: "There is no connection to Google.")
        if (files.isEmpty() && connection?.on == true) return@work
        val record = if (files.isEmpty()) start(email) else join(email, files)
        // What was asked in an earlier connection means nothing to the new one.
        val s = repo.snapshot.value!!
        repo.change(listOf(record), (s.requests + s.carried).map { it.str("id") })
        repo.syncNow()
    }

    private suspend fun start(email: String): JsonObject {
        repo.cloud.google.allowFiles(email)
        val drive = repo.cloud.files(email)
        val pair = "p-" + Uuid.random().toHexString()
        fun empty(name: String) = JsonObject(emptyMap()).edit("format" to TOGETHER_FORMAT, "version" to TOGETHER_VERSION, "app" to name, "pair" to pair, "state" to "new", "basis" to 0, "written" to stamp(), "test" to true.takeIf { tie.test }).toString()
        val folder = drive.makeFolder(tie.folder)
        val mine = drive.makeFile("from-social-link.json", folder, empty("social-link"))
        val theirs = drive.makeFile("from-lifora.json", folder, empty("lifora"))
        return record(pair, mine, theirs)
    }

    private suspend fun join(email: String, files: List<String>): JsonObject {
        val picked = repo.cloud.google.allowFiles(email, files)
        if (!picked.containsAll(files)) throw NetError(400, if (picked.any { it in files }) "Only one file was picked. Try again and pick both files." else "The two files were not picked. Try again and pick both files.")
        val drive = repo.cloud.files(email)
        val heads = files.associateWith { id ->
            if (drive.info(id).size > TOGETHER_MAX) JsonObject(emptyMap())
            else runCatching { AppJson.parseToJsonElement(drive.download(id).decodeToString()) as JsonObject }.onFailure { if (it is NetError || it is CancellationException) throw it }.getOrDefault(JsonObject(emptyMap()))
        }
        fun of(name: String) = heads.entries.singleOrNull { (_, o) -> o.str("format") == TOGETHER_FORMAT && o.str("app") == name && o.bool("test") == tie.test && o.str("pair").isNotEmpty() }
        val ours = of("social-link"); val theirs = of("lifora")
        if (ours == null || theirs == null || ours.value.str("pair") != theirs.value.str("pair")) throw NetError(400, "These are not the files of Social Link and Lifora. Open Lifora and start from there again.")
        if (theirs.value.str("state") == "off") throw NetError(400, "Lifora has ended this connection. Open Lifora and start from there again.")
        return record(ours.value.str("pair"), ours.key, theirs.key)
    }

    private fun record(pair: String, mine: String, theirs: String): JsonObject {
        // The switches stay as they were.
        val old = connection?.json ?: JsonObject(emptyMap())
        return old.edit("id" to Connection.ID, "kind" to "together", "pair" to pair, "mine" to mine, "theirs" to theirs, "state" to "on", "told" to null)
    }

    /** Google's page once more, after the permission was lost. */
    fun allowAgain() = work {
        val c = connection ?: return@work
        repo.cloud.google.allowFiles(repo.phone.first().google, listOf(c.mine, c.theirs))
        repo.syncNow()
    }

    /** The data of this app stays. What came from Lifora goes from this device. */
    fun disconnect() = work {
        val s = repo.snapshot.value!!
        val c = s.together ?: return@work
        repo.change(listOf(c.json.edit("state" to "off", "told" to null)), (s.requests + s.carried + s.joined).map { it.str("id") })
        lock.withLock { forget() }
        repo.syncNow()
    }

    /** Switches one of the lists on or off: "birthdays", "reminders" or "events". */
    fun share(what: String, on: Boolean) { app.scope.launch { switching.withLock { connection?.let { repo.change(listOf(it.json.edit(what to if (on) null else "false"))) } } } }
    /** Two switches tapped quickly must not undo each other. */
    private val switching = Mutex()

    /** Ticks a task in Lifora, or takes the tick away. It shows at once, and Lifora does it the next time it looks. */
    suspend fun tick(t: LiforaTask, on: Boolean): Done {
        val before = requests("tick", "untick", t.id).filter { it.str("id") !in sent }.map { it.str("id") }
        // A tick that Lifora has not seen can simply go.
        if (on == t.done) { if (requests("tick", "untick", t.id).all { it.str("id") in before }) return Done(Message.DISMISSED, "", repo.change(delete = before)) }
        repo.change(listOf(request(if (on) "tick" else "untick", t.id, "date" to t.date?.toString().orEmpty())), before)
        return if (on) Done(Message.DONE, t.title) { tick(t, false) } else Done(Message.DISMISSED)
    }

    /** Links people in Lifora to people here. [add] = names that become new people here first. */
    suspend fun match(links: Map<String, String>, add: List<LiforaName>): Done {
        val now = nowMillis()
        val people = add.associateWith { newItem("contact", "c", "name" to it.name, "cats" to listOf("friend"), "cat" to "friend", "added" to now) }
        val all = links + people.map { (n, p) -> n.key to p.str("id") }
        val old = all.keys.flatMap { requests("match", "unmatch", it) }.map { it.str("id") }
        return Done(Message.SAVED, "", repo.change(people.values + all.map { (key, person) -> request("match", key, "person" to person) }, old))
    }
    suspend fun unmatch(key: String): Done = Done(Message.DISMISSED, "", repo.change(listOf(request("unmatch", key)), requests("match", "unmatch", key).map { it.str("id") }))

    private fun requests(a: String, b: String, of: String) = repo.snapshot.value!!.requests.filter { it.str("of") == of && (it.str("do") == a || it.str("do") == b) }
    private fun request(verb: String, of: String, vararg more: Pair<String, Any?>) =
        newItem("treq", "r", "do" to verb, "of" to of, "at" to Instant.fromEpochMilliseconds(nowMillis()).toString(), *more)

    /** Opens Lifora. False when it is not on this device. */
    fun openLifora(rest: String = ""): Boolean = app.platform.open("${tie.lifora}://open$rest")
    fun openConnect(): Boolean = connection?.let { openLifora("?action=connect&files=" + urlPart(it.mine) + "," + urlPart(it.theirs)) } ?: openLifora()

    private companion object { const val NOTE = "together" }
}
