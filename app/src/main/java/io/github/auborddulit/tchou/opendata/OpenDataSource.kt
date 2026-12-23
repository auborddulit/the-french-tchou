package io.github.auborddulit.tchou.opendata

import io.github.auborddulit.tchou.data.Ticket
import io.github.auborddulit.tchou.data.looseSameStation
import io.github.auborddulit.tchou.net.BoardRow
import io.github.auborddulit.tchou.net.FeedCache
import io.github.auborddulit.tchou.net.RtFetch
import io.github.auborddulit.tchou.net.RealtimeInfo
import io.github.auborddulit.tchou.net.RunStop
import io.github.auborddulit.tchou.net.StationHit
import io.github.auborddulit.tchou.net.StopUpdate
import io.github.auborddulit.tchou.net.TrainSource
import io.github.auborddulit.tchou.pdf.TicketParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Source « open data » : horaires prévus lus dans la base GTFS du téléphone (hors ligne),
 * temps réel lu dans le flux GTFS-RT public de la SNCF (~1 Mo, sans clé), gardé en mémoire
 * (voir [FeedCache] : 2 minutes en actualisation automatique, jusqu'au prochain appui en manuelle).
 * Les gares ont pour identifiant « uic:87784009 ».
 */
class OpenDataSource(
    private val store: GtfsStore,
    /** Reçoit le volume de chaque flux temps réel téléchargé. */
    private val onBytes: (Long) -> Unit = {},
) : TrainSource {

    companion object {
        const val PREFIX = "uic:"
        private val YMD = DateTimeFormatter.BASIC_ISO_DATE
        /** Numéro du train dans un trip_id du flux (« OCESN6201F… »). */
        private val TRIP_NUMBER = Regex("""^OCESN(\d+)""")

        /** Noms des horaires open data parfois en capitales (« FIGUERES-VILAFANT ») : on les adoucit. */
        fun pretty(name: String): String {
            // « Paris Gare de Lyon Hall 1 - 2 » → « Paris Gare de Lyon »
            val n = name.replace(Regex("""\s+Hall\s.*$""", RegexOption.IGNORE_CASE), "").trim()
            return if (n.any { it.isLowerCase() }) n else TicketParser.prettyStation(n)
        }

        /** Comparaison de gares un peu plus souple : « Paris Gare de Lyon » = « Paris Gare de Lyon Hall 1 & 2 ». */
        fun looseSame(a: String, b: String): Boolean = looseSameStation(a, b)

        private fun localTime(epoch: Long): LocalTime = Instant.ofEpochSecond(epoch).atZone(Ticket.ZONE).toLocalTime()

        /** Retard (secondes) et suppression de chaque arrêt, avec propagation du dernier retard connu. */
        internal class StopRt(val arrDelay: Int?, val depDelay: Int?, val arr: LocalTime?, val dep: LocalTime?, val skipped: Boolean)

        internal fun applyRt(stops: List<GtfsStop>, rt: RtTrip): List<StopRt?> {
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

        /**
         * Les arrêts de [stops] dont le temps réel [rt] change l'heure (ou qu'il supprime). Après un arrêt
         * modifié, les arrêts revenus à l'heure sont gardés aussi : un retard rattrapé se distingue ainsi
         * d'une heure inconnue, que les écrans estiment en reportant le dernier retard.
         * La liste est vide si rien ne change.
         */
        internal fun stopUpdates(stops: List<GtfsStop>, rt: RtTrip): List<StopUpdate> {
            val per = applyRt(stops, rt)
            var changedBefore = false
            return stops.mapIndexedNotNull { i, s ->
                val r = per[i] ?: return@mapIndexedNotNull null
                val baseArr = GtfsStore.timeOf(s.arrival)
                val baseDep = GtfsStore.timeOf(s.departure)
                val changed = r.skipped || rt.canceled || r.arr != baseArr || r.dep != baseDep
                if (!changed && !changedBefore) return@mapIndexedNotNull null
                if (changed) changedBefore = true
                StopUpdate(pretty(s.name), PREFIX + s.uic, baseArr, baseDep, r.arr, r.dep, deleted = r.skipped || rt.canceled)
            }
        }
    }

    // ------------------------------------------------------------------ temps réel (gardé en mémoire)

    /** Le flux, rangé une fois pour toutes : par trajet et jour, et par numéro de train et jour. */
    private class Feed(val byTrip: Map<String, RtTrip>, val byNumber: Map<String, RtTrip>)

    private val noFeed = Feed(emptyMap(), emptyMap())

    private val feed = FeedCache(download = {
        val trips = GtfsRealtime.fetch(onBytes)
        val byNumber = HashMap<String, RtTrip>()
        for (t in trips) {
            val number = TRIP_NUMBER.find(t.tripId)?.groupValues?.get(1) ?: continue
            byNumber.putIfAbsent("$number|${t.startDate}", t)
        }
        Feed(trips.associateBy { "${it.tripId}|${it.startDate}" }, byNumber)
    })

    /** Heure du dernier flux téléchargé (heure de Paris), null s'il n'y en a pas encore. */
    fun feedAt(): LocalDateTime? = feed.takenAt.takeIf { it > 0 }?.let { Instant.ofEpochMilli(it).atZone(Ticket.ZONE).toLocalDateTime() }

    private fun rtFor(feed: Feed, tripId: String, number: String, serviceDate: LocalDate): RtTrip? {
        val day = serviceDate.format(YMD)
        // Repli : même numéro de train, même jour (trajets ajoutés ou renumérotés dans le flux).
        return feed.byTrip["$tripId|$day"] ?: feed.byNumber["$number|$day"]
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

    override suspend fun realtime(number: String, date: LocalDate, from: String, to: String, departure: LocalTime?, fetch: RtFetch): RealtimeInfo? {
        val trip = withContext(Dispatchers.IO) { store.findTrip(number, date, from, to, ::looseSame) } ?: return null
        // Mode manuel sans flux téléchargé : rien à dire.
        val f = feed.get(fetch) ?: return null
        val at = feedAt() ?: LocalDateTime.now(Ticket.ZONE)
        val rt = rtFor(f, trip.tripId, number, trip.serviceDate)
            // Le flux ne contient que les trains de l'heure qui vient ou en route : rien à dire de plus.
            ?: return RealtimeInfo(disrupted = false, cancelled = false, message = null, cause = null, stops = emptyList(), known = false, fetchedAt = at)
        // Vide si rien ne change : la liste ne contient un arrêt à l'heure qu'après un arrêt modifié.
        val updates = stopUpdates(trip.stops, rt)
        val disrupted = rt.canceled || updates.isNotEmpty()
        return RealtimeInfo(disrupted, rt.canceled, null, null, updates, known = true, fetchedAt = at)
    }

    override suspend fun board(stationId: String, arrivals: Boolean, from: LocalDateTime, count: Int, fetch: RtFetch): List<BoardRow> {
        val uic = stationId.removePrefix(PREFIX)
        val passages = withContext(Dispatchers.IO) { store.passages(uic, arrivals, from, hours = 4, limit = count) }
        // Le temps réel est un plus : sans réseau, on affiche les horaires prévus (en mode manuel,
        // avec le dernier flux connu, dont l'écran donne l'heure).
        val feed = runCatching { this.feed.get(fetch) }.getOrElse { if (fetch == RtFetch.AUTO) null else this.feed.peek() } ?: noFeed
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
