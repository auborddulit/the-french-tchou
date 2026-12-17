package io.github.auborddulit.tchou.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.provider.CalendarContract
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.auborddulit.tchou.app
import io.github.auborddulit.tchou.data.LiveTrip
import io.github.auborddulit.tchou.data.PadpermiLink
import io.github.auborddulit.tchou.data.Ticket
import io.github.auborddulit.tchou.data.pretty
import io.github.auborddulit.tchou.data.connectionWait
import io.github.auborddulit.tchou.data.journeyOf
import io.github.auborddulit.tchou.data.travellerLabel
import io.github.auborddulit.tchou.data.travellersOf
import io.github.auborddulit.tchou.ui.TravellerSwitch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import io.github.auborddulit.tchou.ui.InfoCell
import io.github.auborddulit.tchou.ui.CarteTouchable
import io.github.auborddulit.tchou.ui.FondDuCode
import io.github.auborddulit.kit.BoutonSecondaire
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.tchou.ui.PastilleIcone
import kotlinx.coroutines.launch
import io.github.auborddulit.tchou.data.RealtimeMode
import java.time.format.DateTimeFormatter
import java.util.Locale

private val LONG_DATE = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRENCH)

@Composable
fun TicketScreen(
    id: String,
    onBack: () -> Unit,
    onControl: (id: String) -> Unit,
    onEdit: (id: String) -> Unit,
    onStation: (id: String, name: String, from: java.time.LocalDateTime?) -> Unit,
) {
    val ctx = LocalContext.current
    val c = Kit.couleurs
    val repo = ctx.app.tickets
    val tickets by repo.tickets.collectAsStateWithLifecycle()
    // Plusieurs passagers sur ce train : on passe de l'un à l'autre sans quitter l'écran.
    var currentId by rememberSaveable(id) { mutableStateOf(id) }
    val t = tickets.firstOrNull { it.id == currentId }
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (t == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val codeBitmap = remember(t.id, t.barcodeImage) {
        repo.barcodeFile(t)?.let { BitmapFactory.decodeFile(it.path) }?.asImageBitmap()
    }

    Column(
        Modifier.fillMaxSize().background(c.fond).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        EnTeteSecondaire("Billet", onRetour = onBack) {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Plus d'options", tint = c.texte) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Modifier") }, onClick = { menu = false; onEdit(t.id) })
                    DropdownMenuItem(text = { Text("Supprimer") }, onClick = { menu = false; confirmDelete = true })
                }
            }
        }
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {

            val travellers = remember(t, tickets) { travellersOf(t, tickets) }
            if (travellers.size > 1) {
                val index = travellers.indexOfFirst { it.id == t.id }.coerceAtLeast(0)
                val go = { step: Int -> currentId = travellers[(index + step + travellers.size) % travellers.size].id }
                TravellerSwitch(
                    onPrevious = { go(-1) }, onNext = { go(1) },
                    modifier = Modifier.semantics(mergeDescendants = false) { liveRegion = LiveRegionMode.Polite },
                ) {
                    Text(
                        travellerLabel(t, index), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.texte,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text("Billet ${index + 1} sur ${travellers.size}", fontSize = 13.sp, color = c.texteSecondaire)
                }
            }

            Carte(interieur = PaddingValues(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PastilleIcone(t.title, Icons.Outlined.Train)
                    Spacer(Modifier.weight(1f))
                    Text(
                        t.localDate?.format(LONG_DATE)?.replaceFirstChar { it.titlecase(Locale.FRENCH) } ?: "",
                        fontSize = 13.sp, color = c.texteSecondaire,
                    )
                }
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(Ticket.formatTime(t.depTime), fontSize = 32.sp, fontWeight = FontWeight.Bold, color = c.texte)
                        Text(t.from, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = c.texte)
                    }
                    Column(
                        Modifier.padding(top = 12.dp, start = 6.dp, end = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = c.texteSecondaire)
                        t.duration?.let { Text(it.pretty(), fontSize = 12.sp, color = c.texteSecondaire) }
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(Ticket.formatTime(t.arrTime), fontSize = 32.sp, fontWeight = FontWeight.Bold, color = c.texte)
                        Text(t.to, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = c.texte, textAlign = TextAlign.End)
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.separateur))
                val cells = buildList {
                    if (t.coach.isNotBlank()) add("Voiture" to t.coach)
                    if (t.seat.isNotBlank()) add("Place" to t.seat)
                    if (t.travelClass.isNotBlank()) add("Classe" to t.travelClass)
                    if (t.passenger.isNotBlank()) add("Passager" to t.passenger)
                    if (t.reference.isNotBlank()) add("Référence" to t.reference)
                    if (t.price.isNotBlank()) add("Prix" to t.price)
                }
                cells.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { (l, v) -> InfoCell(l, v, Modifier.weight(1f)) }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            CarteTouchable(onClick = { onControl(t.id) }, interieur = PaddingValues(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(
                        Modifier.size(84.dp).clip(RoundedCornerShape(10.dp)).background(FondDuCode).padding(6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (codeBitmap != null) Image(codeBitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit, filterQuality = FilterQuality.None)
                        else Icon(Icons.Outlined.QrCode2, null, tint = c.texteAttenue, modifier = Modifier.size(40.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Afficher pour le contrôle", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.texte)
                        Text(
                            if (codeBitmap != null) "Code en plein écran, luminosité au maximum" else "Aucun code trouvé dans le PDF",
                            fontSize = 13.sp, color = c.texteSecondaire, lineHeight = 18.sp,
                        )
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.texteSecondaire)
                }
            }

            // Arrêts et temps réel : seulement si la source choisie est prête (sinon, section masquée).
            var realtime by remember(t.id) { mutableStateOf<io.github.auborddulit.tchou.net.RealtimeInfo?>(null) }
            val settings by ctx.app.settings.settings.collectAsStateWithLifecycle()
            val openData by ctx.app.trains.openDataStatus.collectAsStateWithLifecycle()
            val available = ctx.app.trains.available(settings, openData)
            if (available) {
                LaunchedEffect(t.id, settings.source, settings.apiKey, openData.ready) {
                    if (t.stops == null) runCatching { ctx.app.trains.ensureStops(t.id) }
                }
                val manualMode = settings.realtimeMode == RealtimeMode.MANUAL
                val lifecycle = LocalLifecycleOwner.current.lifecycle
                LaunchedEffect(t.id, settings.source, settings.apiKey, openData.ready, manualMode, lifecycle) {
                    // Automatique : rechargé toutes les 2 minutes tant que l'écran est visible (la position avance entre deux).
                    // Appli en arrière-plan : on arrête, pour ne rien télécharger sans que ce soit vu ;
                    // au retour, on recharge tout de suite (sauf si le dernier temps réel a moins de 2 minutes).
                    // Manuelle : rien n'est téléchargé ici ; on relit le dernier temps réel connu (actualisé ailleurs, peut-être).
                    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                        while (ctx.app.trains.realtimeUseful(t)) {
                            realtime = runCatching { ctx.app.trains.realtime(t) }.getOrNull() ?: realtime
                            kotlinx.coroutines.delay(if (manualMode) 30_000 else 120_000)
                        }
                    }
                }
                var refreshing by remember(t.id) { mutableStateOf(false) }
                val manual = if (manualMode && ctx.app.trains.realtimeUseful(t)) ManualRefresh(refreshing) {
                    refreshing = true
                    scope.launch {
                        val info = runCatching { ctx.app.trains.realtime(t, asked = true) }.getOrNull()
                        if (info != null) realtime = info
                        else Toast.makeText(ctx, "Temps réel indisponible (réseau ?)", Toast.LENGTH_SHORT).show()
                        refreshing = false
                    }
                } else null
                val stops = t.stops
                if (!stops.isNullOrEmpty()) {
                    StopsSection(t, stops, realtime, manual) { stationId, name ->
                        // Voyage à venir : on ouvre le tableau à l'heure du passage du train (si c'est plus tard qu'aujourd'hui).
                        val now = java.time.LocalDateTime.now(Ticket.ZONE)
                        val dep = t.departure?.minusMinutes(30)
                        onStation(stationId, name, dep?.takeIf { it.isAfter(now.plusHours(2)) })
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            val journey = remember(t, tickets) { journeyOf(t, tickets) }
            BoutonSecondaire(
                if (journey.size > 1) "Ajouter le voyage au calendrier" else "Ajouter au calendrier",
                onClick = { addToCalendar(ctx, journey) }, icone = Icons.Outlined.CalendarMonth,
            )
            // Padpermi : seulement s'il est installé, et selon le temps réel déjà en mémoire (rien de plus n'est téléchargé).
            var now by remember { mutableStateOf(java.time.LocalDateTime.now(Ticket.ZONE)) }
            LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(60_000); now = java.time.LocalDateTime.now(Ticket.ZONE) } }
            val homeLive by ctx.app.trains.live.collectAsStateWithLifecycle()
            val padpermiActions = remember(journey, now, realtime, homeLive) {
                if (!padpermiInstalled(ctx)) emptyList()
                else PadpermiLink.actions(journey, now) { leg ->
                    val info = if (leg.id == t.id) realtime ?: ctx.app.trains.knownRealtime(leg) else ctx.app.trains.knownRealtime(leg)
                    LiveTrip.of(leg, info)
                }
            }
            padpermiActions.forEach { a -> BoutonSecondaire(a.label, onClick = { openPadpermi(ctx, a.link) }) }
            if (padpermiActions.isNotEmpty()) {
                Text(
                    "Ouvre Padpermi avec la gare et l'heure seulement. Ton nom, ta référence et ton code ne quittent pas Tchou.",
                    fontSize = 13.sp, color = c.texteSecondaire, lineHeight = 18.sp,
                )
            }
            val hasPdf = remember(t.id, t.pdfFile) { repo.pdfFile(t) != null }
            if (hasPdf) {
                TextButton(onClick = { openPdf(ctx, t) }, modifier = Modifier.fillMaxWidth().height(44.dp)) {
                    Icon(Icons.Outlined.Description, null, Modifier.size(18.dp), tint = c.texteAccentDoux)
                    Spacer(Modifier.size(8.dp))
                    Text("Ouvrir le PDF d'origine", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.texteAccentDoux)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Check, null, Modifier.size(16.dp), tint = c.texteSecondaire)
                Spacer(Modifier.size(8.dp))
                Text("Enregistré sur le téléphone · disponible hors ligne", fontSize = 13.sp, color = c.texteSecondaire)
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Supprimer ce billet ?") },
            text = { Text("Le billet et son PDF seront effacés du téléphone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    // Il reste un autre passager sur ce train : on affiche son billet.
                    val other = travellersOf(t, tickets).firstOrNull { it.id != t.id }
                    scope.launch {
                        if (other != null) currentId = other.id
                        repo.delete(t.id)
                        if (other == null) onBack()
                    }
                }) { Text("Supprimer") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } },
        )
    }
}

private val CAL_DAY = DateTimeFormatter.ofPattern("EEEE d MMM", Locale.FRENCH)

/**
 * Un seul événement pour tout le voyage (correspondances comprises), comme le fichier
 * calendrier de SNCF Connect : titre « Départ → Arrivée », lieu = gare de départ,
 * et le détail de chaque train dans la description.
 */
private fun addToCalendar(ctx: Context, journey: List<Ticket>) {
    val first = journey.first()
    val last = journey.last()
    val start = first.departure?.atZone(Ticket.ZONE)?.toInstant()?.toEpochMilli()
    val end = last.arrival?.atZone(Ticket.ZONE)?.toInstant()?.toEpochMilli()
    val total = first.departure?.let { d -> last.arrival?.let { a -> java.time.Duration.between(d, a) } }

    val description = buildString {
        appendLine("Ton voyage")
        appendLine("${first.from} → ${last.to}")
        first.departure?.let { appendLine("Départ le ${it.format(CAL_DAY)}, ${Ticket.formatTime(first.depTime)}") }
        appendLine("Arrivée à ${Ticket.formatTime(last.arrTime)}")
        total?.let { if (!it.isNegative) appendLine("Durée : ${it.pretty()}") }
        appendLine()
        journey.forEachIndexed { i, leg ->
            if (i > 0) connectionWait(journey[i - 1], leg)?.let { appendLine("Correspondance à ${leg.from} : ${it.pretty()}") }
            appendLine("${leg.title} · ${Ticket.formatTime(leg.depTime)} ${leg.from} → ${Ticket.formatTime(leg.arrTime)} ${leg.to}")
            val seat = buildList {
                if (leg.coach.isNotBlank()) add("Voiture ${leg.coach}")
                if (leg.seat.isNotBlank()) add("Place ${leg.seat}")
                if (leg.coach.isBlank() && leg.seat.isBlank() && leg.travelClass.isNotBlank()) add("Classe ${leg.travelClass}")
            }
            if (seat.isNotEmpty()) appendLine("    " + seat.joinToString(" - "))
        }
        val refs = journey.map { it.reference }.filter { it.isNotBlank() }.distinct()
        if (refs.isNotEmpty()) {
            appendLine()
            append(if (refs.size > 1) "Références : " else "Référence : ")
            append(refs.joinToString(", "))
        }
    }.trim()

    val intent = Intent(Intent.ACTION_INSERT).apply {
        data = CalendarContract.Events.CONTENT_URI
        putExtra(CalendarContract.Events.TITLE, "${first.from} → ${last.to}")
        if (first.from.isNotBlank()) putExtra(CalendarContract.Events.EVENT_LOCATION, first.from)
        putExtra(CalendarContract.Events.DESCRIPTION, description)
        if (start != null) putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
        if (end != null) putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end)
        putExtra(CalendarContract.Events.EVENT_TIMEZONE, Ticket.ZONE.id)
        // Comme SNCF Connect : l'événement ne bloque pas l'agenda (« disponible »).
        putExtra(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_FREE)
    }
    try {
        ctx.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(ctx, "Aucune appli de calendrier trouvée.", Toast.LENGTH_LONG).show()
    }
}

private fun padpermiIntent(link: String) =
    Intent(Intent.ACTION_VIEW, android.net.Uri.parse(link)).setPackage(PadpermiLink.PACKAGE)

private fun padpermiInstalled(ctx: Context): Boolean =
    runCatching { padpermiIntent("padpermi://itineraire").resolveActivity(ctx.packageManager) != null }.getOrDefault(false)

/** Le lien ne va qu'à Padpermi ; si l'ouverture échoue, on ne fait rien. */
private fun openPadpermi(ctx: Context, link: String) {
    runCatching { ctx.startActivity(padpermiIntent(link)) }
}

private fun openPdf(ctx: Context, t: Ticket) {
    val file = ctx.app.tickets.pdfFile(t) ?: return
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/pdf")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        ctx.startActivity(Intent.createChooser(intent, "Ouvrir le billet avec…"))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(ctx, "Aucune appli pour lire les PDF.", Toast.LENGTH_LONG).show()
    }
}
