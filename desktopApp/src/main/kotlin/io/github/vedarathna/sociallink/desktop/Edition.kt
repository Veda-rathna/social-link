package io.github.vedarathna.sociallink.desktop

import io.github.vedarathna.sociallink.platform.Tie

/**
 * The normal program, or the test version for trying how it works together with Lifora. The test version is installed beside the normal one,
 * so everything the system knows a program by is different: nobody's real data or links may reach it. See "Test version with Lifora" in docs/BUILD.md.
 */
class Edition(test: Boolean) {
    val name = if (test) "Social Link Test" else "Social Link"
    /** What links to the program begin with. */
    val scheme = if (test) "sociallink-test" else "sociallink"
    val id = "io.github.vedarathna.sociallink" + if (test) ".test" else ""
    /** The name of files and folders on Linux. */
    val unix = if (test) "social-link-test" else "social-link"
    val tie = if (test) Tie.TEST else Tie.REAL

    companion object { val current = Edition(System.getProperty("sociallink.test") == "true") }
}
