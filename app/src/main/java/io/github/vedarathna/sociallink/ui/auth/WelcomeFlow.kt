package io.github.vedarathna.sociallink.ui.auth

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.animation.core.tween
import androidx.compose.animation.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.ui.kit.*

/** Shown until the first steps are done. */
@Composable
fun WelcomeFlow() {
    var started by rememberSaveable { mutableStateOf(false) }
    val google = rememberGoogleConnect { started = true }
    BackHandler(started) { if (!google.busy) started = false }
    Turn(if (started) 1 else 0, forward = started) { if (it == 0) Welcome(google) { started = true } else FirstSteps() }
}

/** Slides from one page of the welcome flow to the next. */
@Composable
internal fun Turn(page: Int, forward: Boolean, content: @Composable (Int) -> Unit) {
    AnimatedContent(page, label = "page", transitionSpec = {
        val side = if (forward) 1 else -1
        (slideInHorizontally(tween(260)) { it / 10 * side } + fadeIn(tween(200, 60))) togetherWith fadeOut(tween(90))
    }) { p -> content(p) }
}

/** A scrolling page of the welcome flow, narrow enough to read on a tablet. */
@Composable
internal fun AuthPage(onBack: (() -> Unit)? = null, center: Boolean = false, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        if (onBack != null) IconButton(onBack, Modifier.padding(4.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = if (center) Arrangement.spacedBy(16.dp, Alignment.CenterVertically) else Arrangement.spacedBy(16.dp), content = content,
            )
        }
    }

@Composable
internal fun Headline(text: String, detail: String? = null) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
    if (detail != null) Text(detail, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Welcome(google: GoogleConnect, onStart: () -> Unit) = AuthPage(center = true) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(112.dp).clip(RoundedCornerShape(30.dp)).background(colorResource(R.color.icon_background)), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(168.dp))
        }
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.app_name), Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.auth_tagline), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
    Spacer(Modifier.height(24.dp))
    google.error?.let { ErrorLine(it) }
    if (google.busy) Busy(stringResource(R.string.drive_connecting))
    MainButton(stringResource(R.string.drive_connect), google.start, Modifier.fillMaxWidth(), enabled = !google.busy)
    Text(stringResource(R.string.drive_connect_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(4.dp))
    SoftButton(stringResource(R.string.drive_without), onStart, Modifier.fillMaxWidth(), enabled = !google.busy)
    Text(stringResource(R.string.drive_without_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
}

@Composable
internal fun ErrorLine(text: String) = Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)

@Composable
internal fun Busy(text: String) = Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    LinearProgressIndicator(Modifier.fillMaxWidth())
    Text(text, style = MaterialTheme.typography.bodyMedium)
}
