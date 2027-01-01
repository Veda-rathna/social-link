package io.github.vedarathna.sociallink.ui.more

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.data.Cat
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.data.PhoneSettings
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.LocalApp
import io.github.vedarathna.sociallink.ui.nav.LocalNav
import io.github.vedarathna.sociallink.ui.nav.LocalPhone
import io.github.vedarathna.sociallink.ui.theme.Look
import io.github.vedarathna.sociallink.ui.theme.isDark
import kotlinx.coroutines.launch

internal val modes = listOf("system" to Res.string.theme_system, "light" to Res.string.theme_light, "dark" to Res.string.theme_dark)

/** Light or dark, and the colours. A tap changes the whole app at once, so the screen itself is the preview. */
@Composable
fun AppearanceScreen() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val phone = LocalPhone.current
    val buzz = rememberBuzz()
    fun change(f: (PhoneSettings) -> PhoneSettings) { app.scope.launch { app.repo.prefs.update(f) } }
    val looks = Look.entries.filter { it != Look.PHONE || Look.phoneHasColors }
    // Three in a large window, so that the pictures keep the shape of a phone screen.
    val perRow = if (LocalDensity.current.fontScale > 1.3f || windowWidth < 340) 1 else if (roomy) 3 else 2
    ListScreen(stringResource(Res.string.look_title), onBack = { nav.back() }) {
        item {
            TitledPanel(stringResource(Res.string.more_theme)) {
                Choices(modes, modes.find { it.first == phone.theme } ?: modes[0], { stringResource(it.second) }, { (key, _) -> change { it.copy(theme = key) } }, CardPadding)
            }
        }
        item {
            TitledPanel(stringResource(Res.string.look_colours)) {
                Column(CardPadding.padding(bottom = 8.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    looks.chunked(perRow).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { l -> LookTile(l, l == Look.of(phone.look), Modifier.weight(1f)) { buzz.tick(); change { it.copy(look = l.key) } } }
                            repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        item { Text(stringResource(Res.string.look_note), Modifier.padding(horizontal = textEdge), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** A small picture of the app in this look: the page, two blocks, a card with someone it is time to call, and a button. */
@Composable
private fun LookTile(look: Look, on: Boolean, modifier: Modifier, onPick: () -> Unit) {
    val colors = look.colors(isDark(LocalPhone.current.theme))
    val taps = remember { MutableInteractionSource() }
    val ring by animateColorAsState(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, label = "ring")
    val width by animateDpAsState(if (on) 3.dp else 1.dp, label = "ring width")
    Column(modifier.pressed(taps).clip(MaterialTheme.shapes.medium).border(width, ring, MaterialTheme.shapes.medium).selectable(on, taps, ripple(), role = Role.RadioButton, onClick = onPick)) {
        Column(Modifier.fillMaxWidth().background(colors.background).padding(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(Cat.FAMILY, Cat.FRIEND, Cat.SCHOOL).forEach { Box(Modifier.weight(1f).height(26.dp).clip(MaterialTheme.shapes.extraSmall).background(it.color)) }
            }
            Column(Modifier.padding(top = 6.dp).fillMaxWidth().clip(MaterialTheme.shapes.small).background(colors.surfaceContainerLow).padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Strip(colors.primary, colors.surfaceVariant, 1f)
                Strip(colors.primaryContainer, colors.surfaceVariant, 0.6f)
            }
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(look.label), Modifier.weight(1f).padding(vertical = 6.dp), style = MaterialTheme.typography.titleSmall)
            if (on) Icon(Icons.Rounded.CheckCircle, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun Strip(fill: Color, track: Color, part: Float) = Box(Modifier.fillMaxWidth().height(16.dp).clip(MaterialTheme.shapes.extraSmall).background(track)) {
    Box(Modifier.fillMaxWidth(part).fillMaxHeight().clip(MaterialTheme.shapes.extraSmall).background(fill))
}
