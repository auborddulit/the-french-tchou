package io.github.auborddulit.tchou.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.auborddulit.tchou.R
import io.github.auborddulit.tchou.app
import io.github.auborddulit.tchou.data.FavoriteStation
import io.github.auborddulit.tchou.data.Ticket
import io.github.auborddulit.tchou.net.BoardRow
import io.github.auborddulit.kit.BoutonSecondaire
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.Selecteur
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import io.github.auborddulit.tchou.data.RealtimeMode
import io.github.auborddulit.tchou.data.Problem
import io.github.auborddulit.tchou.data.problem
import io.github.auborddulit.tchou.ui.ManualRefreshRow
import io.github.auborddulit.tchou.ui.modeLabel
import io.github.auborddulit.tchou.ui.text

/**
 * Tableau des départs et arrivées d'une gare (open data ou API SNCF, selon la gare et les réglages).
 * [from] : à partir de quand (par défaut maintenant).
 */
@Composable
fun StationScreen(stationId: String, stationName: String, from: LocalDateTime?, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val c = Kit.couleurs
    val settings by ctx.app.settings.settings.collectAsStateWithLifecycle()
    val tickets by ctx.app.tickets.tickets.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var arrivals by rememberSaveable { mutableStateOf(false) }
    var count by rememberSaveable { mutableIntStateOf(20) }
    var rows by remember { mutableStateOf<List<BoardRow>?>(null) }
    var error by remember { mutableStateOf<Problem?>(null) }
    var loading by remember { mutableStateOf(false) }
    var updatedAt by remember { mutableStateOf<LocalDateTime?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    /** Appui sur « Actualiser » en attente : en actualisation manuelle, seul cet appui télécharge le temps réel open data. */
    var asked by remember { mutableStateOf(false) }
    /** Heure du flux temps réel open data utilisé par le tableau (mode manuel). */
    var feedAt by remember { mutableStateOf<LocalDateTime?>(null) }
    val manual = settings.realtimeMode == RealtimeMode.MANUAL

    // Numéros de mes trains, pour les repérer dans le tableau.
    val myNumbers = remember(tickets) { tickets.filterNot { it.isPast() }.map { it.trainNumber }.filter { it.isNotBlank() }.toSet() }

    val openData = stationId.startsWith(io.github.auborddulit.tchou.opendata.OpenDataSource.PREFIX)
    val openDataStatus by ctx.app.trains.openDataStatus.collectAsStateWithLifecycle()

    LaunchedEffect(arrivals, count, reload, settings.source, settings.apiKey, openDataStatus.ready, manual) {
        loading = true
        error = null
        val ask = asked
        asked = false
        try {
            rows = ctx.app.trains.board(stationId, stationName, arrivals, from ?: LocalDateTime.now(Ticket.ZONE), count, asked = ask)
            updatedAt = LocalDateTime.now(Ticket.ZONE)
            feedAt = ctx.app.trains.openDataFeedAt()
        } catch (e: Exception) {
            error = when (e) {
                is java.net.UnknownHostException, is java.net.SocketTimeoutException, is java.net.ConnectException ->
                    Problem.BoardOffline
                else -> e.problem(Problem.BoardFailed)
            }
        } finally {
            loading = false
        }
    }

    val fav = settings.isFavorite(stationId)

    Column(Modifier.fillMaxSize().background(c.fond).statusBarsPadding().navigationBarsPadding()) {
        EnTeteSecondaire(stationName, onRetour = onBack) {
            IconButton(onClick = { asked = true; reload++ }) { Icon(Icons.Filled.Refresh, stringResource(R.string.refresh), tint = c.texte) }
            IconButton(
                onClick = { ctx.app.settings.toggleFavorite(FavoriteStation(stationId, stationName)) },
                modifier = Modifier.size(44.dp).clip(CircleShape).background(c.carte),
            ) {
                Icon(
                    if (fav) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = stringResource(if (fav) R.string.station_favorite_remove else R.string.station_favorite_add),
                    tint = if (fav) c.accent else c.texteSecondaire,
                )
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp)) {
            if (manual) {
                // Actualisation manuelle : open data, heure du dernier flux utilisé ; API, heure du chargement (l'ouverture charge).
                Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(if (error == null) c.accent else c.texteSecondaire))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(if (openData) R.string.station_open_data else R.string.station_live), fontSize = 12.sp, color = c.texteSecondaire)
                }
                ManualRefreshRow(
                    at = if (openData) feedAt else updatedAt,
                    refreshing = loading,
                    onRefresh = { asked = true; reload++ },
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            } else Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(if (error == null) c.accent else c.texteSecondaire))
                Spacer(Modifier.width(6.dp))
                Text(
                    when {
                        loading -> stringResource(R.string.station_loading)
                        updatedAt != null && openData -> stringResource(R.string.station_open_data_updated, Ticket.formatTime(updatedAt!!.toLocalTime()))
                        updatedAt != null -> stringResource(R.string.station_live_updated, Ticket.formatTime(updatedAt!!.toLocalTime()))
                        else -> stringResource(if (openData) R.string.station_open_data else R.string.station_live)
                    },
                    fontSize = 12.sp, color = c.texteSecondaire,
                )
            }

            Selecteur(
                options = listOf(false to stringResource(R.string.station_departures), true to stringResource(R.string.station_arrivals)),
                choisi = arrivals, onChoix = { arrivals = it; count = 20 },
            )

            Row(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.station_time), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.texteSecondaire, modifier = Modifier.width(58.dp))
                Text(stringResource(if (arrivals) R.string.station_from else R.string.station_to), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.texteSecondaire, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.station_platform), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.texteSecondaire, modifier = Modifier.width(48.dp), textAlign = TextAlign.Center)
            }

            val list = rows
            when {
                error != null && list == null -> Text(
                    ctx.text(error!!), color = c.texte, fontSize = 15.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                )
                list == null -> Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = c.accent)
                }
                list.isEmpty() -> Text(
                    stringResource(if (arrivals) R.string.station_no_arrivals else R.string.station_no_departures),
                    color = c.texteSecondaire, fontSize = 15.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                )
                else -> LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    items(list) { row -> BoardLine(row, mine = row.number in myNumbers) }
                    item {
                        BoutonSecondaire(
                            stringResource(R.string.station_more),
                            onClick = { scope.launch { count += 20 } },
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    item {
                        Text(
                            stringResource(if (openData) R.string.station_no_platforms else R.string.station_platform_help),
                            fontSize = 13.sp, color = c.texteSecondaire, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BoardLine(r: BoardRow, mine: Boolean) {
    val ctx = LocalContext.current
    val c = Kit.couleurs
    val warn = c.erreur
    val shape = RoundedCornerShape(16.dp)
    Row(
        // Carte grise sans bordure, comme celles du kit ; ton train garde son contour d'accent.
        Modifier.fillMaxWidth().clip(shape).background(c.carte)
            .then(if (mine) Modifier.border(2.dp, c.accent, shape) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.width(58.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                Ticket.formatTime(r.planned.toLocalTime()), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.texte,
                textDecoration = if (r.cancelled) TextDecoration.LineThrough else null,
            )
            val status = when {
                r.cancelled -> stringResource(R.string.station_cancelled)
                r.delayMinutes > 0 -> stringResource(R.string.delay_minutes, "${r.delayMinutes}")
                else -> stringResource(R.string.station_on_time)
            }
            Text(
                status, fontSize = 12.sp,
                fontWeight = if (r.cancelled || r.delayMinutes > 0) FontWeight.Bold else FontWeight.Normal,
                color = if (r.cancelled || r.delayMinutes > 0) warn else c.texteSecondaire,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(r.place.ifBlank { "—" }, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.texte, lineHeight = 20.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(listOf(ctx.modeLabel(r.mode), r.number).filter { it.isNotBlank() }.joinToString(" "), fontSize = 13.sp, color = c.texteSecondaire)
                if (mine) Text(
                    stringResource(R.string.station_my_train), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.texteAccentDoux,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(c.accentDoux).padding(horizontal = 8.dp, vertical = 1.dp),
                )
            }
        }
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, c.separateur, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(r.platform.ifBlank { "–" }, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = if (r.platform.isBlank()) c.texteSecondaire else c.texte)
        }
    }
}
