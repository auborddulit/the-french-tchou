package io.github.auborddulit.tchou.net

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
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class ApiException(message: String, val code: Int? = null) : IOException(message)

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
    val fetchedAt: LocalDateTime = LocalDateTime.now(),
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
class SncfApi(private val token: String) {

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

    private suspend fun get(path: String, params: Map<String, String> = emptyMap()): JsonObject = withContext(Dispatchers.IO) {
        val q = params.entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }
        val conn = URL(BASE + path + if (q.isEmpty()) "" else "?$q").openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 20_000
        // Authentification « basique » demandée par la SNCF : la clé comme identifiant, sans mot de passe.
        conn.setRequestProperty("Authorization", "Basic " + java.util.Base64.getEncoder().encodeToString("$token:".toByteArray()))
        conn.setRequestProperty("Accept", "application/json")
        try {
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            when {
                code == 401 || code == 403 -> throw ApiException("Clé API SNCF refusée.", code)
                code == 429 -> throw ApiException("Trop de demandes à l'API SNCF, réessaie plus tard.", code)
                // Navitia répond 404 quand il n'y a « pas de résultat » (aucun départ, train inconnu…).
                code == 404 -> JsonObject(emptyMap())
                code !in 200..299 -> throw ApiException("Le serveur SNCF a répondu $code.", code)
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

    private fun trainParams(number: String, date: LocalDate, freshness: String) = mapOf(
        "headsign" to number,
        "since" to date.atStartOfDay().format(DT),
        "until" to date.atTime(23, 59, 59).format(DT),
        "data_freshness" to freshness,
        "depth" to "2",
        "count" to "10",
    )

    /**
     * Les arrêts prévus du train [number] le [date]. Parmi les trains qui portent ce numéro,
     * on garde celui qui dessert [from] puis [to].
     */
    suspend fun trainStops(number: String, date: LocalDate, from: String, to: String): List<RunStop>? {
        val vjs = get("vehicle_journeys", trainParams(number, date, "base_schedule")).a("vehicle_journeys")
        val runs = vjs.map { parseStops(it) }.filter { it.isNotEmpty() }
        fun serves(run: List<RunStop>): Boolean {
            val i = run.indexOfFirst { sameStation(it.name, from) }
            val j = run.indexOfLast { sameStation(it.name, to) }
            return i >= 0 && j > i
        }
        return runs.firstOrNull { serves(it) } ?: runs.firstOrNull()
    }

    /** Retards, suppressions et messages du train [number] le [date]. */
    suspend fun realtime(number: String, date: LocalDate): RealtimeInfo {
        val root = get("vehicle_journeys", trainParams(number, date, "realtime"))
        val disruptions = root.a("disruptions").filter { (it.s("status") ?: "active") != "past" }
        if (disruptions.isEmpty()) return RealtimeInfo(false, false, null, null, emptyList())

        var cancelled = false
        var message: String? = null
        var cause: String? = null
        val updates = mutableListOf<StopUpdate>()
        for (d in disruptions) {
            val effect = d.o("severity")?.s("effect").orEmpty()
            if (effect == "NO_SERVICE") cancelled = true
            if (message == null) message = d.a("messages").firstNotNullOfOrNull { it.s("text") }
            for (io in d.a("impacted_objects")) {
                for (st in io.a("impacted_stops")) {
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
        }
        return RealtimeInfo(true, cancelled, message, cause, updates)
    }

    // ------------------------------------------------------------------ tableau d'une gare

    suspend fun board(stationId: String, arrivals: Boolean, from: LocalDateTime, count: Int = 20): List<BoardRow> {
        val kind = if (arrivals) "arrivals" else "departures"
        val root = get(
            "stop_areas/${enc(stationId)}/$kind",
            mapOf("from_datetime" to from.format(DT), "count" to "$count", "data_freshness" to "realtime", "depth" to "2"),
        )
        // Trains supprimés : perturbations « NO_SERVICE », repérées par leur numéro.
        val cancelledNumbers = root.a("disruptions")
            .filter { it.o("severity")?.s("effect") == "NO_SERVICE" }
            .flatMap { d -> d.a("impacted_objects").mapNotNull { it.o("pt_object")?.let { p -> p.o("trip")?.s("name") ?: p.s("name") } } }
            .toSet()

        val rows = root.a(kind).mapNotNull { item ->
            val di = item.o("display_informations") ?: return@mapNotNull null
            val sdt = item.o("stop_date_time") ?: return@mapNotNull null
            val planned = parseDateTime(if (arrivals) sdt.s("base_arrival_date_time") else sdt.s("base_departure_date_time"))
                ?: parseDateTime(if (arrivals) sdt.s("arrival_date_time") else sdt.s("departure_date_time"))
                ?: return@mapNotNull null
            val expected = parseDateTime(if (arrivals) sdt.s("arrival_date_time") else sdt.s("departure_date_time")) ?: planned
            val number = di.s("trip_short_name") ?: di.s("headsign") ?: ""
            val vj = item.a("links").firstOrNull { it.s("type") == "vehicle_journey" }?.s("id")
            BoardRow(
                planned = planned, expected = expected,
                cancelled = number in cancelledNumbers,
                mode = di.s("commercial_mode") ?: di.s("physical_mode") ?: "Train",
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
                        limit.withPermit {
                            runCatching {
                                get("vehicle_journeys/${enc(id)}", mapOf("depth" to "2")).a("vehicle_journeys")
                                    .firstOrNull()?.let { parseStops(it).firstOrNull()?.name }
                            }.getOrNull()
                        }
                    }
                    row.copy(place = origin.orEmpty())
                }
            }.awaitAll()
        }
    }

    /** Recherche d'une gare par son nom (pour les favoris). */
    suspend fun searchStation(name: String): List<StationHit> =
        get("places", mapOf("q" to name, "type[]" to "stop_area", "count" to "5")).a("places").mapNotNull { p ->
            val id = p.s("id") ?: return@mapNotNull null
            StationHit(id, cleanName(p.o("stop_area")?.s("name") ?: p.s("name") ?: return@mapNotNull null))
        }
}
