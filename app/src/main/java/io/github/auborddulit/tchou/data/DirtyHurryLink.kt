package io.github.auborddulit.tchou.data

import java.net.URLEncoder
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Les liens `dirtyhurry://itineraire?gare=…&heure=…&sens=…` envoyés à Dirty Hurry (même format dans les deux applis),
 * ou `padpermi://itineraire?…` à Padpermi, son ancien nom, tant que Dirty Hurry n'est pas installé.
 * Seuls la gare et l'heure sortent de Tchou : jamais le nom, la référence, la voiture, la place ni le code.
 */
object DirtyHurryLink {
    /**
     * Les applis d'itinéraires connues, dans l'ordre où on les cherche. L'identifiant [id] dit si l'appli est installée,
     * et le lien ne part qu'à elle ; [scheme] est le début de son lien, [label] son nom à l'écran.
     */
    enum class App(val id: String, val scheme: String, val label: String) {
        DIRTY_HURRY("io.github.auborddulit.dirtyhurry", "dirtyhurry", "Dirty Hurry"),

        /** L'ancien nom, à retirer quand plus personne n'a Padpermi (ticket 64). */
        PADPERMI("io.github.auborddulit.padpermi", "padpermi", "Padpermi");

        /** Le lien sans gare ni heure, pour savoir si l'appli est installée. */
        val base: String get() = "$scheme://itineraire"
    }

    /** L'appli à ouvrir : Dirty Hurry, sinon Padpermi, sinon null. */
    fun find(installed: (App) -> Boolean): App? = App.entries.firstOrNull(installed)

    /** Marge avant le départ du train pour « Rejoindre la gare de départ ». */
    val MARGIN: Duration = Duration.ofMinutes(10)

    private val HEURE = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")

    /** Ce que propose un bouton : rejoindre la gare de départ, ou continuer après l'arrivée. */
    enum class Kind { JOIN, CONTINUE }

    /** Un bouton, avec le lien à envoyer. */
    data class Action(val kind: Kind, val link: String)

    fun link(app: App, station: String, time: LocalDateTime, arrive: Boolean): String =
        "${app.base}?gare=${enc(station)}&heure=${time.format(HEURE)}&sens=${if (arrive) "arriver" else "partir"}"

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /**
     * Les boutons à afficher pour le voyage [journey] (billets enchaînés, dans l'ordre) à [now], avec les liens de [app].
     * [live] : le temps réel déjà en mémoire d'un billet, ou null. Aucun bouton si un train est supprimé ;
     * « Rejoindre… » disparaît au départ prévu du premier train, « Continuer… » à l'arrivée du dernier.
     */
    fun actions(app: App, journey: List<Ticket>, now: LocalDateTime, live: (Ticket) -> LiveTrip? = { null }): List<Action> {
        if (journey.isEmpty() || journey.any { live(it)?.cancelled == true }) return emptyList()
        val first = journey.first()
        val last = journey.last()
        val out = mutableListOf<Action>()
        val dep = first.departure
        if (first.depTime != null && dep != null && first.from.isNotBlank() && now.isBefore(dep)) {
            out += Action(Kind.JOIN, link(app, officialName(first, first.from, false), dep.minus(MARGIN), arrive = true))
        }
        val lastLive = live(last)
        val arr = lastLive?.arrival ?: last.arrival
        if (arr != null && last.to.isNotBlank() && !last.isPast(now, lastLive)) {
            out += Action(Kind.CONTINUE, link(app, officialName(last, last.to, true), arr, arrive = false))
        }
        return out
    }

    /** Le nom de la liste des arrêts du train quand on l'a, sinon celui du billet. */
    private fun officialName(t: Ticket, written: String, last: Boolean): String {
        val stops = t.stops ?: return written
        val i = stops.indexOfStation(written, last)
        return if (i >= 0) stops[i].name.ifBlank { written } else written
    }
}
