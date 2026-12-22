package io.github.vedarathna.sociallink.ui.kit

import io.github.vedarathna.sociallink.ui.theme.Water
import io.github.vedarathna.sociallink.ui.theme.BarlowCondensed
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.Cat
import io.github.vedarathna.sociallink.data.Contact
import io.github.vedarathna.sociallink.ui.nav.LocalNav
import io.github.vedarathna.sociallink.ui.nav.LocalRules

/** Space kept at the end of lists so the + button never covers the last row. */
val FabSpace = 96.dp
/** Text and forms stay readable on tablets. */
val MaxContentWidth = 640.dp

val Cat.color get() = Color(argb)

/**
 * A scrolling screen. [title] is large and bold. Pass [onBack] on every screen that is not one of the four tabs.
 * [content] adds list items; side padding of 16 dp is already applied.
 */
@Composable
fun ListScreen(
    title: String, modifier: Modifier = Modifier, subtitle: String? = null, onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}, state: LazyListState = rememberLazyListState(), content: LazyListScope.() -> Unit,
) = Column(modifier.fillMaxSize()) {
    ScreenBar(title, subtitle, onBack, actions)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = MaxContentWidth).fillMaxSize(), state, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = FabSpace), content = content)
    }
}

/** The bar at the top of a screen. Handles the status bar. */
@Composable
fun ScreenBar(title: String, subtitle: String? = null, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) =
    Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).ghost(title.uppercase(), MaterialTheme.colorScheme.secondary.copy(alpha = 0.17f), if (onBack == null) 118.dp else 84.dp, alignEnd = false, up = 22.dp).padding(start = if (onBack == null) 20.dp else 4.dp, end = 4.dp).heightIn(min = if (onBack == null) 80.dp else 64.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
        Column(Modifier.weight(1f).entrance((-70).dp).padding(vertical = 8.dp, horizontal = if (onBack == null) 0.dp else 4.dp)) {
            Text(title, Modifier.semantics { heading() }, style = if (onBack == null) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        actions()
    }

/** A full-screen form: close on the left, one Save button on the right, fields below in a scrolling column. */
@Composable
fun FormScreen(title: String, onClose: () -> Unit, onSave: () -> Unit, saveEnabled: Boolean = true, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize().imePadding()) {
    Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = 4.dp, end = 12.dp).heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
        Text(title, Modifier.weight(1f).entrance().padding(horizontal = 4.dp).semantics { heading() }, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        MainButton(stringResource(R.string.save), onSave, enabled = saveEnabled)
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = MaxContentWidth).fillMaxSize().verticalScrollForm().padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 32.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
    }
}

/** Small heading above a group of rows, with an optional action such as "See all". */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) =
    Row(modifier.fillMaxWidth().entrance().padding(top = 16.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.padding(start = 2.dp, end = 10.dp).size(16.dp, 18.dp).clip(Slant(7.dp)).background(MaterialTheme.colorScheme.primary))
        Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = Water.Foam)
        if (action != null) TextButton(onAction, Modifier.heightIn(min = 48.dp)) { Text(action) }
    }

/** The one main action on a screen or card. */
@Composable
fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) =
    LeaningButton(text, onClick, modifier, icon, enabled, MaterialTheme.colorScheme.primary, Water.Ink, null)

/** Any other action. */
@Composable
fun SoftButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, danger: Boolean = false, enabled: Boolean = true) =
    if (danger) LeaningButton(text, onClick, modifier, icon, enabled, MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer, null)
    else LeaningButton(text, onClick, modifier, icon, enabled, MaterialTheme.colorScheme.surfaceContainerHigh, Water.Foam, BorderStroke(1.dp, Water.Foam.copy(alpha = 0.35f)))

@Composable
private fun LeaningButton(text: String, onClick: () -> Unit, modifier: Modifier, icon: ImageVector?, enabled: Boolean, fill: Color, ink: Color, border: BorderStroke?) {
    val source = remember { MutableInteractionSource() }
    Button(onClick, modifier.heightIn(min = 48.dp).press(source), enabled, Slant(), ButtonDefaults.buttonColors(fill, ink, MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)),
        elevation = null, border = border, contentPadding = PaddingValues(horizontal = 24.dp), interactionSource = source) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** True inside a card, where rows are plain. Outside one each row is its own leaning strip. */
private val LocalInCard = compositionLocalOf { false }

/** A leaning ink card with a coloured edge. [ghost] is a large faint number or word drawn behind the content. */
@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, edge: Color = MaterialTheme.colorScheme.primary, ghost: String = "", padding: PaddingValues = PaddingValues(start = 30.dp, end = 22.dp, top = 14.dp, bottom = 14.dp), content: @Composable ColumnScope.() -> Unit) {
    val lean = 18.dp
    val source = remember { MutableInteractionSource() }
    Column(
        modifier.fillMaxWidth().entrance().press(source, 0.975f).clip(Slant(lean)).background(Brush.horizontalGradient(listOf(Water.Ink, CardEnd))).edge(edge, lean)
            .then(if (ghost.isEmpty()) Modifier else Modifier.ghost(ghost, edge.copy(alpha = 0.2f)))
            .then(if (onClick == null) Modifier else Modifier.clickable(source, ripple(), onClick = onClick))
            .padding(padding),
    ) { CompositionLocalProvider(LocalInCard provides true) { content() } }
}

private val CardEnd = Color(0xF2101A4E)

/** A row: optional leading item, title, one line of detail, optional trailing item. At least 56 dp tall. */
@Composable
fun ItemRow(
    title: String, modifier: Modifier = Modifier, detail: String? = null, detailColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: (() -> Unit)? = null, edge: Color = MaterialTheme.colorScheme.primary, leading: (@Composable () -> Unit)? = null, trailing: (@Composable () -> Unit)? = null, more: String = "",
) {
    val source = remember { MutableInteractionSource() }
    val tap = if (onClick == null) Modifier else Modifier.clickable(source, ripple(), onClick = onClick)
    val look = if (LocalInCard.current) Modifier.then(tap).heightIn(min = 56.dp).padding(vertical = 8.dp)
    else Modifier.padding(vertical = 4.dp).entrance().press(source, 0.97f).clip(Slant(12.dp)).background(Brush.horizontalGradient(listOf(Water.Ink, CardEnd))).edge(edge, 12.dp).then(tap).heightIn(min = 60.dp).padding(start = 24.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)
    Row(modifier.fillMaxWidth().then(look), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) { leading(); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!detail.isNullOrEmpty()) Text(detail, style = MaterialTheme.typography.bodyMedium, color = detailColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (more.isNotEmpty()) Text(more, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) { Spacer(Modifier.width(8.dp)); trailing() }
    }
}

/** A person's photo, or their initials in their top category's colour. */
@Composable
fun Avatar(c: Contact, size: Dp = 44.dp) {
    val color = LocalRules.current.topCat(c).color
    val photo = rememberPhoto(c.photo)
    Box(Modifier.size(size).clip(CircleShape).background(Brush.linearGradient(listOf(color.copy(alpha = 0.42f), color.copy(alpha = 0.1f)))).border(size / 22, color, CircleShape).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        if (photo != null) androidx.compose.foundation.Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(remember(c.name) { initials(c.name) }, color = Water.Paper, fontFamily = BarlowCondensed, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = (size.value * 0.44f).sp, maxLines = 1)
    }
}

fun initials(name: String): String = name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "?" }

/** Shown when a list has nothing in it: what belongs here and one way to start. */
@Composable
fun EmptyState(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) =
    Column(modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.popIn().bob().slab(Water.Pink, 20.dp, 7.dp, 7.dp).clip(Slant(20.dp)).background(Water.Paper).size(112.dp, 84.dp), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(46.dp), tint = Water.Red) }
        Spacer(Modifier.height(24.dp))
        Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null) { Spacer(Modifier.height(20.dp)); MainButton(action, onAction) }
    }

/** Asks before something that cannot be undone. Everything else uses Undo instead. */
@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(text) },
    confirmButton = { SoftButton(confirm, onConfirm, danger = true) },
    dismissButton = { TextButton(onDismiss, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.cancel)) } },
)

@Composable fun rowDivider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
