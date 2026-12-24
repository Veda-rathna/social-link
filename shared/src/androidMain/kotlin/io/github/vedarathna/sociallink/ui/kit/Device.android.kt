package io.github.vedarathna.sociallink.ui.kit

import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import io.github.vedarathna.sociallink.platform.AppContext

/** Keeps the clock and battery readable when the app's look differs from the phone's. */
@Composable
actual fun SystemBars(dark: Boolean, page: Color) {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    SideEffect { WindowCompat.getInsetsController(window, view).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark } }
    LaunchedEffect(page) { window.setBackgroundDrawable(ColorDrawable(page.toArgb())) }
}

/** Android 12 and later take colours from the wallpaper. */
actual fun deviceColor(dark: Boolean): Color? =
    if (Build.VERSION.SDK_INT < 31) null else AppContext.value.let { if (dark) dynamicDarkColorScheme(it) else dynamicLightColorScheme(it) }.primary
