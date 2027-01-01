package io.github.vedarathna.sociallink

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import io.github.vedarathna.sociallink.device.GooglePage
import io.github.vedarathna.sociallink.device.sharedFrom
import io.github.vedarathna.sociallink.ui.AppRoot
import io.github.vedarathna.sociallink.ui.Shared

/** Where a link such as "sociallink-test://open/person/<id>" goes. Any app or web page can send one, so only these two shapes count, and both only open a page. */
internal fun linkTarget(link: String?): String? {
    val rest = Regex("sociallink(-test)?://open/(.+)").matchEntire(link ?: return null)?.groupValues?.get(2) ?: return null
    return android.net.Uri.decode(rest).takeIf { Regex("person/[A-Za-z0-9_.@-]{1,120}|connect\\?files=[A-Za-z0-9_-]{5,120},[A-Za-z0-9_-]{5,120}").matches(it) }
}

class MainActivity : ComponentActivity() {
    /** Where a notification, the widget or a shortcut asked to go: "today", "person/<id>", "event/<id>" or "add/<what>". */
    private var target by mutableStateOf<String?>(null)
    /** What another app sent with its Share button. */
    private var shared by mutableStateOf<Shared?>(null)

    private val googlePage = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult(), GooglePage::answered)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // The tab bar and lists draw behind the phone's own buttons, so no extra shade is needed there.
        if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        GooglePage.ready(googlePage)
        val app = container
        splash.setKeepOnScreenCondition { app.repo.snapshot.value == null }
        if (savedInstanceState == null) read(intent)
        // Changes from another phone come in when the app opens and every two minutes while it is open.
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { app.repo.syncNow(); delay(120_000) } } }
        // While a PIN is set, the list of open apps shows no picture of this one.
        lifecycleScope.launch { app.repo.phone.map { it.lock.isNotEmpty() }.distinctUntilChanged().collect(::hidePicture) }
        setContent { AppRoot(app, target, { target = null }, shared, { shared = null }) }
    }

    private fun hidePicture(on: Boolean) {
        if (android.os.Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!on)
        else if (on) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onDestroy() { GooglePage.gone(googlePage); super.onDestroy() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); read(intent) }
    private fun read(intent: Intent) { target = intent.getStringExtra(TARGET) ?: linkTarget(intent.data?.toString()); shared = sharedFrom(this, intent) }

    companion object { const val TARGET = "target" }
}
