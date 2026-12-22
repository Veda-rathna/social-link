package io.github.vedarathna.sociallink.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.vedarathna.sociallink.R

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

private val Type = Typography(
    displayLarge = type(40, 46, FontWeight.SemiBold, -1.2), displayMedium = type(34, 40, FontWeight.SemiBold, -1.0), displaySmall = type(28, 36, FontWeight.SemiBold, -0.7),
    headlineLarge = type(28, 34, FontWeight.SemiBold, -0.7), headlineMedium = type(24, 30, FontWeight.SemiBold, -0.5), headlineSmall = type(21, 28, FontWeight.SemiBold, -0.4),
    titleLarge = type(20, 26, FontWeight.SemiBold, -0.3), titleMedium = type(17, 22, FontWeight.SemiBold, -0.2), titleSmall = type(15, 20, FontWeight.SemiBold),
    bodyLarge = type(16, 24), bodyMedium = type(15, 20), bodySmall = type(13, 18),
    labelLarge = type(15, 20, FontWeight.SemiBold), labelMedium = type(12, 16, FontWeight.SemiBold), labelSmall = type(12, 16, FontWeight.SemiBold),
)

private val Rounded = Shapes(extraSmall = RoundedCornerShape(12.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(14.dp), large = RoundedCornerShape(22.dp), extraLarge = RoundedCornerShape(26.dp))

/** [dark] follows the phone unless the person chose one under More. */
@Composable
fun SocialLinkTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, shapes = Rounded, content = content)
