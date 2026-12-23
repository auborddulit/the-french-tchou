package io.github.auborddulit.tchou.data

import io.github.auborddulit.tchou.net.RealtimeInfo
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Ce que le temps réel dit d'un train de l'accueil : supprimé, ou heures réelles de départ et d'arrivée
 * (égales aux heures du billet quand le train est à l'heure).
 */
data class LiveTrip(
    /** La mention, la même que sur l'écran du billet. */
    val status: RealtimeStatus,
    val departure: LocalDateTime,
    val arrival: LocalDateTime,
) {
    /** Retard au départ de la gare de montée, en minutes ; 0 s'il n'y en a pas (à l'heure, en avance, supprimé). */
    val departureDelay: Long get() = (status as? RealtimeStatus.Delayed)?.departure ?: 0

    /** Retard à l'arrivée à la gare de descente, en minutes (une estimation quand la source ne donne pas l'heure d'arrivée) ; 0 s'il n'y en a pas. */
    val arrivalDelay: Long get() = (status as? RealtimeStatus.Delayed)?.arrival ?: 0


    /** Train supprimé, ou qui ne s'arrête plus à la gare de montée : pas de compte à rebours. */
    val cancelled: Boolean get() = status is RealtimeStatus.Cancelled || status is RealtimeStatus.StopDeleted
    val onTime: Boolean get() = status is RealtimeStatus.OnTime

    companion object {
        /** Heure du jour [x] placée le jour le plus proche de [planned] (gère le passage de minuit). */
        private fun near(x: LocalTime, planned: LocalDateTime): LocalDateTime {
            val same = LocalDateTime.of(planned.toLocalDate(), x)
            return listOf(same.minusDays(1), same, same.plusDays(1)).minBy { Duration.between(it, planned).abs() }
        }

        /**
         * Ce que dit [rt] du train du billet [t] ; null si la source n'a pas d'information
         * (ou si le billet n'a pas d'heure de départ) : la carte reste alors celle des horaires du billet.
         * Une information de plus de [maxAge] à [now] est ignorée, sauf un train supprimé (`maxAge` null : jamais ignorée).
         */
        fun of(
            t: Ticket, rt: RealtimeInfo?,
            now: LocalDateTime = LocalDateTime.now(Ticket.ZONE), maxAge: Duration? = MAX_AGE,
        ): LiveTrip? {
            if (rt == null || !rt.known || t.depTime == null) return null
            val dep = t.departure ?: return null
            val arr = t.arrival ?: dep
            // Comme l'écran du billet : la gare de montée telle que la nomme la liste des arrêts, à défaut celle du billet.
            val boardName = t.stops?.let { it.getOrNull(it.indexOfStation(t.from))?.name }
            val status = RealtimeStatus.of(rt, t.from, t.to, boardName)
            if (status is RealtimeStatus.Cancelled || status is RealtimeStatus.StopDeleted) return LiveTrip(status, dep, arr)
            if (status is RealtimeStatus.Unknown) return null
            if (maxAge != null && Duration.between(rt.fetchedAt, now) > maxAge) return null
            // Même lecture que l'écran du billet : l'arrêt de montée, puis l'arrêt de descente.
            val depReal = (boardName?.let { rt.updateFor(it) } ?: rt.updateFor(t.from))?.newDeparture?.let { near(it, dep) }
            val delay = depReal?.let { Duration.between(dep, it).toMinutes() }?.coerceAtLeast(0) ?: 0
            val arrReal = rt.updateFor(t.to)?.newArrival?.let { near(it, arr) } ?: arr.plusMinutes(delay)
            val arrDelay = Duration.between(arr, arrReal).toMinutes().coerceAtLeast(0)
            return LiveTrip(
                status = status,
                departure = if (delay > 0) dep.plusMinutes(delay) else dep,
                arrival = if (arrDelay > 0) arr.plusMinutes(arrDelay) else arr,
            )
        }

        /** Faut-il garder le temps réel [rt] du billet [t] à [now] ? Non s'il est passé, sauf un train supprimé. */
        fun keep(t: Ticket, rt: RealtimeInfo, now: LocalDateTime): Boolean {
            val l = of(t, rt, now, maxAge = null) ?: return true
            return l.cancelled || !t.isPast(now, l)
        }

        /** Au-delà, un temps réel n'est plus affiché (le réseau a pu tomber) : la carte revient aux horaires du billet. */
        val MAX_AGE: Duration = Duration.ofMinutes(10)

        /**
         * Le temps réel que l'accueil affiche à [now], par billet, d'après le dernier temps réel connu ([infos]).
         * À recalculer quand l'heure avance, même sans nouvelle information. En actualisation automatique,
         * une information de plus de [MAX_AGE] n'est plus affichée. En actualisation manuelle ([manual]), elle
         * le reste : l'accueil en donne l'heure (« Temps réel de 15:12 »). Un train supprimé reste affiché dans les deux cas.
         */
        fun shown(tickets: List<Ticket>, infos: Map<String, RealtimeInfo>, now: LocalDateTime, manual: Boolean): Map<String, LiveTrip> =
            tickets.mapNotNull { t -> of(t, infos[t.id], now, maxAge = if (manual) null else MAX_AGE)?.let { t.id to it } }.toMap()

        /** Heure de début de l'actualisation les jours de voyage (heure de Paris). */
        val MORNING: LocalTime = LocalTime.of(4, 0)
        private val EARLY_TRAIN: LocalTime = LocalTime.of(5, 0)

        /**
         * Open data : le flux public ne contient un train qu'à moins d'une heure de son départ
         * (mesuré : 59,9 min au plus, suppressions comprises). On commence 30 minutes plus tôt, par marge.
         */
        val OPEN_DATA_LEAD: Duration = Duration.ofMinutes(90)

        /**
         * L'accueil doit-il actualiser le temps réel du billet [t] à [now] ?
         * API SNCF : le jour du voyage à partir de 4 h (1 h avant le départ pour un train qui part avant 5 h).
         * Open data ([openData]) : 1 h 30 avant le départ, quand le flux peut répondre.
         * Dans les deux cas, jusqu'à l'arrivée réelle de [live] (à défaut, l'arrivée prévue). Jamais un autre jour.
         */
        fun shouldRefresh(t: Ticket, now: LocalDateTime, live: LiveTrip? = null, openData: Boolean = false): Boolean {
            val dep = t.departure ?: return false
            if (t.depTime == null) return false
            val start = if (openData) dep.minus(OPEN_DATA_LEAD)
            else if (t.depTime!!.isBefore(EARLY_TRAIN)) dep.minus(TripHighlight.ADVANCE) else dep.toLocalDate().atTime(MORNING)
            val planned = t.arrival ?: dep
            val end = if (live != null && !live.cancelled) maxOf(live.arrival, planned) else planned
            return !now.isBefore(start) && !now.isAfter(end)
        }
    }
}

/** Le billet est-il passé à [now] ? Un train en retard ne l'est qu'après son arrivée réelle. */
fun Ticket.isPast(now: LocalDateTime, live: LiveTrip?): Boolean {
    val end = if (live != null && !live.cancelled) maxOf(live.arrival, arrival ?: return false) else arrival ?: return false
    return end.isBefore(now)
}
