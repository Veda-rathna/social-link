package io.github.vedarathna.sociallink.ui.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.AppContainer
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.data.Actions
import io.github.vedarathna.sociallink.data.Contact
import io.github.vedarathna.sociallink.data.Done
import io.github.vedarathna.sociallink.data.Event
import io.github.vedarathna.sociallink.rules.TodayItem
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*

fun eventRoute(e: Event) = Route.EditEvent(e.id)

/** Where tapping a card goes. */
fun openRoute(item: TodayItem, person: Contact?): Route? = when (item) {
    is TodayItem.Upcoming -> eventRoute(item.event)
    is TodayItem.Reminder -> eventRoute(item.event)
    is TodayItem.MissedEvent -> eventRoute(item.event)
    else -> person?.let { Route.Person(it.id) }
}

internal class Choice(val label: String, val icon: ImageVector = Icons.Rounded.Check, val run: () -> Unit)

/** The actions for one thing: the button, and what is behind ⋮. */
internal class Acts(val main: Choice?, val menu: List<Choice>)

@Composable
internal fun actsFor(item: TodayItem, person: Contact?): Acts {
    val nav = LocalNav.current
    val app: AppContainer = LocalApp.current
    fun act(block: suspend Actions.() -> Done) = app.run({ nav.say(it) }, block)
    fun call(c: Contact) = nav.call(app, c)

    var main: Choice? = null
    var other: Choice? = null
    var menu = emptyList<Choice>()
    val phone = person?.takeIf { it.phone.isNotBlank() }
    when (item) {
        is TodayItem.Date -> {
            if (phone != null && item.item.daysLeft == 0) main = Choice(stringResource(Res.string.send_wish), Icons.Rounded.Cake) { nav.wish = phone.id to item.item.date.key }
            other = Choice(stringResource(Res.string.done)) { act { reminderDone(item.key) } }
        }
        is TodayItem.Upcoming -> {
            other = Choice(stringResource(Res.string.done)) { act { reminderDone(item.key) } }
            if (item.event.people.isNotEmpty()) menu = listOf(Choice(stringResource(Res.string.brief_title)) { nav.brief = item.event.people })
        }
        is TodayItem.Reminder -> {
            main = Choice(stringResource(Res.string.done)) { act { remindDone(item.event) } }
            other = Choice(stringResource(Res.string.tomorrow)) { act { remindTomorrow(item.event) } }
            menu = listOfNotNull(
                phone?.let { Choice(stringResource(Res.string.call_name, it.first)) { call(it) } },
                Choice(stringResource(Res.string.change_reminder)) { nav.open(eventRoute(item.event)) },
            )
        }
        is TodayItem.MissedEvent -> {
            main = Choice(stringResource(Res.string.it_happened)) { act { eventHappened(item.event) } }
            other = Choice(stringResource(Res.string.reschedule)) { nav.open(eventRoute(item.event)) }
            menu = listOf(Choice(stringResource(Res.string.dismiss)) { act { eventDismiss(item.event) } })
        }
        is TodayItem.MissedCall -> {
            if (phone != null) main = Choice(stringResource(Res.string.call_back), callIcon) { call(phone) }
            other = Choice(stringResource(Res.string.we_talked)) { act { calledBack(item.interaction) } }
            menu = listOf(
                Choice(stringResource(Res.string.remind_tomorrow)) { act { callBackTomorrow(item.interaction) } },
                Choice(stringResource(Res.string.dismiss)) { act { missedDismiss(item.interaction) } },
            )
        }
        is TodayItem.CatchUp -> {
            val c = item.contact
            val log = { nav.log(LogRequest(listOf(c.id))) }
            main = if (phone != null) Choice(stringResource(Res.string.call)) { call(c) } else Choice(stringResource(Res.string.log_talk), run = log)
            other = Choice(stringResource(Res.string.later)) { act { catchUpLater(c.id) } }
            menu = listOfNotNull(
                Choice(stringResource(Res.string.brief_title)) { nav.brief = listOf(c.id) },
                Choice(stringResource(Res.string.log_a_talk), run = log),
                phone?.let { Choice(stringResource(Res.string.whatsapp)) { nav.wish = c.id to "" } },
                Choice(stringResource(Res.string.open_profile)) { nav.open(Route.Person(c.id)) },
            )
        }
    }

    // The second action leads the menu. One that stands alone is the button.
    val second = other
    return if (main == null) Acts(second, menu) else Acts(main, listOfNotNull(second) + menu)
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
    val today = LocalRules.current.today
    val title = itemTitle(data, item)
    val extra = itemExtra(data, item)
    val acts = if (buttons) actsFor(item, person) else Acts(null, emptyList())
    Column((if (open == null) Modifier else Modifier.clickable(onClick = open)).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            // With large text, and on a narrow phone, the words need the room more than the icon.
            if (LocalDensity.current.fontScale <= 1.3f && windowWidth >= 340) { IconTile(itemIcon(item), color = person?.let { LocalRules.current.topCat(it).color }); Spacer(Modifier.width(12.dp)) }
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(itemDetail(today, item), style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (extra.isNotEmpty()) Text(extra, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            // The menu also has the button's action, in words.
            if (acts.menu.isNotEmpty()) Menu(title, listOfNotNull(acts.main) + acts.menu)
            acts.main?.let { ActionTile(it.icon, it.label, onClick = it.run) }
        }
    }
}

/** What kind of thing it is, at the start of its row. */
private fun itemIcon(item: TodayItem) = when (item) {
    is TodayItem.Date -> Icons.Rounded.Cake
    is TodayItem.Reminder -> Icons.Rounded.Alarm
    is TodayItem.MissedCall -> Icons.AutoMirrored.Rounded.PhoneMissed
    else -> Icons.Rounded.Event
}

@Composable
internal fun Menu(name: String, choices: List<Choice>) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) { Icon(Icons.Rounded.MoreVert, stringResource(Res.string.more_for, name)) }
        DropdownMenu(open, { open = false }) {
            choices.forEach { c -> DropdownMenuItem({ Text(c.label) }, { open = false; c.run() }) }
        }
    }
}
