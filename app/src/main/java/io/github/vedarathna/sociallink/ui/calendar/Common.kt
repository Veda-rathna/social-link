package io.github.vedarathna.sociallink.ui.calendar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.Event
import io.github.vedarathna.sociallink.ui.nav.LocalNav
import io.github.vedarathna.sociallink.ui.nav.Route

/** A circle's saved "#RRGGBB", or [fallback] when it is missing or unreadable. */
internal fun circleColor(hex: String, fallback: Color): Color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)

internal fun eventIcon(e: Event) = if (e.reminder) Icons.Rounded.Alarm else Icons.Rounded.Event

@Composable
internal fun ColorDot(hex: String) = Box(Modifier.padding(horizontal = 10.dp).size(20.dp).clip(CircleShape).background(circleColor(hex, MaterialTheme.colorScheme.primary)))

/** The record is gone: leave this screen, but only while it is still the one on top. */
@Composable
internal fun LeaveScreen(route: Route) {
    val nav = LocalNav.current
    LaunchedEffect(Unit) { if (nav.top == (route as NavKey)) nav.back() }
}

/** Returns what Close should do: leave, or first ask when something was typed. Back does the same. */
@Composable
internal fun closeForm(dirty: Boolean): () -> Unit {
    val nav = LocalNav.current
    var ask by rememberSaveable { mutableStateOf(false) }
    BackHandler(dirty) { ask = true }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false }, title = { Text(stringResource(R.string.ev_discard)) }, text = { Text(stringResource(R.string.ev_discard_text)) },
        confirmButton = { TextButton({ ask = false; nav.back() }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.ev_discard_yes)) } },
        dismissButton = { TextButton({ ask = false }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.ev_keep)) } },
    )
    return { if (dirty) ask = true else nav.back() }
}

/** The ⋮ button. [items] are label to action. */
@Composable
internal fun Overflow(vararg items: Pair<String, () -> Unit>) = Box {
    var open by remember { mutableStateOf(false) }
    IconButton({ open = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more_options)) }
    DropdownMenu(open, { open = false }) { items.forEach { (label, act) -> DropdownMenuItem({ Text(label) }, { open = false; act() }) } }
}
