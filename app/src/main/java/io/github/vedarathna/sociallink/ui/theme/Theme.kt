package io.github.vedarathna.sociallink.ui.theme

import androidx.compose.foundation.shape.CutCornerShape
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
val BarlowCondensed = FontFamily(
    Font(R.font.barlowcondensed_semibold, FontWeight.SemiBold), Font(R.font.barlowcondensed_bold, FontWeight.Bold),
    Font(R.font.barlowcondensed_bolditalic, FontWeight.Bold, FontStyle.Italic), Font(R.font.barlowcondensed_blackitalic, FontWeight.Black, FontStyle.Italic),
)

/** The "Deep Water" colours, shared with the website. Ink cards on night water, cyan to act, paper and red for what is chosen. */
object Water {
    val Abyss = Color(0xFF040A2C)
    val Deep = Color(0xFF0B2A9E)
    val Ocean = Color(0xFF1752E8)
    val Cyan = Color(0xFF3FD8FF)
    val Foam = Color(0xFFC9F4FF)
    val Ink = Color(0xFF07070D)
    val Paper = Color(0xFFF4F8FF)
    val Red = Color(0xFFD3103A)
    val Pink = Color(0xFFFF2E8A)
}

private val DeepWater = darkColorScheme(
    primary = Color(0xFF5CDDFF), onPrimary = Water.Ink,
    primaryContainer = Color(0xFF0E4A66), onPrimaryContainer = Water.Foam,
    secondary = Color(0xFFA9B8E8), onSecondary = Color(0xFF12204F),
    // Chosen chips and tabs: red on paper.
    secondaryContainer = Water.Paper, onSecondaryContainer = Water.Red,
    tertiary = Color(0xFFF5C842), onTertiary = Color(0xFF3A2D00),
    tertiaryContainer = Color(0xFF574500), onTertiaryContainer = Color(0xFFFFE28A),
    error = Color(0xFFFF7A93), onError = Color(0xFF5C0015), errorContainer = Water.Red, onErrorContainer = Color.White,
    background = Water.Abyss, onBackground = Water.Paper,
    surface = Water.Abyss, onSurface = Water.Paper,
    surfaceVariant = Color(0xFF1A2657), onSurfaceVariant = Color(0xFFBECAF0),
    surfaceContainerLowest = Water.Ink, surfaceContainerLow = Color(0xFF081040), surfaceContainer = Color(0xFF0B1550),
    surfaceContainerHigh = Color(0xFF0E1A5E), surfaceContainerHighest = Color(0xFF17277A),
    outline = Color(0xFF7F92D6), outlineVariant = Color(0xFF2B3D8C),
    inverseSurface = Water.Paper, inverseOnSurface = Water.Ink, inversePrimary = Water.Red,
)

private fun body(size: Int, line: Int, w: FontWeight = FontWeight.Normal) = TextStyle(fontFamily = Barlow, fontWeight = w, fontSize = size.sp, lineHeight = line.sp)
private fun title(size: Int, line: Int, w: FontWeight = FontWeight.Black) = TextStyle(fontFamily = BarlowCondensed, fontWeight = w, fontStyle = FontStyle.Italic, fontSize = size.sp, lineHeight = line.sp)

private val Type = Typography(
    displayLarge = title(84, 80), displayMedium = title(60, 58), displaySmall = title(46, 46),
    headlineLarge = title(42, 42), headlineMedium = title(34, 36), headlineSmall = title(28, 30),
    titleLarge = title(26, 28), titleMedium = title(21, 25, FontWeight.Bold), titleSmall = title(18, 22, FontWeight.Bold),
    bodyLarge = body(17, 24), bodyMedium = body(15, 21), bodySmall = body(13, 18),
    labelLarge = title(18, 22, FontWeight.Bold), labelMedium = body(13, 16, FontWeight.Medium), labelSmall = body(12, 16, FontWeight.Medium),
)

/** Two opposite corners cut off, so menus, dialogs, boxes and chips share the slanted look. */
private fun cut(dp: Int) = CutCornerShape(topStart = 0.dp, topEnd = dp.dp, bottomEnd = 0.dp, bottomStart = dp.dp)

@Composable
fun SocialLinkTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = DeepWater, typography = Type,
    shapes = Shapes(extraSmall = cut(8), small = cut(8), medium = cut(12), large = cut(18), extraLarge = cut(28)),
    content = content,
)
