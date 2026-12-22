package io.github.vedarathna.sociallink.ui.today

import java.time.LocalDate
import io.github.vedarathna.sociallink.rules.daysBetween
import io.github.vedarathna.sociallink.ui.theme.Water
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

/** The big faint number on a card: the age reached, or how many days it has been. */
@Composable
private fun ghostOf(item: TodayItem, today: LocalDate): String = when (item) {
    is TodayItem.Date -> item.item.years?.toString() ?: ""
    is TodayItem.CatchUp -> LocalData.current.lastTalked(item.contact.id)?.let { daysBetween(it, today).toString() } ?: "?"
    else -> ""
}

/** The round picture at the start of a card: the person, or an icon for an event. */
@Composable
fun Leading(person: Contact?, icon: ImageVector, size: Dp = 44.dp, flight: String? = null) {
    if (person != null) Avatar(person, size, flight)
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
 * [buttons] = false gives a plain card for things that are still ahead. [lead] is the first one, which stands out from the rest.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayCard(item: TodayItem, modifier: Modifier = Modifier, buttons: Boolean = true, lead: Boolean = false) {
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

    val edge = when (item) {
        is TodayItem.MissedCall, is TodayItem.MissedEvent -> Water.Pink
        is TodayItem.Reminder -> MaterialTheme.colorScheme.tertiary
        else -> person?.let { LocalRules.current.topCat(it).color } ?: MaterialTheme.colorScheme.primary
    }
    val flight = "card|" + item.key
    Panel(modifier, lead, onClick = openRoute(item, person)?.let { r -> { nav.open(r, flight) } }, edge = edge, ghost = ghostOf(item, today)) {
        Row(verticalAlignment = Alignment.Top) {
            Leading(person, itemIcon(item), if (lead) 60.dp else 44.dp, flight)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = if (lead) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge, maxLines = if (item is TodayItem.Reminder) 3 else 2, overflow = TextOverflow.Ellipsis)
                Text(detail, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    color = if (item !is TodayItem.CatchUp) softText else if (lead) Water.Red else MaterialTheme.colorScheme.error)
                if (extra.isNotEmpty()) Text(extra, style = MaterialTheme.typography.bodyMedium, color = softText, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (buttons && menu.isNotEmpty()) Menu(title, menu)
        }
        if (buttons && (main != null || other != null)) FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            main?.let { MainButton(it.label, it.run, quiet = true) }
            other?.let { if (lead && main == null) MainButton(it.label, it.run) else SoftButton(it.label, it.run) }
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
