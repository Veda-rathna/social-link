package io.github.vedarathna.sociallink.ui.kit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color

/** A window on a computer has a frame of its own. */
/** Set by the program: gives the frame of the window the colour of the page. */
var windowColors: (dark: Boolean, page: Color) -> Unit = { _, _ -> }

@Composable
actual fun SystemBars(dark: Boolean, page: Color) = LaunchedEffect(dark, page) { windowColors(dark, page) }
