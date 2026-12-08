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
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.auborddulit.tchou.R
import io.github.auborddulit.tchou.data.groupByTrain
import io.github.auborddulit.tchou.data.travellerLabel
import io.github.auborddulit.tchou.app
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import io.github.auborddulit.tchou.ui.theme.Outfit
import androidx.compose.ui.text.style.TextOverflow
import io.github.auborddulit.tchou.data.Ticket
import io.github.auborddulit.tchou.data.TripHighlight
import io.github.auborddulit.tchou.data.connectionWait
import io.github.auborddulit.tchou.data.pretty
import io.github.auborddulit.tchou.ui.Pill
import io.github.auborddulit.tchou.ui.PrimaryButton
import io.github.auborddulit.tchou.ui.Segmented
import io.github.auborddulit.tchou.ui.TCard
import io.github.auborddulit.tchou.ui.theme.LocalTchou
import java.time.Duration
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private sealed interface TripRow {
    data class Day(val title: String, val subtitle: String) : TripRow
    data class Connection(val station: String, val wait: Duration) : TripRow
    /** Un train : un billet, ou ceux de plusieurs passagers qui voyagent ensemble. */
    data class Item(val tickets: List<Ticket>, val highlight: TripHighlight? = null) : TripRow
}

private val FR = Locale.FRENCH
private val DAY_FMT = DateTimeFormatter.ofPattern("EEEE d MMMM", FR)
private val DAY_FMT_YEAR = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", FR)

fun dayLabel(d: LocalDate?, today: LocalDate = LocalDate.now(Ticket.ZONE)): Pair<String, String> {
    if (d == null) return "Date inconnue" to ""
    val full = d.format(if (d.year == today.year) DAY_FMT else DAY_FMT_YEAR)
    return when (d) {
        today -> "Aujourd'hui" to full
        today.plusDays(1) -> "Demain" to full
        today.minusDays(1) -> "Hier" to full
        else -> full.replaceFirstChar { it.titlecase(FR) } to ""
    }
}

private fun buildRows(list: List<Ticket>, past: Boolean, now: LocalDateTime): List<TripRow> {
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
    val featured = if (past) null else TripHighlight.featured(groupByTrain(sorted), now)?.let { (i, h) -> groupByTrain(sorted)[i][0].id to h }
    val rows = mutableListOf<TripRow>()
    sorted.groupBy { it.localDate }.forEach { (day, tickets) ->
        val (t, s) = dayLabel(day)
        rows += TripRow.Day(t, s)
        groupByTrain(tickets.sortedWith(compareBy({ it.departure }, { it.createdAt }))).forEach { group ->
            group.firstNotNullOfOrNull { waits[it.id] }?.let { rows += TripRow.Connection(group[0].from, it) }
            rows += TripRow.Item(group, featured?.takeIf { it.first == group[0].id }?.second)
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
    val c = LocalTchou.current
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
            while (true) {
                now = LocalDateTime.now(Ticket.ZONE)
                delay(60_000)
            }
        }
    }
    val upcoming = remember(tickets, now) { tickets.filterNot { it.isPast(now) } }
    val past = remember(tickets, now) { tickets.filter { it.isPast(now) } }
    // Plusieurs passagers sur un même train comptent pour un voyage.
    val upcomingTrains = remember(upcoming) { groupByTrain(upcoming).size }
    val rows = remember(tickets, showPast, now) { buildRows(if (showPast) past else upcoming, showPast, now) }

    Column(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                // Noir sur fond clair, blanc sur fond sombre : l'icône prend la couleur du texte.
                Icon(painterResource(R.drawable.ic_tchou_trait), contentDescription = null, tint = c.text, modifier = Modifier.size(40.dp))
                Spacer(Modifier.width(10.dp))
                // « The French » fin et discret, « Tchou » gras en couleur d'accent (police Outfit, OFL).
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontFamily = Outfit, fontWeight = FontWeight.Light, color = c.muted)) { append("The French ") }
                        withStyle(SpanStyle(fontFamily = Outfit, fontWeight = FontWeight.Bold, color = c.accent)) { append("Tchou") }
                    },
                    fontSize = 25.sp, letterSpacing = (-0.2).sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { contentDescription = "The French Tchou" },
                )
            }
            IconButton(
                onClick = onSettings,
                modifier = Modifier.size(44.dp).clip(CircleShape).background(c.surface).border(1.dp, c.border, CircleShape),
            ) { Icon(Icons.Outlined.Settings, contentDescription = "Réglages", tint = c.text) }
        }

        // Gares favorites (seulement si une source d'horaires est prête).
        val settings by ctx.app.settings.settings.collectAsStateWithLifecycle()
        val openData by ctx.app.trains.openDataStatus.collectAsStateWithLifecycle()
        if (ctx.app.trains.available(settings, openData) && settings.favorites.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                settings.favorites.forEach { f ->
                    Row(
                        Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(c.surface)
                            .border(1.dp, c.border, RoundedCornerShape(20.dp))
                            .clickable(role = Role.Button) { onStation(f.id, f.name) }
                            .padding(start = 10.dp, end = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Filled.Star, null, Modifier.size(16.dp), tint = c.accent)
                        Text(f.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text, maxLines = 1)
                    }
                }
            }
        }

        Segmented(
            options = listOf(false to "À venir · ${upcomingTrains}", true to "Passés"),
            selected = showPast, onSelect = { showPast = it },
        )

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(top = 18.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            if (rows.isEmpty()) item {
                Text(
                    if (showPast) "Aucun voyage passé." else "Aucun voyage à venir.\nImporte le PDF de ton billet, reçu par mail, avec le bouton ci-dessous ou en le partageant vers Tchou.",
                    color = c.muted, fontSize = 15.sp, textAlign = TextAlign.Center, lineHeight = 22.sp,
                    modifier = Modifier.fillMaxWidth().padding(top = 48.dp, start = 12.dp, end = 12.dp),
                )
            }
            items(rows) { row ->
                when (row) {
                    is TripRow.Day -> Row(
                        Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Text(row.title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.text, modifier = Modifier.weight(1f))
                        if (row.subtitle.isNotEmpty()) Text(row.subtitle, fontSize = 14.sp, color = c.muted)
                    }
                    is TripRow.Connection -> Row(
                        Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Outlined.Schedule, null, Modifier.size(18.dp), tint = c.muted)
                        Text(
                            "Correspondance à ${row.station} · ${row.wait.pretty()}",
                            fontSize = 13.sp, color = c.muted,
                        )
                    }
                    is TripRow.Item -> Box(Modifier.padding(bottom = 4.dp)) { TripCard(row.tickets, row.highlight) { onOpen(row.tickets[0].id) } }
                }
            }
        }

        PrimaryButton("Importer des billets PDF", onClick = { picker.launch(arrayOf("application/pdf")) }, icon = Icons.Filled.Add)
        Text(
            "Un ou plusieurs PDF à la fois. Tu peux aussi les partager depuis ton appli mail vers Tchou.",
            fontSize = 13.sp, color = c.muted, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp),
        )
    }
}

/** Carte d'un train. [travellers] : le billet, ou ceux des passagers qui voyagent ensemble. */
@Composable
fun TripCard(travellers: List<Ticket>, highlight: TripHighlight? = null, onClick: () -> Unit) {
    val c = LocalTchou.current
    val t = travellers[0]
    fun details(x: Ticket) = buildList {
        if (x.coach.isNotBlank()) add("Voiture ${x.coach}")
        if (x.seat.isNotBlank()) add("Place ${x.seat}")
        if (x.coach.isBlank() && x.seat.isBlank() && x.travelClass.isNotBlank()) add("Classe ${x.travelClass}")
    }.joinToString(" · ")
    // L'étiquette fait partie de la carte : le lecteur d'écran la lit avec elle.
    TCard(onClick = onClick, accentBorder = highlight != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pill(t.title, icon = Icons.Outlined.Train)
            Spacer(Modifier.weight(1f))
            if (highlight != null) {
                Text(
                    highlight.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.onAccent,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(c.accent).padding(horizontal = 10.dp, vertical = 4.dp),
                )
            } else t.duration?.let { Text(it.pretty(), fontSize = 13.sp, color = c.muted) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StopLine(Ticket.formatTime(t.depTime), t.from.ifBlank { "Départ" }, filled = false)
            StopLine(Ticket.formatTime(t.arrTime), t.to.ifBlank { "Arrivée" }, filled = true)
        }
        if (travellers.size > 1) {
            // Une ligne par passager : nom, voiture et place.
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                travellers.forEachIndexed { i, x ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            travellerLabel(x, i), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        Text(details(x), fontSize = 13.sp, color = c.muted, maxLines = 1)
                    }
                }
            }
        } else {
            val line = details(t)
            if (line.isNotEmpty() || t.reference.isNotBlank()) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (line.isNotEmpty()) Text(line, fontSize = 13.sp, color = c.muted)
                    if (t.reference.isNotBlank()) Row {
                        Text("Réf. ", fontSize = 13.sp, color = c.muted)
                        Text(t.reference, fontSize = 13.sp, color = c.text, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun StopLine(time: String, station: String, filled: Boolean) {
    val c = LocalTchou.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(time, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.text, modifier = Modifier.width(62.dp))
        io.github.auborddulit.tchou.ui.Dot(10.dp, filled)
        Spacer(Modifier.width(12.dp))
        Text(station, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = c.text, lineHeight = 20.sp)
    }
}
