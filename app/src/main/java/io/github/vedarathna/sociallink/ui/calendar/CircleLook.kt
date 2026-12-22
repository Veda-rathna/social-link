package io.github.vedarathna.sociallink.ui.calendar

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.Circle
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.people.Sheet
import io.github.vedarathna.sociallink.ui.people.SheetTitle
import java.text.BreakIterator

private class BadgeShape(val key: String, val label: Int, val shape: @Composable () -> Shape)
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val shapes = listOf(
    BadgeShape("circle", R.string.shape_circle) { CircleShape }, BadgeShape("square", R.string.shape_square) { MaterialShapes.Square.toShape() },
    BadgeShape("diamond", R.string.shape_diamond) { MaterialShapes.Diamond.toShape() }, BadgeShape("pentagon", R.string.shape_pentagon) { MaterialShapes.Pentagon.toShape() },
    BadgeShape("gem", R.string.shape_gem) { MaterialShapes.Gem.toShape() }, BadgeShape("heart", R.string.shape_heart) { MaterialShapes.Heart.toShape() },
    BadgeShape("clover", R.string.shape_clover) { MaterialShapes.Clover4Leaf.toShape() }, BadgeShape("flower", R.string.shape_flower) { MaterialShapes.Flower.toShape() },
    BadgeShape("cookie", R.string.shape_cookie) { MaterialShapes.Cookie9Sided.toShape() }, BadgeShape("sun", R.string.shape_sun) { MaterialShapes.Sunny.toShape() },
    BadgeShape("arch", R.string.shape_arch) { MaterialShapes.Arch.toShape() }, BadgeShape("ghost", R.string.shape_ghost) { MaterialShapes.Ghostish.toShape() },
    BadgeShape("pill", R.string.shape_pill) { MaterialShapes.Pill.toShape() }, BadgeShape("burst", R.string.shape_burst) { MaterialShapes.SoftBurst.toShape() },
)

/** The keys are saved with the circle. The names, in the same order, are in R.array.circle_icons. */
private val icons = listOf(
    "home" to Icons.Rounded.Home, "family" to Icons.Rounded.FamilyRestroom, "heart" to Icons.Rounded.Favorite, "group" to Icons.Rounded.Groups, "work" to Icons.Rounded.Work, "school" to Icons.Rounded.School, "shop" to Icons.Rounded.Storefront, "handshake" to Icons.Rounded.Handshake,
    "hiking" to Icons.Rounded.Hiking, "cricket" to Icons.Rounded.SportsCricket, "football" to Icons.Rounded.SportsSoccer, "gym" to Icons.Rounded.FitnessCenter, "bike" to Icons.AutoMirrored.Rounded.DirectionsBike, "swim" to Icons.Rounded.Pool, "games" to Icons.Rounded.SportsEsports, "music" to Icons.Rounded.MusicNote,
    "books" to Icons.AutoMirrored.Rounded.MenuBook, "films" to Icons.Rounded.Movie, "art" to Icons.Rounded.Palette, "camera" to Icons.Rounded.PhotoCamera, "food" to Icons.Rounded.Restaurant, "coffee" to Icons.Rounded.LocalCafe, "party" to Icons.Rounded.Celebration, "cake" to Icons.Rounded.Cake,
    "travel" to Icons.Rounded.Flight, "beach" to Icons.Rounded.BeachAccess, "car" to Icons.Rounded.DirectionsCar, "city" to Icons.Rounded.LocationCity, "nature" to Icons.Rounded.Park, "pets" to Icons.Rounded.Pets, "children" to Icons.Rounded.ChildCare, "elders" to Icons.Rounded.Elderly,
    "health" to Icons.Rounded.LocalHospital, "volunteer" to Icons.Rounded.VolunteerActivism, "temple" to Icons.Rounded.TempleHindu, "church" to Icons.Rounded.Church, "mosque" to Icons.Rounded.Mosque, "computer" to Icons.Rounded.Computer, "star" to Icons.Rounded.Star, "neighbours" to Icons.Rounded.HolidayVillage, "train" to Icons.Rounded.Train, "money" to Icons.Rounded.Savings,
)

private val emojis = "👨‍👩‍👧‍👦 🏠 ❤️ 👯 🤝 💼 🎓 🏫 🏏 ⚽ 🏸 🏋️ 🚴 🏊 🥾 🎮 🎵 🎸 📚 🎬 🎨 📷 🍛 ☕ 🎉 🎂 ✈️ 🏖️ 🚗 🏍️ 🌳 🐶 🐱 👶 🙏 🪔 🏥 💻 ⭐ 🔥 🍀 🚀".split(" ")

private const val EMOJI = "emoji:"
private const val ICON = "icon:"
private const val PLAIN = "none"

/** The first whole character as a person sees it, so an emoji made of several parts stays in one piece. */
internal fun firstSign(s: String): String = s.trim().let { t -> BreakIterator.getCharacterInstance().run { setText(t); first(); next().let { if (it == BreakIterator.DONE) "" else t.substring(0, it) } } }

/** A circle's own sign: a [shape] in its colour with the first letter, an emoji, an icon or nothing inside. [mark] is what the record keeps. */
@Composable
internal fun CircleBadge(name: String, color: String, shape: String, mark: String, size: Dp = 40.dp) {
    val scheme = MaterialTheme.colorScheme
    val own = circleColor(color, scheme.primary)
    // An emoji has colours of its own, so it stands on a pale version.
    val fill by animateColorAsState(if (mark.startsWith(EMOJI)) lerp(scheme.surfaceContainerLow, own, 0.4f) else own, label = "badge")
    val ink = if (own.luminance() > 0.4f) Color.Black else Color.White
    val form = (shapes.find { it.key == shape } ?: shapes[0]).shape()
    Box(Modifier.size(size).clip(form).background(fill).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        // The sign belongs to the badge, so it does not grow with the text size of the phone.
        @Composable fun sign(text: String, part: Float) = Text(text, color = if (part > 0.45f) scheme.onSurface else ink, fontSize = with(LocalDensity.current) { (size * part).toSp() }, lineHeight = 1.em, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        when {
            mark == PLAIN -> {}
            mark.startsWith(EMOJI) -> sign(mark.removePrefix(EMOJI), 0.5f)
            mark.startsWith(ICON) -> Icon(icons.find { it.first == mark.removePrefix(ICON) }?.second ?: Icons.Rounded.Groups, null, Modifier.size(size * 0.55f), tint = ink)
            else -> sign(firstSign(name).uppercase(), 0.42f)
        }
    }
}

@Composable
internal fun CircleBadge(g: Circle, size: Dp = 40.dp) = CircleBadge(g.name, g.color, g.shape, g.mark, size)

internal val swatches = listOf(
    "#E5173F" to R.string.ci_color_red, "#FF9D4D" to R.string.ci_color_orange, "#F5C842" to R.string.ci_color_yellow, "#33D69F" to R.string.ci_color_green,
    "#3FD8FF" to R.string.ci_color_cyan, "#5B8CFF" to R.string.ci_color_blue, "#8C5CFF" to R.string.ci_color_purple, "#FF6FB5" to R.string.ci_color_pink, "#FF5C7A" to R.string.ci_color_rose, "#A9714B" to R.string.ci_color_brown,
    "#A4D037" to R.string.ci_color_lime, "#0FA3A3" to R.string.ci_color_teal, "#2F4B8F" to R.string.ci_color_navy, "#8A94A6" to R.string.ci_color_grey,
)

/** Chooses how a circle's badge looks. Every tap shows at once. [first] is the colour the circle had, kept when it is not one of these. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BadgeSheet(name: String, color: String, first: String, shape: String, mark: String, onColor: (String) -> Unit, onShape: (String) -> Unit, onMark: (String) -> Unit, onClose: () -> Unit) = Sheet(onClose) {
    var inside by rememberSaveable { mutableStateOf(when { mark == PLAIN -> PLAIN; mark.startsWith(EMOJI) -> EMOJI; mark.startsWith(ICON) -> ICON; else -> "" }) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { SheetTitle(stringResource(R.string.look_badge)) }
        CircleBadge(name, color, shape, mark, 72.dp)
    }
    Part(R.string.ci_colour) {
        for ((hex, label) in if (swatches.any { it.first.equals(first, true) }) swatches else swatches + (first to R.string.ci_color_current)) {
            val fill = circleColor(hex, MaterialTheme.colorScheme.primary)
            Pick(hex.equals(color, true), stringResource(label), { onColor(hex) }) { on ->
                Box(Modifier.size(36.dp).clip(CircleShape).background(fill), contentAlignment = Alignment.Center) { if (on) Icon(Icons.Rounded.Check, null, tint = if (fill.luminance() > 0.4f) Color.Black else Color.White) }
            }
        }
    }
    Part(R.string.look_shape) {
        val now = shapes.find { it.key == shape }?.key ?: shapes[0].key
        shapes.forEach { s -> Pick(s.key == now, stringResource(s.label), { onShape(s.key) }) { CircleBadge("", color, s.key, PLAIN, 32.dp) } }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(R.string.look_inside)
        Choices(listOf("", EMOJI, ICON, PLAIN), inside, { stringResource(when (it) { "" -> R.string.look_letter; EMOJI -> R.string.look_emoji; ICON -> R.string.look_icon; else -> R.string.look_plain }) }, {
            inside = it
            onMark(when (it) { EMOJI -> if (mark.startsWith(EMOJI)) mark else EMOJI + emojis[0]; ICON -> if (mark.startsWith(ICON)) mark else ICON + icons[0].first; else -> it })
        })
        Reveal(inside == EMOJI) {
            Tiles { emojis.forEach { e -> Pick(mark == EMOJI + e, e, { onMark(EMOJI + e) }) { Text(e, fontSize = with(LocalDensity.current) { 24.dp.toSp() }, lineHeight = 1.em) } } }
            val own = mark.removePrefix(EMOJI).takeIf { mark.startsWith(EMOJI) && it !in emojis } ?: ""
            // The last thing typed wins, so another emoji replaces the first one.
            InputBox(own, { typed -> val t = if (own.isNotEmpty() && typed.startsWith(own)) typed.removePrefix(own).ifBlank { typed } else typed; firstSign(t).let { if (it.isNotEmpty()) onMark(EMOJI + it) else if (own.isNotEmpty()) onMark(EMOJI + emojis[0]) } }, stringResource(R.string.look_own_emoji))
        }
        Reveal(inside == ICON) {
            val names = stringArrayResource(R.array.circle_icons)
            Tiles { icons.forEachIndexed { i, (key, icon) -> Pick(mark == ICON + key, names[i], { onMark(ICON + key) }) { on -> Icon(icon, null, tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) } } }
        }
    }
    MainButton(stringResource(R.string.done), onClose, Modifier.fillMaxWidth())
}

@Composable private fun Label(text: Int) = Text(stringResource(text), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
@Composable private fun Part(title: Int, content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Label(title); Tiles(content) }
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Tiles(content: @Composable () -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }

/** One thing to choose, on a tile that is outlined when it is chosen. */
@Composable
private fun Pick(on: Boolean, label: String, onClick: () -> Unit, content: @Composable (Boolean) -> Unit) {
    val buzz = rememberBuzz()
    val round = MaterialTheme.shapes.small
    Box(Modifier.size(48.dp).clip(round).then(if (on) Modifier.background(MaterialTheme.colorScheme.primaryContainer).border(2.dp, MaterialTheme.colorScheme.primary, round) else Modifier)
        .selectable(on, role = Role.RadioButton) { buzz.tick(); onClick() }.semantics { contentDescription = label }, contentAlignment = Alignment.Center) { Box(Modifier.clearAndSetSemantics {}) { content(on) } }
}
