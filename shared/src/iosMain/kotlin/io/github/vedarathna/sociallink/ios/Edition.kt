package io.github.vedarathna.sociallink.ios

import io.github.vedarathna.sociallink.platform.Tie
import platform.Foundation.NSBundle

/**
 * The normal app, or the test version for trying how it works together with Lifora. iosApp/Configuration/Config.xcconfig says which one is built,
 * and Info.plist carries it here. The test version is a second app on the phone, so nobody's real data or links may reach it.
 */
object Edition {
    private fun text(key: String) = (NSBundle.mainBundle.objectForInfoDictionaryKey(key) as? String)?.trim().orEmpty()
    /** What links to the app begin with. */
    val scheme: String by lazy { text("SocialLinkScheme").ifEmpty { "sociallink" } }
    /** The folder shared with the widget and the share button. */
    val group: String by lazy { text("SocialLinkGroup").ifEmpty { "group.io.github.vedarathna.sociallink" } }
    val tie: Tie by lazy { if (scheme == "sociallink-test") Tie.TEST else Tie.REAL }
}
