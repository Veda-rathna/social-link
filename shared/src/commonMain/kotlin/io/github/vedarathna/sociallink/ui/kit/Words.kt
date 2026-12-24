package io.github.vedarathna.sociallink.ui.kit

import androidx.compose.runtime.Composable
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

/*
 * The texts are in composeResources/values. Take them with these functions and not with those of the library,
 * so that a device can have its own wording.
 */

/** Other texts for this device, for example "this computer" where the usual one says "this phone". Set once, before the first screen. */
object Wording {
    var texts: Map<StringResource, StringResource> = emptyMap()
    var plurals: Map<PluralStringResource, PluralStringResource> = emptyMap()
}

@Composable
fun stringResource(text: StringResource, vararg args: Any): String {
    val t = Wording.texts[text] ?: text
    return if (args.isEmpty()) org.jetbrains.compose.resources.stringResource(t) else org.jetbrains.compose.resources.stringResource(t, *args)
}

@Composable
fun pluralStringResource(text: PluralStringResource, count: Int, vararg args: Any): String =
    org.jetbrains.compose.resources.pluralStringResource(Wording.plurals[text] ?: text, count, *args)

/** The same outside a screen, for example in a notification. The texts are part of the app, so this does not wait for anything. */
fun text(text: StringResource, vararg args: Any): String = runBlocking { val t = Wording.texts[text] ?: text; if (args.isEmpty()) getString(t) else getString(t, *args) }
fun text(text: PluralStringResource, count: Int, vararg args: Any): String = runBlocking { getPluralString(Wording.plurals[text] ?: text, count, *args) }
