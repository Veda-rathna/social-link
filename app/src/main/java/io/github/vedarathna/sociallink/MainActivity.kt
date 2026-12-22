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

class MainActivity : ComponentActivity() {
    /** Where a notification or the widget asked to go: "today", "person/<id>" or "event/<id>". */
    private var target by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // The tab bar and lists draw behind the phone's own buttons, so no extra shade is needed there.
        if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        val app = container
        splash.setKeepOnScreenCondition { app.repo.snapshot.value == null }
        if (savedInstanceState == null) target = intent.getStringExtra(TARGET)
        setContent { AppRoot(app, target, { target = null }) }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); target = intent.getStringExtra(TARGET) }
    override fun onStart() { super.onStart(); lifecycleScope.launch { container.repo.syncNow() } }

    companion object { const val TARGET = "target" }
}
