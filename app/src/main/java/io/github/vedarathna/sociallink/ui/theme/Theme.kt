package io.github.vedarathna.sociallink.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.vedarathna.sociallink.R
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/*
 * "Name bars": warm paper (or a green near-black), white cards and one deep green.
 * primaryContainer fills a bar that still has time, tertiaryContainer fills one that is over its goal, surfaceVariant is the empty part.
 * Tertiary is the text colour for "time to call". Error is kept for mistakes and deleting.
 */
private val Light = lightColorScheme(
    primary = Color(0xFF1F5A41), onPrimary = Color.White, primaryContainer = Color(0xFFDCE9DE), onPrimaryContainer = Color(0xFF17432F),
    secondary = Color(0xFF55625A), onSecondary = Color.White, secondaryContainer = Color(0xFFDCE9DE), onSecondaryContainer = Color(0xFF17432F),
    tertiary = Color(0xFFA53D13), onTertiary = Color.White, tertiaryContainer = Color(0xFFF7CDB9), onTertiaryContainer = Color(0xFF8F330F),
    error = Color(0xFFA8302C), onError = Color.White, errorContainer = Color(0xFFF9DEDB), onErrorContainer = Color(0xFF6A1714),
    background = Color(0xFFEFECE2), onBackground = Color(0xFF1E2720), surface = Color(0xFFEFECE2), onSurface = Color(0xFF1E2720),
    surfaceVariant = Color(0xFFF5F4EE), onSurfaceVariant = Color(0xFF59655B),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFFAF9F5), surfaceContainerHighest = Color(0xFFE1DDCF),
    outline = Color(0xFF7D877E), outlineVariant = Color(0xFFDBD8CB),
    inverseSurface = Color(0xFF26302A), inverseOnSurface = Color(0xFFF3F2EB), inversePrimary = Color(0xFF93CFAC),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF93CFAC), onPrimary = Color(0xFF0B2B1B), primaryContainer = Color(0xFF2B4B39), onPrimaryContainer = Color(0xFFCBE9D6),
    secondary = Color(0xFFB4C2B7), onSecondary = Color(0xFF1F2B23), secondaryContainer = Color(0xFF2B4B39), onSecondaryContainer = Color(0xFFCBE9D6),
    tertiary = Color(0xFFFFAB80), onTertiary = Color(0xFF4A1B05), tertiaryContainer = Color(0xFF6E3820), onTertiaryContainer = Color(0xFFFFCDB4),
    error = Color(0xFFF4B0AA), onError = Color(0xFF5F1512), errorContainer = Color(0xFF7A2A26), onErrorContainer = Color(0xFFFBDDDA),
    background = Color(0xFF121713), onBackground = Color(0xFFECF0E9), surface = Color(0xFF121713), onSurface = Color(0xFFECF0E9),
    surfaceVariant = Color(0xFF28302A), onSurfaceVariant = Color(0xFFAEB9AF),
    surfaceContainerLowest = Color(0xFF0C100D), surfaceContainerLow = Color(0xFF1D241F), surfaceContainer = Color(0xFF252D27), surfaceContainerHigh = Color(0xFF252D27), surfaceContainerHighest = Color(0xFF354038),
    outline = Color(0xFF85918A), outlineVariant = Color(0xFF39443C),
    inverseSurface = Color(0xFFECF0E9), inverseOnSurface = Color(0xFF26302A), inversePrimary = Color(0xFF1F5A41),
)

/** Onest (Open Font License, see licenses/). Letters it does not have, such as Tamil, come from the phone's own font. */
@OptIn(ExperimentalTextApi::class)
private val Onest = FontFamily(listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { Font(R.font.onest, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight))) })

private fun type(size: Int, line: Int, w: FontWeight = FontWeight.Normal, spacing: Double = 0.0) = TextStyle(fontFamily = Onest, fontWeight = w, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.sp)

/** Few sizes, so that size always means something: 40 a person's name, 28 a screen, 20 a card, 16 names and reading, 14 details, 12 small labels. */
private val Type = Typography(
    displayLarge = type(40, 46, FontWeight.SemiBold, -1.2), displayMedium = type(28, 36, FontWeight.SemiBold, -0.7), displaySmall = type(28, 36, FontWeight.SemiBold, -0.7),
    headlineLarge = type(28, 36, FontWeight.SemiBold, -0.7), headlineMedium = type(20, 28, FontWeight.SemiBold, -0.3), headlineSmall = type(20, 28, FontWeight.SemiBold, -0.3),
    titleLarge = type(20, 28, FontWeight.SemiBold, -0.3), titleMedium = type(16, 22, FontWeight.SemiBold, -0.1), titleSmall = type(14, 20, FontWeight.SemiBold),
    bodyLarge = type(16, 24), bodyMedium = type(14, 20), bodySmall = type(14, 20),
    labelLarge = type(14, 20, FontWeight.SemiBold), labelMedium = type(12, 16, FontWeight.SemiBold), labelSmall = type(12, 16, FontWeight.SemiBold),
)

private val Rounded = Shapes(extraSmall = RoundedCornerShape(12.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(28.dp))

/**
 * The colours to choose from. Each one is the green look with its hue moved, so every pair of colours keeps the contrast it was checked for.
 * [late] is the hue of "time to call": orange with the green look, and a neighbour of the main colour with the others.
 */
enum class Look(val key: String, val label: Int, private val hue: Float?, private val strength: Float = 1f, private val late: Float = 0f, private val lateStrength: Float = 1f) {
    FOREST("forest", R.string.look_forest, null), LAGOON("lagoon", R.string.look_lagoon, 205f, late = 255f), OCEAN("ocean", R.string.look_ocean, 255f, 1.25f, late = 305f),
    VIOLET("violet", R.string.look_violet, 300f, 1.25f, late = 350f), GRAPHITE("graphite", R.string.look_graphite, 260f, 0.12f, late = 255f, lateStrength = 0.7f), PHONE("phone", R.string.look_phone, null);

    /** [context] is only needed for the phone's own colours. */
    fun colors(dark: Boolean, context: Context): ColorScheme = when (this) {
        FOREST -> if (dark) Dark else Light
        PHONE -> if (!phoneHasColors) FOREST.colors(dark, context) else {
            val (h, c) = hueOf((if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)).primary)
            (if (dark) Dark else Light).turned(h, (c / hueOf(Light.primary).second).coerceIn(0.1f, 1.3f), h + 50f)
        }
        else -> (if (dark) darks else lights).getValue(this)
    }

    companion object {
        /** Android 12 and later take colours from the wallpaper. */
        val phoneHasColors get() = Build.VERSION.SDK_INT >= 31
        fun of(key: String) = entries.find { it.key == key } ?: FOREST
        private fun all(from: ColorScheme) = entries.filter { it.hue != null }.associateWith { from.turned(it.hue!!, it.strength, it.late, it.lateStrength) }
        private val lights by lazy { all(Light) }
        private val darks by lazy { all(Dark) }
    }
}

/** Hue in degrees and strength of a colour, as the eye sees them. */
private fun hueOf(c: Color): Pair<Float, Float> { val lab = c.convert(ColorSpaces.Oklab); return Math.toDegrees(atan2(lab.blue, lab.green).toDouble()).toFloat() to hypot(lab.green, lab.blue) }

/** The same lightness in another hue. */
private fun Color.turned(hue: Float, strength: Float): Color {
    val lab = convert(ColorSpaces.Oklab)
    val c = hypot(lab.green, lab.blue) * strength
    val h = Math.toRadians(hue.toDouble())
    return Color(lab.red, (c * cos(h)).toFloat(), (c * sin(h)).toFloat(), 1f, ColorSpaces.Oklab).convert(ColorSpaces.Srgb)
}

/** Every colour except red (mistakes, deleting). "Time to call" goes to its own hue, [late]. */
private fun ColorScheme.turned(hue: Float, strength: Float, late: Float, lateStrength: Float = 1f): ColorScheme = change { it.turned(hue, strength) }.changeLate { it.turned(late, lateStrength) }

private inline fun ColorScheme.changeLate(f: (Color) -> Color) = copy(tertiary = f(tertiary), onTertiary = f(onTertiary), tertiaryContainer = f(tertiaryContainer), onTertiaryContainer = f(onTertiaryContainer))

private inline fun ColorScheme.change(f: (Color) -> Color) = copy(
    primary = f(primary), onPrimary = f(onPrimary), primaryContainer = f(primaryContainer), onPrimaryContainer = f(onPrimaryContainer), inversePrimary = f(inversePrimary),
    secondary = f(secondary), onSecondary = f(onSecondary), secondaryContainer = f(secondaryContainer), onSecondaryContainer = f(onSecondaryContainer),
    background = f(background), onBackground = f(onBackground), surface = f(surface), onSurface = f(onSurface), surfaceVariant = f(surfaceVariant), onSurfaceVariant = f(onSurfaceVariant),
    surfaceContainerLowest = f(surfaceContainerLowest), surfaceContainerLow = f(surfaceContainerLow), surfaceContainer = f(surfaceContainer), surfaceContainerHigh = f(surfaceContainerHigh), surfaceContainerHighest = f(surfaceContainerHighest),
    outline = f(outline), outlineVariant = f(outlineVariant), inverseSurface = f(inverseSurface), inverseOnSurface = f(inverseOnSurface),
)

/** Fades to new colours when the look, or light and dark, is changed. */
@Composable
private fun ColorScheme.faded(): ColorScheme {
    @Composable fun f(c: Color) = animateColorAsState(c, tween(350), label = "look").value
    return change { f(it) }.changeLate { f(it) }.copy(error = f(error), onError = f(onError), errorContainer = f(errorContainer), onErrorContainer = f(onErrorContainer))
}

/** Whether [theme], one of "system", "light" and "dark", is dark now. */
@Composable
fun isDark(theme: String?): Boolean = when (theme) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }

/** [dark] follows the phone unless the person chose one in the settings. */
@Composable
fun SocialLinkTheme(dark: Boolean = isSystemInDarkTheme(), look: Look = Look.FOREST, content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = look.colors(dark, LocalContext.current).faded(), typography = Type, shapes = Rounded, content = content)
