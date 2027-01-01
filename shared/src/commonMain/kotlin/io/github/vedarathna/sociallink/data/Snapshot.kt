package io.github.vedarathna.sociallink.data

import io.github.vedarathna.sociallink.rules.Connection
import kotlinx.serialization.json.JsonObject
import kotlinx.datetime.LocalDate

/** Everything the screens show, held in memory and replaced as a whole after each change. */
class Snapshot(records: Collection<JsonObject>) {
    val contacts: List<Contact>
    val interactions: List<Interaction>
    val events: List<Event>
    val circles: List<Circle>
    val relations: List<Relation>
    val gifts: List<Gift>
    val memories: List<Memory>
    val settings: Settings
    val series: List<Series>
    val states: Map<String, ReminderState>
    /** The connection with Lifora, what was asked of it, what was done for it, and people who were made one meanwhile. See rules/TogetherRules.kt. */
    val together: Connection?
    val requests: List<JsonObject>
    val carried: List<JsonObject>
    val joined: List<JsonObject>
    private val byId = HashMap<String, Item>()

    init {
        val c = ArrayList<Contact>(); val i = ArrayList<Interaction>(); val e = ArrayList<Event>(); val g = ArrayList<Circle>()
        val r = ArrayList<Relation>(); val gi = ArrayList<Gift>(); val m = ArrayList<Memory>(); val s = HashMap<String, ReminderState>()
        var st = Settings.default()
        val sr = ArrayList<Series>()
        // First, because people may be in categories that are named there.
        records.find { it.str("kind") == "settings" && it.str("id") == "settings" }?.let { st = Settings(it) }
        for (j in records) when (j.str("kind")) {
            "contact" -> c += Contact(j, st::cat)
            "series" -> sr += Series(j)
            "inter" -> i += Interaction(j)
            "event" -> e += Event(j)
            "group" -> g += Circle(j)
            "rel" -> r += Relation(j)
            "gift" -> gi += Gift(j)
            "memory" -> m += Memory(j)
            "rstate", "kt" -> ReminderState(j).let { s[it.id] = it }
        }
        val tie = records.filter { it.str("kind") in TIE_KINDS }.groupBy { it.str("kind") }
        together = tie["together"]?.find { it.str("id") == Connection.ID }?.let(::Connection)
        requests = tie["treq"].orEmpty(); carried = tie["tdone"].orEmpty(); joined = tie["tjoin"].orEmpty()
        contacts = c.sortedBy { it.name.lowercase() }
        interactions = i.filter { it.date != null }.sortedWith(compareByDescending<Interaction> { it.date }.thenByDescending { it.time })
        events = e.sortedWith(compareBy({ it.date ?: LocalDate(9999, 12, 31) }, { it.time }))
        circles = g.sortedBy { it.name.lowercase() }
        relations = r; gifts = gi; memories = m; settings = st; states = s; series = sr
        for (l in listOf(contacts, interactions, events, circles, relations, gifts, memories)) for (x in l) byId[x.id] = x
    }

    fun contact(id: String): Contact? = byId[id] as? Contact
    fun circle(id: String): Circle? = byId[id] as? Circle
    fun event(id: String): Event? = byId[id] as? Event
    fun interaction(id: String): Interaction? = byId[id] as? Interaction
    fun memory(id: String): Memory? = byId[id] as? Memory
    fun reminderState(key: String): ReminderState? = states["rs_$key"]
    fun catchUpState(contactId: String): ReminderState? = states["kt_$contactId"]

    private val lastTalk: Map<String, LocalDate> by lazy {
        val m = HashMap<String, LocalDate>()
        for (x in interactions) if (!x.missed) for (p in x.people) if (p !in m) m[p] = x.date!!
        m
    }
    fun lastTalked(contactId: String): LocalDate? = lastTalk[contactId]
    private val interByPerson: Map<String, List<Interaction>> by lazy { interactions.flatMap { x -> x.people.map { it to x } }.groupBy({ it.first }, { it.second }) }
    /** The latest talk that was not a missed call. */
    fun lastTalk(contactId: String): Interaction? = interactionsWith(contactId).firstOrNull { !it.missed }
    fun interactionsWith(contactId: String): List<Interaction> = interByPerson[contactId].orEmpty()
    fun eventsWith(contactId: String): List<Event> = events.filter { contactId in it.people }
    fun circlesOf(contactId: String): List<Circle> = circles.filter { contactId in it.members }
    fun giftsFor(contactId: String): List<Gift> = gifts.filter { it.contact == contactId }.sortedWith(compareBy<Gift> { it.given.isNotEmpty() }.thenByDescending { it.created })
    fun memoriesOf(contactId: String): List<Memory> = memories.filter { it.contact == contactId && it.date != null }.sortedByDescending { it.date }
    fun relationsOf(contactId: String): List<Relation> = relations.filter { it.a == contactId || it.b == contactId }
    /** How many characters all photos take. They go to Google Drive with every save, so they have a limit. */
    val photoSize: Int by lazy { contacts.sumOf { it.photo.length } + memories.sumOf { it.photo.length } }
    /** "Arun, Selvi" from a list of person ids. Unknown ids are skipped. */
    fun names(ids: List<String>): String = ids.mapNotNull { contact(it)?.name }.joinToString(", ")
}

/** Records about the connection with Lifora. They never go into a backup file. */
private val TIE_KINDS = setOf("together", "treq", "tdone", "tjoin")
