package io.github.vedarathna.sociallink.ui

import io.github.vedarathna.sociallink.time.*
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
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.snap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.DialogSceneStrategy
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import io.github.vedarathna.sociallink.AppContainer
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.ui.theme.Look
import io.github.vedarathna.sociallink.ui.theme.SocialLinkTheme
import io.github.vedarathna.sociallink.ui.theme.isDark
import androidx.compose.ui.draw.scale
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.Alignment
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
import io.github.vedarathna.sociallink.work.TieNews
import io.github.vedarathna.sociallink.work.Together
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import org.jetbrains.compose.resources.StringResource
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString

private class Tab(val route: Route, val label: StringResource, val icon: ImageVector, val plain: ImageVector)
private val tabs = listOf(
    Tab(Route.Today, Res.string.tab_today, Icons.Rounded.WbSunny, Icons.Outlined.WbSunny), Tab(Route.People, Res.string.tab_people, Icons.Rounded.People, Icons.Outlined.People),
    Tab(Route.Calendar, Res.string.tab_calendar, Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth), Tab(Route.More, Res.string.tab_more, Icons.Rounded.Menu, Icons.Outlined.Menu),
)

/**
 * Chooses between the first-use steps and the app itself, and gives every screen the current data.
 * [bar] is the title bar of a program that draws its own.
 * [target] is where something outside the app asked to go: "today", "people", "calendar", "more", "person/<id>", "event/<id>", or "search", "import", "add/" with "talk", "note", "reminder" or "person".
 */
@Composable
fun AppRoot(app: AppContainer, target: String? = null, targetUsed: () -> Unit = {}, shared: Shared? = null, sharedUsed: () -> Unit = {}, start: List<Route> = listOf(Route.Today), bar: TitleBar? = null) {
    val data = app.repo.snapshot.collectAsStateWithLifecycle().value
    val phone = app.repo.phone.collectAsStateWithLifecycle(null).value
    var today by remember { mutableStateOf(app.today()) }
    LifecycleResumeEffect(Unit) { today = app.today(); onPauseOrDispose {} }
    // A window can stay open over midnight.
    LaunchedEffect(Unit) { while (true) { delay(30_000); today = app.today() } }
    LaunchedEffect(today, data == null) { if (data != null) app.actions.topUp() }
    val dark = isDark(phone?.theme)
    val look = Look.of(phone?.look ?: "")
    SystemBars(dark, look.colors(dark).background)
    SocialLinkTheme(dark, look) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        // The outer box is there because a Surface makes what is directly in it as large as itself.
        if (bar != null) Box(Modifier.zIndex(1f)) { Box(Modifier.fillMaxWidth().height(bar.height)) { bar.content(bar) } }
        if (data == null || phone == null) return@Surface
        val rules = remember(data, today) { Rules(data, today) }
        val stack = rememberNavBackStack(keepRoutes, *start.toTypedArray())
        val nav = remember(stack) { Nav(stack) }
        val clipboard = LocalClipboardManager.current
        SideEffect { nav.copy = { clipboard.setText(AnnotatedString(it)) } }
        CompositionLocalProvider(LocalApp provides app, LocalData provides data, LocalRules provides rules, LocalPhone provides phone, LocalNav provides nav, LocalTitleBar provides bar) {
            // What was being typed is kept while the lock is shown.
            val kept = rememberSaveableStateHolder()
            if (app.lock.watch(phone)) Box(Modifier.padding(top = titleBarHeight), propagateMinConstraints = true) { LockScreen(phone) }
            else kept.SaveableStateProvider("app") { if (!phone.welcomeDone) Box(Modifier.padding(top = titleBarHeight), propagateMinConstraints = true) { WelcomeFlow() }
            else {
                LaunchedEffect(target) {
                    when { target == null -> {}; target.startsWith("person/") -> { nav.tab(Route.People); nav.open(Route.Person(target.substringAfter('/'))) }
                        target.startsWith("event/") -> { nav.tab(Route.Calendar); nav.open(Route.EditEvent(target.substringAfter('/'))) }
                        target == "add/talk" -> nav.log(LogRequest()); target == "add/note" -> nav.note(); target == "add/reminder" -> nav.open(Route.EditReminder()); target == "add/person" -> nav.open(Route.EditPerson())
                        target.startsWith("connect?files=") -> if (app.together != null) { nav.tab(Route.More); nav.open(Route.Together(target.substringAfter('=').split(','))) }
                        target == "search" -> { nav.tab(Route.People); nav.searches++ }
                        target == "import" -> nav.open(Route.ImportContacts)
                        target == "people" -> nav.tab(Route.People); target == "calendar" -> nav.tab(Route.Calendar); target == "more" -> nav.tab(Route.More); else -> nav.tab(Route.Today) }
                    if (target != null) targetUsed()
                }
                Shell(nav, stack, phone)
                if (app.platform.features.contacts) KeepContacts(phone)
                if (phone.justMoved) MovedSheet()
                shared?.let { OpenShared(it, sharedUsed) }
                app.together?.let { LiforaNews(it) }
                CrashNotice()
            } }
        }
    } }
}

/** Says in one line what came from Lifora and needs to be known. */
@Composable
private fun LiforaNews(t: Together) {
    val nav = LocalNav.current
    val news by t.news.collectAsState()
    LaunchedEffect(news) {
        val n = news ?: return@LaunchedEffect
        nav.say(text(when (n) {
            TieNews.MOVED -> Res.string.tie_news_moved; TieNews.GONE -> Res.string.tie_news_gone; TieNews.ASK -> Res.string.tie_news_ask
            TieNews.REFUSED -> Res.string.tie_news_refused; TieNews.LEFT -> Res.string.tie_news_left; TieNews.CONNECTED -> Res.string.tie_news_connected
        }))
        t.news.value = null
    }
}

/** Compares people with the phone's contacts when the app comes to the front, at most every ten minutes. */
@Composable
private fun KeepContacts(phone: PhoneSettings) {
    val app = LocalApp.current
    val nav = LocalNav.current
    LifecycleResumeEffect(phone.contactSync) {
        if (phone.contactSync && nowMillis() - phone.contactsAt > 600_000) app.scope.launch { ContactSync.run(app)?.let { nav.say(it) } }
        onPauseOrDispose {}
    }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun Shell(nav: Nav, stack: MutableList<NavKey>, phone: PhoneSettings) {
    val snack = remember { SnackbarHostState() }
    Messages(nav, snack)
    val wide = windowWidth >= 600
    val top = stack.last()
    val tab = tabs.lastOrNull { it.route in stack } ?: tabs[0]
    val isTab = tabs.any { it.route == top }
    val due = LocalRules.current.let { remember(it) { it.dueNow(TodayFilter.ALL).size } }
    // In a large window the list keeps one width beside what was chosen from it. The pages bring their own margins. Until something is chosen, the list has all the room.
    val large = roomy
    val pages = stack.filter { !it.isForm }
    val list = if (large && windowWidth >= TWO_PANES) listUnder(pages) else null
    val panes = calculatePaneScaffoldDirective(currentWindowAdaptiveInfo()).let {
        if (large) it.copy(maxHorizontalPartitions = if (list != null) 2 else 1, horizontalPartitionSpacerSize = 0.dp, defaultPanePreferredWidth = ListWidth) else it
    }
    val listDetail = rememberListDetailSceneStrategy<NavKey>(directive = panes)
    // Where a form is a window over the page, the page stays in sight.
    val scenes = remember(listDetail, large) { if (large) listOf(DialogSceneStrategy<NavKey>(), listDetail) else listOf(listDetail) }
    val beside by rememberUpdatedState(list)
    val opened = remember { NavEntryDecorator<NavKey> { entry ->
        val margins = beside?.let { if (IS_LIST in entry.metadata) 20.dp to 6.dp else 6.dp to 20.dp }
        CompositionLocalProvider(LocalPageOpened provides remember { PageOpened() }, LocalPageMargins provides margins) { entry.Content() }
    } }
    val form = DialogSceneStrategy.dialog(DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false))
    val setting = ListDetailSceneStrategy.detailPane(Route.More.toString())
    var height by remember { mutableIntStateOf(0) }
    var bar by remember { mutableStateOf(Rect.Zero) }
    // A message goes away as soon as anything else on the screen is touched. The touch still does what it was meant to do.
    val touches = Modifier.onSizeChanged { height = it.height }.pointerInput(snack) {
        awaitEachGesture { val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); if (down.position !in bar) snack.currentSnackbarData?.dismiss() }
    }
    CompositionLocalProvider(LocalBeside provides (list != null), LocalCloses provides (list != null && pages.getOrNull(pages.lastIndex - 1) == list)) { Row(Modifier.fillMaxSize().then(touches)) {
        if (large) SideBar(tab, due, phone, { nav.addMenuOpen = true }) { nav.tapTab(it.route) }
        else if (wide) NavigationRail(Modifier.padding(top = titleBarHeight), containerColor = MaterialTheme.colorScheme.background, header = { Box(Modifier.padding(top = 12.dp)) { AddButton { nav.addMenuOpen = true } } }) {
            Spacer(Modifier.height(12.dp))
            tabs.forEach { t -> NavigationRailItem(tab == t, { nav.tapTab(t.route) }, { Icon(if (tab == t) t.icon else t.plain, null) }, label = { Text(stringResource(t.label)) }) }
        }
        Scaffold(
            Modifier.weight(1f).padding(top = titleBarHeight), containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = WindowInsets(0),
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
                stack, Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding()), onBack = { nav.back() }, sceneStrategies = scenes,
                entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), opened),
                transitionSpec = { slide(true, isTab || list != null) },
                popTransitionSpec = { slide(false, isTab || list != null) },
                predictivePopTransitionSpec = { slide(false, false) },
                entryProvider = entryProvider {
                    entry<Route.Today> { TodayScreen() }
                    entry<Route.People>(metadata = ListDetailSceneStrategy.listPane() + (IS_LIST to true)) { PeopleScreen() }
                    entry<Route.Calendar> { CalendarScreen() }
                    entry<Route.More>(metadata = ListDetailSceneStrategy.listPane(Route.More.toString()) + (IS_LIST to true)) { MoreScreen() }
                    entry<Route.Due> { DueScreen(it.filter) }
                    entry<Route.Person>(metadata = ListDetailSceneStrategy.detailPane()) { PersonScreen(it.id) }
                    entry<Route.EditPerson>(metadata = form) { EditPersonScreen(it.id, it.scan, it.card) }
                    entry<Route.EditMemory>(metadata = form) { EditMemoryScreen(it.personId, it.id, it.photoKey) }
                    entry<Route.LinkPeople>(metadata = form) { LinkPeopleScreen(it.personId) }
                    entry<Route.FamilyTree> { FamilyScreen(it.focus) }
                    entry<Route.EditEvent>(metadata = form) { EditEventScreen(it) }
                    entry<Route.EditReminder>(metadata = form) { EditReminderScreen(null, it.people) }
                    entry<Route.Circles>(metadata = setting) { CirclesScreen() }
                    entry<Route.CircleDetail>(metadata = setting) { CircleScreen(it.id) }
                    entry<Route.EditCircle>(metadata = form) { EditCircleScreen(it.id) }
                    entry<Route.History>(metadata = setting) { HistoryScreen() }
                    entry<Route.ImportContacts>(metadata = setting) { ImportContactsScreen() }
                    entry<Route.ImportFile>(metadata = setting) { ImportFileScreen() }
                    entry<Route.Appearance>(metadata = setting) { AppearanceScreen() }
                    entry<Route.ReminderSettings>(metadata = setting) { ReminderSettingsScreen() }
                    entry<Route.CategorySettings>(metadata = setting) { CategorySettingsScreen() }
                    entry<Route.CalendarSettings>(metadata = setting) { CalendarSettingsScreen() }
                    entry<Route.ContactSettings>(metadata = setting) { ContactSettingsScreen() }
                    entry<Route.Together>(metadata = setting) { TogetherScreen(it.files) }
                    entry<Route.TogetherPeople>(metadata = setting) { TogetherPeopleScreen() }
                    entry<Route.YourData>(metadata = setting) { YourDataScreen() }
                    entry<Route.Duplicates>(metadata = setting) { DuplicatesScreen() }
                    entry<Route.YearReview>(metadata = setting) { YearReviewScreen(it.year) }
                    entry<Route.Lock>(metadata = setting) { LockSettingsScreen() }
                    entry<Route.Help>(metadata = setting) { HelpScreen() }
                    entry<Route.About>(metadata = setting) { AboutScreen() }
                },
            )
        }
    } }
    val person = (top as? Route.Person)?.id
    if (nav.addMenuOpen) AddMenu(person) { nav.addMenuOpen = false }
    nav.sentence?.let { SentenceSheet(it) { nav.sentence = null } }
    nav.logRequest?.let { LogSheet(it) { nav.closeLog() } }
    nav.notePerson?.let { NoteSheet(it) { nav.closeNote() } }
    nav.quick?.let { QuickSheet(it) { nav.quick = null } }
    nav.brief.takeIf { it.isNotEmpty() }?.let { BriefSheet(it) { nav.brief = emptyList() } }
    nav.wish?.let { (who, date) -> WishSheet(who, date) { nav.wish = null } }
    DidYouTalk(phone)
}

/** Tabs change with a short fade. A screen that opens or closes also moves a little, to show which way it went. */
private fun slide(forward: Boolean, tab: Boolean): ContentTransform {
    val side = if (forward) 1 else -1
    val enter = fadeIn(tween(180, 60))
    return (if (tab) enter else enter + slideInHorizontally(tween(260)) { it / 10 * side }) togetherWith fadeOut(tween(90))
}

/** From this width on, a large window shows what was chosen beside the list it was chosen from. */
internal const val TWO_PANES = 1080
/** Marks the lists that something can stand beside. */
private const val IS_LIST = "list"

/** Forms are windows over the page in a large window. */
private val NavKey.isForm get() = this is Route.EditPerson || this is Route.EditMemory || this is Route.LinkPeople || this is Route.EditEvent || this is Route.EditReminder || this is Route.EditCircle

/** The list that stays beside the page on top: the people beside a person, the menu beside what was opened from it. Null when the page on top has all the room. */
private fun listUnder(pages: List<NavKey>): Route? = when (pages.last()) {
    is Route.Person -> Route.People.takeIf { pages.getOrNull(pages.lastIndex - 1) == it }
    Route.Today, Route.People, Route.Calendar, Route.More, is Route.Due, is Route.FamilyTree -> null
    else -> Route.More.takeIf { it in pages && pages.subList(pages.indexOf(it), pages.size).none { p -> p is Route.Person || p is Route.FamilyTree } }
}

/** The height of a tab in the side bar, with the gap to the next. */
private val TabHeight = 52.dp

/** The side bar of a large window: the name, the four tabs, and at the bottom finding and adding someone. It has the colour of the page, so only the chosen tab stands out. */
@Composable
private fun SideBar(chosen: Tab, due: Int, phone: PhoneSettings, onAdd: () -> Unit, onPick: (Tab) -> Unit) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val sync by app.repo.sync.collectAsState()
    val colors = MaterialTheme.colorScheme
    val title = LocalTitleBar.current
    DisposableEffect(title) { title?.named = false; onDispose { title?.named = true } }
    Column(Modifier.width(SideBarWidth).fillMaxHeight().padding(start = 16.dp, end = 4.dp, bottom = 20.dp, top = 16.dp)) {
        Text(stringResource(Res.string.app_name), Modifier.width(140.dp).padding(start = 12.dp, top = maxOf(titleBarHeight - 16.dp, 8.dp), bottom = 24.dp), style = MaterialTheme.typography.headlineLarge.copy(fontSize = 30.sp, lineHeight = 32.sp))
        // The mark of the chosen tab moves to the next one.
        val at = animateFloatAsState(tabs.indexOf(chosen).toFloat(), if (lively) spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow) else snap(), label = "tab")
        Box {
            Box(Modifier.offset { IntOffset(0, (at.value * TabHeight.toPx()).roundToInt()) }.fillMaxWidth().padding(vertical = 2.dp).height(TabHeight - 4.dp).clip(MaterialTheme.shapes.medium).background(colors.primary))
            Column { tabs.forEach { t ->
                val on = t == chosen
                val ink by animateColorAsState(if (on) colors.onPrimary else colors.onBackground, tween(180), label = "tab text")
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(MaterialTheme.shapes.medium)
                    .selectable(on, role = Role.Tab) { onPick(t) }.height(TabHeight - 4.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (on) t.icon else t.plain, null, tint = ink)
                    Text(stringResource(t.label), Modifier.weight(1f).padding(horizontal = 12.dp), color = ink, style = MaterialTheme.typography.labelLarge)
                    if (t.route == Route.Today && due > 0) AnimatedContent(due, label = "due") { Text(if (it > 99) "99+" else it.toString(), color = ink, style = MaterialTheme.typography.labelLarge) }
                }
            } }
        }
        Spacer(Modifier.weight(1f))
        val problem = phone.signInAgain || sync.error != null
        Text(syncText(sync, phone), Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { nav.tab(Route.More); nav.open(Route.YourData) }.padding(12.dp),
            style = MaterialTheme.typography.bodyMedium, color = if (problem) colors.error else colors.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(role = Role.Button) { nav.tab(Route.People); nav.searches++ }.height(TabHeight - 4.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Search, null)
            Text(stringResource(Res.string.find_person), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(colors.surfaceContainerLow).clickable(role = Role.Button, onClick = onAdd).height(TabHeight).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Add, null)
            Text(stringResource(Res.string.add), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun AddButton(onClick: () -> Unit) = FloatingActionButton(onClick, shape = MaterialTheme.shapes.medium, containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary, elevation = FloatingActionButtonDefaults.elevation(2.dp, 2.dp, 2.dp, 3.dp)) {
    Icon(Icons.Rounded.Add, stringResource(Res.string.add))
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
                FilledIconButton(onAdd, Modifier.pressed(taps, 0.9f).size(56.dp, 48.dp), shape = MaterialTheme.shapes.medium, interactionSource = taps) { Icon(Icons.Rounded.Add, stringResource(Res.string.add), Modifier.size(28.dp)) }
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
private val finished = setOf(Message.MISSED_LOGGED, Message.IMPORTED, Message.PHOTO_SAVED, Message.PHOTOS_SAVED, Message.SAVED, Message.SAMPLE_ADDED, Message.LOGGED, Message.DONE, Message.CONFIRMED, Message.NOTE_SAVED, Message.CLEARED, Message.STARRED, Message.ALL_REMOVED, Message.RESTORED, Message.MERGED)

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
    val m = nav.message
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(m) {
        if (m == null) return@LaunchedEffect
        if (m is Done && m.message in finished) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        else if (m is Done) haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
        else haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val text = when (m) {
            is Done -> when (m.message) {
                Message.SAVED -> text(Res.string.msg_saved)
                Message.SAMPLE_ADDED -> text(Res.string.msg_sample_added)
                Message.SAMPLE_REMOVED -> text(Res.string.msg_sample_removed)
                Message.LOGGED -> if (m.name.isEmpty()) text(Res.string.msg_logged) else text(Res.string.msg_logged_with, m.name)
                Message.MISSED_LOGGED -> text(Res.string.msg_missed_logged)
                Message.DONE -> text(Res.string.msg_done)
                Message.SNOOZED_DAY -> text(Res.string.msg_tomorrow)
                Message.SNOOZED_WEEK -> text(Res.string.msg_week, m.name)
                Message.DELETED -> if (m.name.isEmpty()) text(Res.string.msg_deleted) else text(Res.string.msg_deleted_name, m.name)
                Message.CONFIRMED -> text(Res.string.msg_confirmed)
                Message.DISMISSED -> text(Res.string.msg_dismissed)
                Message.NOTE_SAVED -> text(Res.string.msg_note, m.name)
                Message.CLEARED -> m.name.toInt().let { text(Res.plurals.msg_cleared, it, it) }
                Message.IMPORTED -> m.name.toInt().let { text(Res.plurals.msg_imported, it, it) }
                Message.PHOTO_SAVED -> text(Res.string.msg_photo)
                Message.PHOTOS_SAVED -> m.name.toInt().let { text(Res.plurals.msg_photos, it, it) }
                Message.PHOTO_REMOVED -> text(Res.string.msg_photo_removed)
                Message.CALL_BACK_TOMORROW -> text(Res.string.msg_call_back)
                Message.STARRED -> text(Res.string.msg_starred, m.name)
                Message.UNSTARRED -> text(Res.string.msg_unstarred, m.name)
                Message.CONTACTS_SYNCED -> m.name.toInt().let { text(Res.plurals.msg_contacts, it, it) }
                Message.RESTORED -> m.name.toInt().let { text(Res.plurals.msg_restored, it, it) }
                Message.MERGED -> text(Res.string.msg_merged, m.name)
                Message.ALL_REMOVED -> text(Res.string.msg_wiped)
            }
            else -> m.toString()
        }
        val undo = (m as? Done)?.undo
        val r = snack.showSnackbar(text, if (undo != null) text(Res.string.undo) else null, duration = if (undo != null) SnackbarDuration.Long else SnackbarDuration.Short)
        if (r == SnackbarResult.ActionPerformed && undo != null) {
            app.run({ nav.say(text(Res.string.msg_undone)) }) { undo(); Done(Message.SAVED) }
        } else nav.messageShown(m)
    }
}
