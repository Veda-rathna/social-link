package io.github.vedarathna.sociallink

import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.rules.*
import io.github.vedarathna.sociallink.time.*
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.*
import org.junit.Test

/** Repeating events, bulk import, breaks, goals from real talks, duplicates, what to know before a talk, the year, and messages. */
class CloserRulesTest {
    private val today = LocalDate(2026, 12, 22)
    private fun rec(id: String, kind: String, vararg f: Pair<String, Any?>) = JsonObject(emptyMap()).edit("id" to id, "kind" to kind, *f)
    private fun person(id: String, name: String, vararg f: Pair<String, Any?>) = rec(id, "contact", "name" to name, "added" to today.startMillis(), *f)
    private fun talk(id: String, day: LocalDate, vararg who: String, note: String = "", missed: Boolean = false) =
        rec(id, "inter", "type" to "call", "date" to day, "people" to who.toList(), "note" to note, "status" to if (missed) "missed" else null)
    private fun snap(vararg r: JsonObject) = Snapshot(r.toList())
    private fun rules(vararg r: JsonObject, day: LocalDate = today) = Rules(snap(*r), day)

    // ---- repeating events ----

    private fun event(day: LocalDate, every: String) = rec("e1", "event", "title" to "Tea", "date" to day, "repeat" to every, "series" to "e1")
    private fun dates(s: Snapshot) = s.events.map { it.date!! }

    @Test fun repeatingGoesOnForYears() {
        var items = (listOf(event(today, "weekly")) + newSeries(event(today, "weekly"), "weekly", today, today)).associateBy { it.str("id") }
        assertEquals("the first and twelve weeks ahead", 13, dates(Snapshot(items.values.toList())).size)
        var day = today
        repeat(104) { day = day.plusDays(7); items = items + topUp(Snapshot(items.values.toList()), day).associateBy { it.str("id") } }
        val all = dates(Snapshot(items.values.toList()))
        assertEquals("no gap and nothing twice", (0..116).map { today.plusDays(it * 7) }, all.sorted())
        assertTrue("nothing to do on the same day", topUp(Snapshot(items.values.toList()), day).isEmpty())
    }
    @Test fun monthEndStays() {
        val jan = LocalDate(2027, 1, 31)
        assertEquals(listOf(LocalDate(2027, 2, 28), LocalDate(2027, 3, 31), LocalDate(2027, 4, 30)), dates(Snapshot(newSeries(event(jan, "monthly"), "monthly", jan, today))).sorted().take(3))
    }
    @Test fun deletedTimeStaysDeletedAndEndedSeriesEnds() {
        val made = newSeries(event(today, "weekly"), "weekly", today, today)
        val less = made.filter { it.str("date") != today.plusDays(14).toString() }
        assertTrue(topUp(Snapshot(less), today).isEmpty())
        assertFalse(today.plusDays(14) in topUp(Snapshot(less), today.plusDays(7)).filter { it.str("kind") == "event" }.map { parseDate(it.str("date")) })
        val rule = Series(made.last())
        assertTrue(topUp(Snapshot(listOf(rule.with("ended" to true))), today.plusDays(300)).isEmpty())
    }
    @Test fun oldCopiesGoOnOnlyWhileSomeAreAhead() {
        fun old(start: LocalDate) = (0..11).map { rec("o$it", "event", "title" to "Gym", "date" to start.plusDays(it * 7), "repeat" to "weekly", "series" to "o0") }
        val going = topUp(Snapshot(old(today.minusDays(21))), today)
        assertEquals(1, going.count { it.str("kind") == "series" })
        assertEquals("nothing twice", going.size, going.map { it.str("id") }.distinct().size)
        assertTrue("only after the last copy", going.filter { it.str("kind") == "event" }.all { parseDate(it.str("date"))!! > today.plusDays(56) })
        assertTrue("one that is over stays over", topUp(Snapshot(old(today.minusDays(200))), today).isEmpty())
    }

    // ---- many people at once ----

    @Test fun importedPeopleDoNotAllWaitOnOneDay() {
        for ((n, goal) in listOf(100 to 30, 60 to 2, 500 to 7, 4 to 30)) {
            val people = spread(n, goal).mapIndexed { i, w -> person("p$i", "P$i", "cats" to listOf("friend"), "keep" to goal.toString(), "wait" to w) }.toTypedArray()
            val s = snap(*people)
            val late = (0..400).map { d -> Rules(s, today.plusDays(d)).let { r -> s.contacts.count(r::isLate) } }
            assertEquals("nobody on the day of the import ($n, $goal)", 0, late[0])
            assertEquals("everyone in the end ($n, $goal)", n, late.last())
            val most = late.zipWithNext { a, b -> b - a }.max()
            assertTrue("$most new on one day ($n people, $goal days)", most <= maxOf(3, (n + goal - 1) / goal).coerceAtMost(4))
        }
        assertEquals("a few people keep their goal", listOf(0, 0, 0), spread(3, 30))
    }
    @Test fun waitEndsWithTheFirstTalk() {
        val p = person("a", "Arun", "keep" to "5", "wait" to 20, "added" to today.minusDays(10).startMillis())
        assertFalse(rules(p).let { it.isLate(it.s.contact("a")!!) })
        assertTrue(rules(p, talk("t", today.minusDays(6), "a")).let { it.isLate(it.s.contact("a")!!) })
    }

    // ---- breaks ----

    @Test fun breakStopsTheCount() {
        val set = rec("settings", "settings", "pauseFrom" to today.minusDays(3), "pauseTo" to today.plusDays(3))
        val items = arrayOf(person("a", "Arun", "keep" to "5"), talk("t", today.minusDays(6), "a"), set)
        fun late(d: Int) = rules(*items, day = today.plusDays(d)).let { it.isLate(it.s.contact("a")!!) }
        assertTrue("late without a break", rules(items[0], items[1]).let { it.isLate(it.s.contact("a")!!) })
        assertFalse(late(0)); assertFalse(late(3))
        // Two days had passed before it, so three more are left.
        assertFalse(late(6)); assertTrue(late(7))
    }

    // ---- goals ----

    @Test fun goalFromRealTalks() {
        fun r(every: Int, goal: Int, n: Int = 8, kept: Int? = null) = rules(person("a", "Arun", "keep" to goal.toString(), "goalKept" to kept?.toString()), *(0 until n).map { talk("t$it", today.minusDays(it * every), "a") }.toTypedArray())
        fun better(r: Rules) = r.betterGoal(r.s.contact("a")!!)
        assertEquals(14, better(r(14, 5)))
        assertEquals(7, better(r(7, 30)))
        assertNull("close enough", better(r(14, 12)))
        assertNull("too few talks", better(r(14, 5, n = 4)))
        assertNull("the user said no", better(r(14, 5, kept = 5)))
        assertEquals("another goal is a new question", 14, better(r(14, 5, kept = 3)))
        assertNull("no goal, no question", better(r(14, 0)))
    }

    // ---- duplicates ----

    @Test fun findsTheSamePersonTwice() {
        val s = snap(
            person("a", "Arun Kumar", "phone" to "+91 98400 11111"), person("b", "Arun K", "phones" to listOf(mapOf("label" to "Home", "value" to "098400 11111").toJson())),
            person("c", "Meena Rao", "phone" to "1234567"), person("d", "meena  rao", "phone" to "7654321"),
            person("e", "Ravi", "phone" to "9999999999"), person("f", "Ravi", "phone" to "8888888888"),
            person("g", "Uma", "email" to "U@x.in"), person("h", "Uma Devi", "email" to "u@x.in "),
        )
        assertEquals(setOf("a|b", "c|d", "g|h"), findTwins(s).map { pairKey(it.a.id, it.b.id) }.toSet())
        assertEquals(listOf(Likeness.PHONE, Likeness.EMAIL, Likeness.NAME), findTwins(s).map { it.why })
        val apart = rec("settings", "settings", "notSame" to listOf("a|b"))
        assertFalse(findTwins(Snapshot(s.contacts.map { it.json } + apart)).any { it.a.id == "a" })
    }
    private fun Map<String, String>.toJson() = JsonObject(emptyMap()).edit(*toList().toTypedArray())

    @Test fun mergeLosesNothing() {
        val s = snap(
            person("a", "Arun Kumar", "phone" to "98400 11111", "cats" to listOf("friend"), "notes" to "Likes tea", "tags" to "gym"),
            person("b", "Arun", "phone" to "98400 22222", "email" to "a@x.in", "city" to "Chennai", "cats" to listOf("office"), "notes" to "New job", "tags" to "Gym, chess", "star" to true, "later" to "x"),
            person("c", "Meena"), person("d", "Ravi"),
            talk("t1", today, "b", "a"), talk("t2", today, "b", "c"), rec("g", "group", "name" to "Team", "members" to listOf("a", "b", "c")),
            rec("r1", "rel", "type" to "friend", "a" to "b", "b" to "c"), rec("r2", "rel", "type" to "friend", "a" to "c", "b" to "a"), rec("r3", "rel", "type" to "friend", "a" to "b", "b" to "d"),
            rec("w", "gift", "contact" to "b", "text" to "Book"), rec("m", "memory", "contact" to "b"), rec("rs_b|bday|2026", "rstate", "key" to "b|bday|2026", "done" to true),
        )
        val p = mergePeople(s, s.contact("a")!!, s.contact("b")!!)
        val records = (s.contacts + s.interactions + s.circles + s.relations + s.gifts + s.memories).map { it.json }.associateBy { it.str("id") } + p.save.associateBy { it.str("id") } - p.delete.toSet()
        val after = Snapshot(records.values.toList())
        val a = after.contact("a")!!
        assertNull(after.contact("b"))
        assertEquals(listOf("98400 11111", "98400 22222"), a.phones)
        assertEquals("a@x.in", a.email); assertEquals("Chennai", a.city); assertTrue(a.star)
        assertEquals("a field this version does not know", "x", a.json.str("later"))
        assertEquals(listOf(Cat.FRIEND, Cat.OFFICE), a.cats)
        assertEquals("gym, chess", a.tags); assertEquals("Likes tea\nNew job", a.notes)
        assertEquals(listOf(listOf("a"), listOf("a", "c")), after.interactions.map { it.people }.sortedBy { it.size })
        assertEquals(listOf("a", "c"), after.circle("g")!!.members)
        assertEquals("the same link only once", setOf("r2", "r3"), after.relations.map { it.id }.toSet())
        assertEquals("a", after.gifts.single().contact); assertEquals("a", after.memories.single().contact)
        assertFalse("nothing speaks of b any more", records.values.any { "\"b\"" in it.toString().replace("\"b\":", "") })
        assertTrue("rs_b|bday|2026" in p.delete); assertTrue("a wish that was sent stays sent", p.save.any { it.str("id") == "rs_a|bday|2026" })
    }

    // ---- before a talk, and the year ----

    @Test fun briefHoldsWhatMatters() {
        val s = snap(
            person("a", "Arun", "birthday" to LocalDate(1990, 12, 30), "notes" to "One\nTwo\n\nThree\nFour"), person("b", "Uma"),
            talk("t1", today.minusDays(1), "a", note = "Moved house"), talk("t2", today, "a", missed = true),
            rec("e1", "event", "title" to "Send the book", "date" to today.minusDays(2), "people" to listOf("a"), "reminder" to true, "promise" to "me"),
            rec("e2", "event", "title" to "Old", "date" to today, "people" to listOf("a"), "reminder" to true, "status" to "met"),
        )
        val r = Rules(s, today)
        val b = briefOf(s, r, Family.of(s), s.contact("a")!!)
        assertEquals(listOf("Moved house"), b.talks.map { it.note })
        assertEquals(listOf("me"), b.open.map { it.promise })
        assertEquals(1, b.dates.size); assertEquals(listOf("Four", "Three", "Two"), b.notes)
        assertTrue(briefOf(s, r, Family.of(s), s.contact("b")!!).isEmpty)
    }
    @Test fun meetingsStillToCome() {
        val s = snap(person("a", "Arun", "emails" to listOf(mapOf("label" to "Work", "value" to "arun@work.in").toJson())))
        fun e(id: String, time: String, mail: String, day: LocalDate = today) = PhoneEvent(id, "c", "Plan", day, day, time, "", "", 0, listOf(mail), 0, 0)
        assertEquals(listOf("2"), meetingsAhead(listOf(e("1", "09:00", "arun@work.in"), e("2", "15:00", "Arun@work.in"), e("3", "16:00", "x@y.z"), e("4", "", "arun@work.in"), e("5", "15:00", "arun@work.in", today.plusDays(1))), s, today, "12:00").map { it.event.id })
    }
    @Test fun yearInReview() {
        val y = LocalDate(2026, 1, 10)
        val s = snap(person("a", "Arun", "added" to LocalDate(2025, 1, 1).startMillis()), person("b", "Uma"), person("c", "Ravi", "added" to LocalDate(2025, 1, 1).startMillis()),
            *(0..3).map { talk("a$it", y.plusDays(it * 20), "a") }.toTypedArray(), talk("b1", y.plusDays(5), "b"), talk("b2", today, "b", "c"), talk("c0", LocalDate(2025, 3, 1), "c"), talk("x", today, "a", missed = true))
        val r = yearReview(s, 2026, today)
        assertEquals(6 to 3, r.talks to r.people)
        assertEquals(listOf("a" to 4, "b" to 2, "c" to 1), r.most.map { it.first.id to it.second })
        assertEquals(listOf("a"), r.drifted.map { it.id }); assertEquals(listOf("c", "b"), r.back.map { it.id })
        assertEquals(1, r.added); assertEquals(1, r.busiest)
        assertEquals(2026, reviewYear(LocalDate(2026, 12, 20))); assertEquals(2026, reviewYear(LocalDate(2027, 1, 15))); assertNull(reviewYear(LocalDate(2027, 1, 16)))
    }

    // ---- messages and categories ----

    @Test fun everyMessageHasTheName() {
        for (l in Tongue.entries) for (t in Tone.entries) for (d in listOf("bday", "anniv", "first met", "")) draftMessage(d, "Meena", t, l).let { assertTrue("$l $t $d", "Meena" in it && '%' !in it) }
        assertEquals(36, Tongue.entries.flatMap { l -> Tone.entries.flatMap { t -> listOf("bday", "anniv", "x", "").map { draftMessage(it, "M", t, l) } } }.distinct().size)
    }
    @Test fun noteWithoutItsDate() { assertEquals("Moved house", dated("3 Jan 2026: Moved house")); assertEquals("10:30 works best", dated("10:30 works best")) }
    @Test fun ownCategory() {
        val set = rec("settings", "settings", "ownCats" to listOf(mapOf("key" to "own_1", "label" to "Chess club").toJson()), "keepDays" to mapOf("own_1" to 21), "catOrder" to listOf("own_1", "family"))
        val r = rules(person("a", "Arun", "cats" to listOf("friend", "own_1")), set)
        assertEquals("Chess club", r.topCat(r.s.contact("a")!!)?.label)
        assertEquals(21, r.keepDays(r.s.contact("a")!!))
        assertEquals("own_1", r.settings.catOrder.first().key); assertEquals(9, r.settings.catOrder.size)
    }
}
