package io.github.vedarathna.sociallink

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import io.github.vedarathna.sociallink.ui.AppRoot
import io.github.vedarathna.sociallink.ui.Shared

class MainActivity : ComponentActivity() {
    /** Where a notification, the widget or a shortcut asked to go: "today", "person/<id>", "event/<id>" or "add/<what>". */
    private var target by mutableStateOf<String?>(null)
    /** What another app sent with its Share button. */
    private var shared by mutableStateOf<Shared?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // The tab bar and lists draw behind the phone's own buttons, so no extra shade is needed there.
        if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        val app = container
        splash.setKeepOnScreenCondition { app.repo.snapshot.value == null }
        if (savedInstanceState == null) read(intent)
        setContent { AppRoot(app, target, { target = null }, shared, { shared = null }) }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); read(intent) }
    private fun read(intent: Intent) { target = intent.getStringExtra(TARGET); shared = Shared.from(this, intent) }
    override fun onStart() { super.onStart(); lifecycleScope.launch { container.repo.syncNow() } }

    companion object { const val TARGET = "target" }
}
