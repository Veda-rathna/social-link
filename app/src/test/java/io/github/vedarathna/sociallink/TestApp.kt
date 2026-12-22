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

object PlainVault : Vault { override fun lock(s: String) = s; override fun open(s: String) = s }

/** A server in memory. [online] = false makes every call fail like airplane mode. */
class FakeApi(val items: LinkedHashMap<String, JsonObject> = LinkedHashMap()) : Api("https://test.invalid", { "t" }) {
    var online = true
    var expired = false
    var refuse = emptySet<String>()
    var sharesJson: JsonObject = JsonObject(emptyMap())
    var duringItems: suspend () -> Unit = {}
    private fun check() { if (!online) throw ApiError(0, "No connection to the server"); if (expired) throw ApiError(401, "Session expired") }
    override suspend fun login(email: String, password: String): SignIn { check(); if (password != "password123") throw ApiError(401, "Wrong email or password"); return SignIn(User("u-$email", email, "Test Person"), "t") }
    override suspend fun register(name: String, email: String, password: String): SignIn { check(); return SignIn(User("u-$email", email, name), "t") }
    override suspend fun items(): List<JsonObject> { check(); val r = items.values.toList(); duringItems(); return r }
    override suspend fun put(item: JsonObject) { check(); if (item.str("id") in refuse) throw ApiError(413, "Item is too large"); items[item.str("id")] = item }
    override suspend fun putAll(items: List<JsonObject>) { check(); items.forEach { this.items[it.str("id")] = it } }
    override suspend fun delete(id: String) { check(); items.remove(id) }
    override suspend fun shares(): JsonObject { check(); return sharesJson }
}

fun testContainer(api: FakeApi = FakeApi(), signedIn: Boolean = true, welcomeDone: Boolean = true, phone: (PhoneSettings) -> PhoneSettings = { it }): AppContainer = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val ds = PreferenceDataStoreFactory.create { File.createTempFile("phone", ".preferences_pb").also { it.delete() } }
    val prefs = Prefs(ds, PlainVault, "91")
    val repo = Repo(AppDb.open(context, null).records(), prefs, api, CoroutineScope(SupervisorJob() + Dispatchers.Default))
    if (signedIn) repo.signIn { it.login("a@example.com", "password123") } else repo.load()
    prefs.update { phone(it.copy(welcomeDone = welcomeDone)) }
    AppContainer(repo, CoroutineScope(SupervisorJob() + Dispatchers.Main), { TODAY }) { java.time.LocalTime.of(18, 40) }
}

/** Base for tests that draw the real app. [shot] saves a picture to build/shots/<name>.png. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class ScreenTest {
    @get:Rule val rule: ComposeContentTestRule = createComposeRule()
    lateinit var app: AppContainer
    fun open(vararg route: Route, container: AppContainer = testContainer(FakeApi(Sample.items()))) {
        app = container
        rule.setContent { SocialLinkTheme { AppRoot(app, start = listOf(Route.Today) + route.filter { it != Route.Today }) } }
        rule.waitForIdle(); Thread.sleep(150); rule.waitForIdle()
    }
    fun shot(name: String) { rule.waitForIdle(); captureScreenRoboImage("build/shots/$name.png") }
}
