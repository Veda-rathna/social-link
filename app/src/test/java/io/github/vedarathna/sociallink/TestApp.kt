package io.github.vedarathna.sociallink

import android.content.Context
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import io.github.vedarathna.sociallink.data.*
import io.github.vedarathna.sociallink.device.AndroidContacts
import io.github.vedarathna.sociallink.device.AndroidCalendar
import io.github.vedarathna.sociallink.device.AndroidPlatform
import io.github.vedarathna.sociallink.platform.Features
import io.github.vedarathna.sociallink.platform.Platform
import io.github.vedarathna.sociallink.rules.CalendarEntry
import io.github.vedarathna.sociallink.ui.AppRoot
import io.github.vedarathna.sociallink.ui.nav.Route
import io.github.vedarathna.sociallink.ui.theme.SocialLinkTheme
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlinx.datetime.LocalDate

/** Every test runs as if it were this Tuesday. */
val TODAY: LocalDate = LocalDate(2026, 12, 22)

object PlainVault : Vault { override fun open(s: String) = s }

/** What is on the phone when a test begins. */
class Start(val items: LinkedHashMap<String, JsonObject> = LinkedHashMap())

fun newPrefs() = PreferenceDataStoreFactory.create { File.createTempFile("phone", ".preferences_pb").also { it.delete() } }

/** Android starts this with the app, Robolectric does not. Without it a screen fails while it is drawn, and the test waits for ever. */
fun startContext() { org.robolectric.Robolectric.setupContentProvider(io.github.vedarathna.sociallink.platform.AppContext::class.java) }

/** The calendar and the contacts of the phone in a test. Null = what Robolectric has. */
object TestPhone { var calendar: CalendarSource? = null; var book: (suspend () -> List<PhoneContact>)? = null }

private class TestCalendar(private val real: AndroidCalendar) : PhoneCalendar {
    private val now: CalendarSource get() = TestPhone.calendar ?: real
    override fun allowed() = real.allowed()
    override fun show(e: PhoneEvent) = real.show(e)
    override suspend fun calendars() = now.calendars()
    override suspend fun events(from: LocalDate, to: LocalDate, hidden: Set<String>) = now.events(from, to, hidden)
    override suspend fun inside(calendar: String) = now.inside(calendar)
    override suspend fun write(calendar: String, add: List<CalendarEntry>, change: List<Pair<String, CalendarEntry>>, remove: List<String>) = now.write(calendar, add, change, remove)
}
private class TestContacts(private val real: AndroidContacts) : PhoneBook by real { override suspend fun read() = TestPhone.book?.invoke() ?: real.read() }

/** With [drive] and [connected], that Google Drive is in step with the phone. */
fun testContainer(start: Start = Start(), welcomeDone: Boolean = true, drive: FakeDrive = FakeDrive(), connected: Boolean = false, google: GoogleAccess = FakeGoogle(), features: Features = Features(), device: (Platform) -> Platform = { it }, phone: (PhoneSettings) -> PhoneSettings = { it }): AppContainer = runBlocking {
    startContext()
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = Prefs(newPrefs(), PlainVault, "91")
    val dao = openDb(context, null).records()
    dao.upsert(start.items.map { (id, j) -> RecordRow(id, j.toString(), null, dirty = true) })
    val name = java.util.UUID.randomUUID().toString()
    val repo = Repo(dao, prefs, Cloud(google, { name }, OkHttp(drive.http)), FakeOld(), CoroutineScope(SupervisorJob() + Dispatchers.Default))
    repo.load()
    prefs.update { phone(it.copy(welcomeDone = welcomeDone)) }
    if (connected) repo.connect("t")
    AppContainer(repo, CoroutineScope(SupervisorJob() + Dispatchers.Main), device(AndroidPlatform(context, OkHttp(drive.http), google, TestContacts(AndroidContacts(context)), TestCalendar(AndroidCalendar(context)), features)), { TODAY }) { kotlinx.datetime.LocalTime(18, 40) }
}

/** Base for tests that draw the real app. [shot] saves a picture to build/shots/<name>.png. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class ScreenTest {
    @get:Rule val rule: ComposeContentTestRule = createComposeRule()
    lateinit var app: AppContainer
    fun open(vararg route: Route, container: AppContainer = testContainer(Start(Sample.items()))) {
        app = container
        rule.setContent { SocialLinkTheme { AppRoot(app, start = listOf(Route.Today) + route.filter { it != Route.Today }) } }
        rule.waitForIdle(); Thread.sleep(150); rule.waitForIdle()
    }
    fun shot(name: String) { rule.waitForIdle(); captureScreenRoboImage("build/shots/$name.png") }
}
