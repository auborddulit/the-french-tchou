package io.github.auborddulit.tchou.opendata

import io.github.auborddulit.tchou.data.Problem
import io.github.auborddulit.tchou.data.ProblemException
import io.github.auborddulit.tchou.net.Download
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Mise à jour temps réel d'un arrêt (GTFS-RT StopTimeUpdate). Retards en secondes, heures en secondes POSIX. */
data class RtStop(
    val seq: Int?,
    val stopId: String?,
    val arrivalDelay: Int?, val arrivalTime: Long?,
    val departureDelay: Int?, val departureTime: Long?,
    val skipped: Boolean,
)

data class RtTrip(val tripId: String, val startDate: String?, val canceled: Boolean, val stops: List<RtStop>)

/**
 * Lecture du flux « GTFS-RT Trip Updates » de la SNCF (~1 Mo, tous les trains de l'heure qui vient).
 * Décodeur protobuf minimal écrit à la main pour ne dépendre d'aucune bibliothèque : on ne lit
 * que les champs utiles de gtfs-realtime.proto.
 */
object GtfsRealtime {

    const val TRIP_UPDATES_URL = "https://proxy.transport.data.gouv.fr/resource/sncf-gtfs-rt-trip-updates"

    /** Télécharge et lit le flux ; [onBytes] reçoit le volume téléchargé (pour le compteur du temps réel). */
    suspend fun fetch(onBytes: (Long) -> Unit = {}): List<RtTrip> = withContext(Dispatchers.IO) {
        val conn = URL(TRIP_UPDATES_URL).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 30_000
        Download.acceptGzip(conn)
        try {
            if (conn.responseCode !in 200..299) throw ProblemException(Problem.RealtimeServer(conn.responseCode))
            val bytes = Download.body(conn.inputStream, conn.contentEncoding, onBytes)
            parse(bytes)
        } finally {
            conn.disconnect()
        }
    }

    // ------------------------------------------------------------------ protobuf

    private class Reader(val b: ByteArray, var pos: Int, val end: Int) {
        fun more() = pos < end
        fun varint(): Long {
            var shift = 0
            var result = 0L
            while (true) {
                if (pos >= end) throw IOException("protobuf tronqué")
                val x = b[pos++].toInt() and 0xFF
                result = result or ((x and 0x7F).toLong() shl shift)
                if (x and 0x80 == 0) return result
                shift += 7
                if (shift > 63) throw IOException("varint invalide")
            }
        }
        fun tag(): Pair<Int, Int> { val t = varint(); return (t ushr 3).toInt() to (t and 7).toInt() }
        /** Longueur d'un champ, refusée si elle dépasse ce qui reste à lire (flux coupé ou abîmé). */
        private fun length(): Int {
            val len = varint()
            if (len < 0 || len > end - pos) throw IOException("protobuf tronqué")
            return len.toInt()
        }
        private fun advance(n: Int) { if (n > end - pos) throw IOException("protobuf tronqué"); pos += n }
        fun sub(): Reader { val len = length(); val r = Reader(b, pos, pos + len); pos += len; return r }
        fun string(): String { val len = length(); val s = String(b, pos, len, Charsets.UTF_8); pos += len; return s }
        fun skip(wire: Int) {
            when (wire) {
                0 -> varint()
                1 -> advance(8)
                2 -> advance(length())
                5 -> advance(4)
                else -> throw IOException("type protobuf inconnu $wire")
            }
        }
    }

    fun parse(bytes: ByteArray): List<RtTrip> {
        val out = mutableListOf<RtTrip>()
        val feed = Reader(bytes, 0, bytes.size)
        while (feed.more()) {
            val (field, wire) = feed.tag()
            if (field == 2 && wire == 2) {                    // FeedMessage.entity
                val entity = feed.sub()
                while (entity.more()) {
                    val (f, w) = entity.tag()
                    if (f == 3 && w == 2) tripUpdate(entity.sub())?.let { out += it }   // FeedEntity.trip_update
                    else entity.skip(w)
                }
            } else feed.skip(wire)
        }
        return out
    }

    private fun tripUpdate(r: Reader): RtTrip? {
        var tripId: String? = null
        var startDate: String? = null
        var canceled = false
        val stops = mutableListOf<RtStop>()
        while (r.more()) {
            val (f, w) = r.tag()
            when {
                f == 1 && w == 2 -> {                         // TripUpdate.trip (TripDescriptor)
                    val t = r.sub()
                    while (t.more()) {
                        val (tf, tw) = t.tag()
                        when {
                            tf == 1 && tw == 2 -> tripId = t.string()      // trip_id
                            tf == 3 && tw == 2 -> startDate = t.string()   // start_date
                            tf == 4 && tw == 0 -> canceled = t.varint() == 3L  // schedule_relationship CANCELED
                            else -> t.skip(tw)
                        }
                    }
                }
                f == 2 && w == 2 -> stops += stopTimeUpdate(r.sub())   // stop_time_update
                else -> r.skip(w)
            }
        }
        return tripId?.let { RtTrip(it, startDate, canceled, stops) }
    }

    private fun stopTimeUpdate(r: Reader): RtStop {
        var seq: Int? = null
        var stopId: String? = null
        var arr: Pair<Int?, Long?> = null to null
        var dep: Pair<Int?, Long?> = null to null
        var skipped = false
        while (r.more()) {
            val (f, w) = r.tag()
            when {
                f == 1 && w == 0 -> seq = r.varint().toInt()
                f == 2 && w == 2 -> arr = event(r.sub())
                f == 3 && w == 2 -> dep = event(r.sub())
                f == 4 && w == 2 -> stopId = r.string()
                f == 5 && w == 0 -> skipped = r.varint() == 1L       // SKIPPED
                else -> r.skip(w)
            }
        }
        return RtStop(seq, stopId, arr.first, arr.second, dep.first, dep.second, skipped)
    }

    /** StopTimeEvent : delay (int32) et time (int64). */
    private fun event(r: Reader): Pair<Int?, Long?> {
        var delay: Int? = null
        var time: Long? = null
        while (r.more()) {
            val (f, w) = r.tag()
            when {
                f == 1 && w == 0 -> delay = r.varint().toInt()
                f == 2 && w == 0 -> time = r.varint()
                else -> r.skip(w)
            }
        }
        return delay to time
    }
}
