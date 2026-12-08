package io.github.auborddulit.tchou.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.getValue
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
import io.github.auborddulit.tchou.data.Ticket
import io.github.auborddulit.tchou.data.TrainStop
import io.github.auborddulit.tchou.data.sameStation
import io.github.auborddulit.tchou.net.RealtimeInfo
import io.github.auborddulit.tchou.ui.TCard
import io.github.auborddulit.tchou.ui.theme.LocalTchou
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

private enum class Kind { ORIGIN, BOARD, RIDE, ALIGHT, TERMINUS }

private sealed interface StopItem {
    data class Stop(val stop: TrainStop, val kind: Kind) : StopItem
    data class Gap(val count: Int) : StopItem
}

/** Le trajet du voyageur en entier, plus l'origine et le terminus du train ; les autres arrêts sont résumés. */
private fun buildItems(t: Ticket, stops: List<TrainStop>): List<StopItem> {
    val i = stops.indexOfFirst { sameStation(it.name, t.from) }
    val j = stops.indexOfLast { sameStation(it.name, t.to) }
    if (i < 0 || j <= i) return stops.map { StopItem.Stop(it, Kind.RIDE) }
    val out = mutableListOf<StopItem>()
    if (i > 0) {
        out += StopItem.Stop(stops[0], Kind.ORIGIN)
        if (i > 1) out += StopItem.Gap(i - 1)
    }
    for (k in i..j) out += StopItem.Stop(stops[k], if (k == i) Kind.BOARD else if (k == j) Kind.ALIGHT else Kind.RIDE)
    if (j < stops.lastIndex) {
        if (j < stops.lastIndex - 1) out += StopItem.Gap(stops.lastIndex - j - 1)
        out += StopItem.Stop(stops.last(), Kind.TERMINUS)
    }
    return out
}

private fun hm(s: String): LocalTime? = Ticket.parseTime(s)

@Composable
fun StopsSection(
    t: Ticket,
    stops: List<TrainStop>,
    realtime: RealtimeInfo?,
    onStation: (id: String, name: String) -> Unit,
) {
    val c = LocalTchou.current
    var open by rememberSaveable(t.id) { mutableStateOf(true) }
    val items = buildItems(t, stops)
    val rideCount = items.count { it is StopItem.Stop && it.kind in setOf(Kind.BOARD, Kind.RIDE, Kind.ALIGHT) }

    TCard(padding = 0.dp, radius = 20.dp) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button) { open = !open }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Outlined.Timeline, null, tint = c.accent)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Arrêts du train", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                Text(
                    "${stops.first().name} → ${stops.last().name} · $rideCount arrêts sur ton trajet",
                    fontSize = 13.sp, color = c.muted,
                )
            }
            Icon(
                if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = if (open) "Replier" else "Déplier", tint = c.muted,
            )
        }
        if (open) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                InfoBox("Provenance", if (sameStation(stops.first().name, t.from)) "${stops.first().name} (origine)" else stops.first().name, Modifier.weight(1f))
                InfoBox("Destination finale", stops.last().name, Modifier.weight(1f))
            }
            if (realtime != null) RealtimeLine(t, realtime)
            Text("Touche une gare pour voir ses départs et arrivées.", fontSize = 13.sp, color = c.muted)
            Column {
                items.forEachIndexed { index, item ->
                    val prev = items.getOrNull(index - 1)
                    val next = items.getOrNull(index + 1)
                    when (item) {
                        is StopItem.Gap -> GapRow(item.count)
                        is StopItem.Stop -> StopRow(item, prev, next, realtime, onStation)
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoBox(label: String, value: String, modifier: Modifier) {
    val c = LocalTchou.current
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(c.bg).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(label, fontSize = 12.sp, color = c.muted)
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text)
    }
}

private fun minutesAgo(at: LocalDateTime): String {
    val m = Duration.between(at, LocalDateTime.now()).toMinutes()
    return if (m < 1) "à l'instant" else "il y a $m min"
}

@Composable
private fun RealtimeLine(t: Ticket, rt: RealtimeInfo) {
    val c = LocalTchou.current
    val warn = if (c.dark) Color(0xFFFFB68A) else Color(0xFFB4530F)
    val board = rt.updateFor(t.from)
    val delay = board?.let { u ->
        val base = u.baseDeparture ?: return@let null
        val now = u.newDeparture ?: return@let null
        Duration.between(base, now).toMinutes().takeIf { it > 0 }
    }
    val (text, bad) = when {
        rt.cancelled -> "train supprimé" to true
        board?.deleted == true -> "arrêt supprimé à ${t.from}" to true
        delay != null -> "départ +$delay min (${Ticket.formatTime(board?.newDeparture)})" to true
        rt.disrupted -> "perturbation signalée" to true
        !rt.known -> "aucun retard signalé" to false
        else -> "à l'heure" to false
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(if (bad) warn else c.accent))
            Text("Temps réel : ", fontSize = 13.sp, color = c.muted)
            Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (bad) warn else c.text, modifier = Modifier.weight(1f, fill = false))
        }
        Text("Mis à jour ${minutesAgo(rt.fetchedAt)}", fontSize = 12.sp, color = c.muted)
        val why = listOfNotNull(rt.cause, rt.message).distinct().joinToString(" · ")
        if (bad && why.isNotBlank()) Text(why, fontSize = 13.sp, color = c.text)
    }
}

@Composable
private fun GapRow(count: Int) {
    val c = LocalTchou.current
    Row(Modifier.fillMaxWidth().height(30.dp)) {
        Spacer(Modifier.width(52.dp + 10.dp))
        Canvas(Modifier.width(18.dp).fillMaxHeight()) {
            drawLine(
                c.border, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height),
                strokeWidth = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            if (count > 1) "$count autres arrêts" else "1 autre arrêt",
            fontSize = 13.sp, color = c.muted, modifier = Modifier.align(Alignment.CenterVertically),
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
) {
    val c = LocalTchou.current
    val warn = if (c.dark) Color(0xFFFFB68A) else Color(0xFFB4530F)
    val s = item.stop
    val mine = item.kind == Kind.BOARD || item.kind == Kind.ALIGHT
    val outside = item.kind == Kind.ORIGIN || item.kind == Kind.TERMINUS
    val planned = hm(if (item.kind == Kind.ALIGHT || item.kind == Kind.TERMINUS) s.arrival.ifBlank { s.departure } else s.departure.ifBlank { s.arrival })
    val upd = rt?.updateFor(s.name)
    val amended = upd?.let { if (item.kind == Kind.ALIGHT || item.kind == Kind.TERMINUS) it.newArrival ?: it.newDeparture else it.newDeparture ?: it.newArrival }
        ?.takeIf { it != planned }
    val deleted = upd?.deleted == true

    fun lineColor(onRide: Boolean) = if (onRide) c.accent else c.border
    val topOnRide = item.kind == Kind.RIDE || item.kind == Kind.ALIGHT
    val bottomOnRide = item.kind == Kind.BOARD || item.kind == Kind.RIDE
    val topColor = when {
        prev == null -> Color.Transparent
        prev is StopItem.Gap -> c.border
        else -> lineColor(topOnRide)
    }
    val bottomColor = when {
        next == null -> Color.Transparent
        next is StopItem.Gap -> c.border
        else -> lineColor(bottomOnRide)
    }
    val dot: Dp = if (mine) 14.dp else 10.dp
    val textColor = if (outside) c.faded else c.text

    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 44.dp)
            .then(if (s.stationId.isNotBlank()) Modifier.clickable(role = Role.Button) { onStation(s.stationId, s.name) } else Modifier),
    ) {
        Column(Modifier.width(52.dp).padding(top = 12.dp)) {
            Text(
                Ticket.formatTime(planned), fontSize = 14.sp,
                fontWeight = if (mine) FontWeight.Bold else FontWeight.Medium,
                color = if (outside) c.faded else if (mine) c.text else c.muted,
                textDecoration = if (amended != null || deleted) TextDecoration.LineThrough else null,
            )
            if (amended != null && !deleted) Text(Ticket.formatTime(amended), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = warn)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.width(18.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(2.dp).height(16.dp).background(topColor))
            Box(
                Modifier.size(dot).clip(CircleShape)
                    .background(if (mine) c.accent else c.surface)
                    .border(2.dp, if (outside) c.border else c.accent, CircleShape)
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
                Kind.BOARD -> "Montée"; Kind.ALIGHT -> "Descente"; Kind.ORIGIN -> "Origine"; Kind.TERMINUS -> "Terminus"; else -> null
            }
            if (badge != null) Text(
                badge, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                color = if (mine) c.accentText else c.muted,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (mine) c.accentSoft else c.bg)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
            if (s.stationId.isNotBlank()) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp), tint = c.muted)
        }
    }
}
