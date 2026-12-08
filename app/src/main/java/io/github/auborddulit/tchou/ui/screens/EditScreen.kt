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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.auborddulit.tchou.app
import io.github.auborddulit.tchou.ui.PrimaryButton
import io.github.auborddulit.tchou.ui.SecondaryButton
import io.github.auborddulit.tchou.ui.TicketForm
import io.github.auborddulit.tchou.ui.TopBar
import io.github.auborddulit.tchou.ui.theme.LocalTchou
import kotlinx.coroutines.launch

@Composable
fun EditScreen(id: String, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val c = LocalTchou.current
    val repo = ctx.app.tickets
    val ticket = remember(id) { repo.get(id) }
    if (ticket == null) {
        LaunchedEffect(Unit) { onDone() }
        return
    }
    var form by remember(id) { mutableStateOf(TicketForm.from(ticket)) }
    val scope = rememberCoroutineScope()

    Column(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().imePadding()
            .padding(horizontal = 20.dp),
    ) {
        TopBar("Modifier le billet", onBack = onDone, backLabel = "Annuler")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
            TicketFormFields(form) { form = it }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Annuler", onClick = onDone, modifier = Modifier.weight(1f))
            PrimaryButton(
                "Enregistrer",
                onClick = { val f = form; scope.launch { repo.update(id) { f.toTicket(it) }; onDone() } },
                modifier = Modifier.weight(1f).height(52.dp),
            )
        }
    }
}
