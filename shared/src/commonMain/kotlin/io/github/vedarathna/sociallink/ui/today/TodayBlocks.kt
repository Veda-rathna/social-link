package io.github.vedarathna.sociallink.ui.today

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.rules.TodayItem
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*

/** What the large card says about a day that is today: "Selvi turns 34 today". */
internal fun heroTitle(item: TodayItem.Date): String {
    val d = item.item
    val name = d.contact.name
    val years = d.years
    return when {
        d.isBirthday && years != null -> text(Res.plurals.hero_turns, years, years, name)
        d.isBirthday -> text(Res.string.hero_birthday, name)
        years != null -> text(Res.plurals.hero_years, years, years, d.date.label, name)
        else -> text(Res.string.hero_day, d.date.label, name)
    }
}

/** A day that is today, as the largest block of the page, in the colour of the person's group. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DayHero(item: TodayItem.Date, modifier: Modifier = Modifier) {
    val data = LocalData.current
    val nav = LocalNav.current
    val app = LocalApp.current
    val c = item.item.contact
    val acts = actsFor(item, c)
    val large = roomy
    val color = LocalRules.current.topCat(c).color
    val style = MaterialTheme.typography.let { if (large) it.displayLarge else it.displayMedium }
    Box(modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(color).clickable { nav.open(Route.Person(c.id)) }, propagateMinConstraints = true) { OnBlock(color) {
        Column(Modifier.fillMaxWidth().padding(start = if (large) 24.dp else 20.dp, end = 12.dp, top = 12.dp, bottom = if (large) 24.dp else 20.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row {
                Column(Modifier.weight(1f).padding(top = 10.dp)) {
                    BasicText(heroTitle(item), Modifier.semantics { heading() }, style = style.copy(color = BlockInk, lineHeight = 1.08.em, lineBreak = LineBreak.Heading), maxLines = 4, overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(20.sp, style.fontSize, 1.sp))
                    val extra = itemExtra(data, item)
                    if (extra.isNotEmpty()) Text(extra, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                if (c.photo.isNotEmpty()) Photo(c, if (large) 96.dp else 64.dp, Modifier.padding(start = 12.dp, top = 10.dp))
                Menu(c.name, listOfNotNull(acts.main) + acts.menu)
            }
            FlowRow(Modifier.padding(top = 20.dp, end = 8.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                acts.main?.let { MainButton(it.label, it.run, Modifier.heightIn(min = 52.dp), icon = it.icon) }
                if (c.phone.isNotBlank()) SoftButton(stringResource(Res.string.call), { nav.call(app, c) }, Modifier.heightIn(min = 52.dp))
            }
        }
    } }
}

/** A person it is time to call, as a block in the colour of their group: how many days it has been, in large numbers, over the name. */
@Composable
internal fun CallTile(item: TodayItem.CatchUp, modifier: Modifier = Modifier) {
    val nav = LocalNav.current
    val app = LocalApp.current
    val c = item.contact
    val acts = actsFor(item, c)
    val color = LocalRules.current.topCat(c).color
    val taps = remember { MutableInteractionSource() }
    val large = roomy
    val reachable = c.phone.isNotBlank()
    val call = { nav.call(app, c) }
    val log = { nav.log(LogRequest(listOf(c.id))) }
    val callText = stringResource(Res.string.call); val logText = stringResource(Res.string.log_a_talk); val quick = stringResource(Res.string.quick_menu)
    val said = stringResource(Res.string.bar_time_to_call)
    Swipes(modifier, if (reachable) Swipe(callIcon, callText, call) else null, Swipe(Icons.Rounded.Check, logText, log), MaterialTheme.shapes.large) {
        Box(
            Modifier.pressed(taps, 0.985f).fillMaxWidth().clip(MaterialTheme.shapes.large).background(color)
                .combinedClickable(taps, ripple(), onLongClickLabel = quick, onLongClick = { nav.quick = c.id }) { nav.open(Route.Person(c.id)) }
                .then(if (large) Modifier.rightClick { nav.quick = c.id } else Modifier)
                .semantics { stateDescription = said; customActions = listOfNotNull(if (reachable) CustomAccessibilityAction(callText) { call(); true } else null, CustomAccessibilityAction(logText) { log(); true }) },
            propagateMinConstraints = true,
        ) { OnBlock(color) {
            Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    val days = item.daysSince
                    val number = MaterialTheme.typography.displayLarge
                    Column(Modifier.weight(1f).padding(top = 6.dp)) {
                        if (days == null) Text(stringResource(Res.string.no_talk), style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        else if (large && c.photo.isEmpty()) Row {
                            Text(days.toString(), Modifier.alignByBaseline(), style = number.copy(fontSize = 52.sp, lineHeight = 52.sp), maxLines = 1, softWrap = false)
                            Text(pluralStringResource(Res.plurals.tile_days, days), Modifier.padding(start = 6.dp).alignByBaseline(), style = MaterialTheme.typography.titleSmall, maxLines = 1, softWrap = false)
                        } else {
                            // Beside a photo, and on a phone, the word goes under the number.
                            Text(days.toString(), style = number.copy(fontSize = if (large) 52.sp else 42.sp, lineHeight = if (large) 50.sp else 42.sp), maxLines = 1, softWrap = false)
                            Text(pluralStringResource(Res.plurals.tile_days, days), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        }
                    }
                    if (c.photo.isNotEmpty()) Photo(c, if (large) 56.dp else 44.dp, Modifier.padding(top = 6.dp))
                    // The dots stand close to the edge, so that the number keeps its room.
                    Box(Modifier.width(32.dp)) { Box(Modifier.requiredWidth(48.dp)) { Menu(c.name, if (reachable) acts.menu else listOfNotNull(acts.main) + acts.menu.filterNot { it.label == acts.main?.label }) } }
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(c.name, Modifier.weight(1f).padding(end = 4.dp), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (reachable) ActionTile(callIcon, stringResource(Res.string.call_name, c.name), onClick = call)
                }
            }
        } }
    }
}

/** The tiles of one row, all as high as the highest. */
@Composable
internal fun TileRow(people: List<TodayItem.CatchUp>, columns: Int, modifier: Modifier = Modifier, high: Int = 0) =
    Row(modifier.fillMaxWidth().padding(bottom = CardGap).height(IntrinsicSize.Max).heightIn(min = high.dp), Arrangement.spacedBy(CardGap)) {
        people.forEach { CallTile(it, Modifier.weight(1f).fillMaxHeight()) }
        if (people.size < columns) Spacer(Modifier.weight((columns - people.size).toFloat()).padding(start = CardGap * (columns - people.size - 1)))
    }

/** The heading over the tiles. It stands on the page, not in a card. */
@Composable
internal fun BlocksTitle(title: String, note: String, modifier: Modifier = Modifier) =
    Row(modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp).heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        Text(note, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
