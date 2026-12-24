package io.github.vedarathna.sociallink.platform

import platform.Foundation.NSLog

actual fun warn(text: String, e: Throwable?) { NSLog("%@", ("SocialLink: $text " + (e ?: "")).replace("%", "%%")) }
