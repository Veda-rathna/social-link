package io.github.vedarathna.sociallink.desktop.platform

import io.github.vedarathna.sociallink.desktop.Os
import org.junit.Assert.*
import org.junit.Test
import java.net.URI
import java.net.URLDecoder
import java.util.Locale

private val hostile = listOf("\"; rm -rf ~ #", "\$(reboot)", "`x`", "a b", "x&y=1", "?subject=hi", "#frag", "%0d%0aBcc: e@x.y", "\r\nBcc: e@x.y", "--help", "../..", "<script>", "a|b^c{d}", "Zoë 👋 नमस्ते", "\u0000\u202e")

class OpeningTest {
    @Test fun dialler() {
        assertEquals("tel:+919812345678", telUri(" +91 98123-45678 "))
        assertEquals("tel:*123%23", telUri("*123#"))
        assertEquals("tel:123", telUri("१२३"))
        assertNull(telUri("call me")); assertNull(telUri(""))
        for (h in hostile) telUri("12$h")?.let { assertTrue(it, it.matches(Regex("tel:\\+?(\\d|\\*|%23)+"))); assertNotNull(allowed(it)) }
    }

    @Test fun whatsApp() {
        assertEquals("https://wa.me/919812345678", whatsAppUri("919812345678"))
        assertEquals("https://wa.me/12?text=Hi%20%26%20bye%2B%3F%23%0A%C3%A9%F0%9F%91%8B", whatsAppUri("+1/2?a", "Hi & bye+?#\né👋"))
        assertNull(whatsAppUri("abc", "x"))
        for (h in hostile) {
            val u = allowed(whatsAppUri("12$h", h)!!)!!
            assertEquals("wa.me", u.host); assertTrue(u.rawPath, u.rawPath.matches(Regex("/\\d+"))); assertNull(u.rawFragment)
            assertEquals(h, URLDecoder.decode(u.rawQuery.removePrefix("text="), "UTF-8"))
        }
    }

    @Test fun mail() {
        assertEquals("mailto:a.b%2Bc@example.com", mailUri(" a.b+c@example.com "))
        assertEquals("mailto:zo%C3%AB@example.com", mailUri("zoë@example.com"))
        assertEquals("mailto:a%3Fbcc%3De%26x%25@b.c", mailUri("a?bcc=e&x%@b.c"))
        for (bad in listOf("", "a", "@b", "a@", "a@b@c", "a@b.c,d@e.f", "a@b.c;d@e.f", "a b@c.d", "a@b.c\r\nBcc: e@f.g", "<a@b.c>", "mailto:a@b.c")) assertNull(bad, mailUri(bad))
        for (h in hostile) mailUri("a$h@b.c")?.let { assertTrue(it, it.matches(Regex("mailto:[A-Za-z0-9._~%-]+@b\\.c"))) }
    }

    @Test fun opensOnlyKnownLinks() {
        val seen = mutableListOf<URI>()
        fun open(s: String) = openUri(s) { seen += it; true }
        for (ok in listOf("https://example.com/a?b=c", "HTTPS://example.com", "tel:+1", "mailto:a@b.c", "whatsapp://send?text=hi")) assertTrue(ok, open(ok))
        assertEquals(5, seen.size)
        for (bad in listOf("http://example.com", "file:///etc/passwd", "javascript:alert(1)", "smb://host/x", "ms-msdt:/id", "/bin/sh", "-h", "", "https:", "https:///x", "https://a@evil.com", "tel:1 2", "mailto:a@b.c\n", "https://ex.com/é", "https://ex.com/\"x"))
            assertFalse(bad, open(bad))
        assertEquals(5, seen.size)
        assertFalse(openUri("tel:1") { error("no program") }); assertFalse(openUri("tel:1") { false })
    }

    @Test fun clock() {
        val none: (String) -> String? = { null }
        assertFalse(is24Hour(Locale.US, Os.LINUX, none, none)); assertTrue(is24Hour(Locale.GERMANY, Os.LINUX, none, none))
        fun win(vararg v: Pair<String, String>) = is24Hour(Locale.US, Os.WINDOWS, mapOf(*v)::get, none)
        assertTrue(win("sShortTime" to "HH:mm")); assertFalse(win("sShortTime" to "h:mm tt", "iTime" to "1"))
        assertTrue(win("sTimeFormat" to "H.mm 'h'")); assertTrue(win("iTime" to "1")); assertFalse(win())
        fun mac(l: Locale, vararg v: Pair<String, String>) = is24Hour(l, Os.MAC, none, mapOf(*v)::get)
        assertTrue(mac(Locale.US, "AppleICUForce24HourTime" to "1\n")); assertFalse(mac(Locale.GERMANY, "AppleICUForce12HourTime" to "1\n")); assertTrue(mac(Locale.GERMANY))
        is24Hour()
    }

    @Test fun countryCodes() {
        assertEquals("91", guessCountryCode(Locale.of("en", "IN"))); assertEquals("44", guessCountryCode(Locale.UK))
        assertEquals("", guessCountryCode(Locale.of("en"))); assertEquals("", guessCountryCode(Locale.of("x", "ZZ")))
    }
}
