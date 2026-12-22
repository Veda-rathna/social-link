package io.github.vedarathna.sociallink.ui.today

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PhoneMissed
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.AppContainer
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.Actions
import io.github.vedarathna.sociallink.data.Contact
import io.github.vedarathna.sociallink.data.Done
import io.github.vedarathna.sociallink.data.Event
import io.github.vedarathna.sociallink.rules.TodayItem
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.launch

fun eventRoute(e: Event) = Route.EditEvent(e.id, ownerId = e.share?.ownerId, circleId = e.share?.group?.id)

/** Where tapping a card goes. */
fun openRoute(item: TodayItem, person: Contact?): Route? = when (item) {
    is TodayItem.Upcoming -> eventRoute(item.event)
    is TodayItem.Reminder -> eventRoute(item.event)
    is TodayItem.MissedEvent -> eventRoute(item.event)
    else -> person?.let { Route.Person(it.id) }
}

fun itemIcon(item: TodayItem): ImageVector = when (item) {
    is TodayItem.MissedCall -> Icons.AutoMirrored.Rounded.PhoneMissed
    is TodayItem.Reminder -> Icons.Rounded.Alarm
    else -> Icons.Rounded.Event
}

/** The round picture at the start of a card: the person, or an icon for an event. */
@Composable
fun Leading(person: Contact?, icon: ImageVector, size: Dp = 44.dp) {
    if (person != null) Avatar(person, size)
    else Box(Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(size / 2), tint = MaterialTheme.colorScheme.secondary)
    }
}

private class Choice(val label: String, val run: () -> Unit)

private fun show(result: ContactResult, context: Context, nav: Nav) = when (result) {
    ContactResult.OPENED -> Unit
    ContactResult.NO_APP -> nav.say(context.getString(R.string.no_app))
    ContactResult.UNCLEAR_NUMBER -> nav.say(context.getString(R.string.unclear_number))
}

/**
 * One thing to answer: who or what, one line of detail, at most two buttons and a menu.
 * [buttons] = false gives a plain card for things that are still ahead.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayCard(item: TodayItem, modifier: Modifier = Modifier, buttons: Boolean = true) {
    val data = LocalData.current
    val today = LocalRules.current.today
    val nav = LocalNav.current
    val app: AppContainer = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val person = personOf(data, item)
    val title = itemTitle(context, data, item)
    val detail = itemDetail(context, today, item)
    val extra = itemExtra(context, data, item)

    fun act(block: suspend Actions.() -> Done) = app.run({ nav.say(it) }, block)
    fun call(c: Contact) = show(callPerson(context, app, c), context, nav)
    fun message(c: Contact, text: String) { scope.launch { show(whatsApp(context, app, c, text), context, nav) } }

    var main: Choice? = null
    var other: Choice? = null
    var menu = emptyList<Choice>()
    val phone = person?.takeIf { it.phone.isNotBlank() }
    when (item) {
        is TodayItem.Date -> {
            if (phone != null && item.item.daysLeft == 0) main = Choice(stringResource(R.string.send_wish)) { message(phone, wishText(context, item.item.date.key, phone.first)) }
            other = Choice(stringResource(R.string.done)) { act { reminderDone(item.key) } }
        }
        is TodayItem.Upcoming -> other = Choice(stringResource(R.string.done)) { act { reminderDone(item.key) } }
        is TodayItem.Reminder -> {
            main = Choice(stringResource(R.string.done)) { act { remindDone(item.event) } }
            other = Choice(stringResource(R.string.tomorrow)) { act { remindTomorrow(item.event) } }
            menu = listOfNotNull(
                phone?.let { Choice(stringResource(R.string.call_name, it.first)) { call(it) } },
                Choice(stringResource(R.string.change_reminder)) { nav.open(eventRoute(item.event)) },
            )
        }
        is TodayItem.MissedEvent -> {
            main = Choice(stringResource(R.string.it_happened)) { act { eventHappened(item.event) } }
            other = Choice(stringResource(R.string.reschedule)) { nav.open(eventRoute(item.event)) }
            menu = listOf(Choice(stringResource(R.string.dismiss)) { act { eventDismiss(item.event) } })
        }
        is TodayItem.MissedCall -> {
            if (phone != null) main = Choice(stringResource(R.string.call_back)) { call(phone) }
            other = Choice(stringResource(R.string.we_talked)) { act { calledBack(item.interaction) } }
            menu = listOf(
                Choice(stringResource(R.string.remind_tomorrow)) { act { callBackTomorrow(item.interaction) } },
                Choice(stringResource(R.string.dismiss)) { act { missedDismiss(item.interaction) } },
            )
        }
        is TodayItem.CatchUp -> {
            val c = item.contact
            val log = { nav.log(LogRequest(listOf(c.id))) }
            main = if (phone != null) Choice(stringResource(R.string.call)) { call(c) } else Choice(stringResource(R.string.log_talk), log)
            other = Choice(stringResource(R.string.later)) { act { catchUpLater(c.id) } }
            menu = listOfNotNull(
                Choice(stringResource(R.string.log_a_talk), log),
                phone?.let { Choice(stringResource(R.string.whatsapp)) { message(c, "") } },
                Choice(stringResource(R.string.open_profile)) { nav.open(Route.Person(c.id)) },
            )
        }
    }

    val only = other.takeIf { main == null && menu.isEmpty() }
    Panel(modifier, onClick = openRoute(item, person)?.let { r -> { nav.open(r) } }, padding = PaddingValues(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Leading(person, itemIcon(item))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = if (item is TodayItem.Reminder) 3 else 2, overflow = TextOverflow.Ellipsis)
                Text(detail, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (extra.isNotEmpty()) Text(extra, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (buttons && menu.isNotEmpty()) Menu(title, menu)
            // A single action fits beside the text, so the card stays one row high.
            if (buttons) only?.let { TextButton(it.run, Modifier.heightIn(min = 48.dp)) { Text(it.label) } }
        }
        if (buttons && only == null && (main != null || other != null)) FlowRow(Modifier.fillMaxWidth().padding(start = 56.dp, top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            main?.let { CardButton(it.label, it.run) }
            other?.let { TextButton(it.run, Modifier.heightIn(min = 48.dp)) { Text(it.label) } }
        }
    }
}

@Composable
private fun Menu(name: String, choices: List<Choice>) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more_for, name)) }
        DropdownMenu(open, { open = false }) {
            choices.forEach { c -> DropdownMenuItem({ Text(c.label) }, { open = false; c.run() }) }
        }
    }
}
