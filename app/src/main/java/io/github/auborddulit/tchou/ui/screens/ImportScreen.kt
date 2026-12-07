package io.github.auborddulit.tchou.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.auborddulit.tchou.app
import io.github.auborddulit.tchou.ui.ImportState
import io.github.auborddulit.tchou.ui.PrimaryButton
import io.github.auborddulit.tchou.ui.SecondaryButton
import io.github.auborddulit.tchou.ui.Segmented
import io.github.auborddulit.tchou.ui.TicketForm
import io.github.auborddulit.tchou.ui.TopBar
import io.github.auborddulit.tchou.ui.theme.LocalTchou
import kotlinx.coroutines.launch

@Composable
fun ImportScreen(onDone: (String?) -> Unit) {
    val ctx = LocalContext.current
    val c = LocalTchou.current
    val session = ctx.app.importSession
    val state by session.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }

    BackHandler { session.cancel(); onDone(null) }

    Column(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().imePadding()
            .padding(horizontal = 20.dp),
    ) {
        val count = (state as? ImportState.Ready)?.forms?.size ?: 1
        TopBar(
            if (count > 1) "Nouveaux billets ($count)" else "Nouveau billet",
            onBack = { session.cancel(); onDone(null) }, backLabel = "Annuler l'import",
        )

        when (val s = state) {
            ImportState.Idle -> LaunchedEffect(Unit) { if (!saving) onDone(null) }

            is ImportState.Loading -> Column(
                Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator(color = c.accent)
                Spacer(Modifier.height(16.dp))
                Text("Lecture du billet…", color = c.text, fontSize = 16.sp)
                s.name?.let { Text(it, color = c.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }

            is ImportState.Failed -> Column(
                Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                Icon(Icons.Outlined.ErrorOutline, null, Modifier.size(48.dp), tint = c.muted)
                Text(s.message, color = c.text, fontSize = 16.sp, textAlign = TextAlign.Center)
                SecondaryButton("Retour", onClick = { session.cancel(); onDone(null) })
            }

            is ImportState.Ready -> {
                val i = tab.coerceIn(0, s.forms.lastIndex)
                val draft = s.result.drafts[i]
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.accentSoft).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(c.accent),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Filled.Check, null, tint = c.onAccent) }
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (draft.parsed.departureTime.isNotEmpty()) "Billet lu automatiquement" else "Billet à compléter",
                                fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.accentText,
                            )
                            Text(
                                listOf(s.result.displayName, if (draft.barcodePng != null) "code trouvé" else "aucun code trouvé")
                                    .joinToString(" · "),
                                fontSize = 13.sp, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    val preview = remember(draft.barcodePng) {
                        draft.barcodePng?.let { BitmapFactory.decodeFile(it.path) }?.asImageBitmap()
                    }
                    if (preview != null) Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(Modifier.size(96.dp).clip(RoundedCornerShape(8.dp)).background(Color.White).padding(4.dp)) {
                            Image(preview, "Code trouvé dans le PDF", Modifier.fillMaxSize(), contentScale = ContentScale.Fit, filterQuality = FilterQuality.None)
                        }
                        Text(
                            "Voici le code qui sera affiché au contrôle. Vérifie que c'est bien celui du billet.",
                            fontSize = 13.sp, color = c.muted, lineHeight = 18.sp, modifier = Modifier.weight(1f),
                        )
                    }
                    if (s.forms.size > 1) {
                        Segmented(
                            options = s.forms.indices.map { it to "Billet ${it + 1}" },
                            selected = i, onSelect = { tab = it },
                        )
                    }
                    Text("Vérifie les infos, tout reste modifiable.", fontSize = 13.sp, color = c.muted)
                    TicketFormFields(s.forms[i]) { session.updateForm(i, it) }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("Annuler", onClick = { session.cancel(); onDone(null) }, modifier = Modifier.weight(1f))
                    PrimaryButton(
                        if (s.forms.size > 1) "Tout enregistrer" else "Enregistrer",
                        enabled = !saving,
                        onClick = {
                            saving = true
                            scope.launch { onDone(session.saveAll()) }
                        },
                        modifier = Modifier.weight(1f).height(52.dp),
                    )
                }
            }
        }
    }
}

/** Les champs d'un billet, en grille de 2 colonnes comme dans la maquette. */
@Composable
fun TicketFormFields(form: TicketForm, onChange: (TicketForm) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field("Transporteur", form.operator, Modifier.weight(1f)) { onChange(form.copy(operator = it)) }
            Field("N° de train", form.trainNumber, Modifier.weight(1f), KeyboardType.Number) { onChange(form.copy(trainNumber = it)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field("Date (jj/mm/aaaa)", form.date, Modifier.weight(1f), KeyboardType.Number, error = form.date.isNotBlank() && !form.dateValid) { onChange(form.copy(date = it)) }
            Field("Classe", form.travelClass, Modifier.weight(1f), KeyboardType.Number) { onChange(form.copy(travelClass = it)) }
        }
        Field("Départ", form.from, Modifier.fillMaxWidth(), capitalize = true) { onChange(form.copy(from = it)) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field("Heure de départ", form.departureTime, Modifier.weight(1f)) { onChange(form.copy(departureTime = it)) }
            Field("Heure d'arrivée", form.arrivalTime, Modifier.weight(1f)) { onChange(form.copy(arrivalTime = it)) }
        }
        Field("Arrivée", form.to, Modifier.fillMaxWidth(), capitalize = true) { onChange(form.copy(to = it)) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field("Voiture", form.coach, Modifier.weight(1f)) { onChange(form.copy(coach = it)) }
            Field("Place", form.seat, Modifier.weight(1f)) { onChange(form.copy(seat = it)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field("Référence", form.reference, Modifier.weight(1f)) { onChange(form.copy(reference = it)) }
            Field("Prix", form.price, Modifier.weight(1f)) { onChange(form.copy(price = it)) }
        }
        Field("Passager", form.passenger, Modifier.fillMaxWidth(), capitalize = true) { onChange(form.copy(passenger = it)) }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    modifier: Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    error: Boolean = false,
    capitalize: Boolean = false,
    onChange: (String) -> Unit,
) {
    val c = LocalTchou.current
    OutlinedTextField(
        value = value, onValueChange = onChange, modifier = modifier,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true, isError = error,
        shape = RoundedCornerShape(10.dp),
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboard,
            capitalization = if (capitalize) KeyboardCapitalization.Words else KeyboardCapitalization.None,
        ),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = c.surface, unfocusedContainerColor = c.surface,
            focusedBorderColor = c.accent, unfocusedBorderColor = c.border,
            focusedLabelColor = c.accentText, unfocusedLabelColor = c.muted,
            cursorColor = c.accent, focusedTextColor = c.text, unfocusedTextColor = c.text,
        ),
    )
}
