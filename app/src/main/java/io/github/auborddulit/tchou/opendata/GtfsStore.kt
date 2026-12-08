package io.github.auborddulit.tchou.opendata

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import io.github.auborddulit.tchou.pdf.TicketParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.locks.ReentrantReadWriteLock
import java.util.zip.ZipFile
import kotlin.concurrent.read
import kotlin.concurrent.write

/** Un arrêt d'un trajet, tel qu'il est dans les horaires prévus. Heures en secondes depuis minuit (peut dépasser 24 h). */
data class GtfsStop(val seq: Int, val uic: String, val name: String, val arrival: Int, val departure: Int)

/** Un passage en gare pour un tableau. */
data class GtfsPassage(
    val tid: Int, val tripId: String, val number: String, val mode: String,
    /** Jour de service du trajet, et heure (secondes depuis minuit de ce jour). */
    val serviceDate: LocalDate, val seconds: Int,
    /** Destination (départs) ou provenance (arrivées). */
    val place: String,
)

/**
 * Horaires SNCF « open data » (GTFS, TGV, Intercités et TER) importés dans une petite base SQLite
 * sur le téléphone : ~6 Mo à télécharger, puis tout se fait hors ligne.
 * Source : https://transport.data.gouv.fr (jeu « Réseau SNCF TGV, Intercités et TER »), licence ODbL.
 */
class GtfsStore(private val context: Context) {

    companion object {
        const val GTFS_URL = "https://eu.ftp.opendatasoft.com/sncf/plandata/Export_OpenData_SNCF_GTFS_NewTripId.zip"
        private const val DB_NAME = "horaires-sncf.db"
        private val YMD = DateTimeFormatter.BASIC_ISO_DATE

        /** « StopPoint:OCEOUIGO-87784009 » → « OUIGO » ; « StopArea:OCE87784009 » → code UIC. */
        fun modeFromStopId(stopId: String): String {
            val m = Regex("""^StopPoint:OCE(.+)-\d+$""").find(stopId)?.groupValues?.get(1) ?: return "Train"
            return when {
                m.equals("OUIGO", true) -> "OUIGO"
                m.startsWith("TGV INOUI", true) -> "TGV INOUI"
                m.equals("Train TER", true) -> "TER"
                m.equals("Car TER", true) -> "Car TER"
                m.startsWith("INTERCITES de nuit", true) -> "Intercités de nuit"
                m.startsWith("INTERCITES", true) -> "Intercités"
                m.equals("Navette", true) -> "Navette"
                else -> m
            }
        }
        fun uicOf(stopId: String): String = Regex("""(\d{6,9})$""").find(stopId)?.value ?: stopId

        fun secondsOf(hms: String): Int {
            val p = hms.trim().split(':')
            if (p.size < 2) return -1
            return (p[0].toIntOrNull() ?: return -1) * 3600 + (p[1].toIntOrNull() ?: 0) * 60 + (p.getOrNull(2)?.toIntOrNull() ?: 0)
        }
        fun timeOf(seconds: Int): LocalTime = LocalTime.ofSecondOfDay(((seconds % 86400) + 86400).toLong() % 86400)
    }

    private val dbFile: File get() = context.getDatabasePath(DB_NAME)
    private var db: SQLiteDatabase? = null

    /** Les lectures se partagent la base ; la mise à jour attend qu'elles soient finies avant de la remplacer. */
    private val rw = ReentrantReadWriteLock()

    @Synchronized
    private fun open(): SQLiteDatabase? {
        db?.let { if (it.isOpen) return it }
        if (!dbFile.exists()) return null
        return runCatching { SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY) }.getOrNull()?.also { db = it }
    }

    val isReady: Boolean get() = open() != null

    /** Date de publication et dernier jour couvert par les horaires importés. */
    fun info(): Pair<LocalDate, LocalDate>? = rw.read { infoLocked() }

    private fun infoLocked(): Pair<LocalDate, LocalDate>? {
        val d = open() ?: return null
        return runCatching {
            d.rawQuery("SELECT published, valid_until FROM info LIMIT 1", null).use { c ->
                if (!c.moveToFirst()) null
                else LocalDate.parse(c.getString(0), YMD) to LocalDate.parse(c.getString(1), YMD)
            }
        }.getOrNull()
    }

    fun importedAt(): Long = rw.read { importedAtLocked() }

    private fun importedAtLocked(): Long = runCatching {
        open()?.rawQuery("SELECT imported_at FROM info LIMIT 1", null)?.use { c -> if (c.moveToFirst()) c.getLong(0) else 0L } ?: 0L
    }.getOrDefault(0L)

    // ------------------------------------------------------------------ téléchargement et import

    /** Télécharge le zip GTFS et le transforme en base SQLite. [progress] reçoit un texte d'avancement. */
    suspend fun update(progress: (String) -> Unit) = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "gtfs").apply { mkdirs() }
        val zip = File(dir, "horaires.zip")
        progress("Téléchargement des horaires…")
        val conn = URL(GTFS_URL).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 60_000
        try {
            if (conn.responseCode !in 200..299) throw java.io.IOException("Le serveur des horaires a répondu ${conn.responseCode}.")
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                zip.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var last = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (done - last > 512 * 1024) {
                            last = done
                            progress(if (total > 0) "Téléchargement… ${done * 100 / total} %" else "Téléchargement… ${done / 1_000_000} Mo")
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }

        val tmp = File(dbFile.parentFile, "$DB_NAME.tmp").apply { parentFile?.mkdirs(); delete() }
        try {
            buildDatabase(zip, tmp, progress)
            rw.write {
                synchronized(this@GtfsStore) {
                    db?.close(); db = null
                    File(dbFile.path + "-journal").delete()
                    if (!tmp.renameTo(dbFile)) throw java.io.IOException("Impossible d'enregistrer les horaires.")
                }
            }
        } finally {
            tmp.delete()
            File(tmp.path + "-journal").delete()
            zip.delete()
        }
        progress("Horaires à jour.")
    }

    /** Lecture CSV simple (guillemets gérés). */
    private fun splitCsv(line: String): List<String> {
        if ('"' !in line) return line.split(',')
        val out = ArrayList<String>()
        val sb = StringBuilder()
        var q = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && q && i + 1 < line.length && line[i + 1] == '"' -> { sb.append('"'); i++ }
                ch == '"' -> q = !q
                ch == ',' && !q -> { out += sb.toString(); sb.setLength(0) }
                else -> sb.append(ch)
            }
            i++
        }
        out += sb.toString()
        return out
    }

    private inline fun ZipFile.eachRow(name: String, block: (Map<String, Int>, List<String>) -> Unit) {
        val entry = getEntry(name) ?: return
        BufferedReader(InputStreamReader(getInputStream(entry), Charsets.UTF_8), 256 * 1024).use { r ->
            val header = r.readLine()?.removePrefix("﻿")?.let { splitCsv(it) } ?: return
            val idx = header.withIndex().associate { it.value.trim() to it.index }
            while (true) {
                val line = r.readLine() ?: break
                if (line.isEmpty()) continue
                block(idx, splitCsv(line))
            }
        }
    }

    private fun List<String>.col(idx: Map<String, Int>, name: String): String = idx[name]?.let { getOrNull(it) }.orEmpty()

    private fun buildDatabase(zipFile: File, out: File, progress: (String) -> Unit) {
        val d = SQLiteDatabase.openOrCreateDatabase(out, null)
        try {
            // Ces PRAGMA renvoient une ligne : Android refuse execSQL, il faut rawQuery.
            d.rawQuery("PRAGMA journal_mode=OFF", null).use { it.moveToFirst() }
            d.rawQuery("PRAGMA synchronous=OFF", null).use { it.moveToFirst() }
            d.execSQL("CREATE TABLE info(published TEXT, valid_until TEXT, imported_at INTEGER)")
            d.execSQL("CREATE TABLE stops(uic INTEGER PRIMARY KEY, name TEXT, fold TEXT)")
            d.execSQL("CREATE TABLE trips(tid INTEGER PRIMARY KEY, trip_id TEXT, number TEXT, service TEXT, mode TEXT)")
            d.execSQL("CREATE TABLE dates(service TEXT, date INTEGER)")
            d.execSQL("CREATE TABLE times(tid INTEGER, seq INTEGER, uic INTEGER, arr INTEGER, dep INTEGER, pickup INTEGER, dropoff INTEGER)")

            ZipFile(zipFile).use { z ->
                d.beginTransaction()
                try {
                    // Version et validité
                    var published = LocalDate.now().format(YMD)
                    var until = LocalDate.now().plusMonths(1).format(YMD)
                    z.eachRow("feed_info.txt") { i, r ->
                        r.col(i, "feed_start_date").takeIf { it.isNotBlank() }?.let { published = it }
                        r.col(i, "feed_end_date").takeIf { it.isNotBlank() }?.let { until = it }
                    }
                    d.insert("info", null, ContentValues().apply {
                        put("published", published); put("valid_until", until); put("imported_at", System.currentTimeMillis())
                    })

                    progress("Import des gares…")
                    val stopIns = d.compileStatement("INSERT OR REPLACE INTO stops VALUES(?,?,?)")
                    z.eachRow("stops.txt") { i, r ->
                        if (r.col(i, "location_type") != "1") return@eachRow
                        val name = r.col(i, "stop_name")
                        stopIns.bindLong(1, uicOf(r.col(i, "stop_id")).toLongOrNull() ?: return@eachRow)
                        stopIns.bindString(2, name)
                        stopIns.bindString(3, TicketParser.fold(name).replace(Regex("""[^a-z0-9]+"""), " ").trim())
                        stopIns.executeInsert()
                    }

                    progress("Import des trains…")
                    val tids = HashMap<String, Int>(80_000)
                    val tripIns = d.compileStatement("INSERT INTO trips(tid, trip_id, number, service, mode) VALUES(?,?,?,?,?)")
                    var next = 1
                    z.eachRow("trips.txt") { i, r ->
                        val id = r.col(i, "trip_id")
                        val number = r.col(i, "trip_short_name").ifBlank { r.col(i, "trip_headsign") }
                        val tid = next++
                        tids[id] = tid
                        tripIns.bindLong(1, tid.toLong())
                        tripIns.bindString(2, id)
                        tripIns.bindString(3, number)
                        tripIns.bindString(4, r.col(i, "service_id"))
                        tripIns.bindString(5, "")
                        tripIns.executeInsert()
                    }

                    progress("Import du calendrier…")
                    val dateIns = d.compileStatement("INSERT INTO dates VALUES(?,?)")
                    z.eachRow("calendar_dates.txt") { i, r ->
                        if (r.col(i, "exception_type") != "1") return@eachRow
                        dateIns.bindString(1, r.col(i, "service_id"))
                        dateIns.bindLong(2, r.col(i, "date").toLongOrNull() ?: return@eachRow)
                        dateIns.executeInsert()
                    }

                    progress("Import des horaires…")
                    val timeIns = d.compileStatement("INSERT INTO times VALUES(?,?,?,?,?,?,?)")
                    val modeUpd = d.compileStatement("UPDATE trips SET mode=? WHERE tid=?")
                    var count = 0
                    z.eachRow("stop_times.txt") { i, r ->
                        val tid = tids[r.col(i, "trip_id")] ?: return@eachRow
                        val seq = r.col(i, "stop_sequence").toIntOrNull() ?: return@eachRow
                        val stopId = r.col(i, "stop_id")
                        timeIns.bindLong(1, tid.toLong())
                        timeIns.bindLong(2, seq.toLong())
                        timeIns.bindLong(3, uicOf(stopId).toLongOrNull() ?: return@eachRow)
                        timeIns.bindLong(4, secondsOf(r.col(i, "arrival_time")).toLong())
                        timeIns.bindLong(5, secondsOf(r.col(i, "departure_time")).toLong())
                        timeIns.bindLong(6, (r.col(i, "pickup_type").toIntOrNull() ?: 0).toLong())
                        timeIns.bindLong(7, (r.col(i, "drop_off_type").toIntOrNull() ?: 0).toLong())
                        timeIns.executeInsert()
                        if (seq == 0) { modeUpd.bindString(1, modeFromStopId(stopId)); modeUpd.bindLong(2, tid.toLong()); modeUpd.execute() }
                        if (++count % 50_000 == 0) progress("Import des horaires… ${count / 1000} 000 lignes")
                    }
                    d.execSQL("UPDATE trips SET mode='Train' WHERE mode=''")

                    progress("Index…")
                    d.execSQL("CREATE INDEX i_times_stop ON times(uic, dep)")
                    d.execSQL("CREATE INDEX i_times_trip ON times(tid, seq)")
                    d.execSQL("CREATE INDEX i_trips_number ON trips(number)")
                    d.execSQL("CREATE INDEX i_dates ON dates(service, date)")
                    d.setTransactionSuccessful()
                } finally {
                    d.endTransaction()
                }
            }
        } finally {
            d.close()
        }
    }

    // ------------------------------------------------------------------ requêtes

    private fun ymd(d: LocalDate) = d.format(YMD).toLong()

    /** Trajets du train [number] qui circulent le [date] (identifiants internes). */
    private fun tripsOn(d: SQLiteDatabase, number: String, date: LocalDate): List<Pair<Int, String>> =
        d.rawQuery(
            "SELECT t.tid, t.trip_id FROM trips t JOIN dates s ON s.service = t.service AND s.date = ? WHERE t.number = ?",
            arrayOf(ymd(date).toString(), number),
        ).use { c -> buildList { while (c.moveToNext()) add(c.getInt(0) to c.getString(1)) } }

    fun stopsOf(tid: Int): List<GtfsStop> = rw.read { stopsOfLocked(tid) }

    private fun stopsOfLocked(tid: Int): List<GtfsStop> {
        val d = open() ?: return emptyList()
        return d.rawQuery(
            "SELECT x.seq, x.uic, COALESCE(s.name, x.uic), x.arr, x.dep FROM times x LEFT JOIN stops s ON s.uic = x.uic WHERE x.tid = ? ORDER BY x.seq",
            arrayOf(tid.toString()),
        ).use { c -> buildList { while (c.moveToNext()) add(GtfsStop(c.getInt(0), c.getString(1), c.getString(2), c.getInt(3), c.getInt(4))) } }
    }

    /** Un trajet trouvé : identifiant interne, trip_id GTFS, jour de service et arrêts. */
    data class FoundTrip(val tid: Int, val tripId: String, val serviceDate: LocalDate, val stops: List<GtfsStop>)

    /**
     * Le trajet du train [number] le [date] qui dessert [from] puis [to].
     * Essaie aussi la veille (train parti avant minuit) et le numéro voisin
     * (un train change parfois de parité en route : 7882 ↔ 7883).
     */
    fun findTrip(number: String, date: LocalDate, from: String, to: String, same: (String, String) -> Boolean): FoundTrip? =
        rw.read { findTripLocked(number, date, from, to, same) }

    private fun findTripLocked(number: String, date: LocalDate, from: String, to: String, same: (String, String) -> Boolean): FoundTrip? {
        val d = open() ?: return null
        val n = number.toIntOrNull()
        val numbers = listOfNotNull(number, n?.let { (if (it % 2 == 0) it + 1 else it - 1).toString() })
        var fallback: FoundTrip? = null
        var candidates = 0
        for (num in numbers) for (day in listOf(date, date.minusDays(1))) {
            for ((tid, tripId) in tripsOn(d, num, day)) {
                val stops = stopsOfLocked(tid)
                if (stops.isEmpty()) continue
                val i = stops.indexOfFirst { same(it.name, from) }
                val j = stops.indexOfLast { same(it.name, to) }
                // La veille : seulement si le train passe à notre gare après minuit.
                if (day != date && (i < 0 || stops[i].departure < 86400)) continue
                if (i >= 0 && j > i) return FoundTrip(tid, tripId, day, stops)
                if (num == number && day == date) { candidates++; if (fallback == null) fallback = FoundTrip(tid, tripId, day, stops) }
            }
        }
        return if (candidates == 1) fallback else null
    }

    fun stationName(uic: String): String? = rw.read { stationNameLocked(uic) }

    private fun stationNameLocked(uic: String): String? = open()?.rawQuery("SELECT name FROM stops WHERE uic = ?", arrayOf(uic))
        ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }

    fun searchStations(query: String, limit: Int = 8): List<Pair<String, String>> = rw.read { searchStationsLocked(query, limit) }

    private fun searchStationsLocked(query: String, limit: Int): List<Pair<String, String>> {
        val d = open() ?: return emptyList()
        val q = TicketParser.fold(query).replace(Regex("""[^a-z0-9]+"""), " ").trim()
        if (q.isEmpty()) return emptyList()
        return d.rawQuery(
            "SELECT uic, name FROM stops WHERE fold LIKE ? ORDER BY (fold LIKE ?) DESC, length(name) LIMIT ${limit.coerceIn(1, 50)}",
            arrayOf("%$q%", "$q%"),
        ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0) to c.getString(1)) } }
    }

    /**
     * Passages en gare [uic] entre [from] et [from] + [hours] heures.
     * Les trajets de la veille qui passent après minuit (heures > 24 h) sont inclus.
     */
    fun passages(uic: String, arrivals: Boolean, from: LocalDateTime, hours: Int = 4, limit: Int = 40): List<GtfsPassage> =
        rw.read { passagesLocked(uic, arrivals, from, hours, limit) }

    private fun passagesLocked(uic: String, arrivals: Boolean, from: LocalDateTime, hours: Int, limit: Int): List<GtfsPassage> {
        val d = open() ?: return emptyList()
        val col = if (arrivals) "arr" else "dep"
        // Départ : on ignore le terminus (on n'y monte pas). Arrivée : on ignore l'origine.
        val flag = if (arrivals) "x.dropoff != 1" else "x.pickup != 1"
        val placeOrder = if (arrivals) "ASC" else "DESC"
        val out = mutableListOf<GtfsPassage>()
        for (dayOffset in listOf(0L, -1L)) {
            val day = from.toLocalDate().plusDays(dayOffset)
            val start = from.toLocalTime().toSecondOfDay() - (dayOffset * 86400).toInt()
            val end = start + hours * 3600
            d.rawQuery(
                """SELECT x.tid, t.trip_id, t.number, t.mode, x.$col,
                          (SELECT COALESCE(s.name, y.uic) FROM times y LEFT JOIN stops s ON s.uic = y.uic
                             WHERE y.tid = x.tid ORDER BY y.seq $placeOrder LIMIT 1)
                   FROM times x
                   JOIN trips t ON t.tid = x.tid
                   JOIN dates c ON c.service = t.service AND c.date = ?
                   WHERE x.uic = ? AND x.$col BETWEEN ? AND ? AND $flag
                   ORDER BY x.$col LIMIT ${limit.coerceIn(1, 200)}""",
                arrayOf(ymd(day).toString(), uic, start.toString(), end.toString()),
            ).use { c ->
                while (c.moveToNext()) out += GtfsPassage(c.getInt(0), c.getString(1), c.getString(2), c.getString(3), day, c.getInt(4), c.getString(5))
            }
        }
        // Le terminus n'apparaît pas comme destination de lui-même, ni l'origine comme provenance.
        return out.filterNot { it.place.isBlank() }
            .sortedBy { it.serviceDate.atStartOfDay().plusSeconds(it.seconds.toLong()) }
            .take(limit)
    }
}
