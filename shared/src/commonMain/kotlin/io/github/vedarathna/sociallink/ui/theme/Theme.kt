package io.github.vedarathna.sociallink.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.ui.kit.deviceColor
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.StringResource
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/*
 * "Colour blocks": a pale page, white cards, deep ink, and a colour for each group of people (Cat.argb).
 * The colours here are what is around the blocks. What stands on a block gets its colours from OnBlock in ui/kit/Blocks.kt.
 * primary is the ink of buttons and of whatever is chosen. tertiary is the text colour for "time to call". Error is kept for mistakes and deleting.
 */
private val Light = lightColorScheme(
    primary = Color(0xFF261D57), onPrimary = Color.White, primaryContainer = Color(0xFFDDD9F7), onPrimaryContainer = Color(0xFF261D57),
    secondary = Color(0xFF5B5675), onSecondary = Color.White, secondaryContainer = Color(0xFFE9EAF5), onSecondaryContainer = Color(0xFF261D57),
    tertiary = Color(0xFFB0382C), onTertiary = Color.White, tertiaryContainer = Color(0xFFFFB9AF), onTertiaryContainer = Color(0xFF7A1D14),
    error = Color(0xFFB3261E), onError = Color.White, errorContainer = Color(0xFFF9DEDB), onErrorContainer = Color(0xFF6A1714),
    background = Color(0xFFEEF0F7), onBackground = Color(0xFF1B1733), surface = Color(0xFFEEF0F7), onSurface = Color(0xFF1B1733),
    surfaceVariant = Color(0xFFEEF0F7), onSurfaceVariant = Color(0xFF5B5675),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFF8F8FC), surfaceContainerHighest = Color(0xFFE2E4F0),
    outline = Color(0xFF7C7895), outlineVariant = Color(0xFFDFE1EC),
    inverseSurface = Color(0xFF261D57), inverseOnSurface = Color.White, inversePrimary = Color(0xFFCFC6FF),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFE6E1FF), onPrimary = Color(0xFF1B1540), primaryContainer = Color(0xFF3D356F), onPrimaryContainer = Color(0xFFEFEBFF),
    secondary = Color(0xFFBDB7DC), onSecondary = Color(0xFF241E45), secondaryContainer = Color(0xFF363061), onSecondaryContainer = Color(0xFFEFEBFF),
    tertiary = Color(0xFFFFA89C), onTertiary = Color(0xFF4A120B), tertiaryContainer = Color(0xFF7C342C), onTertiaryContainer = Color(0xFFFFD5CF),
    error = Color(0xFFF4B0AA), onError = Color(0xFF5F1512), errorContainer = Color(0xFF7A2A26), onErrorContainer = Color(0xFFFBDDDA),
    background = Color(0xFF14112A), onBackground = Color(0xFFF4F2FF), surface = Color(0xFF14112A), onSurface = Color(0xFFF4F2FF),
    surfaceVariant = Color(0xFF2E2956), onSurfaceVariant = Color(0xFFB8B2D8),
    surfaceContainerLowest = Color(0xFF0E0B20), surfaceContainerLow = Color(0xFF211D3D), surfaceContainer = Color(0xFF2A254B), surfaceContainerHigh = Color(0xFF2A254B), surfaceContainerHighest = Color(0xFF3A3468),
    outline = Color(0xFF8B85AD), outlineVariant = Color(0xFF3A3560),
    inverseSurface = Color(0xFFF4F2FF), inverseOnSurface = Color(0xFF1B1733), inversePrimary = Color(0xFF4A3D9E),
)

/** Gabarito (Open Font License, see licenses/). Letters it does not have, such as Tamil, come from the phone's own font. */
@OptIn(ExperimentalTextApi::class)
@Composable
private fun gabarito() = FontFamily(listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { Font(Res.font.gabarito, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight))) })

private class Sizes(private val font: FontFamily) {
    private fun type(size: Int, line: Int, w: FontWeight = FontWeight.Normal, spacing: Double = 0.0) = TextStyle(fontFamily = font, fontWeight = w, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.sp)

    /** Few sizes, so that size always means something: 46 a person's name, 32 a screen, 22 a card, 17 names and reading, 15 details, 13 small labels. */
    val all = Typography(
        displayLarge = type(46, 46, FontWeight.Bold, -1.4), displayMedium = type(36, 40, FontWeight.Bold, -1.0), displaySmall = type(32, 38, FontWeight.Bold, -0.7),
        headlineLarge = type(32, 38, FontWeight.Bold, -0.7), headlineMedium = type(24, 30, FontWeight.Bold, -0.3), headlineSmall = type(22, 28, FontWeight.Bold, -0.3),
        titleLarge = type(22, 28, FontWeight.Bold, -0.3), titleMedium = type(17, 22, FontWeight.SemiBold), titleSmall = type(15, 20, FontWeight.SemiBold),
        bodyLarge = type(17, 24), bodyMedium = type(15, 20), bodySmall = type(14, 20),
        labelLarge = type(16, 20, FontWeight.SemiBold), labelMedium = type(13, 16, FontWeight.Medium), labelSmall = type(13, 16, FontWeight.Medium),
    )
}

private val Rounded = Shapes(extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(14.dp), medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(26.dp), extraLarge = RoundedCornerShape(30.dp))

/**
 * The colours to choose from. Each one is the indigo look with its hue moved, so every pair of colours keeps the contrast it was checked for.
 * [late] is the hue of "time to call": coral with the indigo look, orange with the green one, and a neighbour of the main colour with the others. The colours of the groups stay the same in all of them.
 */
enum class Look(val key: String, val label: StringResource, private val hue: Float?, private val strength: Float = 1f, private val late: Float = 0f, private val lateStrength: Float = 1f) {
    /** Its key is from when the first look was green. Everyone who never chose a look has it saved. */
    INDIGO("forest", Res.string.look_indigo, null), FOREST("green", Res.string.look_forest, 158f, 0.8f, late = 48f), LAGOON("lagoon", Res.string.look_lagoon, 205f, late = 255f), OCEAN("ocean", Res.string.look_ocean, 255f, 1.25f, late = 305f),
    VIOLET("violet", Res.string.look_violet, 325f, 1.1f, late = 5f), GRAPHITE("graphite", Res.string.look_graphite, 260f, 0.12f, late = 255f, lateStrength = 0.7f), PHONE("phone", Res.string.look_phone, null);

    fun colors(dark: Boolean): ColorScheme = when (this) {
        INDIGO -> if (dark) Dark else Light
        PHONE -> deviceColor(dark).let { own ->
            if (own == null) return INDIGO.colors(dark)
            val (h, c) = hueOf(own)
            (if (dark) Dark else Light).turned(h, (c / hueOf(Light.primary).second).coerceIn(0.1f, 1.3f), h + 50f)
        }
        else -> (if (dark) darks else lights).getValue(this)
    }

    companion object {
        /** The device has colours of its own to offer, so [PHONE] is a choice. */
        val phoneHasColors get() = deviceColor(false) != null
        fun of(key: String) = entries.find { it.key == key } ?: INDIGO
        private fun all(from: ColorScheme) = entries.filter { it.hue != null }.associateWith { from.turned(it.hue!!, it.strength, it.late, it.lateStrength) }
        private val lights by lazy { all(Light) }
        private val darks by lazy { all(Dark) }
    }
}

/** Hue in degrees and strength of a colour, as the eye sees them. */
private fun hueOf(c: Color): Pair<Float, Float> { val lab = c.convert(ColorSpaces.Oklab); return atan2(lab.blue, lab.green) * 180 / PI.toFloat() to hypot(lab.green, lab.blue) }

/** The same lightness in another hue. */
private fun Color.turned(hue: Float, strength: Float): Color {
    val lab = convert(ColorSpaces.Oklab)
    val c = hypot(lab.green, lab.blue) * strength
    val h = hue * PI / 180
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
fun SocialLinkTheme(dark: Boolean = isSystemInDarkTheme(), look: Look = Look.INDIGO, content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = look.colors(dark).faded(), typography = gabarito().let { remember(it) { Sizes(it).all } }, shapes = Rounded, content = content)
