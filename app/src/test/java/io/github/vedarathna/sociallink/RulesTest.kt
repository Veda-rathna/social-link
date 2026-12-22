package io.github.vedarathna.sociallink

import io.github.vedarathna.sociallink.data.Cat
import io.github.vedarathna.sociallink.data.Snapshot
import io.github.vedarathna.sociallink.data.edit
import io.github.vedarathna.sociallink.rules.Rules
import io.github.vedarathna.sociallink.rules.TodayItem
import io.github.vedarathna.sociallink.rules.nextOccurrence
import io.github.vedarathna.sociallink.rules.samePhone
import io.github.vedarathna.sociallink.rules.whatsAppNumber
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Plain JVM tests of the decisions in rules/Rules.kt. Same rules as the website. */
class RulesTest {
    private val today: LocalDate = LocalDate.of(2026, 12, 22)

    private fun rec(id: String, kind: String, vararg f: Pair<String, Any?>): JsonObject =
        JsonObject(emptyMap()).edit("id" to id, "kind" to kind, *f)

    /** Start of the day, [n] days before today, in the phone's time zone (as the app stores "added"). */
    private fun addedDaysAgo(n: Long): Long = today.minusDays(n).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** A person added today, so not late unless a test says otherwise. */
    private fun person(id: String, name: String, vararg f: Pair<String, Any?>): JsonObject =
        rec(id, "contact", "name" to name, "added" to addedDaysAgo(0), *f)

    private fun rules(vararg recs: JsonObject, day: LocalDate = today): Rules = Rules(Snapshot(recs.toList()), day)
    private fun Rules.contactOf(id: String) = s.contact(id)!!
    private fun on(n: Long): LocalDate = today.plusDays(n)

    // ---- birthdays and special dates ----

    @Test fun birthdayToday() {
        val d = rules(person("a", "Arun Kumar", "birthday" to LocalDate.of(1994, 12, 22))).upcomingDates(7).single()
        assertEquals(0, d.daysLeft)
        assertEquals(today, d.on)
        assertEquals(32, d.years)
    }

    @Test fun birthdayTomorrow() {
        val r = rules(person("a", "Arun Kumar", "birthday" to LocalDate.of(1994, 12, 23)))
        val d = r.upcomingDates(7).single()
        assertEquals(1, d.daysLeft)
        assertEquals(on(1), d.on)
        assertEquals(listOf("Arun Kumar's birthday is in 1 day"), r.morningLines())
    }

    @Test fun passedBirthdayRollsToNextYear() {
        val r = rules(person("a", "Arun Kumar", "birthday" to LocalDate.of(1990, 12, 21)))
        assertTrue(r.upcomingDates(30).isEmpty())
        val next = r.nextDate(r.contactOf("a"))!!
        assertEquals(LocalDate.of(2027, 12, 21), next.on)
        assertEquals(364, next.daysLeft)
        assertEquals(37, next.years)
    }

    @Test fun ageIsForTheDayTheDateFalls() {
        // Birthday on 5 January: the next one is in 2027, so the age is 33, not today's.
        val d = rules(person("a", "Arun Kumar", "birthday" to LocalDate.of(1994, 1, 5))).upcomingDates(30).single()
        assertEquals(LocalDate.of(2027, 1, 5), d.on)
        assertEquals(33, d.years)
    }

    @Test fun leapDayInLeapYearFallsOn29February() {
        val r = rules(person("a", "Leap Person", "birthday" to LocalDate.of(2024, 2, 29)), day = LocalDate.of(2028, 2, 28))
        val next = r.nextDate(r.contactOf("a"))!!
        assertEquals(LocalDate.of(2028, 2, 29), next.on)
        assertEquals(1, next.daysLeft)
    }

    @Test fun leapDayInOtherYearsFallsOn1March() {
        assertEquals(LocalDate.of(2027, 3, 1), nextOccurrence(LocalDate.of(2024, 2, 29), LocalDate.of(2027, 2, 1)))
        assertEquals(LocalDate.of(2027, 3, 1), nextOccurrence(LocalDate.of(2024, 2, 29), LocalDate.of(2027, 3, 1)))
        // After 1 March has passed, the next date is 29 February of the next leap year.
        assertEquals(LocalDate.of(2028, 2, 29), nextOccurrence(LocalDate.of(2024, 2, 29), LocalDate.of(2027, 3, 2)))
    }

    @Test fun year1900MeansAgeIsUnknown() {
        val d = rules(person("d", "Divya", "birthday" to LocalDate.of(1900, 12, 22))).upcomingDates(0).single()
        assertNull(d.years)
    }

    // ---- categories and keep-in-touch goals ----

    @Test fun topCategoryFollowsCategoryOrder() {
        val c = person("a", "Arun Kumar", "cats" to listOf("college", "friend"))
        val byDefault = rules(c)
        // Default order lists Friend before College.
        assertEquals(Cat.FRIEND, byDefault.topCat(byDefault.contactOf("a")))
        assertEquals(5, byDefault.keepDays(byDefault.contactOf("a")))

        val byUser = rules(c, rec("settings", "settings", "catOrder" to listOf("college", "friend")))
        assertEquals(Cat.COLLEGE, byUser.topCat(byUser.contactOf("a")))
        assertEquals(7, byUser.keepDays(byUser.contactOf("a")))
    }

    @Test fun ownKeepWinsOverCategoryAndZeroIsOff() {
        val r = rules(
            person("a", "A", "cats" to listOf("friend"), "keep" to "10"),
            person("b", "B", "cats" to listOf("friend"), "keep" to "0", "added" to addedDaysAgo(400)),
            person("c", "C", "cats" to listOf("friend"), "keep" to ""),
        )
        assertEquals(10, r.keepDays(r.contactOf("a")))
        assertEquals(0, r.keepDays(r.contactOf("b")))
        assertFalse(r.isLate(r.contactOf("b")))
        assertEquals(5, r.keepDays(r.contactOf("c")))
    }

    @Test fun settingsKeepDaysOverrideIncludingZero() {
        val r = rules(
            person("a", "A", "cats" to listOf("friend"), "added" to addedDaysAgo(400)),
            person("b", "B", "cats" to listOf("family"), "added" to addedDaysAgo(400)),
            rec("settings", "settings", "keepDays" to mapOf("friend" to 9, "family" to 0)),
        )
        assertEquals(9, r.keepDays(r.contactOf("a")))
        assertEquals(0, r.keepDays(r.contactOf("b")))
        assertEquals(listOf("a"), r.toCatchUp().map { it.contact.id })
    }

    // ---- talking and never-logged people ----

    @Test fun missedCallsDoNotCountAsTalking() {
        val r = rules(
            person("a", "Arun Kumar", "added" to addedDaysAgo(400)),
            rec("i1", "inter", "type" to "call", "status" to "missed", "date" to on(-2), "people" to listOf("a")),
        )
        assertEquals(400, r.daysSince(r.contactOf("a")))
    }

    @Test fun realCallCountsAsTalking() {
        val r = rules(
            person("a", "Arun Kumar", "added" to addedDaysAgo(400)),
            rec("i1", "inter", "type" to "call", "date" to on(-30), "people" to listOf("a")),
        )
        assertEquals(30, r.daysSince(r.contactOf("a")))
    }

    @Test fun neverLoggedPersonUsesAddedDate() {
        val r = rules(
            person("a", "Arun Kumar", "added" to addedDaysAgo(30)),
            person("b", "Bala", "added" to null),
        )
        assertEquals(30, r.daysSince(r.contactOf("a")))
        assertNull(r.daysSince(r.contactOf("b")))
        assertTrue(r.isLate(r.contactOf("b")))
    }

    // ---- catch-up and snoozes ----

    @Test fun catchUpSnoozeHidesUntilItsDate() {
        val snoozed = rules(person("a", "Arun Kumar", "added" to addedDaysAgo(400)), rec("kt_a", "kt", "snooze" to on(3)))
        assertTrue(snoozed.toCatchUp().isEmpty())

        val dueToday = rules(person("a", "Arun Kumar", "added" to addedDaysAgo(400)), rec("kt_a", "kt", "snooze" to today))
        assertEquals(listOf("a"), dueToday.toCatchUp().map { it.contact.id })
    }

    @Test fun mostOverdueComesFirstByRatioAndArchivedIsHidden() {
        val r = rules(
            person("a", "A", "added" to addedDaysAgo(10), "keep" to "5"),          // 10 / 5 = 2.0
            person("b", "B", "added" to addedDaysAgo(45), "keep" to "30"),         // 45 / 30 = 1.5
            person("c", "C", "added" to addedDaysAgo(400), "archived" to true),
        )
        assertEquals(listOf("a", "b"), r.toCatchUp().map { it.contact.id })
    }

    // ---- done and snoozed reminders ----

    @Test fun doneAndSnoozedRemindersAreHidden() {
        val birthday = person("a", "Arun Kumar", "birthday" to LocalDate.of(1994, 12, 23))
        assertEquals(1, rules(birthday).dueDates().size)
        assertTrue(rules(birthday, rec("rs_a|bday|2026", "rstate", "done" to true)).dueDates().isEmpty())
        assertTrue(rules(birthday, rec("rs_a|bday|2026", "rstate", "snooze" to on(2))).dueDates().isEmpty())
        // A snooze that ends today shows again today.
        assertEquals(1, rules(birthday, rec("rs_a|bday|2026", "rstate", "snooze" to today)).dueDates().size)

        val event = rec("e1", "event", "title" to "Dinner", "date" to today)
        assertTrue(rules(event, rec("rs_ev|e1", "rstate", "done" to true)).dueEvents().isEmpty())
    }

    // ---- a person's own offsets ----

    @Test fun ownOffsetsReplaceSettingsOffsets() {
        val seven = LocalDate.of(1994, 12, 29) // 7 days ahead
        val own = rules(person("a", "Arun Kumar", "birthday" to seven, "offsets" to listOf(3)))
        assertTrue(own.dueDates().isEmpty())
        assertTrue(own.morningLines().isEmpty())

        val plain = rules(person("a", "Arun Kumar", "birthday" to seven))
        assertEquals(1, plain.dueDates().size)
        assertEquals(listOf("Arun Kumar's birthday is in 7 days"), plain.morningLines())
    }

    // ---- events ----

    @Test fun eventTodayIsDueAndOnTodayList() {
        val r = rules(rec("e1", "event", "title" to "Dinner with friends", "date" to today, "time" to "18:30"))
        assertEquals(listOf("ev|e1"), r.dueEvents().map { it.key })
        assertEquals(listOf("ev|e1"), r.todayList().map { it.key })
    }

    @Test fun eventRemindOverridesSettings() {
        val five = rec("e5", "event", "title" to "Reunion", "date" to on(5), "remind" to 5)
        val none = rec("e6", "event", "title" to "Other", "date" to on(5))
        assertEquals(listOf("ev|e5"), rules(five).dueEvents().map { it.key })
        assertTrue(rules(none).dueEvents().isEmpty())
    }

    @Test fun answeredEventIsHidden() {
        val answered = rec("e1", "event", "title" to "Dinner", "date" to today, "status" to "going")
        assertTrue(rules(answered).dueEvents().isEmpty())
    }

    // ---- missed list ----

    @Test fun missedListRules() {
        val r = rules(
            rec("e120", "event", "title" to "A", "date" to today.minusDays(120)),        // inside 120 days
            rec("e121", "event", "title" to "B", "date" to today.minusDays(121)),        // too old
            rec("met", "event", "title" to "C", "date" to on(-5), "status" to "met"),
            rec("skip", "event", "title" to "D", "date" to on(-5), "status" to "skipped"),
            rec("unk", "event", "title" to "E", "date" to on(-5), "status" to "missed"),  // kept: not confirmed
            rec("e0", "event", "title" to "F", "date" to today),                        // not yet past
            rec("m1", "inter", "type" to "call", "status" to "missed", "date" to on(-2), "people" to listOf("a")),
            rec("m2", "inter", "type" to "call", "status" to "missed", "resolved" to true, "date" to on(-3), "people" to listOf("a")),
        )
        assertEquals(listOf("mi|m1", "me|unk", "me|e120"), r.missed().map { it.key })
    }

    // ---- Name bars ----

    @Test fun barsFillTowardsTheGoal() {
        val r = rules(
            person("a", "Arun", "keep" to "10", "added" to addedDaysAgo(9)), person("b", "Bala", "keep" to "10", "added" to addedDaysAgo(5)), person("c", "Chitra", "keep" to "10", "added" to addedDaysAgo(4)),
            person("d", "Divya", "keep" to "10", "added" to addedDaysAgo(11)), person("e", "Ezhil", "keep" to "0", "added" to addedDaysAgo(90)), person("f", "Farida", "keep" to "10", "added" to addedDaysAgo(10)),
            rec("i1", "inter", "type" to "call", "date" to on(-9), "people" to listOf("a")), rec("i2", "inter", "type" to "call", "date" to on(-5), "people" to listOf("b")),
            rec("i3", "inter", "type" to "call", "date" to on(-2), "status" to "missed", "people" to listOf("c")),
        )
        assertEquals(listOf(0.9f, 0.5f, 0.4f, 1f, 0f, 1f), listOf("a", "b", "c", "d", "e", "f").map { r.fill(r.contactOf(it)) })
        assertEquals("Not those over their goal, nor those far from it", listOf("f", "a", "b"), r.nextInLine().map { it.id })
        assertEquals("Only real talks in the last seven days", 1, r.talkedThisWeek())
    }

    // ---- Today and Coming up ----

    @Test fun todayListAllowsThreePeopleToCall() {
        val people = (1..5).map { person("p$it", "Person $it", "added" to addedDaysAgo(400)) }
        val r = rules(*people.toTypedArray())
        assertEquals(3, r.todayList().count { it is TodayItem.CatchUp })
        assertEquals(5, r.todayList(people = 5).count { it is TodayItem.CatchUp })
    }

    @Test fun oneCardForEachPerson() {
        val r = rules(
            person("a", "Arun Kumar", "added" to addedDaysAgo(400)),
            person("b", "Divya S", "added" to addedDaysAgo(400), "birthday" to LocalDate.of(1994, 12, 22)),
            person("c", "John Peter", "added" to addedDaysAgo(400)),
            rec("m1", "inter", "type" to "call", "status" to "missed", "date" to on(-2), "people" to listOf("a")),
        )
        assertEquals(listOf("b|bday|2026", "mi|m1", "kt|c"), r.todayList().map { it.key })
        assertEquals(3, r.waiting())
        assertEquals(listOf("a", "c"), r.toCall().map { it.contact.id })
        assertNull("No talk was ever logged", r.toCatchUp().first().daysSince)
    }

    @Test fun comingUpLeavesOutToday() {
        val r = rules(
            person("t", "Today Person", "birthday" to today),
            person("m", "Tomorrow Person", "birthday" to on(1)),
            rec("e1", "event", "title" to "Today event", "date" to today),
            rec("e2", "event", "title" to "Tomorrow event", "date" to on(1)),
        )
        assertEquals(listOf("m|bday|2026", "ev|e2"), r.comingUp(14).map { it.key })
    }

    // ---- morning notification ----

    @Test fun morningLinesTexts() {
        val r = rules(
            person("s", "Selvi Raman", "birthday" to LocalDate.of(1994, 12, 22)),
            person("m", "Meena Lakshmi", "birthday" to LocalDate.of(1995, 12, 25)),
            rec("e1", "event", "title" to "Dinner with friends", "date" to today, "time" to "18:30"),
            rec("e2", "event", "title" to "College reunion", "date" to on(1)),
            rec("e3", "event", "title" to "Tea with John", "date" to on(-1)),
        )
        assertEquals(
            listOf(
                "Today is Selvi Raman's birthday",
                "Meena Lakshmi's birthday is in 3 days",
                "Today: Dinner with friends at 18:30",
                "Tomorrow: College reunion",
                "Did \"Tea with John\" happen yesterday?",
            ),
            r.morningLines(),
        )
    }

    @Test fun morningDigestNamesPeopleToCall() {
        val people = listOf(person("m", "Mohan Raj", "added" to addedDaysAgo(400)), person("a", "Arun Kumar", "added" to addedDaysAgo(400)))
        assertEquals(listOf("Good to call: Arun, Mohan"), rules(*people.toTypedArray()).morningLines())

        val digestOff = rules(*people.toTypedArray(), rec("settings", "settings", "digest" to false))
        assertTrue(digestOff.morningLines().isEmpty())
    }

    @Test fun nothingDueMeansNoMorningLines() {
        assertTrue(rules(person("a", "Arun Kumar")).morningLines().isEmpty())
    }

    // ---- phone numbers ----

    @Test fun whatsAppNumberWithCountryCode() {
        assertEquals("919840022222", whatsAppNumber("+91 98400 22222", "91"))
        assertEquals("919840022222", whatsAppNumber("098400 22222", "91"))
        assertEquals("919840022222", whatsAppNumber("98400 22222", "91"))
        assertEquals("919840022222", whatsAppNumber("0091 98400 22222", "91"))
        assertEquals("919840022222", whatsAppNumber("919840022222", "91"))
    }

    @Test fun whatsAppNumberUnclearIsNull() {
        assertNull(whatsAppNumber("12", "91"))
        assertNull(whatsAppNumber("98400 22222", ""))
    }

    @Test fun samePhoneIgnoresFormatting() {
        assertTrue(samePhone("+91 98400 22222", "98400 22222"))
        assertTrue(samePhone("098400-22222", "+919840022222"))
        assertFalse(samePhone("98400 22222", "98400 33333"))
        assertFalse(samePhone("12", "12"))
    }
}
