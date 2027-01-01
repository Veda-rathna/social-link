package io.github.vedarathna.sociallink.desktop

import org.junit.Assert.*
import org.junit.Test

class EditionTest {
    @Test fun theTestVersionSharesNothingWithTheNormalOne() {
        val normal = Edition(false); val test = Edition(true)
        assertTrue(test.tie.test); assertFalse(normal.tie.test)
        assertNotEquals(normal.tie.folder, test.tie.folder); assertNotEquals(normal.tie.lifora, test.tie.lifora)
        for (part in listOf(Edition::name, Edition::scheme, Edition::id, Edition::unix)) assertNotEquals(part.name, part(normal), part(test))
        for (os in Os.entries) assertNotEquals(AppDirs.folder(os, emptyMap(), "/home/a", normal), AppDirs.folder(os, emptyMap(), "/home/a", test))
        // These are on people's computers already. A change would lose their data or their links.
        assertEquals(listOf("Social Link", "sociallink", "io.github.vedarathna.sociallink", "social-link"), listOf(normal.name, normal.scheme, normal.id, normal.unix))
        assertEquals("/home/a/.local/share/social-link", AppDirs.folder(Os.LINUX, emptyMap(), "/home/a", normal).invariantSeparatorsPath)
    }
}
