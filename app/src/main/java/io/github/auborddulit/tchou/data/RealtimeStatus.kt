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

    /** Retard au départ de la gare de montée, en minutes (toujours > 0). */
    data class Delayed(val minutes: Long) : RealtimeStatus

    /** Perturbation signalée, sans retard chiffré au départ (y compris un retard à l'arrivée seulement). */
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
            val departureDelay = board?.let { delay(it.baseDeparture, it.newDeparture) }?.takeIf { it > 0 }
            val arrivalDelay = alight?.let { delay(it.baseArrival, it.newArrival) }?.takeIf { it > 0 }
            return when {
                rt.cancelled -> Cancelled
                board?.deleted == true -> StopDeleted
                departureDelay != null -> Delayed(departureDelay)
                rt.disrupted || arrivalDelay != null -> Disrupted
                !rt.known -> Unknown
                else -> OnTime
            }
        }
    }
}
