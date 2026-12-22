package io.github.vedarathna.sociallink.ui.kit

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.Contact
import io.github.vedarathna.sociallink.ui.nav.*

/** "34 days ago", "Today", or that no talk was logged. */
@Composable
fun sinceTalk(c: Contact): String = LocalData.current.lastTalked(c.id)?.let { relativeDay(it) } ?: stringResource(R.string.no_talk)

/**
 * A person as a bar with their name on it. It fills as days pass, and is full and orange when it is time to call.
 * [detail] replaces the days since the last talk, and [menu] adds a button before the call button.
 */
@Composable
fun PersonBar(c: Contact, modifier: Modifier = Modifier, detail: String? = null, menu: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val rules = LocalRules.current
    val app = LocalApp.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val late = rules.isLate(c) && !c.archived
    val full by animateFloatAsState(if (late) 1f else rules.fill(c), tween(450), label = "bar")
    val fill = if (late) colors.tertiaryContainer else colors.primaryContainer
    val track = colors.surfaceVariant
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val taps = remember { MutableInteractionSource() }
    val callTaps = remember { MutableInteractionSource() }
    val said = stringResource(if (late) R.string.bar_time_to_call else R.string.bar_fine)
    Row(
        modifier.padding(horizontal = 16.dp, vertical = 3.dp).pressed(taps, 0.985f).fillMaxWidth().clip(MaterialTheme.shapes.medium)
            .drawBehind {
                drawRect(track)
                val w = size.width * full
                if (w > 0f) drawRoundRect(fill, Offset(if (rtl) size.width - w else 0f, 0f), Size(w, size.height), CornerRadius(14.dp.toPx()))
            }
            .clickable(taps, ripple(), onClick = onClick).heightIn(min = 60.dp).padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp).semantics { stateDescription = said }) {
            Text(c.name, style = MaterialTheme.typography.titleMedium, color = colors.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(detail ?: sinceTalk(c), style = if (late) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium, color = if (late) colors.onTertiaryContainer else colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        // On a narrow phone or with large text the name needs the room more than the photo.
        val roomy = LocalConfiguration.current.screenWidthDp >= 360 && LocalDensity.current.fontScale <= 1.3f
        if (roomy || (menu == null && !late)) photoOf(c)?.let { Spacer(Modifier.width(8.dp)); it(); Spacer(Modifier.width(8.dp)) }
        menu?.invoke()
        if (late && c.phone.isNotBlank()) FilledIconButton({ nav.report(callPerson(context, app, c), context) }, Modifier.pressed(callTaps, 0.9f).size(48.dp), shape = MaterialTheme.shapes.small, interactionSource = callTaps) {
            Icon(Icons.Rounded.Call, stringResource(R.string.call_name, c.name), Modifier.size(22.dp))
        }
    }
}

/** Says why a call or message could not be opened. */
fun Nav.report(result: ContactResult, context: android.content.Context) = when (result) {
    ContactResult.OPENED -> Unit
    ContactResult.NO_APP -> say(context.getString(R.string.no_app))
    ContactResult.UNCLEAR_NUMBER -> say(context.getString(R.string.unclear_number))
}

/** One person's days as a bar. Past the goal, the goal becomes a line and the days after it are orange. */
@Composable
fun GoalBar(days: Int, goal: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val late = days > goal
    // The bar fills when the page opens, and again when a talk is logged.
    var ready by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { ready = true }
    val part by animateFloatAsState(if (!ready) 0f else if (late) goal.toFloat() / days else days.toFloat() / goal, tween(500), label = "goal")
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Spacer(modifier.fillMaxWidth().height(42.dp).clip(MaterialTheme.shapes.medium).drawBehind {
        drawRect(if (late) colors.tertiaryContainer else colors.surfaceVariant)
        val w = size.width * part
        val x = if (rtl) size.width - w else 0f
        if (late) {
            drawRect(colors.primaryContainer, Offset(x, 0f), Size(w, size.height))
            val line = 2.dp.toPx()
            drawRect(colors.onSurface, Offset(((if (rtl) size.width - w else w) - line / 2).coerceIn(0f, size.width - line), 0f), Size(line, size.height))
        } else drawRoundRect(colors.primaryContainer, Offset(x, 0f), Size(w, size.height), CornerRadius(14.dp.toPx()))
    })
}
