package io.github.vedarathna.sociallink.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import io.github.vedarathna.sociallink.rules.TodayFilter
import io.github.vedarathna.sociallink.ui.kit.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.roundToInt
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import io.github.vedarathna.sociallink.AppContainer
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.ui.theme.Look
import io.github.vedarathna.sociallink.ui.theme.SocialLinkTheme
import io.github.vedarathna.sociallink.ui.theme.isDark
import androidx.activity.compose.LocalActivity
import android.graphics.drawable.ColorDrawable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.draw.scale
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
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
import io.github.vedarathna.sociallink.work.ContactSync
import kotlinx.coroutines.launch

private class Tab(val route: Route, val label: Int, val icon: ImageVector, val plain: ImageVector)
private val tabs = listOf(
    Tab(Route.Today, R.string.tab_today, Icons.Rounded.WbSunny, Icons.Outlined.WbSunny), Tab(Route.People, R.string.tab_people, Icons.Rounded.People, Icons.Outlined.People),
    Tab(Route.Calendar, R.string.tab_calendar, Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth), Tab(Route.More, R.string.tab_more, Icons.Rounded.Menu, Icons.Outlined.Menu),
)

/** Chooses between the first-use steps and the app itself, and gives every screen the current data. */
@Composable
fun AppRoot(app: AppContainer, target: String? = null, targetUsed: () -> Unit = {}, shared: Shared? = null, sharedUsed: () -> Unit = {}, start: List<Route> = listOf(Route.Today)) {
    val data = app.repo.snapshot.collectAsStateWithLifecycle().value
    val phone = app.repo.phone.collectAsStateWithLifecycle(null).value
    var today by remember { mutableStateOf(app.today()) }
    LifecycleResumeEffect(Unit) { today = app.today(); onPauseOrDispose {} }
    val dark = isDark(phone?.theme)
    val look = Look.of(phone?.look ?: "")
    BarIcons(dark, look.colors(dark, LocalContext.current).background)
    SocialLinkTheme(dark, look) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (data == null || phone == null) return@Surface
        val rules = remember(data, today) { Rules(data, today) }
        val stack = rememberNavBackStack(*start.toTypedArray())
        val nav = remember(stack) { Nav(stack) }
        CompositionLocalProvider(LocalApp provides app, LocalData provides data, LocalRules provides rules, LocalPhone provides phone, LocalNav provides nav) {
            if (!phone.signedIn || !phone.hasSession || !phone.welcomeDone) WelcomeFlow(phone)
            else {
                LaunchedEffect(target) {
                    when { target == null -> {}; target.startsWith("person/") -> { nav.tab(Route.People); nav.open(Route.Person(target.substringAfter('/'))) }
                        target.startsWith("event/") -> { nav.tab(Route.Calendar); nav.open(Route.EditEvent(target.substringAfter('/'))) }
                        target == "add/talk" -> nav.log(LogRequest()); target == "add/note" -> nav.note(); target == "add/reminder" -> nav.open(Route.EditReminder()); target == "add/person" -> nav.open(Route.EditPerson()); else -> nav.tab(Route.Today) }
                    if (target != null) targetUsed()
                }
                Shell(nav, stack, phone)
                KeepContacts(phone)
                shared?.let { OpenShared(it, sharedUsed) }
            }
        }
    } }
}

/** Compares people with the phone's contacts when the app comes to the front, at most every ten minutes. */
@Composable
private fun KeepContacts(phone: PhoneSettings) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val context = LocalContext.current.applicationContext
    LifecycleResumeEffect(phone.contactSync) {
        if (phone.contactSync && System.currentTimeMillis() - phone.contactsAt > 600_000) app.scope.launch { ContactSync.run(context, app)?.let { nav.say(it) } }
        onPauseOrDispose {}
    }
}

/** Keeps the clock and battery readable when the app's look differs from the phone's. */
@Composable
private fun BarIcons(dark: Boolean, page: Color) {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    SideEffect { WindowCompat.getInsetsController(window, view).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark } }
    LaunchedEffect(page) { window.setBackgroundDrawable(ColorDrawable(page.toArgb())) }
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
    val due = LocalRules.current.let { remember(it) { it.dueNow(TodayFilter.ALL).size } }
    val listDetail = rememberListDetailSceneStrategy<NavKey>()
    var height by remember { mutableIntStateOf(0) }
    var bar by remember { mutableStateOf(Rect.Zero) }
    // A message goes away as soon as anything else on the screen is touched. The touch still does what it was meant to do.
    val touches = Modifier.onSizeChanged { height = it.height }.pointerInput(snack) {
        awaitEachGesture { val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); if (down.position !in bar) snack.currentSnackbarData?.dismiss() }
    }
    Row(Modifier.fillMaxSize().then(touches)) {
        if (wide) NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, header = { Box(Modifier.padding(top = 12.dp)) { AddButton { nav.addMenuOpen = true } } }) {
            Spacer(Modifier.height(12.dp))
            tabs.forEach { t -> NavigationRailItem(tab == t, { nav.tapTab(t.route) }, { Icon(if (tab == t) t.icon else t.plain, null) }, label = { Text(stringResource(t.label)) }) }
        }
        Scaffold(
            Modifier.weight(1f), containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = WindowInsets(0),
            snackbarHost = {
                val density = LocalDensity.current
                val keys = WindowInsets.ime.union(WindowInsets.navigationBars).getBottom(density)
                val low = nav.bottoms.values.minOrNull()?.let { (height - it).roundToInt() } ?: 0
                SnackbarHost(snack, if (isTab) Modifier.imePadding() else Modifier.padding(bottom = with(density) { maxOf(keys, low).toDp() })) { m -> MessageBar(m, Modifier.onGloballyPositioned { bar = it.boundsInRoot() }) }
            },
            bottomBar = {
                if (!wide) AnimatedVisibility(isTab, enter = fadeIn(tween(200)) + expandVertically(tween(200)), exit = fadeOut(tween(120)) + shrinkVertically(tween(160))) { TabBar(tab, due, { nav.addMenuOpen = true }) { nav.tapTab(it.route) } }
            },
        ) { pad ->
            NavDisplay(
                stack, Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding()), onBack = { nav.back() }, sceneStrategies = listOf(listDetail),
                transitionSpec = { slide(true, isTab) },
                popTransitionSpec = { slide(false, isTab) },
                predictivePopTransitionSpec = { slide(false, false) },
                entryProvider = entryProvider {
                    entry<Route.Today> { TodayScreen() }
                    entry<Route.People>(metadata = ListDetailSceneStrategy.listPane()) { PeopleScreen() }
                    entry<Route.Calendar> { CalendarScreen() }
                    entry<Route.More> { MoreScreen() }
                    entry<Route.Due> { DueScreen(it.filter) }
                    entry<Route.Person>(metadata = ListDetailSceneStrategy.detailPane()) { PersonScreen(it.id) }
                    entry<Route.EditPerson> { EditPersonScreen(it.id, it.scan, it.card) }
                    entry<Route.EditMemory> { EditMemoryScreen(it.personId, it.id, it.photoKey) }
                    entry<Route.LinkPeople> { LinkPeopleScreen(it.personId) }
                    entry<Route.FamilyTree> { FamilyScreen(it.focus) }
                    entry<Route.EditEvent> { EditEventScreen(it) }
                    entry<Route.EditReminder> { EditReminderScreen(null, it.people) }
                    entry<Route.Circles> { CirclesScreen() }
                    entry<Route.CircleDetail> { CircleScreen(it.id) }
                    entry<Route.SharedCircleDetail> { SharedCircleScreen(it.ownerId, it.id) }
                    entry<Route.EditCircle> { EditCircleScreen(it.id) }
                    entry<Route.History> { HistoryScreen() }
                    entry<Route.ImportContacts> { ImportContactsScreen() }
                    entry<Route.Appearance> { AppearanceScreen() }
                    entry<Route.ReminderSettings> { ReminderSettingsScreen() }
                    entry<Route.CategorySettings> { CategorySettingsScreen() }
                    entry<Route.CalendarSettings> { CalendarSettingsScreen() }
                    entry<Route.ContactSettings> { ContactSettingsScreen() }
                    entry<Route.Account> { AccountScreen() }
                    entry<Route.Backup> { BackupScreen() }
                    entry<Route.Help> { HelpScreen() }
                    entry<Route.About> { AboutScreen() }
                },
            )
        }
    }
    val person = (top as? Route.Person)?.id
    if (nav.addMenuOpen) AddMenu(person) { nav.addMenuOpen = false }
    nav.logRequest?.let { LogSheet(it) { nav.closeLog() } }
    nav.notePerson?.let { NoteSheet(it) { nav.closeNote() } }
    nav.quick?.let { QuickSheet(it) { nav.quick = null } }
    DidYouTalk(phone)
}

/** Tabs change with a short fade. A screen that opens or closes also moves a little, to show which way it went. */
private fun slide(forward: Boolean, tab: Boolean): ContentTransform {
    val side = if (forward) 1 else -1
    val enter = fadeIn(tween(180, 60))
    return (if (tab) enter else enter + slideInHorizontally(tween(260)) { it / 10 * side }) togetherWith fadeOut(tween(90))
}

@Composable
private fun AddButton(onClick: () -> Unit) = FloatingActionButton(onClick, containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary, elevation = FloatingActionButtonDefaults.elevation(2.dp, 2.dp, 2.dp, 3.dp)) {
    Icon(Icons.Rounded.Add, stringResource(R.string.add))
}

/** The four tabs, with the number of things waiting beside Today, and + in the middle where a thumb reaches it. */
@Composable
private fun TabBar(chosen: Tab, due: Int, onAdd: () -> Unit, onPick: (Tab) -> Unit) {
    val colors = NavigationBarItemDefaults.colors(selectedIconColor = MaterialTheme.colorScheme.primary, selectedTextColor = MaterialTheme.colorScheme.primary, indicatorColor = Color.Transparent)
    val big = LocalDensity.current.fontScale.coerceAtLeast(1f)
    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        tabs.forEachIndexed { i, t ->
            if (i == tabs.size / 2) Box(Modifier.weight(1f).height(80.dp), contentAlignment = Alignment.Center) {
                val taps = remember { MutableInteractionSource() }
                FilledIconButton(onAdd, Modifier.pressed(taps, 0.9f).size(56.dp, 48.dp), shape = MaterialTheme.shapes.medium, interactionSource = taps) { Icon(Icons.Rounded.Add, stringResource(R.string.add), Modifier.size(28.dp)) }
            }
            NavigationBarItem(t == chosen, { onPick(t) }, {
                BadgedBox({
                    if (t.route == Route.Today && due > 0) Badge(Modifier.offset(6.dp, (-2).dp).clearAndSetSemantics {}, containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) { AnimatedContent(due, label = "due") { Text(if (it > 99) "99+" else it.toString(), fontSize = 12.sp * (big.coerceAtMost(1.2f) / big), lineHeight = 16.sp / big) } }
                }) {
                    val size by animateFloatAsState(if (t == chosen) 1.12f else 1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow), label = "tab")
                    Icon(if (t == chosen) t.icon else t.plain, null, Modifier.scale(size))
                }
            }, colors = colors, label = { Text(stringResource(t.label), fontSize = 12.sp * (big.coerceAtMost(1.4f) / big), maxLines = 1, softWrap = false) }, alwaysShowLabel = true)
        }
    }
}

/** What the phone answers with a short buzz. */
private val finished = setOf(Message.MISSED_LOGGED, Message.IMPORTED, Message.PHOTO_SAVED, Message.PHOTOS_SAVED, Message.SAVED, Message.SAMPLE_ADDED, Message.LOGGED, Message.DONE, Message.CONFIRMED, Message.NOTE_SAVED, Message.CLEARED, Message.STARRED, Message.ALL_REMOVED)

/** A message with a tick that pops in, so that a finished action is seen at a glance. */
@Composable
private fun MessageBar(data: SnackbarData, modifier: Modifier) {
    val pop = remember(data) { Animatable(0f) }
    LaunchedEffect(data) { pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow)) }
    val undo = data.visuals.actionLabel
    Snackbar(modifier.padding(12.dp), shape = MaterialTheme.shapes.medium,
        action = if (undo == null) null else { { TextButton({ data.performAction() }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.inversePrimary)) { Text(undo) } } }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (undo != null) { Icon(Icons.Rounded.CheckCircle, null, Modifier.size(20.dp).scale(pop.value), tint = MaterialTheme.colorScheme.inversePrimary); Spacer(Modifier.width(12.dp)) }
            Text(data.visuals.message)
        }
    }
}

/** Shows what an action did, with Undo when it can be undone. */
@Composable
private fun Messages(nav: Nav, snack: SnackbarHostState) {
    val app = LocalApp.current
    val res = LocalContext.current.resources
    val m = nav.message
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(m) {
        if (m == null) return@LaunchedEffect
        if (m is Done && m.message in finished) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        else if (m is Done) haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
        else haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val text = when (m) {
            is Done -> when (m.message) {
                Message.SAVED -> res.getString(R.string.msg_saved)
                Message.SAMPLE_ADDED -> res.getString(R.string.msg_sample_added)
                Message.SAMPLE_REMOVED -> res.getString(R.string.msg_sample_removed)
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
                Message.IMPORTED -> m.name.toInt().let { res.getQuantityString(R.plurals.msg_imported, it, it) }
                Message.PHOTO_SAVED -> res.getString(R.string.msg_photo)
                Message.PHOTOS_SAVED -> m.name.toInt().let { res.getQuantityString(R.plurals.msg_photos, it, it) }
                Message.PHOTO_REMOVED -> res.getString(R.string.msg_photo_removed)
                Message.CALL_BACK_TOMORROW -> res.getString(R.string.msg_call_back)
                Message.STARRED -> res.getString(R.string.msg_starred, m.name)
                Message.UNSTARRED -> res.getString(R.string.msg_unstarred, m.name)
                Message.CONTACTS_SYNCED -> m.name.toInt().let { res.getQuantityString(R.plurals.msg_contacts, it, it) }
                Message.ALL_REMOVED -> res.getString(R.string.msg_wiped)
            }
            else -> m.toString()
        }
        val undo = (m as? Done)?.undo
        val r = snack.showSnackbar(text, if (undo != null) res.getString(R.string.undo) else null, duration = if (undo != null) SnackbarDuration.Long else SnackbarDuration.Short)
        if (r == SnackbarResult.ActionPerformed && undo != null) {
            app.run({ nav.say(res.getString(R.string.msg_undone)) }) { undo(); Done(Message.SAVED) }
        } else nav.messageShown(m)
    }
}
