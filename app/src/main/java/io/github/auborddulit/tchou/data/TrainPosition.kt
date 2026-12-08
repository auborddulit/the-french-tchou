package io.github.auborddulit.tchou.data

import io.github.auborddulit.tchou.net.RealtimeInfo
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Position estimée d'un train : la SNCF ne publie pas de position GPS, on la déduit
 * des horaires (et des retards annoncés quand on en a).
 */
sealed interface TrainPosition {
    /** À quai à l'arrêt [index] ; repart à [leaves] (null au terminus). */
    data class AtStop(val index: Int, val leaves: LocalDateTime?) : TrainPosition
    /** Entre les arrêts [from] et [to] (indices dans la liste complète), [fraction] du trajet entre les deux. */
    data class Between(val from: Int, val to: Int, val fraction: Float) : TrainPosition
}

/** Heures prévues, corrigées des retards, de chaque arrêt du train. */
class TrainTimeline(
    val arrival: List<LocalDateTime>,
    val departure: List<LocalDateTime>,
    val skipped: List<Boolean>,
) {
    /** Où est le train à [now] ? null s'il n'est pas encore parti ou s'il est arrivé. */
    fun positionAt(now: LocalDateTime): TrainPosition? {
        val live = arrival.indices.filterNot { skipped[it] }
        if (live.size < 2) return null
        if (now.isBefore(departure[live.first()]) || now.isAfter(arrival[live.last()])) return null
        for ((n, k) in live.withIndex()) {
            if (!now.isBefore(arrival[k]) && !now.isAfter(departure[k])) {
                return TrainPosition.AtStop(k, if (n == live.lastIndex) null else departure[k])
            }
            val k2 = live.getOrNull(n + 1) ?: break
            if (now.isAfter(departure[k]) && now.isBefore(arrival[k2])) {
                val total = Duration.between(departure[k], arrival[k2]).seconds.coerceAtLeast(1)
                val done = Duration.between(departure[k], now).seconds
                return TrainPosition.Between(k, k2, (done.toFloat() / total).coerceIn(0f, 1f))
            }
        }
        return null
    }

    /** Heure de passage prévue (corrigée) à l'arrêt [k] : arrivée, ou départ à l'origine. */
    fun passage(k: Int): LocalDateTime = arrival[k]
}

/**
 * Construit les heures absolues des arrêts (en gérant le passage de minuit) à partir des
 * heures « HH:mm » enregistrées, de la date du billet et du temps réel s'il y en a.
 * Les retards se propagent aux arrêts suivants tant qu'aucune autre information ne les remplace.
 */
fun trainTimeline(t: Ticket, stops: List<TrainStop>, rt: RealtimeInfo?): TrainTimeline? {
    if (stops.size < 2 || rt?.cancelled == true) return null
    val anchor = t.departure ?: return null

    // Minutes depuis le début du parcours, toujours croissantes (minuit franchi = +1440).
    val base = arrayOfNulls<Pair<Long, Long>>(stops.size)
    var dayShift = 0L
    var last = -1L
    for ((k, s) in stops.withIndex()) {
        val a = Ticket.parseTime(s.arrival) ?: Ticket.parseTime(s.departure)
        val d = Ticket.parseTime(s.departure) ?: a
        if (a == null || d == null) continue
        fun minutes(x: LocalTime): Long {
            var m = x.toSecondOfDay() / 60 + dayShift
            if (last >= 0 && m < last) { dayShift += 1440; m += 1440 }
            last = m
            return m
        }
        val am = minutes(a)
        val dm = minutes(d)
        base[k] = am to dm
    }
    if (base.any { it == null }) return null

    // Ancre : le départ du billet à sa gare de montée (sinon, la première gare le jour du billet).
    val b = stops.indexOfFirst { sameStation(it.name, t.from) }
    val start: LocalDateTime = if (b >= 0) anchor.minusMinutes(base[b]!!.second)
    else anchor.toLocalDate().atStartOfDay()

    fun abs(m: Long) = start.plusMinutes(m)
    /** Heure temps réel (LocalTime) placée le jour le plus proche de l'heure prévue. */
    fun near(x: LocalTime, planned: LocalDateTime): LocalDateTime {
        val same = LocalDateTime.of(planned.toLocalDate(), x)
        return listOf(same.minusDays(1), same, same.plusDays(1)).minBy { Duration.between(it, planned).abs() }
    }

    val arr = ArrayList<LocalDateTime>(stops.size)
    val dep = ArrayList<LocalDateTime>(stops.size)
    val skipped = ArrayList<Boolean>(stops.size)
    var delay = Duration.ZERO
    for ((k, s) in stops.withIndex()) {
        val (am, dm) = base[k]!!
        val pa = abs(am)
        val pd = abs(dm)
        val u = rt?.updateFor(s.name)
        val ea = u?.newArrival?.let { near(it, pa) } ?: u?.newDeparture?.takeIf { k == 0 }?.let { near(it, pa) } ?: pa.plus(delay)
        val ed = u?.newDeparture?.let { near(it, pd) } ?: pd.plus(delay).coerceAtLeastTime(ea)
        if (u?.newDeparture != null || u?.newArrival != null) delay = Duration.between(pd, ed).takeIf { u.newDeparture != null }
            ?: Duration.between(pa, ea)
        arr += ea
        dep += if (ed.isBefore(ea)) ea else ed
        skipped += u?.deleted == true
    }
    return TrainTimeline(arr, dep, skipped)
}

private fun LocalDateTime.coerceAtLeastTime(min: LocalDateTime) = if (isBefore(min)) min else this
