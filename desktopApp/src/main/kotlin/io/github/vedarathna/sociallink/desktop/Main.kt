package io.github.vedarathna.sociallink.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import io.github.vedarathna.sociallink.AppContainer
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.desktop.google.DesktopGoogle
import io.github.vedarathna.sociallink.desktop.google.GoogleKind
import io.github.vedarathna.sociallink.desktop.google.SecretStore
import io.github.vedarathna.sociallink.desktop.platform.PickedFile as DroppedFile
import io.github.vedarathna.sociallink.desktop.platform.dropFiles
import io.github.vedarathna.sociallink.desktop.platform.is24Hour
import io.github.vedarathna.sociallink.desktop.platform.openUri
import io.github.vedarathna.sociallink.desktop.system.*
import io.github.vedarathna.sociallink.platform.CrashFile
import io.github.vedarathna.sociallink.platform.DeviceSwitch
import io.github.vedarathna.sociallink.platform.PickedFile
import io.github.vedarathna.sociallink.platform.warn
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.time.hours24
import io.github.vedarathna.sociallink.ui.AppRoot
import io.github.vedarathna.sociallink.ui.Shared
import io.github.vedarathna.sociallink.ui.kit.calmMotion
import io.github.vedarathna.sociallink.ui.kit.stringResource
import io.github.vedarathna.sociallink.ui.kit.text
import io.github.vedarathna.sociallink.ui.kit.photoText
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.jetbrains.skia.Image
import java.awt.Desktop
import java.awt.Dimension
import java.io.File
import java.util.UUID

private val icon: ByteArray by lazy { DesktopApp::class.java.getResourceAsStream("/icon.png")!!.use { it.readBytes() } }

/** The whole program: its data, and what the window shows. */
class DesktopApp(val dir: File) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val layout = WindowMemory(File(dir, "window.properties"))
    private val key = linkKey(dir)

    var shown by mutableStateOf(true)
    /** Counts up to bring the window to the front. */
    var calls by mutableIntStateOf(0)
    var target by mutableStateOf<String?>(null)
    var shared by mutableStateOf<Shared?>(null)
    var window: java.awt.Window? = null
    val tray = TrayState()
    val hasTray = isTraySupported
    private val login = StartAtLogin()

    val notes = Notifier.create(
        key, File(dir, "icon.png").also { runCatching { if (!it.exists()) it.writeBytes(icon) } }.path,
        if (hasTray) Balloon { title, text -> tray.sendNotification(Notification(title, text)) } else null,
    ) { link -> AppLink.parse(link)?.let { scope.launch { follow(it) } } }

    private val http = OkHttp()
    private val contacts = ContactFile(File(dir, "contacts"))
    private val calendars = FileCalendars(File(dir, "calendars"), http)
    private val reminders = DesktopReminders(scope, notes, File(dir, "clock.properties")) { app }
    private val google = SecretStore.system(dir, Edition.current.name).let { store ->
        val browse: (String) -> Unit = { if (!openUri(it)) error("No browser") }
        BrowserGoogle(DesktopGoogle(store, browse = browse), http, DesktopGoogle(store, kind = GoogleKind.FILES, browse = browse))
    }
    private val platform = DesktopPlatform(http, google, contacts, calendars, reminders, buildList {
        add(DeviceSwitch(Res.string.pc_keep, Res.string.pc_keep_detail, { layout.keepRunning ?: canHide }, { layout.keepRunning = it; true }))
        if (login.available) add(DeviceSwitch(Res.string.pc_login, Res.string.pc_login_detail, login::get, login::set))
    }, { window }, CrashFile(File(dir, "crash.txt").path))

    val app: AppContainer by lazy {
        val prefs = Prefs(androidx.datastore.preferences.core.PreferenceDataStoreFactory.create { File(dir, "settings.preferences_pb") }, NoVault, countryCode(platform.country))
        AppContainer(Repo(openDb(File(dir, "sociallink.db")).records(), prefs, Cloud(google, ::deviceName, http), OldAccount("", http), scope), scope, platform)
    }
    /** Without a place to come back from, a closed window ends the program unless the person wants it to run on. */
    private val canHide get() = hasTray || Os.current == Os.MAC

    /** A random name for this computer, for the copies in Google Drive. */
    private fun deviceName(): String {
        val file = File(dir, "device")
        return runCatching { file.readText() }.getOrNull()?.ifBlank { null } ?: UUID.randomUUID().toString().also { file.writeText(it) }
    }

    fun start() {
        platform.crashes?.watch(platform.version, System.getProperty("os.name") + " " + System.getProperty("os.version"))
        app.start()
        // Changes from the person's phone come in at the start and then every two minutes.
        scope.launch { while (true) { withContext(Dispatchers.Default) { runCatching { app.repo.syncNow(); calendars.refresh() }.onFailure { if (it is CancellationException) throw it; warn("Not in step", it) } }; delay(120_000) } }
    }

    /** What the program was started with, or what a second start, a notification or the Dock hands over. */
    fun opened(args: List<String>) {
        val o = readArgs(args, key)
        o.link?.let { scope.launch { follow(it) } }
        if (o.files.isNotEmpty()) scope.launch { take(withContext(Dispatchers.IO) { o.files.filter { it.length() < 60_000_000 }.map { DroppedFile(it.name, it.readBytes()) } }) }
        if (o.front) front()
    }

    private suspend fun follow(link: AppLink) {
        if (link.verb == Verb.OPEN) { target = link.rest; front() } else reminders.act(link)
    }

    fun front() { shown = true; calls++ }

    /** Files dropped on the window, or opened with the program. */
    suspend fun take(files: List<DroppedFile>) {
        if (!app.repo.phone.first().welcomeDone) return
        val people = files.firstOrNull { it.name.substringAfterLast('.').lowercase() in DesktopPlatform.CONTACTS }
        val picture = files.firstOrNull { it.bytes.isNotEmpty() && it.name.substringAfterLast('.').lowercase() in DesktopPlatform.PICTURES }
        when {
            people != null -> {
                val cards = if (people.name.endsWith(".vcf", true)) withContext(Dispatchers.Default) { Regex("(?i)BEGIN:VCARD").findAll(people.bytes.decodeToString()).take(2).count() } else 2
                if (cards == 1) shared = Shared(card = PickedFile(people.name, people.bytes))
                else if (withContext(Dispatchers.Default) { contacts.take(people.name, people.bytes) } > 0) target = "import"
                else notes.show(Note("drop", text(Res.string.pc_file_empty), null, "open/people"))
            }
            picture != null -> shared = Shared(picture = PickedFile(picture.name, picture.bytes))
            files.isNotEmpty() -> notes.show(Note("drop", text(Res.string.pc_drop_unknown), null, "open/people"))
        }
    }

    /** Hides the window, or returns false when the program should end. */
    fun close(): Boolean {
        if (!(layout.keepRunning ?: canHide)) return false
        shown = false
        if (!layout.told) { layout.told = true; notes.show(Note("still", text(Res.string.pc_still_title), text(Res.string.pc_still_text), "open/today")) }
        return true
    }

    /** Gives the last changes a moment to reach Google Drive. */
    fun end() {
        runBlocking(Dispatchers.Default) { withTimeoutOrNull(6000) { if (app.repo.sync.value.waiting > 0) runCatching { app.repo.syncNow() } } }
        notes.close()
    }

    /** For pictures of the installed program: sample people, and no first steps. */
    suspend fun sample(tab: String?) {
        app.repo.ready()
        if (!app.repo.phone.first().welcomeDone) {
            app.actions.addSample { name -> photoText(Res.readBytes("files/sample/$name.webp")) }
            app.repo.prefs.update { it.copy(welcomeDone = true, remindersOn = false) }
        }
        target = tab
    }
}

fun main(args: Array<String>) {
    val dir = AppDirs.data
    var app: DesktopApp? = null
    val early = ArrayList<List<String>>()
    val hand: (List<String>) -> Unit = { a -> javax.swing.SwingUtilities.invokeLater { app?.opened(a) ?: early.add(a) } }
    listenToMac(hand)
    val one = SingleInstance(dir)
    if (!one.start(args.toList(), hand)) return
    if (Os.current == Os.LINUX) nameWindows()
    useComputerWords()
    // Asking the system can take a moment, so it is asked once.
    is24Hour().let { h -> hours24 = { h } }
    calmMotion = !animationsOn()

    application(exitProcessOnExit = true) {
        val it = remember {
            DesktopApp(dir).also { d ->
                app = d
                d.shown = HIDDEN !in args
                d.start()
                if (System.getenv("SOCIALLINK_SAMPLE") == "1") d.scope.launch { d.sample(System.getenv("SOCIALLINK_TAB")) }
                d.opened(args.toList().filter { a -> a != HIDDEN }.ifEmpty { listOf(HIDDEN) })
                early.forEach(d::opened)
            }
        }
        fun quit() { it.shown = false; it.end(); one.close(); exitApplication() }
        LaunchedEffect(Unit) { if (Os.current == Os.MAC && Desktop.isDesktopSupported()) runCatching { Desktop.getDesktop().setQuitHandler { _, _ -> quit() } } }
        val painter = remember { BitmapPainter(Image.makeFromEncoded(icon).toComposeImageBitmap()) }
        if (it.hasTray) Tray(painter, it.tray, Edition.current.name, onAction = { it.notes.balloonClicked(); it.front() }) {
            Item(text(Res.string.pc_open)) { it.front() }
            Item(text(Res.string.add_log)) { it.target = "add/talk"; it.front() }
            Item(text(Res.string.add_reminder)) { it.target = "add/reminder"; it.front() }
            Separator()
            Item(text(Res.string.pc_quit)) { quit() }
        }
        AppWindow(it, painter, ::quit)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun AppWindow(it: DesktopApp, painter: BitmapPainter, quit: () -> Unit) {
    val state = remember { it.layout.state() }
    var over by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Window({ if (!it.close()) quit() }, state, visible = it.shown, title = Edition.current.name, icon = painter, onPreviewKeyEvent = { e -> shortcut(e)?.let { t -> it.target = t; true } ?: false }) {
        val bar = titleBar(window, painter)
        LaunchedEffect(Unit) { window.minimumSize = Dimension(420, 560); it.window = window }
        LaunchedEffect(it.calls) { if (it.calls > 0) { state.isMinimized = false; window.toFront(); window.requestFocus() } }
        LaunchedEffect(state) { snapshotFlow { listOf(state.size, state.position, state.placement) }.collect { _ -> delay(400); it.layout.keep(state) } }
        Box(Modifier.fillMaxSize().dropFiles({ o -> over = o }) { files -> scope.launch { it.take(files) } }) {
            AppRoot(it.app, it.target, { it.target = null }, it.shared, { it.shared = null }, bar = bar)
            if (over) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).padding(24.dp).border(2.dp, Color.White, MaterialTheme.shapes.large), contentAlignment = Alignment.Center) {
                Text(stringResource(Res.string.pc_drop), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Ctrl (Command on a Mac) with a key. Returns where to go. */
internal fun shortcut(e: KeyEvent): String? {
    if (e.type != KeyEventType.KeyDown || e.isAltPressed) return null
    if (!(if (Os.current == Os.MAC) e.isMetaPressed else e.isCtrlPressed)) return null
    return when (e.key) {
        Key.One -> "today"; Key.Two -> "people"; Key.Three -> "calendar"; Key.Four, Key.Comma -> "more"
        Key.F, Key.K -> "search"
        Key.N -> if (e.isShiftPressed) "add/note" else "add/person"
        Key.L -> "add/talk"
        Key.R -> "add/reminder"
        else -> null
    }
}

/** False when the person turned off animations in the settings of the system. */
private fun animationsOn(): Boolean = when (Os.current) {
    Os.WINDOWS -> WindowsFrame.animations()
    Os.LINUX -> ask("gsettings", "get", "org.gnome.desktop.interface", "enable-animations") != "false"
    Os.MAC -> ask("defaults", "read", "com.apple.universalaccess", "reduceMotion") != "1"
}

/** What a small program of the system answers, or null. */
private fun ask(vararg command: String): String? = runCatching {
    val p = ProcessBuilder(*command).redirectErrorStream(true).start()
    if (p.waitFor(1, java.util.concurrent.TimeUnit.SECONDS)) p.inputReader().readText().trim() else { p.destroy(); null }
}.getOrNull()

/** Without this, a Linux desktop calls the window by the name of a Java class and shows it apart from the menu entry. */
private fun nameWindows() {
    runCatching {
        val kit = java.awt.Toolkit.getDefaultToolkit()
        kit.javaClass.getDeclaredField("awtAppClassName").apply { isAccessible = true }.set(kit, Edition.current.run { "$unix-$name" })
    }
}
