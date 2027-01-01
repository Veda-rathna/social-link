package io.github.vedarathna.sociallink

import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.platform.pdfOf
import io.github.vedarathna.sociallink.rules.*
import io.github.vedarathna.sociallink.time.*
import kotlinx.datetime.LocalDate
import org.junit.Assert.*
import org.junit.Test

/** One sentence about a talk, people from a list, and the PDF of the family tree. */
class CaptureRulesTest {
    private val people = listOf("Arun Kumar", "Meena Lakshmi", "John Peter", "Ravi Shankar", "Ravi Menon", "Murugan Raman", "Nisha Thomas", "Selvi Prakash", "Lakshmi Raman")
    private val s = Snapshot(people.map { newItem("contact", "c", "id" to it, "name" to it, "nick" to if (it == "Murugan Raman") "appa" else "") })
    private fun read(t: String) = readSentence(t, s, TODAY)

    @Test fun findsWhoHowAndWhen() {
        fun check(text: String, who: List<String>, type: String, ago: Int, next: Int?) = read(text).let {
            assertEquals(text, listOf(who, type, TODAY.minusDays(ago), next?.let { n -> TODAY.plusDays(n) }), listOf(it.people, it.type, it.date, it.next))
        }
        check("Had coffee with Meena yesterday, call her back on Friday", listOf("Meena Lakshmi"), "meeting", 1, 3)
        check("spoke to appa this morning", listOf("Murugan Raman"), "call", 0, null)
        check("met John and Nisha on Monday about the budget", listOf("John Peter", "Nisha Thomas"), "meeting", 1, null)
        check("dinner at Selvi’s place on Saturday", listOf("Selvi Prakash"), "visit", 3, null)
        check("call with John, I need to send him the invoice by Thursday", listOf("John Peter"), "call", 0, 2)
        check("lunch with Nisha 3 days ago, follow up in two weeks", listOf("Nisha Thomas"), "meeting", 3, 14)
        check("met Aarun on the 20th", listOf("Arun Kumar"), "meeting", 2, null)
        check("Talked to Ravi Menon", listOf("Ravi Menon"), "call", 0, null)
        check("it was a nice day", emptyList(), "call", 0, null)
    }
    @Test fun asksWhenANameIsShared() {
        val r = read("talked to Ravi about the wedding")
        assertTrue(r.people.isEmpty()); assertEquals(setOf("Ravi Shankar", "Ravi Menon"), r.unclear.single().toSet())
        assertTrue("the last name settles it", read("Ravi Menon called, Ravi is fine").unclear.isEmpty())
    }
    @Test fun noAnswer() { assertTrue(read("tried calling Arun, no answer").missed); assertFalse(read("called Arun").missed) }

    private val linkedIn = "Notes:\n\"When exporting your connection data, you may notice that some of the email addresses are missing.\"\n\n" +
        "First Name,Last Name,URL,Email Address,Company,Position,Connected On\r\n" +
        "Asha,\"Nair, PMP\",https://www.linkedin.com/in/asha-nair,,\"Blue \"\"Lake\"\" Ltd\",Engineer,05 Mar 2024\r\n" +
        "Arun,Kumar,https://www.linkedin.com/in/arunk,arun@example.com,,,31 Feb 2024\r\n,,,,,,\r\n" +
        "Asha,\"Nair, PMP\",https://www.linkedin.com/in/asha-nair,,x,y,05 Mar 2024\r\n"

    @Test fun readsALinkedInFile() {
        val all = readPeopleFile("\uFEFF" + linkedIn)
        assertEquals(listOf("Asha Nair, PMP", "Arun Kumar"), all.map { it.name })
        assertEquals(FilePerson("Asha Nair, PMP", "", "", "Blue \"Lake\" Ltd", "Engineer", "https://www.linkedin.com/in/asha-nair", "", null, LocalDate(2024, 3, 5), ""), all[0])
        assertNull("a day that does not exist", all[1].since)
    }
    @Test fun readsOtherLists() {
        val p = readPeopleFile("Name;Phone;Birthday;Notes\nMala;98400 11111;1990-02-03;\"Likes tea\nand cake\"\n").single()
        assertEquals(listOf("Mala", "98400 11111", LocalDate(1990, 2, 3), "Likes tea\nand cake"), listOf(p.name, p.phone, p.birthday, p.notes))
        assertTrue(readPeopleFile("").isEmpty()); assertTrue(readPeopleFile("just some text\nand more").isEmpty())
        assertEquals("an address that is not a link is left out", "", readPeopleFile("Name,URL\nMala,javascript:x").single().link)
    }
    @Test fun knowsWhoIsHere() {
        val (asha, arun) = readPeopleFile(linkedIn)
        fun here(p: FilePerson, vararg f: Pair<String, Any?>) = AlreadyHere(Snapshot(listOf(newItem("contact", "c", *f))).contacts).has(p)
        assertTrue(here(arun, "name" to "A. K.", "email" to "Arun@Example.com")); assertTrue(here(arun, "name" to "arun kumar"))
        assertTrue(here(asha, "name" to "Asha", "links" to labelledJson(listOf(Labelled("LinkedIn", "linkedin.com/in/asha-nair/")))))
        assertFalse("another person with the same name", here(asha, "name" to "Asha Nair, PMP", "company" to "Red Hill"))
    }
    @Test fun pdfPointsAtItsParts() {
        val text = String(pdfOf(byteArrayOf(1, 2, -1), 200, 100), Charsets.ISO_8859_1)
        assertTrue("/MediaBox [0 0 842 421]" in text)
        val table = text.substringAfter("startxref\n").substringBefore('\n').toInt(); assertTrue(text.startsWith("xref", table))
        Regex("(\\d{10}) 00000 n").findAll(text).forEachIndexed { i, m -> assertTrue(text.startsWith("${i + 1} 0 obj", m.groupValues[1].toInt())) }
    }
}
