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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.auborddulit.tchou.R
import io.github.auborddulit.tchou.app
import io.github.auborddulit.tchou.data.Problem
import io.github.auborddulit.tchou.ui.FormatReport
import io.github.auborddulit.tchou.ui.ImportState
import io.github.auborddulit.tchou.ui.TicketForm
import io.github.auborddulit.tchou.ui.text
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
        EnTeteSecondaire(stringResource(R.string.import_title), onRetour = { session.cancel() }) {
            if (ready != null && ready.items.size > 1) {
                Text(
                    stringResource(R.string.import_index, "${ready.index + 1}", "${ready.items.size}"),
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
                        if (s.total > 1) stringResource(R.string.import_reading_index, "${s.current}", "${s.total}") else stringResource(R.string.import_reading),
                        color = c.texte, fontSize = 16.sp,
                    )
                    s.name?.let { Text(it, color = c.texteSecondaire, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }

                is ImportState.Failed -> Column(
                    Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                ) {
                    Icon(Icons.Outlined.ErrorOutline, null, Modifier.size(48.dp), tint = c.texteSecondaire)
                    val why = s.problem?.let { ctx.text(it) }
                    val message =
                        if (s.total == 1) why ?: ctx.text(Problem.ImportFailed)
                        else pluralStringResource(R.plurals.problem_no_file_read, s.total, "${s.total}") + "\n" + why.orEmpty()
                    Text(message, color = c.texte, fontSize = 16.sp, textAlign = TextAlign.Center)
                    BoutonSecondaire(stringResource(R.string.import_back), onClick = { session.acknowledge(); onDone(null) })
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
                                stringResource(R.string.import_unreadable, s.failedFiles.joinToString(", ")),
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
                                    stringResource(if (draft.parsed.departureTime.isNotEmpty()) R.string.import_read else R.string.import_to_complete),
                                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.texteAccentDoux,
                                )
                                Text(
                                    listOf(item.fileName, stringResource(if (draft.barcodePng != null) R.string.import_code_found else R.string.import_code_missing))
                                        .joinToString(" · "),
                                    fontSize = 13.sp, color = c.texte, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (draft.parsed.departureTime.isEmpty()) Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.carte).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(stringResource(R.string.import_report_advice), fontSize = 13.sp, color = c.texteSecondaire, lineHeight = 18.sp)
                            TextButton(onClick = {
                                // Pas de navigateur installé : on ne fait rien plutôt que de planter.
                                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(FormatReport.URL))) }
                            }) {
                                Text(stringResource(R.string.import_report), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.texteAccentDoux)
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
                                Image(preview, stringResource(R.string.import_code_image), Modifier.fillMaxSize(), contentScale = ContentScale.Fit, filterQuality = FilterQuality.None)
                            }
                            Text(
                                stringResource(R.string.import_code_check),
                                fontSize = 13.sp, color = c.texteSecondaire, lineHeight = 18.sp, modifier = Modifier.weight(1f),
                            )
                        }
                        Text(stringResource(R.string.import_check), fontSize = 13.sp, color = c.texteSecondaire)
                        TicketFormFields(s.forms[s.index]) { session.updateForm(it) }
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BoutonSecondaire(
                            stringResource(if (s.items.size > 1) R.string.import_skip else R.string.cancel),
                            onClick = { if (s.items.size > 1) session.skip() else session.cancel() },
                            modifier = Modifier.weight(1f),
                        )
                        BoutonPrincipal(
                            stringResource(if (s.isLast) R.string.save else R.string.import_save_next),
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
            Field(stringResource(R.string.field_operator), form.operator, Modifier.weight(1f)) { onChange(form.copy(operator = it)) }
            Field(stringResource(R.string.field_train_number), form.trainNumber, Modifier.weight(1f), KeyboardType.Number) { onChange(form.copy(trainNumber = it)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(stringResource(R.string.field_date), form.date, Modifier.weight(1f), KeyboardType.Number, error = form.date.isNotBlank() && !form.dateValid) { onChange(form.copy(date = it)) }
            Field(stringResource(R.string.travel_class), form.travelClass, Modifier.weight(1f), KeyboardType.Number) { onChange(form.copy(travelClass = it)) }
        }
        Field(stringResource(R.string.departure), form.from, Modifier.fillMaxWidth(), capitalize = true) { onChange(form.copy(from = it)) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(stringResource(R.string.field_departure_time), form.departureTime, Modifier.weight(1f), error = !form.departureValid) { onChange(form.copy(departureTime = it)) }
            Field(stringResource(R.string.field_arrival_time), form.arrivalTime, Modifier.weight(1f), error = !form.arrivalValid) { onChange(form.copy(arrivalTime = it)) }
        }
        Field(stringResource(R.string.arrival), form.to, Modifier.fillMaxWidth(), capitalize = true) { onChange(form.copy(to = it)) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(stringResource(R.string.coach), form.coach, Modifier.weight(1f)) { onChange(form.copy(coach = it)) }
            Field(stringResource(R.string.seat), form.seat, Modifier.weight(1f)) { onChange(form.copy(seat = it)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(stringResource(R.string.reference), form.reference, Modifier.weight(1f)) { onChange(form.copy(reference = it)) }
            Field(stringResource(R.string.price), form.price, Modifier.weight(1f)) { onChange(form.copy(price = it)) }
        }
        Field(stringResource(R.string.passenger), form.passenger, Modifier.fillMaxWidth(), capitalize = true) { onChange(form.copy(passenger = it)) }
        if (!form.valid) Text(
            stringResource(R.string.field_invalid),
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
