package io.github.vedarathna.sociallink.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.vedarathna.sociallink.R

val Barlow = FontFamily(Font(R.font.barlow_regular), Font(R.font.barlow_medium, FontWeight.Medium), Font(R.font.barlow_semibold, FontWeight.SemiBold), Font(R.font.barlow_bold, FontWeight.Bold))
val BarlowCondensed = FontFamily(Font(R.font.barlowcondensed_semibold, FontWeight.SemiBold), Font(R.font.barlowcondensed_bold, FontWeight.Bold), Font(R.font.barlowcondensed_bolditalic, FontWeight.Bold, FontStyle.Italic))

/** Calm "Deep Water": navy surfaces, one cyan accent. Red (colorScheme.error) is only for overdue items and deleting. */
private val DeepWater = darkColorScheme(
    primary = Color(0xFF5CDDFF), onPrimary = Color(0xFF00222E),
    primaryContainer = Color(0xFF0E4A66), onPrimaryContainer = Color(0xFFC9F4FF),
    secondary = Color(0xFFA9B8E8), onSecondary = Color(0xFF12204F),
    secondaryContainer = Color(0xFF1B2D6B), onSecondaryContainer = Color(0xFFDCE4FF),
    tertiary = Color(0xFFF5C842), onTertiary = Color(0xFF3A2D00),
    tertiaryContainer = Color(0xFF574500), onTertiaryContainer = Color(0xFFFFE28A),
    error = Color(0xFFFF8A9F), onError = Color(0xFF5C0015), errorContainer = Color(0xFF7A1029), onErrorContainer = Color(0xFFFFDADF),
    background = Color(0xFF060C2A), onBackground = Color(0xFFF1F5FF),
    surface = Color(0xFF060C2A), onSurface = Color(0xFFF1F5FF),
    surfaceVariant = Color(0xFF1A2657), onSurfaceVariant = Color(0xFFB4C0E8),
    surfaceContainerLowest = Color(0xFF040820), surfaceContainerLow = Color(0xFF0A1238), surfaceContainer = Color(0xFF0E1846),
    surfaceContainerHigh = Color(0xFF142055), surfaceContainerHighest = Color(0xFF1B2963),
    outline = Color(0xFF7584BC), outlineVariant = Color(0xFF26346F),
    inverseSurface = Color(0xFFE3E9FF), inverseOnSurface = Color(0xFF111B45), inversePrimary = Color(0xFF00677F),
)

private fun body(size: Int, line: Int, w: FontWeight = FontWeight.Normal) = TextStyle(fontFamily = Barlow, fontWeight = w, fontSize = size.sp, lineHeight = line.sp)
private fun title(size: Int, line: Int) = TextStyle(fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic, fontSize = size.sp, lineHeight = line.sp)

private val Type = Typography(
    displayLarge = title(72, 72), displayMedium = title(52, 54), displaySmall = title(40, 44),
    headlineLarge = title(34, 38), headlineMedium = title(30, 34), headlineSmall = title(26, 30),
    titleLarge = title(24, 28), titleMedium = body(17, 24, FontWeight.SemiBold), titleSmall = body(15, 20, FontWeight.SemiBold),
    bodyLarge = body(17, 24), bodyMedium = body(15, 21), bodySmall = body(13, 18),
    labelLarge = body(15, 20, FontWeight.SemiBold), labelMedium = body(13, 16, FontWeight.Medium), labelSmall = body(12, 16, FontWeight.Medium),
)

@Composable
fun SocialLinkTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = DeepWater, typography = Type,
    shapes = Shapes(small = RoundedCornerShape(8.dp), medium = RoundedCornerShape(14.dp), large = RoundedCornerShape(20.dp), extraLarge = RoundedCornerShape(28.dp)),
    content = content,
)
