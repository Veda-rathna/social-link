package io.github.vedarathna.sociallink.platform

import java.util.logging.Level
import java.util.logging.Logger

actual fun warn(text: String, e: Throwable?) { Logger.getLogger("SocialLink").log(Level.WARNING, text, e) }
