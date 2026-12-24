package io.github.vedarathna.sociallink.ui.kit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/** Does [onBack] when the person goes back, with a button, a gesture or a key. The last one on the screen that is [enabled] gets it. */
@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) =
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = enabled, onBackCompleted = onBack)

/** The width of the window, in dp. */
val windowWidth: Float @Composable get() = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp().value }
/** The height of the window, in dp. */
val windowHeight: Float @Composable get() = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp().value }

/** Keeps what is typed in a form when the screen turns. */
fun <T : Any> formSaver(serializer: KSerializer<T>): Saver<T, String> = Saver({ Json.encodeToString(serializer, it) }, { Json.decodeFromString(serializer, it) })

/** Makes the parts of the system around the app, such as the clock, fit [dark] and the colour of the [page]. */
@Composable
expect fun SystemBars(dark: Boolean, page: Color)
/** The main colour of the device's own look, for example from its wallpaper. Null when there is none. */
expect fun deviceColor(dark: Boolean): Color?
/** The first whole character as a person sees it, so an emoji made of several parts stays in one piece. */
expect fun firstCharacter(s: String): String
