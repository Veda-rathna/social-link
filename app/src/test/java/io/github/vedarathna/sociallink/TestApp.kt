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
import io.github.vedarathna.sociallink.ui.AppRoot
import io.github.vedarathna.sociallink.ui.nav.Route
import io.github.vedarathna.sociallink.ui.theme.SocialLinkTheme
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Every test runs as if it were this Tuesday. */
val TODAY: LocalDate = LocalDate.of(2026, 12, 22)

object PlainVault : Vault { override fun open(s: String) = s }

/** What is on the phone when a test begins. */
class Start(val items: LinkedHashMap<String, JsonObject> = LinkedHashMap())

fun newPrefs() = PreferenceDataStoreFactory.create { File.createTempFile("phone", ".preferences_pb").also { it.delete() } }

/** With [drive] and [connected], that Google Drive is in step with the phone. */
fun testContainer(start: Start = Start(), welcomeDone: Boolean = true, drive: FakeDrive = FakeDrive(), connected: Boolean = false, google: GoogleAccess = FakeGoogle(), phone: (PhoneSettings) -> PhoneSettings = { it }): AppContainer = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = Prefs(newPrefs(), PlainVault, "91")
    val dao = AppDb.open(context, null).records()
    dao.upsert(start.items.map { (id, j) -> RecordRow(id, j.toString(), null, dirty = true) })
    val name = java.util.UUID.randomUUID().toString()
    val repo = Repo(dao, prefs, Cloud(google, { name }) { drive.http }, FakeOld(), CoroutineScope(SupervisorJob() + Dispatchers.Default))
    repo.load()
    prefs.update { phone(it.copy(welcomeDone = welcomeDone)) }
    if (connected) repo.connect("t")
    AppContainer(repo, CoroutineScope(SupervisorJob() + Dispatchers.Main), { TODAY }) { java.time.LocalTime.of(18, 40) }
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
