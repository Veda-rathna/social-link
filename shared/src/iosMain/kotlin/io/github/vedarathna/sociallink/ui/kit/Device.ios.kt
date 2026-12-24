package io.github.vedarathna.sociallink.ui.kit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.Foundation.NSString
import platform.Foundation.rangeOfComposedCharacterSequenceAtIndex
import platform.UIKit.UIApplication
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIWindow

/** The status bar and the keyboard follow the style of the window. */
@Composable
actual fun SystemBars(dark: Boolean, page: Color) = LaunchedEffect(dark) {
    val style = if (dark) UIUserInterfaceStyle.UIUserInterfaceStyleDark else UIUserInterfaceStyle.UIUserInterfaceStyleLight
    UIApplication.sharedApplication.windows.forEach { (it as? UIWindow)?.overrideUserInterfaceStyle = style }
}

@OptIn(ExperimentalForeignApi::class)
@Suppress("CAST_NEVER_SUCCEEDS")
actual fun firstCharacter(s: String): String = if (s.isEmpty()) "" else (s as NSString).rangeOfComposedCharacterSequenceAtIndex(0u).useContents { s.substring(0, length.toInt()) }
