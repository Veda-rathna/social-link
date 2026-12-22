package io.github.vedarathna.sociallink

import io.github.vedarathna.sociallink.rules.readCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Made-up visiting cards, as the text reader returns them: one line at a time, top to bottom. */
class VisitingCardTest {
    @Test fun usualCard() {
        val c = readCard(listOf("GREENLEAF INTERIORS PVT LTD", "ARUN KUMAR", "Senior Design Manager", "Mobile: +91 98400 12345", "Tel: 044 2345 6789", "arun.kumar@greenleaf.example", "www.greenleaf.example", "12, Anna Salai, Chennai 600002"))
        assertEquals("Arun Kumar", c.name)
        assertEquals("+91 98400 12345", c.phone)
        assertEquals("arun.kumar@greenleaf.example", c.email)
        assertEquals("Senior Design Manager, GREENLEAF INTERIORS PVT LTD", c.work)
        assertEquals(listOf("Tel: 044 2345 6789", "www.greenleaf.example", "12, Anna Salai, Chennai 600002"), c.rest)
    }

    @Test fun nameFirstWithHonorific() {
        val c = readCard(listOf("Dr. S. Meena Lakshmi", "M.B.B.S., M.D.", "City Care Hospital", "98400 33333 / 98400 33334"))
        assertEquals("Dr. S. Meena Lakshmi", c.name)
        assertEquals("98400 33333", c.phone)
        assertEquals("City Care Hospital", c.work)
        assertTrue("The second number is kept", c.rest.any { "98400 33334" in it })
    }

    @Test fun mobileIsPreferredAndFaxIsLeftOut() {
        val c = readCard(listOf("John Peter", "Architect", "Office 0422 234 5678", "Fax 0422 234 5679", "M 98400 44444"))
        assertEquals("98400 44444", c.phone)
        assertEquals("Architect", c.work)
        assertTrue(c.rest.any { it.startsWith("Fax") })
    }

    @Test fun companyWithoutAUsualWordIsNotTheName() {
        val c = readCard(listOf("Zentrova", "Priya Dharshini", "priya@zentrova.example", "+1 (415) 555-0132"))
        assertEquals("Priya Dharshini", c.name)
        assertEquals("+1 (415) 555-0132", c.phone)
        assertTrue("Zentrova" in c.rest)
    }

    @Test fun gstAndPinAreNotPhones() {
        val c = readCard(listOf("GSTIN 33 1234 5678 901", "PIN 600 002 123", "hello"))
        assertEquals("", c.phone)
    }

    @Test fun nothingUseful() { assertTrue(readCard(emptyList()).isEmpty); assertTrue(readCard(listOf("12", "--")).isEmpty) }
}
