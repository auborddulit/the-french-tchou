package io.github.auborddulit.tchou.ui.screens

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.filled.Train
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import io.github.auborddulit.tchou.R
import io.github.auborddulit.tchou.data.TrainPosition
import io.github.auborddulit.tchou.data.TrainTimeline
import io.github.auborddulit.tchou.data.trainTimeline
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.auborddulit.tchou.data.RealtimeStatus
import io.github.auborddulit.tchou.data.Ticket
import io.github.auborddulit.tchou.data.TrainStop
import io.github.auborddulit.tchou.data.indexOfStation
import io.github.auborddulit.tchou.data.shown
import io.github.auborddulit.tchou.net.RealtimeInfo
import io.github.auborddulit.tchou.ui.ManualRefreshRow
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.Kit
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

private enum class Kind { ORIGIN, BOARD, RIDE, ALIGHT, TERMINUS }

private sealed interface StopItem {
    /** [index] : position de l'arrêt dans la liste complète des arrêts du train. */
    data class Stop(val stop: TrainStop, val kind: Kind, val index: Int) : StopItem
    /** Arrêts repliés, de [from] à [to] inclus. */
    data class Gap(val count: Int, val from: Int, val to: Int) : StopItem
}

/** Le trajet du voyageur en entier, plus l'origine et le terminus du train ; les autres arrêts sont résumés. */
private fun buildItems(t: Ticket, stops: List<TrainStop>): List<StopItem> {
    val i = stops.indexOfStation(t.from)
    val j = stops.indexOfStation(t.to, last = true)
    if (i < 0 || j <= i) return stops.mapIndexed { k, s -> StopItem.Stop(s, Kind.RIDE, k) }
    val out = mutableListOf<StopItem>()
    if (i > 0) {
        out += StopItem.Stop(stops[0], Kind.ORIGIN, 0)
        if (i > 1) out += StopItem.Gap(i - 1, 1, i - 1)
    }
    for (k in i..j) out += StopItem.Stop(stops[k], if (k == i) Kind.BOARD else if (k == j) Kind.ALIGHT else Kind.RIDE, k)
    if (j < stops.lastIndex) {
        if (j < stops.lastIndex - 1) out += StopItem.Gap(stops.lastIndex - j - 1, j + 1, stops.lastIndex - 1)
        out += StopItem.Stop(stops.last(), Kind.TERMINUS, stops.lastIndex)
    }
    return out
}

private fun hm(s: String): LocalTime? = Ticket.parseTime(s)

/** Actualisation manuelle du temps réel : appui sur « Actualiser » (null en automatique). */
class ManualRefresh(val refreshing: Boolean, val onRefresh: () -> Unit)

@Composable
fun StopsSection(
    t: Ticket,
    stops: List<TrainStop>,
    realtime: RealtimeInfo?,
    manual: ManualRefresh? = null,
    onStation: (id: String, name: String) -> Unit,
) {
    val ctx = LocalContext.current
    val c = Kit.couleurs
    var open by rememberSaveable(t.id) { mutableStateOf(true) }
    val items = buildItems(t, stops)

    // Position estimée du train, recalculée toutes les 30 secondes (sans réseau).
    var now by remember { mutableStateOf(LocalDateTime.now(Ticket.ZONE)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        // Seulement quand l'écran est visible ; au retour dans l'appli, la position est recalculée aussitôt.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = LocalDateTime.now(Ticket.ZONE)
                delay(30_000)
            }
        }
    }
    val timeline = remember(t, stops, realtime) { trainTimeline(t, stops, realtime) }
    val position = timeline?.positionAt(now)
    // Élément affiché (arrêt ou arrêts repliés) qui contient un arrêt donné.
    fun shownAt(k: Int): Int = items.indexOfFirst {
        (it is StopItem.Stop && it.index == k) || (it is StopItem.Gap && k in it.from..it.to)
    }
    val trainGap: Int? = when (position) {
        is TrainPosition.AtStop -> shownAt(position.index).takeIf { items.getOrNull(it) is StopItem.Gap }
        is TrainPosition.Between -> listOf(shownAt(position.from), shownAt(position.to)).firstOrNull { items.getOrNull(it) is StopItem.Gap }
        null -> null
    }
    // Haut et hauteur (px) de chaque ligne affichée, pour placer l'icône du train.
    val rowBounds = remember(items) { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val density = LocalDensity.current

    val rideCount = items.count { it is StopItem.Stop && it.kind in setOf(Kind.BOARD, Kind.RIDE, Kind.ALIGHT) }

    Carte(interieur = PaddingValues(0.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button) { open = !open }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Outlined.Timeline, null, tint = c.accent)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(R.string.stops_title), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.texte)
                Text(
                    pluralStringResource(R.plurals.stops_summary, rideCount, stops.first().name, stops.last().name, "$rideCount"),
                    fontSize = 13.sp, color = c.texteSecondaire,
                )
            }
            Icon(
                if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = stringResource(if (open) R.string.stops_collapse else R.string.stops_expand), tint = c.texteSecondaire,
            )
        }
        if (open) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                InfoBox(stringResource(R.string.stops_origin_label), if (stops.indexOfStation(t.from) == 0) stringResource(R.string.stops_origin_value, stops.first().name) else stops.first().name, Modifier.weight(1f))
                InfoBox(stringResource(R.string.stops_final), stops.last().name, Modifier.weight(1f))
            }
            if (realtime != null) RealtimeLine(t, realtime, stops.getOrNull(stops.indexOfStation(t.from))?.name ?: t.from, manual)
            else if (manual != null) ManualRefreshRow(null, manual.refreshing, manual.onRefresh)
            if (position != null && timeline != null) PositionLine(t, stops, timeline, position, now)
            Text(stringResource(R.string.stops_help), fontSize = 13.sp, color = c.texteSecondaire)
            Box {
                Column {
                    items.forEachIndexed { index, item ->
                        val prev = items.getOrNull(index - 1)
                        val next = items.getOrNull(index + 1)
                        val measure = Modifier.onGloballyPositioned {
                            rowBounds[index] = it.positionInParent().y to it.size.height.toFloat()
                        }
                        when (item) {
                            is StopItem.Gap -> GapRow(
                                item.count,
                                if (trainGap == index && position != null) ctx.trainInGap(position, stops) else null,
                                measure,
                            )
                            is StopItem.Stop -> StopRow(item, prev, next, realtime, onStation, measure)
                        }
                    }
                }
                // Icône du train : sur la gare où il est à quai, entre deux gares sans les cacher,
                // ou sur la ligne pointillée quand il est dans les arrêts repliés.
                val y: Float? = with(density) {
                    fun dotY(i: Int): Float? {
                        val (top, _) = rowBounds[i] ?: return null
                        val st = items[i] as? StopItem.Stop ?: return null
                        val mine = st.kind == Kind.BOARD || st.kind == Kind.ALIGHT
                        return top + (16.dp + (if (mine) 7.dp else 5.dp)).toPx()
                    }
                    when {
                        position == null -> null
                        trainGap != null -> rowBounds[trainGap]?.let { (top, h) -> top + h / 2 }
                        position is TrainPosition.AtStop -> dotY(shownAt(position.index))
                        position is TrainPosition.Between -> {
                            val a = dotY(shownAt(position.from))
                            val b = dotY(shownAt(position.to))
                            if (a == null || b == null) null else {
                                val pad = 16.dp.toPx()
                                if (b - a > 2 * pad) a + pad + position.fraction * (b - a - 2 * pad) else (a + b) / 2
                            }
                        }
                        else -> null
                    }
                }
                if (y != null) {
                    val half = with(density) { 8.dp.toPx() }
                    TrainMarker(
                        Modifier.offset { IntOffset((52.dp + 10.dp + 9.dp).roundToPx() - half.toInt(), (y - half).toInt()) }
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoBox(label: String, value: String, modifier: Modifier) {
    val c = Kit.couleurs
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(c.fond).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(label, fontSize = 12.sp, color = c.texteSecondaire)
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.texte)
    }
}

private fun Context.updatedAgo(at: LocalDateTime): String {
    val m = Duration.between(at, LocalDateTime.now(Ticket.ZONE)).toMinutes()
    return if (m < 1) getString(R.string.stops_updated_now) else getString(R.string.stops_updated_ago, "$m")
}

@Composable
private fun RealtimeLine(t: Ticket, rt: RealtimeInfo, boardName: String, manual: ManualRefresh?) {
    val c = Kit.couleurs
    val warn = c.erreur
    // Même lecture que la carte de l'accueil. [boardName] : la gare de montée telle que la nomme la liste des arrêts.
    val (text, bad) = when (val st = RealtimeStatus.of(rt, t.from, t.to, boardName)) {
        RealtimeStatus.Cancelled -> stringResource(R.string.stops_cancelled) to true
        RealtimeStatus.StopDeleted -> stringResource(R.string.stops_stop_cancelled, t.from) to true
        is RealtimeStatus.Delayed -> {
            // Seulement ce qui est en retard : « départ +5 min (16:07) · arrivée +12 min (17:58) ».
            val shown = st.shown(t, rt, boardName)
            listOfNotNull(
                shown.departure?.let { stringResource(R.string.stops_delayed, "${it.minutes}", Ticket.formatTime(it.time)) },
                shown.arrival?.let { d ->
                    if (d.time != null) stringResource(R.string.stops_delayed_arrival, "${d.minutes}", Ticket.formatTime(d.time))
                    else stringResource(R.string.stops_delayed_arrival_no_time, "${d.minutes}")
                },
            ).joinToString(" · ") to true
        }
        RealtimeStatus.Disrupted -> stringResource(R.string.stops_disrupted) to true
        RealtimeStatus.Unknown -> stringResource(R.string.stops_unknown) to false
        RealtimeStatus.OnTime -> stringResource(R.string.stops_on_time) to false
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(if (bad) warn else c.accent))
            Text(stringResource(R.string.stops_realtime), fontSize = 13.sp, color = c.texteSecondaire)
            Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (bad) warn else c.texte, modifier = Modifier.weight(1f, fill = false))
        }
        if (manual != null) ManualRefreshRow(rt.fetchedAt, manual.refreshing, manual.onRefresh)
        else Text(LocalContext.current.updatedAgo(rt.fetchedAt), fontSize = 12.sp, color = c.texteSecondaire)
        val why = listOfNotNull(rt.cause, rt.message).distinct().joinToString(" · ")
        if (bad && why.isNotBlank()) Text(why, fontSize = 13.sp, color = c.texte)
    }
}

@Composable
private fun GapRow(count: Int, trainLabel: String? = null, modifier: Modifier = Modifier) {
    val c = Kit.couleurs
    Row(modifier.fillMaxWidth().height(30.dp)) {
        Spacer(Modifier.width(52.dp + 10.dp))
        Canvas(Modifier.width(18.dp).fillMaxHeight()) {
            drawLine(
                c.separateur, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height),
                strokeWidth = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            trainLabel ?: pluralStringResource(R.plurals.stops_hidden, count, "$count"),
            fontSize = 13.sp,
            fontWeight = if (trainLabel != null) FontWeight.SemiBold else FontWeight.Normal,
            color = if (trainLabel != null) c.texte else c.texteSecondaire,
            modifier = Modifier.align(Alignment.CenterVertically),
        )
    }
}

@Composable
private fun StopRow(
    item: StopItem.Stop,
    prev: StopItem?,
    next: StopItem?,
    rt: RealtimeInfo?,
    onStation: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Kit.couleurs
    val warn = c.erreur
    val s = item.stop
    val mine = item.kind == Kind.BOARD || item.kind == Kind.ALIGHT
    val outside = item.kind == Kind.ORIGIN || item.kind == Kind.TERMINUS
    val planned = hm(if (item.kind == Kind.ALIGHT || item.kind == Kind.TERMINUS) s.arrival.ifBlank { s.departure } else s.departure.ifBlank { s.arrival })
    val upd = rt?.updateFor(s.name)
    val amended = upd?.let { if (item.kind == Kind.ALIGHT || item.kind == Kind.TERMINUS) it.newArrival ?: it.newDeparture else it.newDeparture ?: it.newArrival }
        ?.takeIf { it != planned }
    val deleted = upd?.deleted == true

    fun lineColor(onRide: Boolean) = if (onRide) c.accent else c.separateur
    val topOnRide = item.kind == Kind.RIDE || item.kind == Kind.ALIGHT
    val bottomOnRide = item.kind == Kind.BOARD || item.kind == Kind.RIDE
    val topColor = when {
        prev == null -> Color.Transparent
        prev is StopItem.Gap -> c.separateur
        else -> lineColor(topOnRide)
    }
    val bottomColor = when {
        next == null -> Color.Transparent
        next is StopItem.Gap -> c.separateur
        else -> lineColor(bottomOnRide)
    }
    val dot: Dp = if (mine) 14.dp else 10.dp
    val textColor = if (outside) c.texteAttenue else c.texte

    Row(
        modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 44.dp)
            .then(if (s.stationId.isNotBlank()) Modifier.clickable(role = Role.Button) { onStation(s.stationId, s.name) } else Modifier),
    ) {
        Column(Modifier.width(52.dp).padding(top = 12.dp)) {
            Text(
                Ticket.formatTime(planned), fontSize = 14.sp,
                fontWeight = if (mine) FontWeight.Bold else FontWeight.Medium,
                color = if (outside) c.texteAttenue else if (mine) c.texte else c.texteSecondaire,
                textDecoration = if (amended != null || deleted) TextDecoration.LineThrough else null,
            )
            if (amended != null && !deleted) Text(Ticket.formatTime(amended), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = warn)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.width(18.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(2.dp).height(16.dp).background(topColor))
            Box(
                Modifier.size(dot).clip(CircleShape)
                    .background(if (mine) c.accent else c.carte)
                    .border(2.dp, if (outside) c.separateur else c.accent, CircleShape)
            )
            Box(Modifier.width(2.dp).weight(1f).background(bottomColor))
        }
        Spacer(Modifier.width(10.dp))
        Row(
            Modifier.weight(1f).padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                s.name, fontSize = 15.sp, fontWeight = if (mine) FontWeight.Bold else FontWeight.Medium,
                color = if (deleted) warn else textColor,
                textDecoration = if (deleted) TextDecoration.LineThrough else null,
                modifier = Modifier.weight(1f),
            )
            val badge = when (item.kind) {
                Kind.BOARD -> stringResource(R.string.stops_board)
                Kind.ALIGHT -> stringResource(R.string.stops_alight)
                Kind.ORIGIN -> stringResource(R.string.stops_origin)
                Kind.TERMINUS -> stringResource(R.string.stops_terminus)
                Kind.RIDE -> null
            }
            if (badge != null) Text(
                badge, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                color = if (mine) c.texteAccentDoux else c.texteSecondaire,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (mine) c.accentDoux else c.fond)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
            if (s.stationId.isNotBlank()) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp), tint = c.texteSecondaire)
        }
    }
}

/** « Entre Narbonne et Béziers » ou « À l'arrêt à Sète ». */
private fun Context.trainWhere(p: TrainPosition, stops: List<TrainStop>): String = when (p) {
    is TrainPosition.AtStop -> getString(R.string.position_at_stop, stops[p.index].name)
    is TrainPosition.Between -> getString(R.string.position_between, stops[p.from].name, stops[p.to].name)
}

/** La même position en phrase, sur la ligne des arrêts repliés : « Le train est entre Narbonne et Béziers ». */
private fun Context.trainInGap(p: TrainPosition, stops: List<TrainStop>): String = when (p) {
    is TrainPosition.AtStop -> getString(R.string.position_train_at_stop, stops[p.index].name)
    is TrainPosition.Between -> getString(R.string.position_train_between, stops[p.from].name, stops[p.to].name)
}

/** « arrive à Sète dans 12 min », pour un train attendu à [station] à [to]. */
private fun Context.reaches(station: String, from: LocalDateTime, to: LocalDateTime): String {
    val m = Duration.between(from, to).toMinutes()
    return when {
        m < 1 -> getString(R.string.position_reaches_now, station)
        m < 60 -> getString(R.string.position_reaches_minutes, station, "$m")
        else -> getString(R.string.position_reaches_hours, station, "${m / 60}", "${m % 60}".padStart(2, '0'))
    }
}

/** Ligne de résumé : où est le train, et quand il arrive à ma gare. */
@Composable
private fun PositionLine(t: Ticket, stops: List<TrainStop>, tl: TrainTimeline, p: TrainPosition, now: LocalDateTime) {
    val ctx = LocalContext.current
    val c = Kit.couleurs
    val board = stops.indexOfStation(t.from)
    val alight = stops.indexOfStation(t.to, last = true)
    // Dernier arrêt déjà atteint (ou quitté) par le train.
    val reached = when (p) { is TrainPosition.AtStop -> p.index; is TrainPosition.Between -> p.from }
    val leaves = when (p) {
        is TrainPosition.AtStop -> p.leaves?.takeIf { it.isAfter(now) }?.let { ctx.getString(R.string.position_leaves, Ticket.formatTime(it.toLocalTime())) }
        is TrainPosition.Between -> null
    }
    val next = when {
        board >= 0 && reached < board -> ctx.reaches(stops[board].name, now, tl.passage(board))
        alight > board && board >= 0 && reached < alight -> ctx.getString(R.string.position_arrival, stops[alight].name, Ticket.formatTime(tl.passage(alight).toLocalTime()))
        else -> null
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(16.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Train, null, Modifier.size(11.dp), tint = c.surAccent)
        }
        Text(listOfNotNull(ctx.trainWhere(p, stops), leaves, next).joinToString(" · "), fontSize = 13.sp, color = c.texte, lineHeight = 18.sp)
    }
    Text(
        stringResource(R.string.position_estimated),
        fontSize = 12.sp, color = c.texteSecondaire,
    )
}

/** Petite icône de train posée sur la ligne, avec un halo clair qui laisse voir la ligne dessous. */
@Composable
private fun TrainMarker(modifier: Modifier) {
    val c = Kit.couleurs
    Box(
        modifier.size(16.dp)
            .drawBehind { drawCircle(c.accent.copy(alpha = 0.22f), radius = size.minDimension / 2 + 4.dp.toPx()) }
            .clip(CircleShape).background(c.accent),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Train, contentDescription = null, modifier = Modifier.size(11.dp), tint = c.surAccent)
    }
}
