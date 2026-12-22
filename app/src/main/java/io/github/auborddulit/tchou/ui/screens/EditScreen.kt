package io.github.auborddulit.tchou.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.auborddulit.tchou.R
import io.github.auborddulit.tchou.app
import io.github.auborddulit.tchou.ui.TicketForm
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.BoutonSecondaire
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import kotlinx.coroutines.launch

@Composable
fun EditScreen(id: String, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val c = Kit.couleurs
    val repo = ctx.app.tickets
    val ticket = remember(id) { repo.get(id) }
    if (ticket == null) {
        LaunchedEffect(Unit) { onDone() }
        return
    }
    // Gardé quand l'écran est recréé (rotation) : la saisie en cours n'est pas perdue.
    var form by rememberSaveable(id, stateSaver = TicketForm.Saver) { mutableStateOf(TicketForm.from(ticket)) }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().background(c.fond).statusBarsPadding().navigationBarsPadding().imePadding()) {
        EnTeteSecondaire(stringResource(R.string.edit_title), onRetour = onDone)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 8.dp)) {
            TicketFormFields(form) { form = it }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BoutonSecondaire(stringResource(R.string.cancel), onClick = onDone, modifier = Modifier.weight(1f))
            BoutonPrincipal(
                stringResource(R.string.save),
                actif = form.valid,
                onClick = {
                    val f = form
                    scope.launch {
                        val saved = repo.update(id) { old ->
                            val new = f.toTicket(old)
                            // Autre train, autre jour ou autres gares : les arrêts enregistrés ne sont plus les bons.
                            val sameTrain = new.trainNumber == old.trainNumber && new.date == old.date &&
                                new.from == old.from && new.to == old.to && new.departureTime == old.departureTime
                            if (sameTrain) new else new.copy(stops = null)
                        }
                        if (saved != null && saved.stops == null) ctx.app.trains.fetchStopsInBackground(id)
                        onDone()
                    }
                },
                modifier = Modifier.weight(1f).height(52.dp),
            )
        }
    }
}
