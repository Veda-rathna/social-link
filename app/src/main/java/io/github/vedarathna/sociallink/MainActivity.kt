package io.github.vedarathna.sociallink

import android.content.Intent
import android.os.Bundle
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
import kotlinx.coroutines.launch
import io.github.vedarathna.sociallink.device.GooglePage
import io.github.vedarathna.sociallink.device.sharedFrom
import io.github.vedarathna.sociallink.ui.AppRoot
import io.github.vedarathna.sociallink.ui.Shared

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
        setContent { AppRoot(app, target, { target = null }, shared, { shared = null }) }
    }

    override fun onDestroy() { GooglePage.gone(googlePage); super.onDestroy() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); read(intent) }
    private fun read(intent: Intent) { target = intent.getStringExtra(TARGET); shared = sharedFrom(this, intent) }

    companion object { const val TARGET = "target" }
}
