package io.github.vedarathna.sociallink.ui.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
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

private class Choice(val label: String, val run: () -> Unit)

/** The actions for one thing: the button, and what is behind ⋮. */
private class Acts(val main: Choice?, val menu: List<Choice>, val soft: Boolean = false)

@Composable
private fun actsFor(item: TodayItem, person: Contact?): Acts {
    val nav = LocalNav.current
    val app: AppContainer = LocalApp.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun act(block: suspend Actions.() -> Done) = app.run({ nav.say(it) }, block)
    fun call(c: Contact) = nav.report(callPerson(context, app, c), context)
    fun message(c: Contact, text: String) { scope.launch { nav.report(whatsApp(context, app, c, text), context) } }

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

    // The second action leads the menu. One that stands alone is a quiet button.
    val second = other
    return if (main == null) Acts(second, menu, soft = true) else Acts(main, listOfNotNull(second) + menu)
}

/** One thing to answer, as a row of a card: a person to call is a bar, anything else is text with one button. */
@Composable
fun TodayRow(item: TodayItem, buttons: Boolean = true) {
    val data = LocalData.current
    val nav = LocalNav.current
    val person = personOf(data, item)
    val open = openRoute(item, person)?.let { r -> { nav.open(r) } }
    if (item is TodayItem.CatchUp) {
        val acts = actsFor(item, person)
        val choices = if (person?.phone.isNullOrBlank()) listOfNotNull(acts.main) + acts.menu.filterNot { it.label == acts.main?.label } else acts.menu
        PersonBar(item.contact, menu = { Menu(item.contact.name, choices) }) { nav.open(Route.Person(item.contact.id)) }
        return
    }
    val context = LocalContext.current
    val today = LocalRules.current.today
    val title = itemTitle(context, data, item)
    val extra = itemExtra(context, data, item)
    val acts = if (buttons) actsFor(item, person) else Acts(null, emptyList())
    // With large text or on a narrow phone the button goes under the words.
    val under = LocalDensity.current.fontScale > 1.3f || LocalConfiguration.current.screenWidthDp < 340
    val button: @Composable () -> Unit = { acts.main?.let { if (acts.soft) SoftButton(it.label, it.run) else MainButton(it.label, it.run) } }
    Column((if (open == null) Modifier else Modifier.clickable(onClick = open)).fillMaxWidth().padding(start = 16.dp, end = if (acts.menu.isEmpty()) 16.dp else 4.dp, top = 8.dp, bottom = 8.dp)) {
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(itemDetail(context, today, item), style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (extra.isNotEmpty()) Text(extra, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (!under) button()
            if (acts.menu.isNotEmpty()) Menu(title, acts.menu)
        }
        if (under && acts.main != null) Box(Modifier.padding(top = 6.dp)) { button() }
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
