package io.github.auborddulit.tchou.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.auborddulit.tchou.R
import io.github.auborddulit.tchou.app
import io.github.auborddulit.tchou.data.RealtimeMode
import io.github.auborddulit.tchou.data.Ticket
import java.time.LocalDate

/**
 * Fenêtre « 50 Mo téléchargés aujourd'hui » : quand le temps réel a atteint le seuil du jour sur
 * données mobiles, une fois par jour, seulement quand l'appli est ouverte (pas de notification Android).
 * [enabled] : faux sur l'écran du contrôle, pour ne jamais cacher le billet.
 */
@Composable
fun UsageAlert(enabled: Boolean) {
    val ctx = LocalContext.current
    val meter = ctx.app.trains.usage
    val settings = ctx.app.settings
    val s by settings.settings.collectAsStateWithLifecycle()
    val usage by meter.usage.collectAsStateWithLifecycle()
    var shownMb by rememberSaveable { mutableStateOf<Int?>(null) }

    val due = enabled && usage.alertDue(s, LocalDate.now(Ticket.ZONE))
    LaunchedEffect(due) {
        if (due) {
            meter.markAlerted()     // une seule fois par jour, quoi qu'on réponde
            shownMb = s.alertMb
        }
    }

    shownMb?.let { mb ->
        AlertDialog(
            onDismissRequest = { shownMb = null },
            title = { Text(stringResource(R.string.usage_alert_title, "$mb")) },
            text = {
                Text(stringResource(R.string.usage_alert_text, "$mb"))
            },
            confirmButton = {
                TextButton(onClick = {
                    settings.update { it.copy(realtimeMode = RealtimeMode.MANUAL) }
                    shownMb = null
                }) { Text(stringResource(R.string.usage_alert_manual)) }
            },
            dismissButton = { TextButton(onClick = { shownMb = null }) { Text(stringResource(R.string.usage_alert_keep)) } },
        )
    }
}
