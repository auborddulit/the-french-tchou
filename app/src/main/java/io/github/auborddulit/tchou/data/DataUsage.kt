package io.github.auborddulit.tchou.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Volume téléchargé pour le temps réel pendant la journée [day] (heure de Paris), sur données
 * mobiles (réseau cellulaire) et en Wi-Fi. Seules les données mobiles comptent pour l'alerte
 * et pour le volume affiché. [alerted] : la fenêtre d'alerte a déjà été montrée ce jour-là.
 */
data class DayUsage(
    val day: LocalDate,
    val mobileBytes: Long = 0,
    val wifiBytes: Long = 0,
    val alerted: Boolean = false,
) {
    /** Le compteur de [today] : celui-ci, ou un compteur à zéro si la journée a changé. */
    fun on(today: LocalDate): DayUsage = if (today == day) this else DayUsage(today)

    /** Ajoute [bytes] octets téléchargés [today], sur réseau cellulaire si [cellular], sinon en Wi-Fi. */
    fun add(today: LocalDate, bytes: Long, cellular: Boolean): DayUsage {
        val u = on(today)
        if (bytes <= 0) return u
        return if (cellular) u.copy(mobileBytes = u.mobileBytes + bytes) else u.copy(wifiBytes = u.wifiBytes + bytes)
    }

    /**
     * La fenêtre d'alerte doit-elle s'ouvrir [today] ? Une fois par jour, en actualisation automatique,
     * alerte active, quand le volume sur données mobiles atteint le seuil.
     */
    fun alertDue(s: Settings, today: LocalDate): Boolean =
        day == today && !alerted && s.mobileAlert && s.realtimeMode == RealtimeMode.AUTO &&
            mobileBytes >= s.alertMb * MB

    fun encode(): String = "$day;$mobileBytes;$wifiBytes;${if (alerted) 1 else 0}"

    companion object {
        /** Les Mo de l'appli sont des millions d'octets, comme la taille des horaires dans les réglages. */
        const val MB = 1_000_000L

        /** Compteur enregistré ; à zéro s'il est illisible ou d'un autre jour (les jours passés sont effacés). */
        fun decode(s: String?, today: LocalDate): DayUsage {
            val p = s?.split(';') ?: return DayUsage(today)
            val day = p.getOrNull(0)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return DayUsage(today)
            val u = DayUsage(
                day = day,
                mobileBytes = p.getOrNull(1)?.toLongOrNull()?.coerceAtLeast(0) ?: 0,
                wifiBytes = p.getOrNull(2)?.toLongOrNull()?.coerceAtLeast(0) ?: 0,
                alerted = p.getOrNull(3) == "1",
            )
            return u.on(today)
        }

        /** Nombre de Mo, écrit selon [locale] : « 12,4 » en français, « 12.4 » en anglais. */
        fun formatMb(bytes: Long, locale: Locale): String = String.format(locale, "%.1f", bytes / MB.toDouble())
    }
}

/**
 * Compteur du temps réel, gardé sur le téléphone (préférences privées, exclues des sauvegardes)
 * et envoyé nulle part. Seule la journée en cours est gardée.
 */
class UsageMeter(context: Context, private val today: () -> LocalDate = { LocalDate.now(Ticket.ZONE) }) {
    private val prefs = context.getSharedPreferences("compteur_temps_reel", Context.MODE_PRIVATE)
    private val _usage = MutableStateFlow(DayUsage.decode(prefs.getString(KEY, null), today()))
    val usage: StateFlow<DayUsage> = _usage.asStateFlow()

    init {
        save(_usage.value)
    }

    /** Le compteur du jour (à zéro si la journée a changé depuis le dernier téléchargement). */
    fun current(): DayUsage = _usage.value.on(today())

    @Synchronized
    fun record(bytes: Long, cellular: Boolean) {
        if (bytes > 0) save(_usage.value.add(today(), bytes, cellular))
    }

    @Synchronized
    fun markAlerted() = save(current().copy(alerted = true))

    private fun save(u: DayUsage) {
        prefs.edit().putString(KEY, u.encode()).apply()
        _usage.value = u
    }

    private companion object {
        const val KEY = "jour"
    }
}

/** Actualisation manuelle : de quand date le temps réel affiché. */
sealed interface RealtimeAge {
    /** Pas encore actualisé. */
    data object Never : RealtimeAge

    /** « Temps réel de 15:12 » */
    data class Today(val time: String) : RealtimeAge

    /** « Temps réel du 07/12 à 23:50 » */
    data class Earlier(val day: String, val time: String) : RealtimeAge

    companion object {
        private val DM = DateTimeFormatter.ofPattern("dd/MM")

        /** Pour un temps réel de [at], vu à [now] : avec la date si ce n'est pas aujourd'hui. */
        fun of(at: LocalDateTime?, now: LocalDateTime): RealtimeAge = when {
            at == null -> Never
            at.toLocalDate() == now.toLocalDate() -> Today(Ticket.formatTime(at.toLocalTime()))
            else -> Earlier(at.format(DM), Ticket.formatTime(at.toLocalTime()))
        }
    }
}
