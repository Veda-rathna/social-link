package io.github.vedarathna.sociallink.ui.today

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.vedarathna.sociallink.res.*
import io.github.vedarathna.sociallink.rules.Rules
import io.github.vedarathna.sociallink.ui.kit.*
import io.github.vedarathna.sociallink.ui.nav.*
import kotlinx.coroutines.launch

/** Says why nobody is to be called, and ends it. */
@Composable
internal fun PauseCard(rules: Rules, modifier: Modifier) {
    val app = LocalApp.current
    val nav = LocalNav.current
    Panel(modifier.padding(bottom = CardGap)) {
        Text(stringResource(Res.string.pause_on, longDate(rules.settings.pauseTo!!)), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(Res.string.pause_on_text), Modifier.padding(top = 4.dp, bottom = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SoftButton(stringResource(Res.string.pause_end), { app.run({ nav.say(it) }) { pause(null, null) } })
    }
}

/** Offers the look back on a year, until it is opened or put away. */
@Composable
internal fun YearCard(year: Int, modifier: Modifier) {
    val app = LocalApp.current
    val nav = LocalNav.current
    fun seen() { app.scope.launch { app.repo.prefs.update { it.copy(reviewSeen = year) } } }
    Panel(modifier.padding(bottom = CardGap)) {
        Text(stringResource(Res.string.year_card, year), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(Res.string.year_card_text), Modifier.padding(top = 4.dp, bottom = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(stringResource(Res.string.year_open), { seen(); nav.open(Route.YearReview(year)) })
            TextButton({ seen() }, Modifier.heightIn(min = 48.dp)) { Text(stringResource(Res.string.dismiss)) }
        }
    }
}
