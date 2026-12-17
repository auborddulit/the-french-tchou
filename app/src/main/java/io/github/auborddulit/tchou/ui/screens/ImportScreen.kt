package io.github.auborddulit.tchou.ui.screens

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import io.github.auborddulit.tchou.ui.FormatReport
import io.github.auborddulit.tchou.ui.ImportState
import io.github.auborddulit.tchou.ui.TicketForm
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.BoutonSecondaire
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.tchou.ui.FondDuCode
import kotlinx.coroutines.launch

@Composable
fun ImportScreen(onDone: (String?) -> Unit) {
    val ctx = LocalContext.current
    val c = Kit.couleurs
    val session = ctx.app.importSession
    val state by session.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }

    BackHandler { session.cancel() }

    Column(Modifier.fillMaxSize().background(c.fond).statusBarsPadding().navigationBarsPadding().imePadding()) {
        val ready = state as? ImportState.Ready
        EnTeteSecondaire("Nouveau billet", onRetour = { session.cancel() }) {
            if (ready != null && ready.items.size > 1) {
                Text(
                    "${ready.index + 1} sur ${ready.items.size}",
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.texteSecondaire,
                    modifier = Modifier.padding(end = 12.dp),
                )
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp)) {
            if (ready != null && ready.items.size > 1) {
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ready.items.indices.forEach { k ->
                        Box(
                            Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp))
                                .background(if (k <= ready.index) c.accent else c.separateur)
                        )
                    }
                }
            }

            when (val s = state) {
                ImportState.Idle -> LaunchedEffect(Unit) { onDone(null) }

                is ImportState.Done -> LaunchedEffect(s) {
                    session.acknowledge()
                    onDone(s.savedIds.singleOrNull())
                }

                is ImportState.Loading -> Column(
                    Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(color = c.accent)
                    Spacer(Modifier.height(16.dp))
                    Text(
                        if (s.total > 1) "Lecture du billet ${s.current} sur ${s.total}…" else "Lecture du billet…",
                        color = c.texte, fontSize = 16.sp,
                    )
                    s.name?.let { Text(it, color = c.texteSecondaire, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }

                is ImportState.Failed -> Column(
                    Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                ) {
                    Icon(Icons.Outlined.ErrorOutline, null, Modifier.size(48.dp), tint = c.texteSecondaire)
                    Text(s.message, color = c.texte, fontSize = 16.sp, textAlign = TextAlign.Center)
                    BoutonSecondaire("Retour", onClick = { session.acknowledge(); onDone(null) })
                }

                is ImportState.Ready -> {
                    val item = s.current
                    val draft = item.draft
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState(), reverseScrolling = false),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (s.failedFiles.isNotEmpty() && s.index == 0) {
                            Text(
                                "Illisible, ignoré : " + s.failedFiles.joinToString(", "),
                                fontSize = 13.sp, color = c.texteSecondaire,
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.accentDoux).padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(c.accent),
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Filled.Check, null, tint = c.surAccent) }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (draft.parsed.departureTime.isNotEmpty()) "Billet lu automatiquement" else "Billet à compléter",
                                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.texteAccentDoux,
                                )
                                Text(
                                    listOf(item.fileName, if (draft.barcodePng != null) "code trouvé" else "aucun code trouvé")
                                        .joinToString(" · "),
                                    fontSize = 13.sp, color = c.texte, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (draft.parsed.departureTime.isEmpty()) Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.carte).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(FormatReport.ADVICE, fontSize = 13.sp, color = c.texteSecondaire, lineHeight = 18.sp)
                            TextButton(onClick = {
                                // Pas de navigateur installé : on ne fait rien plutôt que de planter.
                                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(FormatReport.URL))) }
                            }) {
                                Text(FormatReport.LINK_LABEL, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.texteAccentDoux)
                            }
                        }
                        val preview = remember(draft.barcodePng) {
                            draft.barcodePng?.let { BitmapFactory.decodeFile(it.path) }?.asImageBitmap()
                        }
                        if (preview != null) Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.carte).padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(Modifier.size(96.dp).clip(RoundedCornerShape(8.dp)).background(FondDuCode).padding(4.dp)) {
                                Image(preview, "Code trouvé dans le PDF", Modifier.fillMaxSize(), contentScale = ContentScale.Fit, filterQuality = FilterQuality.None)
                            }
                            Text(
                                "Voici le code qui sera affiché au contrôle. Vérifie que c'est bien celui du billet.",
                                fontSize = 13.sp, color = c.texteSecondaire, lineHeight = 18.sp, modifier = Modifier.weight(1f),
                            )
                        }
                        Text("Vérifie les infos, tout reste modifiable.", fontSize = 13.sp, color = c.texteSecondaire)
                        TicketFormFields(s.forms[s.index]) { session.updateForm(it) }
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BoutonSecondaire(
                            if (s.items.size > 1) "Passer ce billet" else "Annuler",
                            onClick = { if (s.items.size > 1) session.skip() else session.cancel() },
                            modifier = Modifier.weight(1f),
                        )
                        BoutonPrincipal(
                            if (s.isLast) "Enregistrer" else "Enregistrer · suivant",
                            actif = !saving && s.forms[s.index].valid,
                            onClick = {
                                saving = true
                                scope.launch {
                                    try { session.saveCurrent() } finally { saving = false }
                                }
                            },
                            modifier = Modifier.weight(1f).height(52.dp),
                        )
                    }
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
            Field("Heure de départ", form.departureTime, Modifier.weight(1f), error = !form.departureValid) { onChange(form.copy(departureTime = it)) }
            Field("Heure d'arrivée", form.arrivalTime, Modifier.weight(1f), error = !form.arrivalValid) { onChange(form.copy(arrivalTime = it)) }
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
        if (!form.valid) Text(
            "Corrige la date ou l'heure en rouge pour pouvoir enregistrer (par exemple 08/12/2026 et 14h05).",
            fontSize = 13.sp, color = Kit.couleurs.erreur,
        )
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
    val c = Kit.couleurs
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
            focusedContainerColor = c.carte, unfocusedContainerColor = c.carte,
            focusedBorderColor = c.accent, unfocusedBorderColor = c.separateur,
            focusedLabelColor = c.texteAccentDoux, unfocusedLabelColor = c.texteSecondaire,
            cursorColor = c.accent, focusedTextColor = c.texte, unfocusedTextColor = c.texte,
        ),
    )
}
