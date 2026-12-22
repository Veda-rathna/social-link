package io.github.vedarathna.sociallink.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.vedarathna.sociallink.rules.TodayFilter
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.theme.Water
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import io.github.vedarathna.sociallink.AppContainer
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.Done
import io.github.vedarathna.sociallink.data.Message
import io.github.vedarathna.sociallink.data.PhoneSettings
import io.github.vedarathna.sociallink.rules.Rules
import io.github.vedarathna.sociallink.ui.auth.WelcomeFlow
import io.github.vedarathna.sociallink.ui.calendar.*
import io.github.vedarathna.sociallink.ui.more.*
import io.github.vedarathna.sociallink.ui.nav.*
import io.github.vedarathna.sociallink.ui.people.*
import io.github.vedarathna.sociallink.ui.today.*

private class Tab(val route: Route, val label: Int, val icon: ImageVector)
private val tabs = listOf(
    Tab(Route.Today, R.string.tab_today, Icons.Rounded.WbSunny), Tab(Route.People, R.string.tab_people, Icons.Rounded.People),
    Tab(Route.Calendar, R.string.tab_calendar, Icons.Rounded.CalendarMonth), Tab(Route.More, R.string.tab_more, Icons.Rounded.Menu),
)

/** Chooses between the first-use steps and the app itself, and gives every screen the current data. */
@Composable
fun AppRoot(app: AppContainer, target: String? = null, targetUsed: () -> Unit = {}, start: List<Route> = listOf(Route.Today)) {
    val data = app.repo.snapshot.collectAsStateWithLifecycle().value
    val phone = app.repo.phone.collectAsStateWithLifecycle(null).value
    var today by remember { mutableStateOf(app.today()) }
    LifecycleResumeEffect(Unit) { today = app.today(); onPauseOrDispose {} }
    val motion = rememberMotion()
    val splash = remember { Splash() }
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground, LocalMotion provides motion, LocalSplash provides splash) { SplashLayer(splash, motion) {
        Sea(motion && phone?.livelyBackground != false)
        if (data == null || phone == null) return@SplashLayer
        val rules = remember(data, today) { Rules(data, today) }
        val stack = rememberNavBackStack(*start.toTypedArray())
        val nav = remember(stack) { Nav(stack) }
        CompositionLocalProvider(LocalApp provides app, LocalData provides data, LocalRules provides rules, LocalPhone provides phone, LocalNav provides nav) {
            if (!phone.signedIn || !phone.hasSession || !phone.welcomeDone) WelcomeFlow(phone)
            else {
                LaunchedEffect(target) {
                    when { target == null -> {}; target.startsWith("person/") -> { nav.tab(Route.People); nav.open(Route.Person(target.substringAfter('/'))) }
                        target.startsWith("event/") -> { nav.tab(Route.Calendar); nav.open(Route.EditEvent(target.substringAfter('/'))) }; else -> nav.tab(Route.Today) }
                    if (target != null) targetUsed()
                }
                Shell(nav, stack, phone)
            }
        }
    } }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun Shell(nav: Nav, stack: MutableList<NavKey>, phone: PhoneSettings) {
    val snack = remember { SnackbarHostState() }
    Messages(nav, snack)
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val top = stack.last()
    val tab = tabs.lastOrNull { it.route in stack } ?: tabs[0]
    val isTab = tabs.any { it.route == top }
    // Out of the way while typing, so it never covers the button inside a text box.
    val showFab = !WindowInsets.isImeVisible && (top == Route.Today || top == Route.People || top == Route.Calendar || top is Route.Person)
    val motion = LocalMotion.current
    val order = tabs.indexOf(tab)
    // Set while drawing, so the change that starts a transition still sees the tab that is being left.
    val before = remember { intArrayOf(order, order) }
    if (before[1] != order) { before[0] = before[1]; before[1] = order }
    val backwards = before[1] < before[0]
    val due = LocalRules.current.let { remember(it) { it.dueNow(TodayFilter.ALL).size } }
    val seen = remember { mutableSetOf<Any>() }
    val fab: @Composable () -> Unit = { AddButton(nav.addMenuOpen) { nav.addMenuOpen = true } }
    val listDetail = rememberListDetailSceneStrategy<NavKey>()
    Row(Modifier.fillMaxSize()) {
        if (wide) NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.85f), header = { Box(Modifier.padding(top = 12.dp)) { fab() } }) {
            Spacer(Modifier.height(12.dp))
            tabs.forEach { t -> NavigationRailItem(tab == t, { nav.tab(t.route) }, { Icon(t.icon, null) }, label = { Text(stringResource(t.label)) }) }
        }
        Scaffold(
            Modifier.weight(1f), containerColor = Color.Transparent, contentWindowInsets = WindowInsets(0),
            snackbarHost = { SnackbarHost(snack) },
            floatingActionButton = { if (!wide && showFab) Box(if (isTab) Modifier else Modifier.navigationBarsPadding()) { fab() } },
            bottomBar = {
                if (!wide) AnimatedVisibility(isTab, enter = slideInVertically(tween(300, easing = SwiftOut)) { it } + expandVertically(tween(1)), exit = slideOutVertically(tween(180)) { it } + shrinkVertically(tween(1, 180))) { TabBar(tab, due) { nav.tab(it.route) } }
            },
        ) { pad ->
            SharedTransitionLayout(Modifier.fillMaxSize()) { CompositionLocalProvider(LocalFlight provides if (wide) null else this) { NavDisplay(
                stack, Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding()), onBack = { nav.back() }, sceneStrategies = listOf(listDetail),
                transitionSpec = { slide(if (isTab) !backwards else true, isTab) },
                popTransitionSpec = { slide(if (isTab && before[0] != before[1]) !backwards else false, isTab) },
                predictivePopTransitionSpec = { slide(false, false) },
                entryProvider = entryProvider {
                    entry<Route.Today> { Scene(seen, it) { TodayScreen() } }
                    entry<Route.People>(metadata = ListDetailSceneStrategy.listPane()) { Scene(seen, it) { PeopleScreen() } }
                    entry<Route.Calendar> { Scene(seen, it) { CalendarScreen() } }
                    entry<Route.More> { Scene(seen, it) { MoreScreen() } }
                    entry<Route.Due> { Scene(seen, it) { DueScreen(it.filter) } }
                    entry<Route.Person>(metadata = ListDetailSceneStrategy.detailPane()) { Scene(seen, it) { PersonScreen(it.id) } }
                    entry<Route.EditPerson> { Scene(seen, it) { EditPersonScreen(it.id, it.scan) } }
                    entry<Route.EditMemory> { Scene(seen, it) { EditMemoryScreen(it.personId, it.id) } }
                    entry<Route.LinkPeople> { Scene(seen, it) { LinkPeopleScreen(it.personId) } }
                    entry<Route.EditEvent> { Scene(seen, it) { EditEventScreen(it) } }
                    entry<Route.EditReminder> { Scene(seen, it) { EditReminderScreen(null, it.people) } }
                    entry<Route.Circles> { Scene(seen, it) { CirclesScreen() } }
                    entry<Route.CircleDetail> { Scene(seen, it) { CircleScreen(it.id) } }
                    entry<Route.SharedCircleDetail> { Scene(seen, it) { SharedCircleScreen(it.ownerId, it.id) } }
                    entry<Route.EditCircle> { Scene(seen, it) { EditCircleScreen(it.id) } }
                    entry<Route.History> { Scene(seen, it) { HistoryScreen() } }
                    entry<Route.ReminderSettings> { Scene(seen, it) { ReminderSettingsScreen() } }
                    entry<Route.CategorySettings> { Scene(seen, it) { CategorySettingsScreen() } }
                    entry<Route.Account> { Scene(seen, it) { AccountScreen() } }
                    entry<Route.Backup> { Scene(seen, it) { BackupScreen() } }
                    entry<Route.Help> { Scene(seen, it) { HelpScreen() } }
                    entry<Route.About> { Scene(seen, it) { AboutScreen() } }
                },
            ) } }
        }
    }
    Wipe(tab, motion, backwards)
    val person = (top as? Route.Person)?.id
    if (nav.addMenuOpen) AddMenu(person) { nav.addMenuOpen = false }
    nav.logRequest?.let { LogSheet(it) { nav.closeLog() } }
    nav.notePerson?.let { NoteSheet(it) { nav.closeNote() } }
    DidYouTalk(phone)
}

/** One screen. Its rows arrive one after another the first time it is opened. After that the slide alone brings it in, so moving around never means waiting. */
@Composable
private fun Scene(seen: MutableSet<Any>, route: NavKey, content: @Composable () -> Unit) {
    val fresh = remember { seen.add(route) }
    Stage(fresh, content)
}

/** The next screen slides in over the water while the old one leaves quickly, so the two are never read on top of each other. */
private fun slide(forward: Boolean, tab: Boolean): ContentTransform {
    val side = if (forward) 1 else -1
    val part = if (tab) 5 else 3
    val time = if (tab) 260 else 320
    return (slideInHorizontally(tween(time, easing = SwiftOut)) { it / part * side } + fadeIn(tween(180, 50)) + scaleIn(tween(time, easing = SwiftOut), 0.96f)) togetherWith
        (slideOutHorizontally(tween(180, easing = SwiftOut)) { -it / 5 * side } + fadeOut(tween(100)))
}

/** The red + button. It lands with a bounce and turns while its menu is open. */
@Composable
private fun AddButton(open: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val turn by animateFloatAsState(if (open) 135f else 0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "add")
    Box(
        Modifier.popIn(180).press(source, 0.88f).slab(Water.Paper, 14.dp, 5.dp, 5.dp).clip(Slant(14.dp)).background(Water.Red).clickable(source, ripple(), role = Role.Button, onClick = onClick).size(68.dp, 56.dp),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.Add, stringResource(R.string.add), Modifier.size(34.dp).rotate(turn), tint = Color.White) }
}

/** The four tabs. A paper marker slides to the chosen one, which turns red. */
@Composable
private fun TabBar(chosen: Tab, due: Int, onPick: (Tab) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val at by animateFloatAsState(tabs.indexOf(chosen).toFloat(), spring(0.62f, Spring.StiffnessMediumLow), label = "tab")
    Row(
        Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Water.Ink.copy(alpha = 0.8f), Water.Ink))).drawBehind {
            drawLine(Water.Cyan, Offset.Zero, Offset(size.width, 0f), 2.dp.toPx())
        }.navigationBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp).drawBehind {
            val w = size.width / tabs.size; val lean = 14.dp.toPx(); val gap = 3.dp.toPx(); val slip = 5.dp.toPx()
            val marker = slant(Size(w - gap * 2, size.height), lean)
            translate(at * w + gap + slip, slip) { drawPath(marker, Water.Pink) }
            translate(at * w + gap, 0f) { drawPath(marker, Water.Paper) }
        }.selectableGroup(),
    ) {
        tabs.forEach { t ->
            val on = t == chosen
            val color by animateColorAsState(if (on) Water.Red else Water.Foam, tween(160), label = "tabColor")
            val lift by animateFloatAsState(if (on) 1.14f else 1f, spring(Spring.DampingRatioHighBouncy, Spring.StiffnessMediumLow), label = "tabIcon")
            Column(
                Modifier.weight(1f).clip(Slant(14.dp)).selectable(on, role = Role.Tab) { if (!on) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick); onPick(t) }.heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Box {
                    Icon(t.icon, null, Modifier.size(24.dp).scale(lift), tint = color)
                    if (t.route == Route.Today && due > 0) Text(if (due > 99) "99+" else due.toString(), Modifier.align(Alignment.TopEnd).offset(16.dp, (-3).dp).popIn(300).clip(Slant(4.dp)).background(Water.Red).padding(horizontal = 6.dp).clearAndSetSemantics {}, color = Color.White, style = MaterialTheme.typography.labelSmall.copy(fontSize = with(LocalDensity.current) { 12.dp.toSp() }, lineHeight = with(LocalDensity.current) { 16.dp.toSp() }), fontWeight = FontWeight.Bold)
                }
                BasicText(stringResource(t.label), style = MaterialTheme.typography.titleSmall.copy(color = color), maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(10.sp, MaterialTheme.typography.titleSmall.fontSize))
            }
        }
    }
}

private val celebrated = setOf(Message.SAVED, Message.LOGGED, Message.DONE, Message.CONFIRMED, Message.NOTE_SAVED, Message.CLEARED)

/** Shows what an action did, with Undo when it can be undone. */
@Composable
private fun Messages(nav: Nav, snack: SnackbarHostState) {
    val app = LocalApp.current
    val res = LocalContext.current.resources
    val m = nav.message
    val splash = LocalSplash.current
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(m) {
        if (m == null) return@LaunchedEffect
        if (m is Done && m.message in celebrated) { splash.burst(); haptic.performHapticFeedback(HapticFeedbackType.Confirm) }
        else if (m is String) haptic.performHapticFeedback(HapticFeedbackType.Reject)
        val text = when (m) {
            is Done -> when (m.message) {
                Message.SAVED -> res.getString(R.string.msg_saved)
                Message.LOGGED -> if (m.name.isEmpty()) res.getString(R.string.msg_logged) else res.getString(R.string.msg_logged_with, m.name)
                Message.MISSED_LOGGED -> res.getString(R.string.msg_missed_logged)
                Message.DONE -> res.getString(R.string.msg_done)
                Message.SNOOZED_DAY -> res.getString(R.string.msg_tomorrow)
                Message.SNOOZED_WEEK -> res.getString(R.string.msg_week, m.name)
                Message.DELETED -> if (m.name.isEmpty()) res.getString(R.string.msg_deleted) else res.getString(R.string.msg_deleted_name, m.name)
                Message.CONFIRMED -> res.getString(R.string.msg_confirmed)
                Message.DISMISSED -> res.getString(R.string.msg_dismissed)
                Message.NOTE_SAVED -> res.getString(R.string.msg_note, m.name)
                Message.CLEARED -> m.name.toInt().let { res.getQuantityString(R.plurals.msg_cleared, it, it) }
                Message.CALL_BACK_TOMORROW -> res.getString(R.string.msg_call_back)
            }
            else -> m.toString()
        }
        val undo = (m as? Done)?.undo
        val r = snack.showSnackbar(text, if (undo != null) res.getString(R.string.undo) else null, duration = if (undo != null) SnackbarDuration.Long else SnackbarDuration.Short)
        if (r == SnackbarResult.ActionPerformed && undo != null) app.run { undo(); Done(Message.SAVED) }
        nav.messageShown()
    }
}
