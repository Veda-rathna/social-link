package io.github.vedarathna.sociallink.rules

import io.github.vedarathna.sociallink.data.Relation
import io.github.vedarathna.sociallink.data.Snapshot
import kotlin.math.abs

/** The person who uses the app. They have no contact record, so family links use this id for them. */
const val ME = "me"

/** What someone is to the person who uses the app. Nobody is asked for a gender, so the words are neutral. */
enum class Kin { YOU, PARTNER, PARENT, CHILD, SIBLING, GRANDPARENT, GRANDCHILD, GREAT_GRANDPARENT, GREAT_GRANDCHILD, AUNT_UNCLE, NIECE_NEPHEW, COUSIN, PARENT_IN_LAW, SIBLING_IN_LAW, CHILD_IN_LAW, STEP_PARENT, RELATIVE }

/**
 * Who belongs to whom, worked out from the "parent", "spouse" and "sibling" links. In a "parent" link, a is the parent of b.
 * Brothers and sisters share all parents that any of them has, so a parent has to be added only once.
 */
class Family(relations: List<Relation>, known: (String) -> Boolean) {
    /** The links that place someone in the tree. */
    val links: List<Relation> = relations.filter { it.type in PLACING && it.a != it.b && known(it.a) && known(it.b) }
    val members: Set<String> = links.flatMapTo(LinkedHashSet<String>().apply { add(ME) }) { listOf(it.a, it.b) }

    private val parents = HashMap<String, MutableSet<String>>()
    private val children = HashMap<String, MutableSet<String>>()
    private val partners = HashMap<String, MutableSet<String>>()
    /** Brothers and sisters by a "sibling" link, for example when no parent is known. */
    private val group = HashMap<String, Set<String>>()

    init {
        for (l in links) if (l.type == "sibling") {
            val all = group[l.a].orEmpty() + group[l.b].orEmpty() + l.a + l.b
            all.forEach { group[it] = all }
        }
        for (l in links) when (l.type) {
            "spouse" -> { partners.getOrPut(l.a) { LinkedHashSet() } += l.b; partners.getOrPut(l.b) { LinkedHashSet() } += l.a }
            // A link that would make someone their own ancestor is left out.
            "parent" -> group[l.b].orEmpty().ifEmpty { setOf(l.b) }.let { kids ->
                if (kids.none { it == l.a || isAncestor(it, l.a) }) kids.forEach { k -> parents.getOrPut(k) { LinkedHashSet() } += l.a; children.getOrPut(l.a) { LinkedHashSet() } += k }
            }
        }
    }

    fun parentsOf(id: String): Set<String> = parents[id].orEmpty()
    fun childrenOf(id: String): Set<String> = children[id].orEmpty()
    fun partnersOf(id: String): Set<String> = partners[id].orEmpty()
    fun siblingsOf(id: String): Set<String> = (group[id].orEmpty() + parentsOf(id).flatMap { childrenOf(it) }) - id

    fun isAncestor(old: String, young: String): Boolean {
        val seen = HashSet<String>(); val next = ArrayDeque(parentsOf(young))
        while (next.isNotEmpty()) { val p = next.removeFirst(); if (p == old) return true; if (seen.add(p)) next += parentsOf(p) }
        return false
    }

    /** Steps up from [id] to everyone above, itself included. Brothers and sisters without known parents meet in a parent nobody named. */
    private fun above(id: String): Map<String, Int> {
        val far = LinkedHashMap<String, Int>(); val next = ArrayDeque(listOf(id to 0))
        while (next.isNotEmpty()) {
            val (p, n) = next.removeFirst()
            if (p in far) continue
            far[p] = n
            parentsOf(p).forEach { next += it to n + 1 }
            if (parentsOf(p).isEmpty()) group[p]?.let { g -> next += "?" + g.min() to n + 1 }
        }
        return far
    }

    /** Relation by blood: how far up from [a], then how far down to [b]. */
    private fun steps(a: String, b: String): Pair<Int, Int>? { val up = above(a); return above(b).mapNotNull { (p, n) -> up[p]?.let { it to n } }.minByOrNull { it.first + it.second } }

    private fun blood(a: String, b: String): Kin? = steps(a, b)?.let { (up, down) ->
        when {
            up == 0 && down == 0 -> Kin.YOU
            down == 0 -> when (up) { 1 -> Kin.PARENT; 2 -> Kin.GRANDPARENT; 3 -> Kin.GREAT_GRANDPARENT; else -> Kin.RELATIVE }
            up == 0 -> when (down) { 1 -> Kin.CHILD; 2 -> Kin.GRANDCHILD; 3 -> Kin.GREAT_GRANDCHILD; else -> Kin.RELATIVE }
            up == 1 && down == 1 -> Kin.SIBLING
            up == 2 && down == 1 -> Kin.AUNT_UNCLE
            up == 1 && down == 2 -> Kin.NIECE_NEPHEW
            up >= 2 && down >= 2 -> Kin.COUSIN
            else -> Kin.RELATIVE
        }
    }

    /** What [id] is to [from]. Null when no line in the tree joins them. */
    fun kin(id: String, from: String = ME): Kin? {
        blood(from, id)?.let { return it }
        if (id in partnersOf(from)) return Kin.PARTNER
        for (p in partnersOf(from)) when (blood(p, id)) { Kin.PARENT -> return Kin.PARENT_IN_LAW; Kin.SIBLING -> return Kin.SIBLING_IN_LAW; else -> {} }
        for (p in partnersOf(id)) when (blood(from, p)) {
            Kin.PARENT -> return Kin.STEP_PARENT; Kin.SIBLING -> return Kin.SIBLING_IN_LAW; Kin.CHILD -> return Kin.CHILD_IN_LAW
            Kin.AUNT_UNCLE -> return Kin.AUNT_UNCLE; Kin.GRANDPARENT -> return Kin.GRANDPARENT; else -> {}
        }
        return if (id in together(from)) Kin.RELATIVE else null
    }

    /** True when [who] can become the [link] ("parent", "spouse", "sibling" or "child") of [of] without a contradiction. */
    fun canAdd(of: String, link: String, who: String): Boolean = who != of && who !in near(of) && who !in siblingsOf(of) && when (link) {
        "parent" -> !isAncestor(of, who)
        "child" -> !isAncestor(who, of)
        else -> !isAncestor(of, who) && !isAncestor(who, of)
    }

    fun near(id: String): Set<String> = parentsOf(id) + childrenOf(id) + partnersOf(id) + group[id].orEmpty() - id
    /** Everyone joined to [id] by any line. */
    fun together(id: String): Set<String> {
        val seen = LinkedHashSet<String>(); val next = ArrayDeque(listOf(id))
        while (next.isNotEmpty()) { val p = next.removeFirst(); if (seen.add(p)) next += near(p) }
        return seen
    }
    internal fun siblingGroup(id: String): Set<String> = group[id].orEmpty()

    companion object {
        val PLACING = setOf("parent", "spouse", "sibling")
        fun of(s: Snapshot) = Family(s.relations) { it == ME || s.contact(it) != null }
    }
}

/** Sizes for [layoutFamily], all in the same unit. [join] is how far below the top of a person the lines between partners are. */
class TreeSizes(val width: Float, val height: Float, val partnerGap: Float, val gap: Float, val rowGap: Float, val lane: Float, val join: Float)

/** Where a card goes: its middle [x] and its top [y]. */
class TreeSpot(val id: String, val x: Float, val y: Float)
/**
 * One connection. [people] are the ids it joins, so it can be marked. Two points are a couple. More are a branch to one child:
 * straight between the first two points, then a curve that the points between the second and the last pull towards them.
 */
class TreeLine(val people: Set<String>, val points: List<Pair<Float, Float>>)
class TreeLayout(val spots: List<TreeSpot>, val lines: List<TreeLine>, val width: Float, val height: Float)

/**
 * Places a family in rows, one for each generation, oldest at the top. Partners stand side by side, and children are centred
 * under their parents as far as the room allows. [age] orders brothers and sisters; lower is further left.
 */
fun layoutFamily(f: Family, size: TreeSizes, age: (String) -> Long = { 0 }): TreeLayout {
    val spots = ArrayList<TreeSpot>(); val lines = ArrayList<TreeLine>()
    var left = 0f; var height = size.height
    val waiting = LinkedHashSet(f.members)
    while (waiting.isNotEmpty()) {
        val part = f.together(waiting.first()); waiting -= part
        val one = layoutPart(f, part, size, age)
        one.spots.mapTo(spots) { TreeSpot(it.id, it.x + left, it.y) }
        one.lines.mapTo(lines) { l -> TreeLine(l.people, l.points.map { it.first + left to it.second }) }
        left += one.width + size.gap * 3; height = maxOf(height, one.height)
    }
    return TreeLayout(spots, lines, (left - size.gap * 3).coerceAtLeast(size.width), height)
}

private class Side(val people: List<String>, var x: Float = 0f)

private fun layoutPart(f: Family, part: Set<String>, size: TreeSizes, age: (String) -> Long): TreeLayout {
    // Two parents of one child stand together, also without a partner link.
    val pairs = part.associateWith { id -> (f.partnersOf(id) + f.childrenOf(id).flatMap { f.parentsOf(it) } - id).filterTo(LinkedHashSet()) { it in part } }
    val row = rows(f, part, pairs)

    // A unit is everyone in a row who is joined by partner lines. It moves as one.
    val units = LinkedHashMap<String, Side>()
    for (id in part.sortedBy(age)) if (id !in units) {
        val all = LinkedHashSet<String>()
        fun walk(p: String) { if (all.add(p)) pairs.getValue(p).filter { row[it] == row[id] }.forEach(::walk) }
        // Starting at someone with one partner keeps a person with two partners in the middle.
        walk(id); val end = all.firstOrNull { p -> pairs.getValue(p).count { it in all } <= 1 } ?: id
        all.clear(); walk(end)
        val u = Side(all.toList()); all.forEach { units[it] = u }
    }
    val step = size.width + size.partnerGap
    fun wide(u: Side) = (u.people.size - 1) * step + size.width
    var turned = HashSet<Side>()
    fun xOf(id: String): Float { val u = units.getValue(id); val i = u.people.indexOf(id).let { if (u in turned) u.people.lastIndex - it else it }; return u.x - wide(u) / 2 + size.width / 2 + i * step }
    val last = row.values.max()
    val layers = (0..last).map { r -> units.values.distinct().filter { row[it.people[0]] == r }.toMutableList() }

    fun middle(ids: Collection<String>) = ids.map(::xOf).let { (it.min() + it.max()) / 2 }
    /** Where each person of a unit would like to be, as a wish for the middle of the unit. */
    fun wish(u: Side, up: Boolean, down: Boolean): Float? {
        val w = ArrayList<Float>()
        for (p in u.people) {
            val own = xOf(p) - u.x
            if (up) { val above = f.parentsOf(p).ifEmpty { null }; if (above != null) w += middle(above) - own }
        }
        if (down) u.people.flatMap { f.childrenOf(it) }.groupBy { f.parentsOf(it) }.forEach { (par, kids) -> w += middle(kids.distinct()) - (middle(par) - u.x) }
        return if (w.isEmpty()) null else w.average().toFloat()
    }
    /** Moves the units of a row as near to their wishes as the room allows, without changing their order. */
    fun settle(layer: List<Side>, wishes: List<Float>) {
        class Block(var sum: Float, var n: Int) { val at get() = sum / n }
        val offsets = FloatArray(layer.size)
        for (i in 1 until layer.size) offsets[i] = offsets[i - 1] + (wide(layer[i - 1]) + wide(layer[i])) / 2 + size.gap * if (related(f, layer[i - 1].people, layer[i].people)) 1f else 2f
        val blocks = ArrayList<Block>()
        for (i in layer.indices) {
            blocks += Block(wishes[i] - offsets[i], 1)
            while (blocks.size > 1 && blocks[blocks.size - 2].at > blocks.last().at) { val b = blocks.removeAt(blocks.lastIndex); blocks.last().sum += b.sum; blocks.last().n += b.n }
        }
        var i = 0
        for (b in blocks) repeat(b.n) { layer[i].x = b.at + offsets[i]; i++ }
    }
    fun turn(layer: List<Side>) { for (u in layer) if (u.people.size == 2) {
        val (a, b) = u.people.map { p -> f.parentsOf(p).ifEmpty { null }?.let(::middle) }
        if (a != null && b != null && a != b) { if (a > b) turned += u else turned -= u }
    } }
    fun cost(): Float {
        var c = 0f
        for (id in part) f.parentsOf(id).ifEmpty { null }?.let { c += abs(middle(it) - xOf(id)) }
        val edges = part.flatMap { id -> f.parentsOf(id).ifEmpty { null }?.let { listOf(Triple(row.getValue(id), middle(it), xOf(id))) }.orEmpty() }
        for (i in edges.indices) for (j in 0 until i) if (edges[i].first == edges[j].first && (edges[i].second - edges[j].second) * (edges[i].third - edges[j].third) < 0) c += size.width * 4
        return c
    }

    // A walk from the oldest down gives a fair first order. Then rows are put in order from above and from below, and the best try is kept.
    val order = LinkedHashSet<Side>()
    fun visit(u: Side) { if (order.add(u)) u.people.flatMap { f.childrenOf(it) }.distinct().sortedBy(age).forEach { visit(units.getValue(it)) } }
    layers.forEach { l -> l.sortedBy { u -> u.people.minOf(age) }.forEach(::visit) }
    val place = order.withIndex().associate { it.value to it.index }
    layers.forEach { l -> l.sortBy { place.getValue(it) }; settle(l, l.map { 0f }) }
    var best: Pair<Float, Pair<List<List<Side>>, Set<Side>>>? = null
    fun relax(times: Int) = repeat(times) {
        for (l in layers) settle(l, l.map { wish(it, up = true, down = false) ?: it.x })
        for (l in layers.asReversed()) settle(l, l.map { wish(it, up = false, down = true) ?: wish(it, up = true, down = false) ?: it.x })
    }
    for (t in 0 until 10) {
        relax(6)
        val c = cost(); if (best == null || c < best!!.first - 0.5f) best = c to (layers.map { it.toList() } to turned.toSet())
        if (t % 2 == 0) for (l in layers) { turn(l); val k = l.associateWith { wish(it, up = true, down = false) ?: it.x }; l.sortWith(compareBy<Side> { k.getValue(it) }.thenBy { u -> u.people.filter { f.parentsOf(it).isNotEmpty() }.minOfOrNull(age) ?: u.people.minOf(age) }); settle(l, l.map { k.getValue(it) }) }
        else for (l in layers.asReversed()) { val k = l.associateWith { wish(it, up = false, down = true) ?: it.x }; l.sortBy { k.getValue(it) }; settle(l, l.map { k.getValue(it) }) }
    }
    // Last, two neighbours or two partners change places, with everyone below following, as long as that makes it better.
    fun keep(p: Pair<List<List<Side>>, Set<Side>>) { p.first.forEachIndexed { i, l -> layers[i].clear(); layers[i] += l }; turned = HashSet(p.second) }
    fun attempt(from: Int, change: () -> Unit): Boolean {
        keep(best!!.second); change()
        for (l in layers) settle(l, l.map { it.x })
        for (r in from + 1..last) { val l = layers[r]; val k = l.associateWith { wish(it, up = true, down = false) ?: it.x }; l.sortBy { k.getValue(it) }; settle(l, l.map { k.getValue(it) }) }
        relax(6)
        val c = cost(); if (c >= best!!.first - 1f) return false
        best = c to (layers.map { it.toList() } to turned.toSet()); return true
    }
    if (part.size <= 80) for (round in 0 until 4) {
        var better = false
        for (r in 0..last) {
            for (i in 1 until layers[r].size) if (attempt(r) { val l = layers[r]; val u = l.removeAt(i); l.add(i - 1, u) }) better = true
            for (u in layers[r].filter { it.people.size > 1 }) if (attempt(r) { if (!turned.remove(u)) turned += u }) better = true
        }
        if (!better) break
    }
    best!!.second.let { (rowsNow, turns) -> layers.forEachIndexed { i, l -> l.clear(); l += rowsNow[i] }; turned = HashSet(turns) }
    relax(40)

    // Lines. Children hang from a bar between the rows; bars that would touch go to lanes of their own.
    class Bar(val parents: Set<String>, val kids: List<String>, val row: Int) { val from = if (parents.isEmpty()) null else middle(parents); val a = minOf(kids.minOf(::xOf), from ?: Float.MAX_VALUE); val b = maxOf(kids.maxOf(::xOf), from ?: -Float.MAX_VALUE); var lane = 0 }
    val bars = part.groupBy { id -> f.parentsOf(id).ifEmpty { f.siblingGroup(id).ifEmpty { null }?.let { setOf("?" + it.min()) } ?: emptySet() } }.filterKeys { it.isNotEmpty() }
        .flatMap { (par, kids) -> kids.groupBy { row.getValue(it) }.map { (r, k) -> Bar(par.filterTo(LinkedHashSet()) { !it.startsWith("?") }, k, r) } }
    val lanes = IntArray(last + 1) { 1 }
    for ((r, list) in bars.groupBy { it.row }) {
        val ends = ArrayList<Float>()
        for (b in list.sortedBy { it.a }) { var n = ends.indexOfFirst { it + size.gap / 2 < b.a }; if (n < 0) { n = ends.size; ends += 0f }; ends[n] = b.b; b.lane = n }
        lanes[r] = ends.size
    }
    val top = FloatArray(last + 1)
    if (bars.any { it.row == 0 }) top[0] = size.rowGap / 2 + (lanes[0] - 1) * size.lane
    for (r in 1..last) top[r] = top[r - 1] + size.height + size.rowGap + (lanes[r] - 1) * size.lane
    val min = part.minOf(::xOf) - size.width / 2
    fun x(id: String) = xOf(id) - min

    val lines = ArrayList<TreeLine>()
    for (id in part) for (p in pairs.getValue(id)) if (id < p && row[id] == row[p]) { val y = top[row.getValue(id)] + size.join; lines += TreeLine(setOf(id, p), listOf(x(id) to y, x(p) to y)) }
    for (b in bars) {
        val y = top[b.row] - size.rowGap / 2 - b.lane * size.lane
        val from = b.from?.minus(min)
        for (k in b.kids) lines += if (from == null) { val mid = (b.a + b.b) / 2 - min; TreeLine(b.kids.toSet(), listOf(mid to y, mid to y, (mid + x(k)) / 2 to y, x(k) to y, x(k) to top[b.row])) }
            else TreeLine(b.parents + k, listOf(from to top[b.parents.maxOf { row.getValue(it) }] + size.join, from to y - size.rowGap / 2, from to y, x(k) to y, x(k) to top[b.row]))
    }
    return TreeLayout(part.map { TreeSpot(it, x(it), top[row.getValue(it)]) }, lines, part.maxOf(::x) + size.width / 2, top[last] + size.height)
}

private fun related(f: Family, a: List<String>, b: List<String>) = a.any { x -> f.siblingsOf(x).any { it in b } }

/** The row of each person: partners and siblings share one, and children are always lower than their parents. */
private fun rows(f: Family, part: Set<String>, pairs: Map<String, Set<String>>): Map<String, Int> {
    val row = HashMap<String, Int>(); val next = ArrayDeque(listOf(part.first() to 0))
    while (next.isNotEmpty()) {
        val (p, r) = next.removeFirst()
        if (p in row) continue
        row[p] = r
        f.parentsOf(p).forEach { next += it to r - 1 }; f.childrenOf(p).forEach { next += it to r + 1 }
        (pairs.getValue(p) + f.siblingGroup(p)).forEach { next += it to r }
    }
    // Marriages between generations can pull rows apart. Moving people down settles it; the limit is for links that contradict each other.
    for (t in 0..part.size * 2) {
        var moved = false
        fun down(p: String, r: Int) { if (row.getValue(p) < r) { row[p] = r; moved = true } }
        for (p in part) {
            f.childrenOf(p).forEach { down(it, row.getValue(p) + 1) }
            if (t < part.size) (pairs.getValue(p) + f.siblingGroup(p)).forEach { down(it, row.getValue(p)) }
        }
        if (!moved) break
    }
    val used = row.values.distinct().sorted()
    return row.mapValues { used.indexOf(it.value) }
}
