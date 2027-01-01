package io.github.vedarathna.sociallink.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/*
 * Colour blocks. A card about a group of people, or about one person, has the colour of the group.
 * Inside a block the theme is another one, so buttons, rows and text are drawn as anywhere else and still fit the colour.
 */

/** Text on the colour of a group, in light and dark mode. */
val BlockInk = Color(0xFF1B1733)

/** The colour of the block that something is in, or null on a plain card. */
val LocalBlock = compositionLocalOf<Color?> { null }

/** True inside a card, where rows keep to the card's own padding. */
internal val LocalInCard = compositionLocalOf { false }

/** True in dark mode. */
val darkNow: Boolean @Composable get() = MaterialTheme.colorScheme.background.luminance() < 0.2f

/** The colours for what stands on [block]. [ink] is the text, and [glass] what a quiet button or tile is mixed with. */
private fun ColorScheme.on(block: Color, ink: Color, onInk: Color, glass: Color, soft: Float): ColorScheme {
    fun mix(part: Float) = lerp(block, glass, part)
    val quiet = lerp(ink, block, 0.18f)
    return copy(
        primary = ink, onPrimary = onInk, primaryContainer = mix(soft), onPrimaryContainer = ink, secondary = quiet, onSecondary = onInk, secondaryContainer = mix(soft), onSecondaryContainer = ink,
        tertiary = ink, onTertiary = onInk, tertiaryContainer = ink, onTertiaryContainer = onInk,
        background = block, onBackground = ink, surface = block, onSurface = ink, surfaceVariant = mix(soft * 0.7f), onSurfaceVariant = quiet,
        surfaceContainerLowest = block, surfaceContainerLow = block, surfaceContainerHigh = mix(soft), surfaceContainerHighest = mix(soft), outline = quiet, outlineVariant = lerp(block, ink, 0.14f),
    )
}

/** Gives [content] the colours that fit on a block of [color]. Menus and windows opened from it keep the plain colours of cards. */
@Composable
fun OnBlock(color: Color, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val inside = remember(colors, color) { colors.on(color, BlockInk, Color.White, Color.White, 0.5f).copy(surfaceContainer = lerp(color, Color.White, 0.9f)) }
    MaterialTheme(inside, MaterialTheme.shapes, MaterialTheme.typography) {
        CompositionLocalProvider(LocalBlock provides color, LocalInCard provides true, LocalContentColor provides BlockInk, content = content)
    }
}

/** The colour of a dark block: ink in light mode, and a lighter indigo in dark mode, where the page is darker than ink. */
val solidColor: Color @Composable get() = MaterialTheme.colorScheme.let { if (darkNow) lerp(it.primaryContainer, it.background, 0.4f) else it.primary }

/** A card in the colour of a group. */
@Composable
fun Block(color: Color, modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(20.dp), content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(color).padding(padding)) { OnBlock(color) { content() } }

/** A dark card with white text, for the one thing on a page that is not about a group: a large number, or a day with nothing to do. */
@Composable
fun SolidBlock(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(20.dp), content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val color = solidColor
    val inside = remember(colors, color) { colors.on(color, Color.White, BlockInk, Color.White, 0.16f) }
    Column(modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(color).padding(padding)) {
        MaterialTheme(inside, MaterialTheme.shapes, MaterialTheme.typography) { CompositionLocalProvider(LocalInCard provides true, LocalContentColor provides Color.White) { content() } }
    }
}

/** A group's colour made quiet enough to stand behind the card's own text, for the bars on a plain card. */
@Composable
fun Color.quiet(strong: Boolean = false): Color = lerp(MaterialTheme.colorScheme.surfaceContainerLow, this, if (darkNow) (if (strong) 0.42f else 0.2f) else if (strong) 0.75f else 0.38f)
