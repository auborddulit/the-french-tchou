package io.github.auborddulit.tchou.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Star
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import android.content.Context
import kotlinx.coroutines.launch
import io.github.auborddulit.tchou.data.RealtimeMode
import io.github.auborddulit.tchou.ui.ManualRefreshRow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import io.github.auborddulit.tchou.ui.EcartBandeauBouton
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.auborddulit.tchou.R
import io.github.auborddulit.tchou.data.groupByTrain
import io.github.auborddulit.tchou.app
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import io.github.auborddulit.tchou.data.LiveTrip
import io.github.auborddulit.tchou.data.RealtimeStatus
import io.github.auborddulit.tchou.data.Ticket
import io.github.auborddulit.tchou.data.TripHighlight
import io.github.auborddulit.tchou.data.isPast
import androidx.compose.ui.text.style.TextDecoration
import io.github.auborddulit.tchou.data.connectionWait
import io.github.auborddulit.tchou.data.pretty
import io.github.auborddulit.kit.BoutonFlottant
import io.github.auborddulit.kit.EnTeteAccueil
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.Selecteur
import io.github.auborddulit.tchou.ui.CarteTouchable
import io.github.auborddulit.tchou.ui.Contour
import io.github.auborddulit.tchou.ui.PastilleIcone
import io.github.auborddulit.tchou.ui.dateFormat
import io.github.auborddulit.tchou.ui.seatDetails
import io.github.auborddulit.tchou.ui.text
import io.github.auborddulit.tchou.ui.textLocale
import io.github.auborddulit.tchou.ui.travellerLabel
import java.time.Duration
import java.time.LocalDate

private sealed interface TripRow {
    /** Titre d'une journée ; null : billets sans date. */
    data class Day(val date: LocalDate?) : TripRow
    data class Connection(val station: String, val wait: Duration) : TripRow
    /** Un train : un billet, ou ceux de plusieurs passagers qui voyagent ensemble. */
    data class Item(val tickets: List<Ticket>, val highlight: TripHighlight? = null, val live: LiveTrip? = null) : TripRow
}

/** Titre d'une journée et sa date : « Aujourd'hui » et « jeudi 17 décembre », ou « Samedi 19 décembre » seul. */
private fun Context.dayLabel(d: LocalDate?, today: LocalDate): Pair<String, String> {
    if (d == null) return getString(R.string.trips_no_date) to ""
    val full = d.format(dateFormat(if (d.year == today.year) "EEEE d MMMM" else "EEEE d MMMM yyyy"))
    return when (d) {
        today -> getString(R.string.trips_today) to full
        today.plusDays(1) -> getString(R.string.trips_tomorrow) to full
        today.minusDays(1) -> getString(R.string.trips_yesterday) to full
        else -> full.replaceFirstChar { it.titlecase(textLocale) } to ""
    }
}

private fun buildRows(list: List<Ticket>, past: Boolean, now: LocalDateTime, lives: Map<String, LiveTrip>): List<TripRow> {
    val chrono = list.sortedWith(compareBy<Ticket>({ it.departure ?: LocalDateTime.MAX }, { it.createdAt }))
    // Attente avant chaque billet qui suit une correspondance, y compris quand elle passe minuit
    // (dans « Passés », affichés du plus récent au plus ancien, seulement dans la même journée).
    val waits = HashMap<String, Duration>()
    for (i in 1 until chrono.size) {
        val wait = connectionWait(chrono[i - 1], chrono[i]) ?: continue
        if (!past || chrono[i - 1].localDate == chrono[i].localDate) waits[chrono[i].id] = wait
    }
    val sorted = if (past) chrono.reversed() else chrono
    // Un seul train mis en avant, jamais dans « Passés ».
    val featured = if (past) null else TripHighlight.featured(groupByTrain(sorted), now) { lives[it.id] }?.let { (i, h) -> groupByTrain(sorted)[i][0].id to h }
    val rows = mutableListOf<TripRow>()
    sorted.groupBy { it.localDate }.forEach { (day, tickets) ->
        rows += TripRow.Day(day)
        groupByTrain(tickets.sortedWith(compareBy({ it.departure }, { it.createdAt }))).forEach { group ->
            group.firstNotNullOfOrNull { waits[it.id] }?.let { rows += TripRow.Connection(group[0].from, it) }
            rows += TripRow.Item(group, featured?.takeIf { it.first == group[0].id }?.second, lives[group[0].id])
        }
    }
    return rows
}

@Composable
fun TripsScreen(
    onOpen: (String) -> Unit,
    onImport: () -> Unit,
    onSettings: () -> Unit,
    onStation: (id: String, name: String) -> Unit,
) {
    val ctx = LocalContext.current
    val c = Kit.couleurs
    val tickets by ctx.app.tickets.tickets.collectAsStateWithLifecycle()
    var showPast by rememberSaveable { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            ctx.app.importSession.start(uris)
            onImport()
        }
    }

    // L'heure avance : un voyage terminé passe dans « Passés » (et « Demain » devient « Aujourd'hui »)
    // sans attendre que la liste change. Seulement quand l'écran est visible.
    var now by remember { mutableStateOf(LocalDateTime.now(Ticket.ZONE)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var refresh: Job? = null
            while (true) {
                now = LocalDateTime.now(Ticket.ZONE)
                // Le jour d'un voyage seulement ; le cache de 2 minutes est celui de l'écran du billet.
                // En actualisation manuelle, rien n'est téléchargé : le dernier temps réel connu est relu.
                // L'actualisation part dans sa propre coroutine : une requête lente ne retarde pas l'horloge.
                if (refresh?.isActive != true) {
                    val at = now
                    refresh = launch { ctx.app.trains.refreshHome(ctx.app.tickets.tickets.value, at) }
                }
                delay(60_000)
            }
        }
    }
    val liveInfo by ctx.app.trains.live.collectAsStateWithLifecycle()
    val settings by ctx.app.settings.settings.collectAsStateWithLifecycle()
    // Recalculé quand l'heure avance : sans réseau, un retard de plus de 10 minutes disparaît (actualisation automatique).
    val manualMode = settings.realtimeMode == RealtimeMode.MANUAL
    val lives = remember(tickets, liveInfo, now, manualMode) { LiveTrip.shown(tickets, liveInfo, now, manualMode) }
    // Pour savoir si un train en retard est passé, on garde l'information même ancienne.
    val lastKnown = remember(tickets, liveInfo, now) {
        tickets.mapNotNull { t -> LiveTrip.of(t, liveInfo[t.id], now, maxAge = null)?.let { t.id to it } }.toMap()
    }
    // Un train en retard reste « À venir » jusqu'à son arrivée réelle.
    val upcoming = remember(tickets, now, lastKnown) { tickets.filterNot { it.isPast(now, lastKnown[it.id]) } }
    val past = remember(tickets, now, lastKnown) { tickets.filter { it.isPast(now, lastKnown[it.id]) } }
    // Plusieurs passagers sur un même train comptent pour un voyage.
    val upcomingTrains = remember(upcoming) { groupByTrain(upcoming).size }
    val rows = remember(tickets, showPast, now, lives) {
        // Dans « Passés », aucune mention de temps réel, sauf « Supprimé ».
        buildRows(if (showPast) past else upcoming, showPast, now, if (showPast) lives.filterValues { it.cancelled } else lives)
    }

    val importLabel = stringResource(R.string.trips_import)
    Box(Modifier.fillMaxSize().background(c.fond).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            // En-tête du kit : l'icône au trait, « The French » fin et gris, « Tchou » gras en couleur d'accent (Outfit), la ⚙.
            EnTeteAccueil(
                icone = painterResource(R.drawable.ic_tchou_trait), debutNom = "The French ", finNom = "Tchou",
                onReglages = onSettings,
            )
            Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp)) {
                // Gares favorites (seulement si une source d'horaires est prête).
                val openData by ctx.app.trains.openDataStatus.collectAsStateWithLifecycle()
                if (ctx.app.trains.available(settings, openData) && settings.favorites.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        settings.favorites.forEach { f ->
                            Row(
                                Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(c.carte)
                                    .clickable(role = Role.Button) { onStation(f.id, f.name) }
                                    .padding(start = 10.dp, end = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Filled.Star, null, Modifier.size(16.dp), tint = c.accent)
                                Text(f.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.texte, maxLines = 1)
                            }
                        }
                    }
                }

                Selecteur(
                    options = listOf(false to stringResource(R.string.trips_upcoming, "$upcomingTrains"), true to stringResource(R.string.trips_past)),
                    choisi = showPast, onChoix = { showPast = it },
                )

                // Actualisation manuelle : une ligne au-dessus de la liste, seulement quand un train du jour
                // est dans sa fenêtre d'actualisation ; l'appui actualise tous ces trains.
                val homeTrains = remember(tickets, now, liveInfo) { ctx.app.trains.homeTrains(tickets, now) }
                if (!showPast && manualMode && ctx.app.trains.available(settings, openData) && homeTrains.isNotEmpty()) {
                    val scope = rememberCoroutineScope()
                    var refreshing by remember { mutableStateOf(false) }
                    // Heure du plus ancien temps réel affiché, pour ne pas faire croire les autres plus récents.
                    val at = homeTrains.mapNotNull { liveInfo[it.id]?.fetchedAt }.minOrNull()
                    ManualRefreshRow(
                        at = at, refreshing = refreshing,
                        onRefresh = {
                            refreshing = true
                            scope.launch {
                                val ok = ctx.app.trains.refreshHome(ctx.app.tickets.tickets.value, LocalDateTime.now(Ticket.ZONE), asked = true)
                                if (!ok) ctx.app.bandeaux.erreur(ctx.getString(R.string.realtime_unavailable))
                                refreshing = false
                            }
                        },
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }

                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    // En bas, la place du bouton flottant : le dernier billet peut remonter au-dessus de lui.
                    contentPadding = PaddingValues(top = 18.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    if (rows.isEmpty()) item {
                        Text(
                            stringResource(if (showPast) R.string.trips_none_past else R.string.trips_none_upcoming),
                            color = c.texteSecondaire, fontSize = 15.sp, textAlign = TextAlign.Center, lineHeight = 22.sp,
                            modifier = Modifier.fillMaxWidth().padding(top = 48.dp, start = 12.dp, end = 12.dp),
                        )
                    }
                    items(rows) { row ->
                        when (row) {
                            is TripRow.Day -> Row(
                                Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                val (title, subtitle) = ctx.dayLabel(row.date, now.toLocalDate())
                                Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.texte, modifier = Modifier.weight(1f))
                                if (subtitle.isNotEmpty()) Text(subtitle, fontSize = 14.sp, color = c.texteSecondaire)
                            }
                            is TripRow.Connection -> Row(
                                Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Outlined.Schedule, null, Modifier.size(18.dp), tint = c.texteSecondaire)
                                Text(
                                    stringResource(R.string.connection_at, row.station, row.wait.pretty()),
                                    fontSize = 13.sp, color = c.texteSecondaire,
                                )
                            }
                            is TripRow.Item -> Box(Modifier.padding(bottom = 4.dp)) { TripCard(row.tickets, row.highlight, row.live) { onOpen(row.tickets[0].id) } }
                        }
                    }
                }
            }
        }

        // Le bouton flottant du kit reste visible, dans les deux onglets ; la liste défile dessous.
        // Tant qu'un bandeau est affiché, il remonte au-dessus de lui, puis redescend.
        val bandeau by ctx.app.bandeaux.courant.collectAsStateWithLifecycle()
        val hauteurBandeau by ctx.app.bandeaux.hauteurPx.collectAsStateWithLifecycle()
        val hauteurBandeauDp = with(LocalDensity.current) { hauteurBandeau.toDp() }
        val remonte by animateDpAsState(if (bandeau != null) hauteurBandeauDp + EcartBandeauBouton else 0.dp, label = "bouton flottant")
        BoutonFlottant(
            importLabel,
            onClick = { picker.launch(arrayOf("application/pdf")) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 16.dp + remonte)
                // Le kit ne donne pas le nom du bouton au lecteur d'écran. Ligne à retirer quand il le
                // fera lui-même, sinon le mot serait lu deux fois.
                .semantics { contentDescription = importLabel },
        )
    }
}

/** Carte d'un train. [travellers] : le billet, ou ceux des passagers qui voyagent ensemble. */
@Composable
fun TripCard(travellers: List<Ticket>, highlight: TripHighlight? = null, live: LiveTrip? = null, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val c = Kit.couleurs
    val t = travellers[0]
    fun details(x: Ticket) = ctx.seatDetails(x).joinToString(" · ")
    // L'étiquette fait partie de la carte : le lecteur d'écran la lit avec elle.
    val cancelled = live?.cancelled == true
    // Retard chiffré : au départ, à l'arrivée ou aux deux, chacun sur sa ligne.
    val delayed = live?.status is RealtimeStatus.Delayed
    val disrupted = live?.status is RealtimeStatus.Disrupted
    // Contour seulement pour le train supprimé (erreur) et le trajet mis en avant (accent).
    val contour = when {
        cancelled -> Contour.ERREUR
        highlight != null -> Contour.ACCENT
        else -> Contour.AUCUN
    }
    CarteTouchable(onClick = onClick, contour = contour) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PastilleIcone(t.title, Icons.Outlined.Train)
            Spacer(Modifier.weight(1f))
            if (cancelled) {
                Text(
                    stringResource(if (live?.status is RealtimeStatus.StopDeleted) R.string.trip_stop_cancelled else R.string.trip_cancelled), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.fond,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(c.erreur).padding(horizontal = 10.dp, vertical = 4.dp),
                )
            } else if (highlight != null) {
                Text(
                    ctx.text(highlight), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.surAccent,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(c.accent).padding(horizontal = 10.dp, vertical = 4.dp),
                )
            } else t.duration?.let { Text(it.pretty(), fontSize = 13.sp, color = c.texteSecondaire) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val depPlanned = Ticket.formatTime(t.depTime)
            val arrPlanned = Ticket.formatTime(t.arrTime)
            val shifted = delayed || disrupted
            val depReal = if (shifted && live!!.departure != t.departure) live.departure.toLocalTime() else null
            val arrReal = if (shifted && live!!.arrival != t.arrival) live.arrival.toLocalTime() else null
            StopLine(
                depPlanned, t.from.ifBlank { stringResource(R.string.departure) }, filled = false,
                real = depReal?.let { Ticket.formatTime(it) }, struck = cancelled,
                note = when {
                    cancelled || live == null -> null
                    // « +N min » quand le départ est en retard ; « À l'heure » quand seule l'arrivée l'est.
                    live.departureDelay > 0 -> stringResource(R.string.delay_minutes, "${live.departureDelay}") to c.erreur
                    // Perturbation sans aucun retard chiffré : jamais « À l'heure ».
                    disrupted -> stringResource(R.string.trip_disrupted) to c.erreur
                    delayed || live.onTime -> stringResource(R.string.on_time) to c.texteAccentDoux
                    else -> null
                },
            )
            StopLine(
                arrPlanned, t.to.ifBlank { stringResource(R.string.arrival) }, filled = true,
                real = arrReal?.let { Ticket.formatTime(it) }, struck = cancelled,
                // Le retard à l'arrivée sur sa ligne ; rien quand l'arrivée est à l'heure (retard rattrapé).
                note = if (!cancelled && live != null && live.arrivalDelay > 0) stringResource(R.string.delay_minutes, "${live.arrivalDelay}") to c.erreur else null,
            )
        }
        if (travellers.size > 1) {
            // Une ligne par passager : nom, voiture et place.
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.separateur))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                travellers.forEachIndexed { i, x ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            ctx.travellerLabel(x, i), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.texte,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        Text(details(x), fontSize = 13.sp, color = c.texteSecondaire, maxLines = 1)
                    }
                }
            }
        } else {
            val line = details(t)
            if (line.isNotEmpty() || t.reference.isNotBlank()) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.separateur))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (line.isNotEmpty()) Text(line, fontSize = 13.sp, color = c.texteSecondaire)
                    if (t.reference.isNotBlank()) Row {
                        Text(stringResource(R.string.trip_ref), fontSize = 13.sp, color = c.texteSecondaire)
                        Text(t.reference, fontSize = 13.sp, color = c.texte, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun StopLine(
    time: String, station: String, filled: Boolean,
    /** Heure réelle quand elle diffère de [time] : [time] est alors petite et barrée au-dessus. */
    real: String? = null,
    /** Train supprimé : heure et gare barrées. */
    struck: Boolean = false,
    /** Mention à droite de la gare : « À l'heure », « +5 min » ou « Perturbation », avec sa couleur. */
    note: Pair<String, Color>? = null,
) {
    val c = Kit.couleurs
    val strike = if (struck) TextDecoration.LineThrough else null
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(62.dp)) {
            if (real != null) {
                Text(time, fontSize = 12.sp, color = c.texteSecondaire, textDecoration = TextDecoration.LineThrough, lineHeight = 14.sp)
                Text(real, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.erreur, lineHeight = 20.sp)
            } else {
                Text(time, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.texte, textDecoration = strike)
            }
        }
        io.github.auborddulit.tchou.ui.Dot(10.dp, filled)
        Spacer(Modifier.width(12.dp))
        Text(
            station, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = c.texte, lineHeight = 20.sp,
            textDecoration = strike, modifier = Modifier.weight(1f, fill = false),
        )
        if (note != null) {
            Spacer(Modifier.width(8.dp))
            Text(note.first, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = note.second, maxLines = 1)
        }
    }
}
