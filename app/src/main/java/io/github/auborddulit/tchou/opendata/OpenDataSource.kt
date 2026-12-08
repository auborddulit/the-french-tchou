package io.github.auborddulit.tchou.opendata

import io.github.auborddulit.tchou.data.Ticket
import io.github.auborddulit.tchou.data.sameStation
import io.github.auborddulit.tchou.net.BoardRow
import io.github.auborddulit.tchou.net.RealtimeInfo
import io.github.auborddulit.tchou.net.RunStop
import io.github.auborddulit.tchou.net.StationHit
import io.github.auborddulit.tchou.net.StopUpdate
import io.github.auborddulit.tchou.net.TrainSource
import io.github.auborddulit.tchou.pdf.TicketParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Source « open data » : horaires prévus lus dans la base GTFS du téléphone (hors ligne),
 * temps réel lu dans le flux GTFS-RT public de la SNCF (~1 Mo, sans clé).
 * Les gares ont pour identifiant « uic:87784009 ».
 */
class OpenDataSource(private val store: GtfsStore) : TrainSource {

    companion object {
        const val PREFIX = "uic:"
        private val YMD = DateTimeFormatter.BASIC_ISO_DATE

        /** Noms des horaires open data parfois en capitales (« FIGUERES-VILAFANT ») : on les adoucit. */
        fun pretty(name: String): String {
            // « Paris Gare de Lyon Hall 1 - 2 » → « Paris Gare de Lyon »
            val n = name.replace(Regex("""\s+Hall\s.*$""", RegexOption.IGNORE_CASE), "").trim()
            return if (n.any { it.isLowerCase() }) n else TicketParser.prettyStation(n)
        }

        /** Comparaison de gares un peu plus souple : « Paris Gare de Lyon » = « Paris Gare de Lyon Hall 1 & 2 ». */
        fun looseSame(a: String, b: String): Boolean {
            if (sameStation(a, b)) return true
            fun n(s: String) = TicketParser.fold(s).replace(Regex("""\bsaint\b"""), "st").replace(Regex("""[^a-z0-9]"""), "")
            val x = n(a); val y = n(b)
            return x.length >= 5 && y.length >= 5 && (x.startsWith(y) || y.startsWith(x))
        }
    }

    val ready: Boolean get() = store.isReady

    // ------------------------------------------------------------------ temps réel (gardé 2 minutes)

    private val rtLock = Mutex()
    private var rtCache: Map<String, RtTrip> = emptyMap()
    private var rtAt = 0L

    private suspend fun realtimeFeed(): Map<String, RtTrip> = rtLock.withLock {
        if (System.currentTimeMillis() - rtAt > 120_000) {
            rtCache = GtfsRealtime.fetch().values.associateBy { "${it.tripId}|${it.startDate}" }
            rtAt = System.currentTimeMillis()
        }
        rtCache
    }

    private fun rtFor(feed: Map<String, RtTrip>, tripId: String, number: String, serviceDate: LocalDate): RtTrip? {
        val day = serviceDate.format(YMD)
        feed["$tripId|$day"]?.let { return it }
        // Repli : même numéro de train, même jour (trajets ajoutés ou renumérotés dans le flux).
        return feed.values.firstOrNull { it.startDate == day && Regex("""^OCESN(\d+)""").find(it.tripId)?.groupValues?.get(1) == number }
    }

    private fun localTime(epoch: Long): LocalTime = Instant.ofEpochSecond(epoch).atZone(Ticket.ZONE).toLocalTime()

    /** Retard (secondes) et suppression de chaque arrêt, avec propagation du dernier retard connu. */
    private class StopRt(val arrDelay: Int?, val depDelay: Int?, val arr: LocalTime?, val dep: LocalTime?, val skipped: Boolean)

    private fun applyRt(stops: List<GtfsStop>, rt: RtTrip): List<StopRt?> {
        val byUic = rt.stops.associateBy { GtfsStore.uicOf(it.stopId.orEmpty()) }
        var lastDelay: Int? = null
        return stops.map { s ->
            val u = byUic[s.uic]
            if (u != null) {
                val ad = u.arrivalDelay ?: u.departureDelay ?: lastDelay
                val dd = u.departureDelay ?: u.arrivalDelay ?: lastDelay
                lastDelay = dd ?: lastDelay
                StopRt(
                    ad, dd,
                    u.arrivalTime?.let { localTime(it) } ?: ad?.let { GtfsStore.timeOf(s.arrival + it) },
                    u.departureTime?.let { localTime(it) } ?: dd?.let { GtfsStore.timeOf(s.departure + it) },
                    u.skipped,
                )
            } else lastDelay?.let { d -> StopRt(d, d, GtfsStore.timeOf(s.arrival + d), GtfsStore.timeOf(s.departure + d), false) }
        }
    }

    // ------------------------------------------------------------------ TrainSource

    override suspend fun trainStops(number: String, date: LocalDate, from: String, to: String, departure: LocalTime?): List<RunStop>? =
        withContext(Dispatchers.IO) {
            val trip = store.findTrip(number, date, from, to, ::looseSame) ?: return@withContext null
            trip.stops.mapIndexed { i, s ->
                RunStop(
                    name = pretty(s.name),
                    stationId = PREFIX + s.uic,
                    arrival = if (i == 0) null else GtfsStore.timeOf(s.arrival),
                    departure = if (i == trip.stops.lastIndex) null else GtfsStore.timeOf(s.departure),
                )
            }
        }

    override suspend fun realtime(number: String, date: LocalDate, from: String, to: String, departure: LocalTime?): RealtimeInfo? {
        val trip = withContext(Dispatchers.IO) { store.findTrip(number, date, from, to, ::looseSame) } ?: return null
        val rt = rtFor(realtimeFeed(), trip.tripId, number, trip.serviceDate)
            // Le flux ne contient que les trains de l'heure qui vient ou en route : rien à dire de plus.
            ?: return RealtimeInfo(disrupted = false, cancelled = false, message = null, cause = null, stops = emptyList(), known = false)
        val per = applyRt(trip.stops, rt)
        val updates = trip.stops.mapIndexedNotNull { i, s ->
            val r = per[i] ?: return@mapIndexedNotNull null
            val baseArr = GtfsStore.timeOf(s.arrival)
            val baseDep = GtfsStore.timeOf(s.departure)
            if (!r.skipped && !rt.canceled && r.arr == baseArr && r.dep == baseDep) return@mapIndexedNotNull null
            StopUpdate(pretty(s.name), PREFIX + s.uic, baseArr, baseDep, r.arr, r.dep, deleted = r.skipped || rt.canceled)
        }
        val disrupted = rt.canceled || updates.isNotEmpty()
        return RealtimeInfo(disrupted, rt.canceled, null, null, updates, known = true)
    }

    override suspend fun board(stationId: String, arrivals: Boolean, from: LocalDateTime, count: Int): List<BoardRow> {
        val uic = stationId.removePrefix(PREFIX)
        val passages = withContext(Dispatchers.IO) { store.passages(uic, arrivals, from, hours = 4, limit = count) }
        // Le temps réel est un plus : sans réseau, on affiche les horaires prévus.
        val feed = runCatching { realtimeFeed() }.getOrDefault(emptyMap())
        return withContext(Dispatchers.IO) {
            passages.map { p ->
                val planned = p.serviceDate.atStartOfDay().plusSeconds(p.seconds.toLong())
                val rt = rtFor(feed, p.tripId, p.number, p.serviceDate)
                var expected = planned
                var cancelled = rt?.canceled == true
                if (rt != null && !cancelled) {
                    val stops = store.stopsOf(p.tid)
                    val i = stops.indexOfFirst { it.uic == uic }
                    if (i >= 0) {
                        val r = applyRt(stops, rt)[i]
                        if (r != null) {
                            cancelled = r.skipped
                            val delay = if (arrivals) r.arrDelay ?: r.depDelay else r.depDelay ?: r.arrDelay
                            if (delay != null) expected = planned.plusSeconds(delay.toLong())
                        }
                    }
                }
                BoardRow(
                    planned = planned, expected = expected, cancelled = cancelled,
                    mode = p.mode, number = p.number, place = pretty(p.place),
                    platform = "", vehicleJourneyId = p.tripId,
                )
            }
        }
    }

    override suspend fun searchStation(name: String): List<StationHit> = withContext(Dispatchers.IO) {
        store.searchStations(name).map { (uic, n) -> StationHit(PREFIX + uic, pretty(n)) }
    }
}
