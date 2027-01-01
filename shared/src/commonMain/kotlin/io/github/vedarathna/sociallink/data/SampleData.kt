package io.github.vedarathna.sociallink.data

import io.github.vedarathna.sociallink.rules.LiforaEntry
import io.github.vedarathna.sociallink.rules.LiforaFile
import io.github.vedarathna.sociallink.rules.LiforaOwed
import io.github.vedarathna.sociallink.rules.LiforaTask
import io.github.vedarathna.sociallink.rules.TieState
import kotlinx.datetime.number
import io.github.vedarathna.sociallink.time.*
import io.github.vedarathna.sociallink.rules.ME
import kotlinx.serialization.json.JsonObject
import kotlinx.datetime.LocalDate

/** Every sample record has this in its id. So loading twice changes nothing, and all of it can be taken out again. */
const val SAMPLE = "demo_"
val Snapshot.hasSample: Boolean get() = contacts.any { it.id.startsWith(SAMPLE) }

/**
 * Made-up people that show every feature: a family tree of four generations, all categories, talks of every type with times, missed calls,
 * reminders, events, birthdays, gifts, circles, photos and memories. Phone numbers are from the range Britain keeps for films, so nobody is called by mistake.
 * [root] is who the family belongs to, and [photo] gives a picture from files/sample as text.
 */
fun sampleItems(today: LocalDate, root: String = ME, photo: (String) -> String = { "" }): List<JsonObject> {
    val out = ArrayList<JsonObject>()
    fun day(n: Int) = today.plusDays(n)
    fun id(name: String) = if (name == ME) root else SAMPLE + name
    /** A yearly date that comes in [n] days. */
    fun yearly(n: Int, year: Int) = day(n).let { d -> if (d.month.number == 2 && d.day == 29) d.minusDays(1) else d }.withYear(year)
    fun add(name: String, kind: String, vararg f: Pair<String, Any?>) { out += JsonObject(emptyMap()).edit("id" to id(name), "kind" to kind, *f) }

    var phones = 0
    fun person(key: String, name: String, cats: String, vararg f: Pair<String, Any?>, call: Boolean = true) {
        val list = cats.split(" ")
        add(key, "contact", "name" to name, "cats" to list, "cat" to list[0], "added" to day(-420).startMillis(),
            "phone" to if (call) "+44 7700 900" + (++phones).toString().padStart(3, '0') else "", *f)
    }
    // Family. Those without a goal ("0") get no call reminders.
    if (root != ME) person(root.removePrefix(SAMPLE), "Vikram Murugan", "family", "keep" to "0")
    person("murugan", "Murugan Raman", "family", "star" to true, "birthday" to yearly(3, 1958), "anniv" to yearly(26, 1985), "keep" to "7", "city" to "Madurai", "work" to "Retired teacher", "likes" to "Carnatic music, morning walks", "nick" to "Appa", "photo" to photo("murugan"))
    person("kamala", "Kamala Murugan", "family", "birthday" to yearly(118, 1962), "anniv" to yearly(26, 1985), "keep" to "7", "city" to "Madurai", "nick" to "Amma", "likes" to "Jasmine, crosswords", "dislikes" to "Late dinners")
    person("anitha", "Anitha Prabhu", "family close", "birthday" to yearly(47, 1990), "anniv" to yearly(9, 2014), "keep" to "0", "city" to "Chennai", "work" to "Graphic designer", "photo" to photo("anitha"))
    person("kavin", "Kavin", "family", "birthday" to yearly(74, 2016), "keep" to "0", call = false)
    person("nila", "Nila", "family", "birthday" to yearly(12, 2019), "keep" to "0", "likes" to "Drawing, elephants", "photo" to photo("nila"), call = false)
    person("selvi", "Selvi Prakash", "family close", "birthday" to yearly(0, 1993), "keep" to "7", "city" to "Coimbatore", "work" to "Dentist", "likes" to "Filter coffee, old songs")
    person("prakash", "Prakash Nair", "family", "birthday" to yearly(203, 1989), "keep" to "30", "city" to "Coimbatore")
    person("tara", "Tara", "family", "birthday" to yearly(161, 2021), "keep" to "0", call = false)
    person("raman", "Raman Pillai", "family", "birthday" to LocalDate(1900, 4, 14), "keep" to "0", "notes" to "Ran the village post office for forty years.", call = false)
    person("lakshmi", "Lakshmi Raman", "family", "birthday" to yearly(88, 1938), "keep" to "14", "city" to "Tirunelveli", "nick" to "Paatti")
    person("senthil", "Senthil Raman", "family", "birthday" to yearly(230, 1964), "keep" to "30", "city" to "Tirunelveli", "work" to "Farmer")
    person("geetha", "Geetha Senthil", "family", "keep" to "30", "city" to "Tirunelveli")
    person("vignesh", "Vignesh Senthil", "family", "birthday" to yearly(5, 1998), "keep" to "30", "city" to "Bengaluru", "work" to "Software engineer")
    person("prabhu", "Prabhu Mani", "family", "keep" to "30", "city" to "Salem")
    person("usha", "Usha Prabhu", "family", "birthday" to yearly(140, 1965), "keep" to "30", "city" to "Salem")
    // In the Family category and not in the tree yet.
    person("ravi", "Ravi Shankar", "family", "keep" to "60", "city" to "Salem", "notes" to "A cousin on mother's side. Ask Amma how exactly.")
    // Everyone else.
    person("arun", "Arun Kumar", "friend college", "star" to true, "birthday" to yearly(40, 1991), "keep" to "14", "city" to "Chennai", "work" to "Site engineer", "edu" to "Anna University", "email" to "arun@example.com", "company" to "Marina Builders", "job" to "Site engineer", "phones" to labelledJson(listOf(Labelled("Office", "+44 7700 900998"))), "links" to labelledJson(listOf(Labelled("LinkedIn", "linkedin.com/in/example"))), "custom" to labelledJson(listOf(Labelled("Shirt size", "L"))), "tags" to "cricket, trekking",
        "met" to day(-3900), "metWhere" to "Hostel mess", "metHow" to "Roommates in first year", "likes" to "Trekking, street food", "dislikes" to "Phone calls before 10", "photo" to photo("arun"),
        "notes" to "Moving to a new flat in March.\n" + day(-20).english() + ": Training for a half marathon.",
        "dates" to listOf(JsonObject(emptyMap()).edit("label" to "Half marathon", "date" to day(18))))
    person("meena", "Meena Lakshmi", "close", "birthday" to yearly(1, 1992), "keep" to "10", "city" to "Madurai", "work" to "Doctor", "email" to "meena@example.com", "tags" to "books", "photo" to photo("meena"))
    person("sanjay", "Sanjay Rao", "close", "birthday" to yearly(96, 1990), "keep" to "10", "city" to "Chennai", "work" to "Chef")
    person("divya", "Divya Krishnan", "friend", "birthday" to LocalDate(1900, 7, 14), "keep" to "21", "city" to "Bengaluru", "tags" to "music")
    person("priya", "Priya Dharshini", "college", "birthday" to yearly(16, 1991), "keep" to "30", "city" to "Chennai", "edu" to "Anna University", "work" to "Architect")
    person("fathima", "Fathima Begum", "school", "birthday" to yearly(120, 1991), "keep" to "30", "city" to "Trichy", "work" to "Teacher")
    person("harini", "Harini Suresh", "school", "keep" to "60", "city" to "Singapore")
    person("john", "John Peter", "office", "anniv" to yearly(13, 2015), "keep" to "21", "city" to "Coimbatore", "work" to "Project lead")
    person("nisha", "Nisha Thomas", "office", "birthday" to yearly(29, 1995), "keep" to "30", "city" to "Chennai", "work" to "Accountant")
    person("karthik", "Karthik Subramanian Venkataraman", "mentor", "birthday" to yearly(66, 1961), "keep" to "30", "city" to "Chennai", "work" to "Professor")
    person("mohan", "Mohan Raj", "acquaintance", "keep" to "90", "city" to "Erode", "metWhere" to "Train to Erode", "met" to day(-150))
    person("rosy", "Rosy Fernandes", "acquaintance", "keep" to "0", "city" to "Chennai", "notes" to "Neighbour. Has our spare key.")
    person("kumar", "Kumar", "acquaintance", "keep" to "0", "city" to "Coimbatore", "work" to "Building contractor", "notes" to "Doing the repairs at home.")

    // Links. For "parent" the first one is the parent.
    var links = 0
    fun link(type: String, a: String, b: String) = add("r${++links}", "rel", "a" to id(a), "b" to id(b), "type" to type, "since" to "", "note" to "")
    link("spouse", "raman", "lakshmi")
    for (k in listOf("murugan", "senthil")) { link("parent", "raman", k); link("parent", "lakshmi", k) }
    link("sibling", "murugan", "senthil"); link("spouse", "murugan", "kamala"); link("spouse", "senthil", "geetha")
    for (p in listOf("murugan", "kamala")) { link("parent", p, ME); link("parent", p, "selvi") }
    for (p in listOf("senthil", "geetha")) link("parent", p, "vignesh")
    link("spouse", ME, "anitha"); link("spouse", "selvi", "prakash"); link("spouse", "prabhu", "usha")
    for (p in listOf("prabhu", "usha")) link("parent", p, "anitha")
    for (k in listOf("kavin", "nila")) { link("parent", ME, k); link("parent", "anitha", k) }
    for (p in listOf("selvi", "prakash")) link("parent", p, "tara")
    link("classmate", "arun", "priya"); link("friend", "arun", "sanjay"); link("colleague", "john", "nisha"); link("classmate", "fathima", "harini"); link("mentor", "karthik", "priya"); link("introduced", "meena", "divya"); link("close", "meena", "selvi")

    // Talks: the latest decide who is fine, who is next and who it is time to call.
    var talks = 0
    fun talk(ago: Int, type: String, people: String, time: String, note: String = "", missed: Boolean = false) =
        add("i${++talks}", "inter", "type" to type, "date" to day(-ago), "time" to time, "people" to people.split(" ").map(::id), "note" to note, "status" to if (missed) "missed" else null)
    talk(2, "call", "murugan", "19:10", "Check-up went well"); talk(6, "video call", "kamala", "20:30", "Showed Nila's drawings"); talk(3, "call", "selvi", "21:05", "Planning the family lunch")
    talk(17, "call", "lakshmi", "18:00", "Wants photos of the children"); talk(12, "message", "prakash", "09:40"); talk(48, "visit", "senthil geetha", "12:00", "Mango harvest"); talk(20, "call", "vignesh", "21:30", "New job from next month")
    talk(24, "visit", "prabhu usha", "17:30"); talk(75, "call", "ravi", "11:20")
    talk(19, "call", "arun", "20:15", "Talked about the new flat"); talk(4, "meeting", "meena", "17:45", "Coffee near the hospital"); talk(8, "message", "sanjay", "22:10", "Sent his new menu"); talk(11, "call", "divya", "18:20", "Concert plans")
    talk(16, "message", "priya", "13:05"); talk(38, "visit", "fathima", "16:00", "Met her students"); talk(100, "video call", "harini", "09:00", "Moved to a new house"); talk(9, "meeting", "john nisha", "15:00", "Budget review")
    talk(13, "call", "karthik", "10:30", "Advice on the new course"); talk(150, "meeting", "mohan", "08:45", "Shared a cabin on the train")
    talk(1, "call", "john", "14:20", "In a meeting", missed = true)
    talk(0, "message", "nisha", "09:15", "Invoice sent")
    for ((i, m) in (1..11).withIndex()) { talk(m * 30 + 4, listOf("call", "video call", "visit")[i % 3], "murugan kamala", clock(19, i * 5)); talk(m * 30 + 9, listOf("call", "meeting", "message")[i % 3], if (i % 2 == 0) "arun" else "arun sanjay", clock(20, i * 4)) }
    for (m in listOf(2, 5, 8)) { talk(m * 30 + 15, "call", "meena", "18:05"); talk(m * 30 + 20, "call", "selvi", "21:00"); talk(m * 30 + 25, "meeting", "priya karthik", "16:30", "Alumni meeting") }

    // Events, one of them today, one past without an answer, and reminders with and without a time.
    fun event(key: String, title: String, n: Int, time: String, place: String, people: String, vararg f: Pair<String, Any?>) = add(key, "event", "title" to title, "date" to day(n), "time" to time, "place" to place, "people" to people.split(" ").filter { it.isNotEmpty() }.map(::id), *f)
    event("e1", "Dinner with friends", 0, "19:30", "Besant Nagar", "arun sanjay"); event("e2", "Family lunch", 6, "12:30", "Home", "murugan kamala selvi prakash", "group" to id("family"), "notes" to "Selvi brings dessert")
    event("e3", "College reunion", 20, "11:00", "Anna University", "arun priya", "group" to id("college")); event("e4", "Tea with John", -2, "16:00", "Office canteen", "john"); event("e5", "School annual day", 34, "17:00", "", "kavin")
    event("e6", "Concert", 11, "18:00", "Music Academy", "divya meena"); event("e7", "Beach walk", -28, "06:30", "Marina", "sanjay", "status" to "met")
    listOf(3, 33, 63).forEachIndexed { i, n -> event("e8$i", "Book club", n, "17:30", "City library", "meena", "repeat" to "monthly", "series" to id("e80")) }
    fun reminder(key: String, title: String, n: Int, time: String, people: String) = event(key, title, n, time, "", people, "remind" to "0", "reminder" to true)
    reminder("n1", "Send Lakshmi the photos", 0, "20:00", "lakshmi"); reminder("n2", "Return Sanjay's book", -1, "", "sanjay"); reminder("n3", "Order a cake for Meena", 1, "10:00", "meena"); reminder("n4", "Ask Karthik for a reference", 8, "", "karthik")
    event("n5", "Share the trek photos", 2, "", "", "arun", "remind" to "0", "reminder" to true, "promise" to "me")

    fun circle(key: String, name: String, color: String, shape: String, mark: String, desc: String, members: String) = add(key, "group", "name" to name, "color" to color, "shape" to shape, "mark" to mark, "desc" to desc, "members" to members.split(" ").map(::id))
    circle("family", "Family", "#FF5C7A", "heart", "icon:home", "Everyone at home and nearby", "murugan kamala anitha selvi prakash lakshmi"); circle("college", "College friends", "#B095FF", "cookie", "emoji:🎓", "Batch of 2012", "arun priya sanjay"); circle("work", "Office", "#F5C842", "square", "", "", "john nisha"); circle("trek", "Trekking group", "#33D69F", "sun", "icon:hiking", "One hill every season", "arun sanjay divya vignesh")

    var gifts = 0
    fun gift(who: String, text: String, given: String = "") = add("g${++gifts}", "gift", "contact" to id(who), "text" to text, "given" to given, "created" to gifts)
    gift("selvi", "Coffee grinder"); gift("murugan", "Concert tickets"); gift("murugan", "Walking shoes", yearly(3, today.year - 1).toString()); gift("meena", "Silver earrings"); gift("nila", "Watercolour set"); gift("arun", "Running cap"); gift("arun", "Kindle", day(-325).toString()); gift("anitha", "Weekend in Ooty")
    add("m1", "memory", "contact" to id("arun"), "date" to day(-200), "text" to "Camping above Kodaikanal", "photo" to photo("hills")); add("m2", "memory", "contact" to id("arun"), "date" to day(-900), "text" to "He drove all night to help us move", "photo" to "")
    add("m3", "memory", "contact" to id("kamala"), "date" to day(-250), "text" to "Pongal lunch on banana leaves", "photo" to photo("lunch")); add("m4", "memory", "contact" to id("nila"), "date" to day(-110), "text" to "First day at school", "photo" to "")
    return out
}

/**
 * What Lifora shares about the sample people, as an example. Lifora's own sample data tells the same story, see docs/together/SAMPLE.md.
 * It is never saved and never goes to Lifora.
 */
fun sampleLifora(today: LocalDate): LiforaFile {
    fun day(n: Int) = today.plusDays(n)
    fun task(id: String, title: String, person: String, n: Int?) = LiforaTask(id, title, listOf(SAMPLE + person), n?.let(::day), "", done = false, tick = true)
    fun owed(id: String, name: String, person: String, balance: String, due: Int?, vararg last: LiforaEntry) = LiforaOwed(id, name, SAMPLE + person, balance, "INR", due?.let(::day), last.toList())
    return LiforaFile(
        TieState.ON, "",
        listOf(task("s1", "Ask Kumar about the scaffolding rental", "kumar", null), task("s2", "Buy a gift for Priya", "priya", 1), task("s3", "Give Ravi his drill back", "ravi", 3)),
        listOf(
            owed("o1", "Kumar", "kumar", "6000", 10, LiforaEntry(day(-60), "lent", "10000", ""), LiforaEntry(day(-20), "repaid", "4000", "")),
            owed("o2", "Ravi", "ravi", "-2000", null, LiforaEntry(day(-7), "borrowed", "2000", "")),
            owed("o3", "Selvi", "selvi", "0", null, LiforaEntry(day(-40), "lent", "1500", ""), LiforaEntry(day(-15), "repaid", "1500", "")),
        ),
        emptyList(), emptyList(), emptyList(),
    )
}
