package io.github.vedarathna.sociallink.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okio.Buffer
import okio.ByteString.Companion.encodeUtf8
import okio.GzipSink
import okio.GzipSource
import okio.buffer
import okio.use
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** All records by id. */
typealias Records = Map<String, JsonObject>

/**
 * The person's data in their Google Drive.
 *
 * Drive has no safe "replace this file only if nobody changed it", so a file is never replaced. Every save adds a new one that names
 * the copy it was made from ([Node.parents]), like a small history. The copy nobody built upon is the newest. When two phones save at the
 * same moment there are two of those, and whichever phone sees that first merges them. Copies that are far behind are deleted.
 *
 * [device] is a random name for this phone, so it can recognise a save of its own whose answer never arrived.
 */
@OptIn(ExperimentalUuidApi::class)
class DriveCopy(private val drive: Drive, private val device: String) {
    sealed interface Answer {
        /** Nothing newer than what this phone knows. */
        data object Same : Answer
        /** There is no copy at all. */
        data object Empty : Answer
        /** [mark] is how to name this copy the next time. */
        class Newer(val records: Records, val mark: String) : Answer
    }

    /** One saved copy. [key] is its name in the history: random for a save, made from the parents for a merge, so two phones that merge the same pair get the same key. */
    private class Node(val file: String, val created: String, val key: String, val step: Int, val parents: List<String>, val device: String) { val mark get() = Mark(step, key, file) }
    private class Mark(val step: Int, val key: String, val file: String) {
        override fun toString() = "$step:$key:$file"
        companion object { fun of(s: String?): Mark? = s?.split(':', limit = 3)?.takeIf { it.size == 3 }?.let { (n, k, f) -> n.toIntOrNull()?.let { Mark(it, k, f) } } }
    }

    /** The newest copy, unless it is the one named [known]. */
    suspend fun read(known: String?): Answer {
        val k = Mark.of(known)
        val nodes = nodes()
        if (nodes.isEmpty()) return if (k != null && drive.exists(k.file)) Answer.Same else Answer.Empty
        val head = head(nodes)
        return if (k != null && (head.key == k.key || behind(nodes, head, k))) Answer.Same else Answer.Newer(load(head), head.mark.toString())
    }

    /** Saves [records], made from the copy named [known]. Returns the name of the new copy, or null when another phone was faster: read first, then try again. */
    suspend fun write(records: Records, known: String?): String? {
        val k = Mark.of(known)
        val nodes = nodes()
        val head = if (nodes.isEmpty()) null else head(nodes)
        val parent = when {
            head == null -> k?.takeIf { drive.exists(it.file) }
            head.key == k?.key || k != null && behind(nodes, head, k) -> k
            else -> return null
        }
        val saved = add(records, Uuid.random().toString().take(13), (parent?.step ?: 0) + 1, listOfNotNull(parent?.key))
        runCatching { prune(nodes, saved) }
        return saved.mark.toString()
    }

    /** Deletes every copy older than [known], so nothing that was removed can be found there. */
    suspend fun forgetOld(known: String) {
        val k = Mark.of(known) ?: return
        for (n in nodes().sortedBy { it.step }) if (n.key != k.key && n.step <= k.step) drive.delete(n.file)
    }

    /** The list from Google can lag for a moment, and be older than what this phone knows. A copy that was really deleted does not count. */
    private suspend fun behind(nodes: List<Node>, head: Node, k: Mark) = head.step <= k.step && nodes.none { it.key == k.key } && drive.exists(k.file)

    private suspend fun nodes(): List<Node> = drive.list().mapNotNull { f ->
        Node(f.id, f.created, f.labels["k"] ?: return@mapNotNull null, f.labels["n"]?.toIntOrNull() ?: return@mapNotNull null, f.labels["p"].orEmpty().split(',').filter { it.isNotEmpty() }, f.labels["d"].orEmpty())
    }

    /** The newest copy. Copies that were saved side by side are merged first. */
    private suspend fun head(nodes: List<Node>): Node {
        var all = nodes
        while (true) {
            val used = all.flatMapTo(HashSet()) { it.parents }
            val heads = all.filter { it.key !in used }.distinctBy { it.key }.sortedWith(compareBy({ it.created }, { it.key }))
            if (heads.size == 1) return heads[0]
            // A history that goes in a circle cannot happen. If it did, the highest number is the newest.
            if (heads.isEmpty()) return all.maxBy { it.step }
            all = all + join(all, heads[0], heads[1])
        }
    }

    private suspend fun join(all: List<Node>, a: Node, b: Node): Node {
        val base = ancestors(all, a).intersect(ancestors(all, b)).maxByOrNull { it.step }?.let { load(it) }.orEmpty()
        val parents = listOf(a.key, b.key).sorted()
        // Where both changed the same thing, the later save wins.
        return add(mergeRecords(base, load(b), load(a)), "m" + short(parents.joinToString(",")), maxOf(a.step, b.step) + 1, parents)
    }

    private fun ancestors(all: List<Node>, of: Node): Set<Node> {
        val byKey = all.associateBy { it.key }
        val out = LinkedHashSet<Node>()
        val todo = ArrayDeque(of.parents)
        while (todo.isNotEmpty()) byKey[todo.removeFirst()]?.let { if (out.add(it)) todo += it.parents }
        return out
    }

    /** Deletes copies that are far behind, oldest first and stopping at the first failure: a copy must never outlive the one made from it, or it would look new. */
    private suspend fun prune(nodes: List<Node>, newest: Node) {
        val used = nodes.flatMapTo(HashSet()) { it.parents } + newest.parents
        val now = nodes.mapNotNull { at(it.created) }.maxOrNull() ?: return
        for (n in nodes.sortedBy { it.step }) {
            val old = (at(n.created)?.let { it < now - KEEP_SECONDS.seconds } == true) || n.step <= newest.step - KEEP_MOST
            if (n.step > newest.step - KEEP || !old) return
            if (n.key in used) drive.delete(n.file)
        }
    }
    private fun at(s: String) = runCatching { Instant.parse(s) }.getOrNull()

    private suspend fun load(n: Node): Records {
        val bytes = drive.download(n.file)
        val o = withContext(Dispatchers.Default) { runCatching { unpack(bytes) }.getOrNull() } ?: throw NetError(500, "The copy in Google Drive could not be read. Your data on this $deviceWord is safe.")
        if ((o.str("version").toDoubleOrNull() ?: 1.0) > VERSION) throw NetError(426, "Another device uses a newer Social Link. Update the app on this $deviceWord too.")
        return withContext(Dispatchers.Default) { recordsOf(o) }
    }

    private suspend fun add(records: Records, key: String, step: Int, parents: List<String>): Node {
        val bytes = withContext(Dispatchers.Default) { pack(JsonObject(emptyMap()).edit("app" to "social-link", "version" to VERSION, "items" to records.values.toList())) }
        val id = drive.create("social-link.json.gz", bytes, mapOf("k" to key, "n" to step.toString(), "p" to parents.joinToString(","), "d" to device))
        return Node(id, Clock.System.now().toString(), key, step, parents, device)
    }

    companion object {
        /** Rises when an older app could no longer read the copy. */
        const val VERSION = 1
        /** At least this many copies stay, for merging and as a safety net. */
        const val KEEP = 10
        /** Older ones go once they are ten minutes behind, or in any case beyond this many. */
        const val KEEP_MOST = 40
        private const val KEEP_SECONDS = 600L

        fun pack(o: JsonObject): ByteArray = Buffer().also { b -> GzipSink(b).buffer().use { it.writeUtf8(o.toString()) } }.readByteArray()
        fun unpack(b: ByteArray): JsonObject = AppJson.parseToJsonElement(GzipSource(Buffer().write(b)).buffer().use { it.readUtf8() }).jsonObject
        private fun short(s: String) = s.encodeUtf8().sha256().hex().take(16)
    }
}

/** The records of a copy in Drive or of a backup file. Anything without an id is skipped. */
fun recordsOf(o: JsonObject): Records = (o["items"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.filter { it.str("id").isNotEmpty() && it.str("kind").isNotEmpty() }.associateBy { it.str("id") }

/** Two copies made from [base], merged field by field. Where both changed the same field, [mine] wins. A deletion on either side stands. */
fun mergeRecords(base: Records, mine: Records, theirs: Records): Records {
    val out = LinkedHashMap<String, JsonObject>()
    for (id in theirs.keys + mine.keys) {
        val b = base[id]; val m = mine[id]; val t = theirs[id]
        if (m != null && t != null) out[id] = if (b == null) newest(m, t) else mergeFields(b, m, t)
        else if (b == null) out[id] = (m ?: t)!!
    }
    return out
}

/** The same record from two places that share no history: what was changed last wins, and fields only the other one has are kept. */
fun newest(mine: JsonObject, theirs: JsonObject): JsonObject {
    // A new phone has only standard settings, however new they are.
    val mineWins = mine.str("kind") != "settings" && (mine.str("updated").toDoubleOrNull() ?: 0.0) > (theirs.str("updated").toDoubleOrNull() ?: 0.0)
    return JsonObject(if (mineWins) theirs + mine else mine + theirs)
}
