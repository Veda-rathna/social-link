@file:OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)

package io.github.vedarathna.sociallink.desktop

import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.ui.kit.Wording
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/** No text that a person can meet on a computer may speak of a phone as the thing in their hand. */
class WordsTest {
    private val phoneWords = Regex("""(?i)this phone|the phone\b|your phone's|\bphones\b|\btap(s|ped)?\b|swipe|\bhold\b|android|widget|gallery|home screen|lock screen|unlock|app settings""")

    /** Texts that keep such words because a computer never shows them, with the reason. */
    private val neverShown = mapOf(
        "widget_description" to "a computer has no widget",
        "help_q_widget" to "no widget, so Help leaves it out (Features.widget)",
        "help_a_widget" to "no widget, so Help leaves it out (Features.widget)",
        "set_names" to "Features.lockScreen is off",
        "set_names_detail" to "Features.lockScreen is off",
        "set_battery_text" to "Features.batterySettings is off",
        "set_battery_open" to "a computer never refuses access for good, and Features.batterySettings is off",
        "rem_inexact" to "Features.exactTime is off",
        "scan_text" to "Features.cardScan is off",
        "moved_title" to "only after the phone app was updated from 0.10",
        "moved_text" to "only after the phone app was updated from 0.10",
        "gcal_no_writable" to "events are saved as a file (Features.calendarFile), never written to a calendar",
        "gcal_gone" to "events are saved as a file (Features.calendarFile), never written to a calendar",
        "gcal_refused" to "a computer never refuses access for good",
        "import_refused" to "a computer never refuses access for good",
    )

    /** The wording is one for the whole program, so it is left as this computer has it. */
    @After fun restore() = useComputerWords()

    @Test fun computerTexts() = runBlocking {
        for (mac in listOf(true, false)) {
            useComputerWords(mac)
            val found = mutableMapOf<String, String>()
            for ((name, res) in Res.allStringResources) found[name] = getString(Wording.texts[res] ?: res)
            for ((name, res) in Res.allPluralStringResources) found[name] = listOf(1, 2).joinToString(" ") { n -> runBlocking { getPluralString(Wording.plurals[res] ?: res, n, n, n) } }
            // A text with a computer version is checked as that version.
            val wrong = found.filter { (name, text) -> name !in neverShown && phoneWords.containsMatchIn(text) }
            assertEquals("Texts that speak of a phone", emptyMap<String, String>(), wrong)
        }
    }

    @Test fun callingSaysWhatItDoes() = runBlocking {
        useComputerWords(mac = false)
        assertEquals("Copy number", getString(Wording.texts[Res.string.call] ?: Res.string.call))
        useComputerWords(mac = true)
        assertEquals("Call", getString(Wording.texts[Res.string.call] ?: Res.string.call))
    }
}
