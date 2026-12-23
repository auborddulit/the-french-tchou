package io.github.auborddulit.tchou.data

import io.github.auborddulit.tchou.net.RealtimeInfo
import java.time.Duration
import java.time.LocalTime

/**
 * Ce que le temps réel dit d'un train, lu une seule fois pour l'accueil et pour l'écran du billet :
 * les deux affichent la même mention.
 */
sealed interface RealtimeStatus {
    /** Train supprimé. */
    data object Cancelled : RealtimeStatus

    /** Le train ne s'arrête plus à la gare de montée. */
    data object StopDeleted : RealtimeStatus

    /**
     * Retard chiffré, en minutes : au [departure] de la gare de montée, à l'[arrival] à la gare de descente,
     * ou aux deux (0 = à l'heure ; jamais deux zéros). Quand la source ne donne pas l'heure réelle d'arrivée,
     * [arrival] reprend le retard du départ : c'est une estimation.
     */
    data class Delayed(val departure: Long, val arrival: Long) : RealtimeStatus

    /** Perturbation signalée, sans aucun retard chiffré. */
    data object Disrupted : RealtimeStatus

    /** La source n'a aucune information sur ce train. */
    data object Unknown : RealtimeStatus

    data object OnTime : RealtimeStatus

    /** Vrai pour tout ce qui n'est ni « à l'heure » ni « inconnu » : l'accueil ne dit jamais « À l'heure » alors. */
    val problem: Boolean get() = this !is OnTime && this !is Unknown

    companion object {
        /** Retard de [base] à [now] ; un retard qui franchit minuit (23h55 → 00h10) vaut +15 min, et non -1425. */
        internal fun delay(base: LocalTime?, now: LocalTime?): Long? {
            if (base == null || now == null) return null
            return Duration.between(base, now).toMinutes().let { if (it < -720) it + 1440 else it }
        }

        /**
         * Lecture de [rt] pour un billet de [from] à [to]. [boardName] : la gare de montée telle que la nomme
         * la liste des arrêts (le billet l'écrit parfois autrement).
         */
        fun of(rt: RealtimeInfo, from: String, to: String, boardName: String? = null): RealtimeStatus {
            val board = boardName?.let { rt.updateFor(it) } ?: rt.updateFor(from)
            val alight = rt.updateFor(to)
            // Un retard nul ou négatif (avance) ne compte pas.
            val departureDelay = board?.let { delay(it.baseDeparture, it.newDeparture) }?.coerceAtLeast(0) ?: 0
            // Heure réelle d'arrivée inconnue de la source : le retard du départ est reporté à l'arrivée.
            val arrivalDelay = alight?.let { delay(it.baseArrival, it.newArrival) }?.coerceAtLeast(0) ?: departureDelay
            return when {
                rt.cancelled -> Cancelled
                board?.deleted == true -> StopDeleted
                departureDelay > 0 || arrivalDelay > 0 -> Delayed(departureDelay, arrivalDelay)
                rt.disrupted -> Disrupted
                !rt.known -> Unknown
                else -> OnTime
            }
        }
    }
}

/** Un retard à écrire, avec l'heure réelle correspondante (null si elle n'est pas connue). */
data class DelayAt(val minutes: Long, val time: LocalTime?)

/** Ce que la ligne « Temps réel » de l'écran du billet écrit d'un retard : seulement ce qui est en retard. */
data class ShownDelays(val departure: DelayAt?, val arrival: DelayAt?)

/**
 * Les retards de [this] à écrire pour le billet [t], avec leurs heures réelles lues dans [rt].
 * [boardName] : la gare de montée telle que la nomme la liste des arrêts. L'heure d'une arrivée estimée
 * (la source ne la donne pas) est l'heure prévue plus le retard.
 */
fun RealtimeStatus.Delayed.shown(t: Ticket, rt: RealtimeInfo, boardName: String? = null): ShownDelays {
    val board = boardName?.let { rt.updateFor(it) } ?: rt.updateFor(t.from)
    val alight = rt.updateFor(t.to)
    return ShownDelays(
        departure = if (departure > 0) DelayAt(departure, board?.newDeparture) else null,
        arrival = if (arrival > 0) DelayAt(arrival, alight?.newArrival ?: (alight?.baseArrival ?: t.arrTime)?.plusMinutes(arrival)) else null,
    )
}
