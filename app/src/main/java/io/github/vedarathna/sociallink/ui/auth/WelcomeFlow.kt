package io.github.vedarathna.sociallink.ui.auth

import io.github.vedarathna.sociallink.ui.theme.Water
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.animation.core.tween
import androidx.compose.animation.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.R
import io.github.vedarathna.sociallink.data.ApiError
import io.github.vedarathna.sociallink.data.PhoneSettings
import io.github.vedarathna.sociallink.data.Repo
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.LocalApp
import kotlinx.coroutines.launch

private const val WELCOME = 0
private const val SIGN_IN = 1
private const val CREATE = 2

/** Shown until someone is signed in and has done the first steps. */
@Composable
fun WelcomeFlow(phone: PhoneSettings) {
    var page by rememberSaveable { mutableIntStateOf(WELCOME) }
    when {
        !phone.signedIn -> Turn(page, forward = page != WELCOME) { p ->
            if (p == WELCOME) Welcome({ page = CREATE }, { page = SIGN_IN })
            else {
                BackHandler(p == page) { page = WELCOME }
                AccountForm(create = p == CREATE) { page = WELCOME }
            }
        }
        !phone.hasSession -> Stage { SessionEnded(phone) }
        else -> Stage { FirstSteps() }
    }
}

/** Slides from one page of the welcome flow to the next. */
@Composable
internal fun Turn(page: Int, forward: Boolean, content: @Composable (Int) -> Unit) {
    AnimatedContent(page, label = "page", transitionSpec = {
        val side = if (forward) 1 else -1
        (slideInHorizontally(tween(360, easing = SwiftOut)) { it / 3 * side } + fadeIn(tween(220, 80))) togetherWith (slideOutHorizontally(tween(200)) { -it / 4 * side } + fadeOut(tween(120)))
    }) { p -> Stage { content(p) } }
    Wipe(page, LocalMotion.current, !forward)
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
    Text(text, Modifier.entrance((-90).dp).semantics { heading() }, style = MaterialTheme.typography.displaySmall)
    if (detail != null) Text(detail, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Welcome(onCreate: () -> Unit, onSignIn: () -> Unit) = AuthPage(center = true) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.popIn().bob().size(200.dp))
        Text(stringResource(R.string.app_name), Modifier.entrance((-120).dp).slab(Water.Pink, 20.dp, 7.dp, 7.dp).clip(Slant(20.dp)).background(Water.Paper).padding(horizontal = 32.dp, vertical = 4.dp).semantics { heading() }, color = Water.Ink, style = MaterialTheme.typography.displayMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.auth_tagline), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
    Spacer(Modifier.height(24.dp))
    MainButton(stringResource(R.string.auth_create), onCreate, Modifier.fillMaxWidth())
    SoftButton(stringResource(R.string.auth_sign_in), onSignIn, Modifier.fillMaxWidth())
}

/** A password box with show and hide. */
@Composable
internal fun PasswordBox(value: String, onChange: (String) -> Unit, label: String, new: Boolean, onDone: (() -> Unit)?, modifier: Modifier = Modifier, helper: String? = null, error: String? = null) {
    var show by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value, { onChange(it.take(200)) }, modifier.fillMaxWidth().semantics { contentType = if (new) ContentType.NewPassword else ContentType.Password },
        label = { Text(label) }, singleLine = true, isError = error != null, supportingText = (error ?: helper)?.let { { Text(it) } },
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = { IconButton({ show = !show }) { Icon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, stringResource(if (show) R.string.auth_hide else R.string.auth_show)) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = if (onDone == null) ImeAction.Next else ImeAction.Done, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onDone = onDone?.let { done -> { done() } }),
        colors = boxColors(), shape = MaterialTheme.shapes.medium,
    )
}

@Composable
internal fun ErrorLine(text: String) = Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)

/** The message for a failed request, in words the user can act on. */
@Composable
internal fun errorText(e: Exception?): String? = when {
    e == null -> null
    e is ApiError && e.status == 0 -> stringResource(R.string.auth_offline)
    e is ApiError -> e.message
    else -> stringResource(R.string.auth_failed)
}

@Composable
private fun AccountForm(create: Boolean, onBack: () -> Unit) {
    val app = LocalApp.current
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var tried by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Exception?>(null) }
    var other by remember { mutableStateOf<Int?>(null) }

    val needName = create && name.isBlank()
    val needEmail = !email.contains('@')
    val short = password.length < 8

    fun submit(replace: Boolean = false) {
        tried = true
        if (busy || needName || needEmail || short) return
        busy = true; error = null
        // The app's own scope: signing in changes the screen, and the first sync must still finish.
        app.scope.launch {
            try {
                if (create) app.repo.signIn(replace) { it.register(name.trim(), email.trim(), password) }
                else app.repo.signIn(replace) { it.login(email.trim(), password) }
            } catch (e: Repo.OtherAccount) { other = e.waiting } catch (e: Exception) { error = e }
            busy = false
        }
    }

    AuthPage(onBack) {
        Headline(stringResource(if (create) R.string.auth_create else R.string.auth_sign_in))
        if (create) Field(name, { name = it }, stringResource(R.string.auth_name), ContentType.PersonFullName, KeyboardType.Text, if (tried && needName) stringResource(R.string.auth_need_name) else null)
        Field(email, { email = it }, stringResource(R.string.auth_email), ContentType.EmailAddress, KeyboardType.Email, if (tried && needEmail) stringResource(R.string.auth_need_email) else null)
        PasswordBox(password, { password = it }, stringResource(R.string.auth_password), create, { submit() }, helper = if (create) stringResource(R.string.auth_password_rule) else null, error = if (tried && short) stringResource(R.string.auth_password_rule) else null)
        errorText(error)?.let { ErrorLine(it) }
        if (busy) Busy(stringResource(R.string.auth_working))
        MainButton(stringResource(if (create) R.string.auth_create else R.string.auth_sign_in), { submit() }, Modifier.fillMaxWidth(), enabled = !busy)
        if (!create) Text(stringResource(R.string.auth_forgot), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    other?.let { n ->
        ConfirmDialog(stringResource(R.string.auth_other_title), pluralStringResource(R.plurals.auth_other_text, n, n), stringResource(R.string.auth_replace), { other = null; submit(replace = true) }, { other = null })
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: String, type: ContentType, keyboard: KeyboardType, error: String?) =
    TextBox(value, onChange, label, Modifier.semantics { contentType = type }, error = error, keyboard = keyboard, capitalize = KeyboardCapitalization.Words)

@Composable
internal fun Busy(text: String) = Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    LinearProgressIndicator(Modifier.fillMaxWidth())
    Text(text, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun SessionEnded(phone: PhoneSettings) {
    val app = LocalApp.current
    var password by rememberSaveable { mutableStateOf("") }
    var tried by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Exception?>(null) }
    var leaving by rememberSaveable { mutableStateOf(false) }

    fun submit() {
        tried = true
        if (busy || password.length < 8) return
        busy = true; error = null
        app.scope.launch {
            try { app.repo.signIn { it.login(phone.email, password) } } catch (e: Exception) { error = e }
            busy = false
        }
    }

    AuthPage {
        Spacer(Modifier.height(32.dp))
        Headline(stringResource(R.string.auth_again_title), stringResource(R.string.auth_again_text))
        OutlinedTextField(phone.email, {}, Modifier.fillMaxWidth(), readOnly = true, enabled = false, label = { Text(stringResource(R.string.auth_email)) }, singleLine = true, colors = boxColors(), shape = MaterialTheme.shapes.medium)
        PasswordBox(password, { password = it }, stringResource(R.string.auth_password), false, { submit() }, error = if (tried && password.length < 8) stringResource(R.string.auth_password_rule) else null)
        errorText(error)?.let { ErrorLine(it) }
        if (busy) Busy(stringResource(R.string.auth_working))
        MainButton(stringResource(R.string.auth_sign_in), { submit() }, Modifier.fillMaxWidth(), enabled = !busy)
        TextButton({ leaving = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !busy) { Text(stringResource(R.string.auth_other_account)) }
        Text(stringResource(R.string.auth_forgot), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (leaving) SignOutDialog { leaving = false }
}

/** Asks before signing out, and says how many changes would be lost. */
@Composable
internal fun SignOutDialog(onDismiss: () -> Unit) {
    val app = LocalApp.current
    val sync by app.repo.sync.collectAsState()
    val lost = sync.waiting + sync.refused
    var text = stringResource(R.string.auth_leave_text)
    if (lost > 0) text = pluralStringResource(R.plurals.auth_lose, lost, lost) + " " + text
    ConfirmDialog(stringResource(R.string.auth_leave_title), text, stringResource(R.string.acc_sign_out), { onDismiss(); app.scope.launch { app.repo.signOut() } }, onDismiss)
}
