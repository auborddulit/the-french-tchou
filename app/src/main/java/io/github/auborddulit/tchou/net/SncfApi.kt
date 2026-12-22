package io.github.auborddulit.tchou.net

import io.github.auborddulit.tchou.data.Problem
import io.github.auborddulit.tchou.data.ProblemException
import io.github.auborddulit.tchou.data.sameStation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class ApiException(problem: Problem, val code: Int? = null) : ProblemException(problem)

/** Un arrêt d'un train tel que le renvoie la SNCF. */
data class RunStop(val name: String, val stationId: String, val arrival: LocalTime?, val departure: LocalTime?)

/** Mise à jour temps réel d'un arrêt. */
data class StopUpdate(
    val name: String,
    val stationId: String,
    val baseArrival: LocalTime?, val baseDeparture: LocalTime?,
    val newArrival: LocalTime?, val newDeparture: LocalTime?,
    /** « deleted » = arrêt supprimé. */
    val deleted: Boolean,
)

data class RealtimeInfo(
    /** Le train circule-t-il normalement ? (aucune perturbation signalée) */
    val disrupted: Boolean,
    val cancelled: Boolean,
    val message: String?,
    val cause: String?,
    val stops: List<StopUpdate>,
    /** false : la source n'a aucune information sur ce train (ni retard, ni « à l'heure »). */
    val known: Boolean = true,
    val fetchedAt: LocalDateTime = LocalDateTime.now(io.github.auborddulit.tchou.data.Ticket.ZONE),
) {
    fun updateFor(station: String): StopUpdate? = stops.firstOrNull { sameStation(it.name, station) }
}

data class BoardRow(
    val planned: LocalDateTime,
    val expected: LocalDateTime,
    val cancelled: Boolean,
    val mode: String,
    val number: String,
    /** Destination (départs) ou provenance (arrivées). */
    val place: String,
    val platform: String,
    val vehicleJourneyId: String?,
) {
    val delayMinutes: Long get() = java.time.Duration.between(planned, expected).toMinutes()
}

data class StationHit(val id: String, val name: String)

/**
 * Client minimal de l'API SNCF (Navitia) : https://api.sncf.com
 * La clé personnelle s'obtient gratuitement sur numerique.sncf.com.
 */
class SncfApi(
    private val token: String,
    /** Reçoit le volume de chaque réponse temps réel (retards, tableaux, provenances), pour le compteur. */
    private val onBytes: (Long) -> Unit = {},
) : TrainSource {

    companion object {
        private const val BASE = "https://api.sncf.com/v1/coverage/sncf/"
        private val DT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        fun parseDateTime(s: String?): LocalDateTime? = s?.let { runCatching { LocalDateTime.parse(it, DT) }.getOrNull() }
        fun parseTime(s: String?): LocalTime? {
            if (s == null || s.length < 4) return null
            val h = s.substring(0, 2).toIntOrNull() ?: return null
            val m = s.substring(2, 4).toIntOrNull() ?: return null
            return runCatching { LocalTime.of(h % 24, m) }.getOrNull()
        }

        /** « Paris - Gare de Lyon - Hall 1 & 2 (Paris) » → « Paris - Gare de Lyon - Hall 1 & 2 » */
        fun cleanName(s: String): String = s.replace(Regex("""\s*\([^)]*\)\s*$"""), "").trim()
    }

    // ------------------------------------------------------------------ outils JSON

    private fun JsonElement?.obj(): JsonObject? = this as? JsonObject
    private fun JsonObject.o(k: String): JsonObject? = this[k] as? JsonObject
    private fun JsonObject.s(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    private fun JsonObject.a(k: String): List<JsonObject> = (this[k] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** [counted] : réponse du temps réel, ajoutée au compteur. */
    private suspend fun get(path: String, params: Map<String, String> = emptyMap(), counted: Boolean = false): JsonObject = withContext(Dispatchers.IO) {
        val q = params.entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }
        val conn = URL(BASE + path + if (q.isEmpty()) "" else "?$q").openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 20_000
        // Authentification « basique » demandée par la SNCF : la clé comme identifiant, sans mot de passe.
        conn.setRequestProperty("Authorization", "Basic " + java.util.Base64.getEncoder().encodeToString("$token:".toByteArray()))
        conn.setRequestProperty("Accept", "application/json")
        Download.acceptGzip(conn)
        try {
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.let { Download.body(it, conn.contentEncoding) { n -> if (counted) onBytes(n) } }
                ?.toString(Charsets.UTF_8).orEmpty()
            when {
                code == 401 || code == 403 -> throw ApiException(Problem.KeyRefused, code)
                code == 429 -> throw ApiException(Problem.TooManyRequests, code)
                // Navitia répond 404 quand il n'y a « pas de résultat » (aucun départ, train inconnu…).
                code == 404 -> JsonObject(emptyMap())
                code !in 200..299 -> throw ApiException(Problem.SncfServer(code), code)
                else -> json.parseToJsonElement(body).obj() ?: JsonObject(emptyMap())
            }
        } finally {
            conn.disconnect()
        }
    }

    /** Vérifie que la clé est acceptée. */
    suspend fun check() {
        get("", emptyMap())
    }

    // ------------------------------------------------------------------ un train

    private fun parseStops(vj: JsonObject): List<RunStop> = vj.a("stop_times").map { st ->
        val sp = st.o("stop_point")
        val sa = sp?.o("stop_area")
        RunStop(
            name = cleanName(sa?.s("name") ?: sp?.s("name") ?: "?"),
            stationId = sa?.s("id").orEmpty(),
            arrival = parseTime(st.s("arrival_time")),
            departure = parseTime(st.s("departure_time")),
        )
    }

    // Depuis le 24 novembre 2026, l'API SNCF est alimentée en NeTEx / SIRI : les identifiants
    // de gare ont changé, /places répond 401, « headsign » contient la destination (et non plus
    // le numéro), et commercial_mode vaut souvent « Train ». On retrouve donc un train par les
    // départs de sa gare de montée, en comparant son numéro (trip_short_name).

    private val stationCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Première gare de chaque train déjà vu dans un tableau des arrivées (une demande par train, une seule fois). */
    private val originCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Identifiant SNCF (stop_area) d'une gare à partir de son nom. */
    suspend fun stationId(name: String, counted: Boolean = false): String? {
        stationCache[name]?.let { return it }
        val hits = search(name, counted)
        val best = hits.firstOrNull { sameStation(it.name, name) } ?: hits.firstOrNull() ?: return null
        stationCache[name] = best.id
        return best.id
    }

    private fun numberOf(di: JsonObject?): String =
        di?.s("trip_short_name") ?: di?.s("headsign")?.takeIf { h -> h.all { it.isDigit() } } ?: ""

    /** Libellé du train : réseau (OUIGO, TER…) si connu, sinon déduit du mode. */
    private fun modeOf(di: JsonObject): String {
        val commercial = di.s("commercial_mode")
        val network = di.s("network")
        val physical = di.s("physical_mode").orEmpty()
        return when {
            commercial != null && !commercial.equals("Train", true) -> commercial
            network != null && !network.equals("SNCF", true) && network.length <= 20 -> network
            physical.contains("LongDistance", true) || physical.contains("Grande", true) -> "TGV"
            physical.contains("Coach", true) || physical.contains("Car", true) -> "Car"
            physical.contains("Local", true) || physical.contains("Regional", true) || physical.contains("TER", true) -> "TER"
            else -> commercial ?: "Train"
        }
    }

    /** Le départ du train [number] dans les départs de [stationId] autour de [around]. */
    private suspend fun findDeparture(stationId: String, number: String, around: LocalDateTime, realtime: Boolean): Pair<JsonObject, JsonObject>? {
        val root = get(
            "stop_areas/${enc(stationId)}/departures",
            mapOf(
                "from_datetime" to around.minusMinutes(90).format(DT),
                "duration" to "${4 * 3600}",
                "count" to "100",
                "data_freshness" to if (realtime) "realtime" else "base_schedule",
                "depth" to "2",
            ),
            counted = realtime,
        )
        val dep = root.a("departures").firstOrNull { numberOf(it.o("display_informations")) == number } ?: return null
        return dep to root
    }

    private fun vjIdOf(item: JsonObject): String? =
        item.a("links").firstOrNull { it.s("type") == "vehicle_journey" }?.s("id")

    /**
     * Les arrêts prévus du train [number] le [date], qui part de [from] à [departure].
     * Repli sur l'ancienne méthode (filtre par numéro) si la gare ou le train n'est pas trouvé.
     */
    override suspend fun trainStops(number: String, date: LocalDate, from: String, to: String, departure: LocalTime?): List<RunStop>? {
        val sid = stationId(from)
        if (sid != null) {
            val found = findDeparture(sid, number, date.atTime(departure ?: LocalTime.NOON), realtime = false)
            val vjId = found?.first?.let { vjIdOf(it) }
            if (vjId != null) {
                val vj = get("vehicle_journeys/${enc(vjId)}", mapOf("depth" to "2")).a("vehicle_journeys").firstOrNull()
                val stops = vj?.let { parseStops(it) }.orEmpty()
                if (stops.isNotEmpty()) return stops
            }
        }
        // Ancien format : « headsign » = numéro du train.
        val vjs = get(
            "vehicle_journeys",
            mapOf(
                "headsign" to number,
                "since" to date.atStartOfDay().format(DT), "until" to date.atTime(23, 59, 59).format(DT),
                "data_freshness" to "base_schedule", "depth" to "2", "count" to "10",
            ),
        ).a("vehicle_journeys")
        val runs = vjs.map { parseStops(it) }.filter { it.isNotEmpty() }
        fun serves(run: List<RunStop>): Boolean {
            val i = run.indexOfFirst { sameStation(it.name, from) }
            val j = run.indexOfLast { sameStation(it.name, to) }
            return i >= 0 && j > i
        }
        return runs.firstOrNull { serves(it) }
    }

    /** Retards, suppressions et messages du train [number], qui part de [from] le [date] à [departure]. */
    override suspend fun realtime(number: String, date: LocalDate, from: String, to: String, departure: LocalTime?, fetch: RtFetch): RealtimeInfo? {
        // Mode manuel sans appui : l'API n'a rien sur le téléphone, rien n'est demandé.
        if (fetch == RtFetch.OFFLINE) return null
        val sid = stationId(from, counted = true) ?: return null
        val (dep, root) = findDeparture(sid, number, date.atTime(departure ?: LocalTime.NOON), realtime = true) ?: return null
        val vjId = vjIdOf(dep)
        val sdt = dep.o("stop_date_time")
        val base = parseDateTime(sdt?.s("base_departure_date_time"))
        val now = parseDateTime(sdt?.s("departure_date_time"))

        val mine = root.a("disruptions").filter { d ->
            (d.s("status") ?: "active") != "past" && d.a("impacted_objects").any { io ->
                val p = io.o("pt_object")
                p?.s("id") == vjId || p?.o("trip")?.s("name") == number || p?.s("name") == number
            }
        }
        var cancelled = false
        var message: String? = null
        var cause: String? = null
        val updates = mutableListOf<StopUpdate>()
        for (d in mine) {
            if (d.o("severity")?.s("effect") == "NO_SERVICE") cancelled = true
            if (message == null) message = d.a("messages").firstNotNullOfOrNull { it.s("text") }
            for (io in d.a("impacted_objects")) for (st in io.a("impacted_stops")) {
                val sp = st.o("stop_point")
                if (cause == null) cause = st.s("cause")
                updates += StopUpdate(
                    name = cleanName(sp?.o("stop_area")?.s("name") ?: sp?.s("name") ?: "?"),
                    stationId = sp?.o("stop_area")?.s("id").orEmpty(),
                    baseArrival = parseTime(st.s("base_arrival_time")),
                    baseDeparture = parseTime(st.s("base_departure_time")),
                    newArrival = parseTime(st.s("amended_arrival_time")),
                    newDeparture = parseTime(st.s("amended_departure_time")),
                    deleted = st.s("departure_status") == "deleted" || st.s("arrival_status") == "deleted" ||
                        st.s("stop_time_effect") == "deleted",
                )
            }
        }
        // Le retard à la gare de montée se lit directement dans les départs, même sans perturbation détaillée.
        if (updates.none { sameStation(it.name, from) } && base != null && now != null && now != base) {
            updates += StopUpdate(from, sid, null, base.toLocalTime(), null, now.toLocalTime(), false)
        }
        val disrupted = mine.isNotEmpty() || (base != null && now != null && now.isAfter(base))
        return RealtimeInfo(disrupted, cancelled, message, cause, updates)
    }

    // ------------------------------------------------------------------ tableau d'une gare

    // Le tableau entier vient du réseau : il est chargé quel que soit [fetch] (ouvrir le tableau est un geste de la personne).
    override suspend fun board(stationId: String, arrivals: Boolean, from: LocalDateTime, count: Int, fetch: RtFetch): List<BoardRow> {
        val kind = if (arrivals) "arrivals" else "departures"
        val root = get(
            "stop_areas/${enc(stationId)}/$kind",
            mapOf("from_datetime" to from.format(DT), "count" to "$count", "data_freshness" to "realtime", "depth" to "2"),
            counted = true,
        )
        // Trains supprimés : perturbations « NO_SERVICE », repérées par leur numéro.
        val cancelledNumbers = root.a("disruptions")
            .filter { it.o("severity")?.s("effect") == "NO_SERVICE" }
            .flatMap { d -> d.a("impacted_objects").flatMap { io -> io.o("pt_object")?.let { p -> listOfNotNull(p.o("trip")?.s("name"), p.s("name"), p.s("id")) }.orEmpty() } }
            .toSet()

        val rows = root.a(kind).mapNotNull { item ->
            val di = item.o("display_informations") ?: return@mapNotNull null
            val sdt = item.o("stop_date_time") ?: return@mapNotNull null
            val planned = parseDateTime(if (arrivals) sdt.s("base_arrival_date_time") else sdt.s("base_departure_date_time"))
                ?: parseDateTime(if (arrivals) sdt.s("arrival_date_time") else sdt.s("departure_date_time"))
                ?: return@mapNotNull null
            val expected = parseDateTime(if (arrivals) sdt.s("arrival_date_time") else sdt.s("departure_date_time")) ?: planned
            val number = numberOf(di)
            val vj = vjIdOf(item)
            BoardRow(
                planned = planned, expected = expected,
                cancelled = number in cancelledNumbers || (vj != null && vj in cancelledNumbers),
                mode = modeOf(di),
                number = number,
                place = if (arrivals) "" else cleanName(di.s("direction") ?: ""),
                platform = item.o("stop_point")?.s("platform_code") ?: sdt.s("platform") ?: "",
                vehicleJourneyId = vj,
            )
        }
        if (!arrivals) return rows
        // Arrivées : la provenance est la première gare du train (une demande par train, en parallèle).
        val limit = Semaphore(6)
        return coroutineScope {
            rows.map { row ->
                async {
                    val origin = row.vehicleJourneyId?.let { id ->
                        originCache[id] ?: limit.withPermit {
                            runCatching {
                                get("vehicle_journeys/${enc(id)}", mapOf("depth" to "2"), counted = true).a("vehicle_journeys")
                                    .firstOrNull()?.let { parseStops(it).firstOrNull()?.name }
                            }.getOrNull()
                        }?.also { name ->
                            if (originCache.size > 500) originCache.clear()
                            originCache[id] = name
                        }
                    }
                    row.copy(place = origin.orEmpty())
                }
            }.awaitAll()
        }
    }

    /** Recherche d'une gare par son nom (pour les favoris). */
    override suspend fun searchStation(name: String): List<StationHit> = search(name, counted = false)

    private suspend fun search(name: String, counted: Boolean): List<StationHit> =
        // /places répond 401 depuis le 24 novembre 2026 : on passe par /pt_objects.
        get("pt_objects", mapOf("q" to name, "type[]" to "stop_area", "count" to "8"), counted).a("pt_objects").mapNotNull { p ->
            val id = p.o("stop_area")?.s("id") ?: p.s("id") ?: return@mapNotNull null
            StationHit(id, cleanName(p.o("stop_area")?.s("name") ?: p.s("name") ?: return@mapNotNull null))
        }.distinctBy { it.id }
}
