package io.github.auborddulit.tchou.data

import java.time.Duration
import java.time.LocalDateTime

/** Mise en avant d'un train dans « Mes voyages », d'après les seuls horaires du billet. */
sealed interface TripHighlight {
    /** Le départ est dans moins d'une heure. [minutes] vaut 0 sous la minute. */
    data class Countdown(val minutes: Long) : TripHighlight

    /** Du départ à l'arrivée. */
    data object InProgress : TripHighlight

    /** Texte de l'étiquette. */
    val label: String get() = when (this) {
        is Countdown -> when {
            minutes <= 0 -> "Départ imminent"
            else -> "Départ dans $minutes min"
        }
        InProgress -> "En cours"
    }

    companion object {
        /** Combien de temps avant le départ la carte est mise en avant. */
        val ADVANCE: Duration = Duration.ofHours(1)

        /** Mise en avant de [t] à [now] ; null s'il n'y en a pas (trop tôt, passé, ou billet sans heure de départ). */
        fun of(t: Ticket, now: LocalDateTime): TripHighlight? {
            if (t.depTime == null) return null
            val dep = t.departure ?: return null
            val arr = t.arrival ?: dep
            if (now.isAfter(arr)) return null
            if (!now.isBefore(dep)) return InProgress
            val left = Duration.between(now, dep)
            if (left > ADVANCE) return null
            return Countdown(left.toMinutes())
        }

        /**
         * Le seul train mis en avant parmi [trains] (un groupe de billets par train) : celui qui est en cours,
         * sinon celui qui part le premier. Renvoie son indice et sa mise en avant, ou null.
         */
        fun featured(trains: List<List<Ticket>>, now: LocalDateTime): Pair<Int, TripHighlight>? {
            val lit = trains.mapIndexedNotNull { i, g -> of(g[0], now)?.let { i to it } }
            fun key(p: Pair<Int, TripHighlight>) = trains[p.first][0].departure ?: LocalDateTime.MAX
            return lit.filter { it.second is InProgress }.minByOrNull(::key)
                ?: lit.minByOrNull(::key)
        }
    }
}
