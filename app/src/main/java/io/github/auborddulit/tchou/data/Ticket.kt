package io.github.auborddulit.tchou.data

import kotlinx.serialization.Serializable
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Un billet de train enregistré dans l'appli. */
@Serializable
data class Ticket(
    val id: String,
    val operator: String = "",
    val trainNumber: String = "",
    /** Date du voyage, au format ISO (2026-12-08). */
    val date: String = "",
    /** Heures au format 24 h « HH:mm ». */
    val departureTime: String = "",
    val arrivalTime: String = "",
    val from: String = "",
    val to: String = "",
    val coach: String = "",
    val seat: String = "",
    val travelClass: String = "",
    val reference: String = "",
    val passenger: String = "",
    val price: String = "",
    /** Contenu du code lu dans le PDF (texte brut), s'il a été trouvé. */
    val barcodeText: String? = null,
    /** Nom du fichier image du code dans le dossier du billet. */
    val barcodeImage: String? = null,
    /** Nom du PDF d'origine dans le dossier du billet. */
    val pdfFile: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    /** Tous les arrêts du train (horaires prévus), récupérés une fois auprès de la SNCF. */
    val stops: List<TrainStop>? = null,
) {
    val localDate: LocalDate? get() = runCatching { LocalDate.parse(date) }.getOrNull()
    val depTime: LocalTime? get() = parseTime(departureTime)
    val arrTime: LocalTime? get() = parseTime(arrivalTime)

    val departure: LocalDateTime? get() {
        val d = localDate ?: return null
        return LocalDateTime.of(d, depTime ?: LocalTime.MIDNIGHT)
    }

    val arrival: LocalDateTime? get() {
        val d = localDate ?: return null
        val a = arrTime ?: return departure
        val dep = depTime
        // Arrivée après minuit
        val day = if (dep != null && a.isBefore(dep)) d.plusDays(1) else d
        return LocalDateTime.of(day, a)
    }

    val duration: Duration? get() {
        val a = arrival ?: return null
        val b = departure ?: return null
        return Duration.between(b, a).takeIf { !it.isNegative }
    }

    fun isPast(now: LocalDateTime = LocalDateTime.now(ZONE)): Boolean {
        val end = arrival ?: return false
        return end.isBefore(now)
    }

    val title: String get() = listOf(operator, trainNumber).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Train" }

    companion object {
        val ZONE: ZoneId = ZoneId.of("Europe/Paris")

        fun parseTime(s: String): LocalTime? {
            val m = Regex("""(\d{1,2})\s*[hH:]\s*(\d{2})""").find(s) ?: return null
            val h = m.groupValues[1].toInt()
            val min = m.groupValues[2].toInt()
            if (h > 23 || min > 59) return null
            return LocalTime.of(h, min)
        }

        /** Heure affichée, sur 24 h dans les deux langues : « 16:02 ». */
        private val HM = DateTimeFormatter.ofPattern("HH:mm")
        fun formatTime(t: LocalTime?): String = t?.format(HM) ?: "--:--"
    }
}

/** Un arrêt du train. Heures prévues au format « HH:mm » (vides au départ / au terminus). */
@Serializable
data class TrainStop(
    val name: String,
    /** Identifiant SNCF de la gare (stop_area), pour ouvrir son tableau des départs. */
    val stationId: String = "",
    val arrival: String = "",
    val departure: String = "",
)

/** Durée lisible : « 50 min », « 1 h 44 ». */
fun Duration.pretty(): String {
    val total = toMinutes()
    val h = total / 60
    val m = total % 60
    return when {
        h == 0L -> "$m min"
        m == 0L -> "$h h"
        else -> "$h h ${m.toString().padStart(2, '0')}"
    }
}
