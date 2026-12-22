package io.github.vedarathna.sociallink.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Quiet surfaces and one green for what can be tapped. Cards use surfaceContainerLow.
 * Tertiary (a soft amber) marks what is overdue, and error is kept for mistakes and deleting.
 */
private val Light = lightColorScheme(
    primary = Color(0xFF256B5B), onPrimary = Color.White, primaryContainer = Color(0xFFD5EAE3), onPrimaryContainer = Color(0xFF0B3B31),
    secondary = Color(0xFF52635D), onSecondary = Color.White, secondaryContainer = Color(0xFFD5EAE3), onSecondaryContainer = Color(0xFF0B3B31),
    tertiary = Color(0xFF8A5613), onTertiary = Color.White, tertiaryContainer = Color(0xFFF8E6CC), onTertiaryContainer = Color(0xFF4A2C05),
    error = Color(0xFFA83632), onError = Color.White, errorContainer = Color(0xFFF9DEDB), onErrorContainer = Color(0xFF5F1512),
    background = Color(0xFFF4F6F5), onBackground = Color(0xFF1A211E), surface = Color(0xFFF4F6F5), onSurface = Color(0xFF1A211E),
    surfaceVariant = Color(0xFFE3E8E5), onSurfaceVariant = Color(0xFF56615C),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color(0xFFFBFCFB), surfaceContainerHigh = Color(0xFFE9EDEB), surfaceContainerHighest = Color(0xFFE0E6E3),
    outline = Color(0xFF7A8680), outlineVariant = Color(0xFFDCE2DF),
    inverseSurface = Color(0xFF2C3431), inverseOnSurface = Color(0xFFEFF3F1), inversePrimary = Color(0xFF93D3C1),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF93D3C1), onPrimary = Color(0xFF07372D), primaryContainer = Color(0xFF214D42), onPrimaryContainer = Color(0xFFCDECE2),
    secondary = Color(0xFFB2C4BD), onSecondary = Color(0xFF1D2E28), secondaryContainer = Color(0xFF214D42), onSecondaryContainer = Color(0xFFCDECE2),
    tertiary = Color(0xFFE7BC82), onTertiary = Color(0xFF452B05), tertiaryContainer = Color(0xFF5B3E13), onTertiaryContainer = Color(0xFFFBE3C2),
    error = Color(0xFFF2AFA9), onError = Color(0xFF5F1512), errorContainer = Color(0xFF7A2A26), onErrorContainer = Color(0xFFFBDDDA),
    background = Color(0xFF111614), onBackground = Color(0xFFE4E9E6), surface = Color(0xFF111614), onSurface = Color(0xFFE4E9E6),
    surfaceVariant = Color(0xFF313A36), onSurfaceVariant = Color(0xFFA9B5B0),
    surfaceContainerLowest = Color(0xFF0C100E), surfaceContainerLow = Color(0xFF1B211F), surfaceContainer = Color(0xFF202725), surfaceContainerHigh = Color(0xFF29312E), surfaceContainerHighest = Color(0xFF333C39),
    outline = Color(0xFF84918B), outlineVariant = Color(0xFF323B37),
    inverseSurface = Color(0xFFE4E9E6), inverseOnSurface = Color(0xFF2C3431), inversePrimary = Color(0xFF256B5B),
)

/** The phone's own font, so every language and text size looks at home. */
private fun type(size: Int, line: Int, w: FontWeight = FontWeight.Normal) = TextStyle(fontWeight = w, fontSize = size.sp, lineHeight = line.sp)

private val Type = Typography(
    displayLarge = type(40, 48, FontWeight.SemiBold), displayMedium = type(34, 42, FontWeight.SemiBold), displaySmall = type(30, 38, FontWeight.SemiBold),
    headlineLarge = type(28, 36, FontWeight.SemiBold), headlineMedium = type(24, 32, FontWeight.SemiBold), headlineSmall = type(21, 28, FontWeight.SemiBold),
    titleLarge = type(19, 26, FontWeight.SemiBold), titleMedium = type(16, 22, FontWeight.Medium), titleSmall = type(14, 20, FontWeight.Medium),
    bodyLarge = type(16, 24), bodyMedium = type(14, 20), bodySmall = type(13, 18),
    labelLarge = type(15, 20, FontWeight.Medium), labelMedium = type(12, 16, FontWeight.Medium), labelSmall = type(12, 16, FontWeight.Medium),
)

private val Rounded = Shapes(extraSmall = RoundedCornerShape(10.dp), small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(14.dp), large = RoundedCornerShape(18.dp), extraLarge = RoundedCornerShape(26.dp))

/** [dark] follows the phone unless the person chose one under More. */
@Composable
fun SocialLinkTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, shapes = Rounded, content = content)

private val isDark: Boolean @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.background.luminance() < 0.5f

/** A category or circle colour, softened to sit behind text. */
@Composable @ReadOnlyComposable
fun Color.soft(): Color = lerp(MaterialTheme.colorScheme.surfaceContainerLow, this, if (isDark) 0.24f else 0.2f)

/** The same colour, deep or light enough to be read on [soft] and on cards. */
@Composable @ReadOnlyComposable
fun Color.readable(): Color = if (isDark) lerp(this, Color.White, 0.45f) else lerp(this, Color.Black, 0.56f)
