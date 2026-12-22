package io.github.auborddulit.tchou.data

import io.github.auborddulit.tchou.pdf.TicketParser
import java.time.Duration

/** Deux noms de gare désignent-ils la même gare ? (« Montpellier St Roch » = « MONTPELLIER SAINT-ROCH ») */
fun sameStation(a: String, b: String): Boolean = a.isNotBlank() && stationKey(a) == stationKey(b)

private val SAINT = Regex("""\bsaint\b""")
private val NOT_ALNUM = Regex("""[^a-z0-9]""")
private val stationKeys = java.util.concurrent.ConcurrentHashMap<String, String>()

/**
 * Nom de gare réduit à l'essentiel pour la comparaison (« MONTPELLIER SAINT-ROCH » → « montpellierstroch »).
 * Gardé en mémoire : les mêmes noms sont comparés à chaque affichage de la liste des arrêts.
 */
private fun stationKey(s: String): String {
    stationKeys[s]?.let { return it }
    val key = TicketParser.fold(s).replace(SAINT, "st").replace(NOT_ALNUM, "")
    if (stationKeys.size > 2000) stationKeys.clear()
    stationKeys[s] = key
    return key
}

/** Comparaison un peu plus souple : « Paris Gare de Lyon » = « Paris Gare de Lyon Hall 1 & 2 », « Nîmes » = « Nîmes Centre ». */
fun looseSameStation(a: String, b: String): Boolean {
    if (sameStation(a, b)) return true
    val x = stationKey(a); val y = stationKey(b)
    return x.length >= 5 && y.length >= 5 && (x.startsWith(y) || y.startsWith(x))
}

/**
 * Position de la gare [name] (telle qu'écrite sur le billet) parmi les arrêts du train : le nom exact
 * d'abord, sinon la comparaison souple, celle qui a servi à trouver le train. -1 si elle n'y est pas.
 */
fun List<TrainStop>.indexOfStation(name: String, last: Boolean = false): Int {
    fun pick(same: (String, String) -> Boolean) =
        if (last) indexOfLast { same(it.name, name) } else indexOfFirst { same(it.name, name) }
    return pick(::sameStation).takeIf { it >= 0 } ?: pick(::looseSameStation)
}

/** Attente entre deux billets s'ils forment une correspondance (même gare, moins de 8 h), sinon null. */
fun connectionWait(prev: Ticket, next: Ticket): Duration? {
    if (!sameStation(prev.to, next.from)) return null
    val a = prev.arrival ?: return null
    val d = next.departure ?: return null
    val wait = Duration.between(a, d)
    return wait.takeIf { !it.isNegative && it.toHours() < 8 }
}

/** Le voyage complet dont fait partie ce billet : les billets enchaînés par des correspondances. */
fun journeyOf(ticket: Ticket, all: List<Ticket>): List<Ticket> {
    // Plusieurs passagers sur un même train : un seul billet par train, sinon la chaîne s'arrêterait
    // au billet du voisin (même train, donc pas une correspondance).
    val kept = mutableListOf(ticket)
    for (o in all) if (o.id != ticket.id && kept.none { sameTrain(it, o) }) kept += o
    val sorted = kept.filter { it.departure != null }.sortedBy { it.departure }
    val i = sorted.indexOfFirst { it.id == ticket.id }
    if (i < 0) return listOf(ticket)
    var start = i
    while (start > 0 && connectionWait(sorted[start - 1], sorted[start]) != null) start--
    var end = i
    while (end < sorted.lastIndex && connectionWait(sorted[end], sorted[end + 1]) != null) end++
    return sorted.subList(start, end + 1)
}

/**
 * Deux billets pour le même train et le même trajet : des passagers qui voyagent ensemble.
 * Sans numéro de train ou sans date, on ne peut rien affirmer.
 */
fun sameTrain(a: Ticket, b: Ticket): Boolean =
    a.trainNumber.isNotBlank() && a.trainNumber.trim() == b.trainNumber.trim() &&
        a.date.isNotBlank() && a.date == b.date &&
        a.depTime != null && a.depTime == b.depTime && a.arrTime == b.arrTime &&
        sameStation(a.from, b.from) && sameStation(a.to, b.to)

/** Le billet et ceux des autres passagers du même train, dans l'ordre d'enregistrement. */
fun travellersOf(ticket: Ticket, all: List<Ticket>): List<Ticket> =
    all.filter { it.id == ticket.id || sameTrain(it, ticket) }.sortedWith(compareBy({ it.createdAt }, { it.id }))

/** Regroupe les billets d'un même train, sans changer l'ordre des trains. */
fun groupByTrain(list: List<Ticket>): List<List<Ticket>> {
    val groups = mutableListOf<MutableList<Ticket>>()
    for (t in list) groups.firstOrNull { sameTrain(it[0], t) }?.add(t) ?: groups.add(mutableListOf(t))
    return groups.map { g -> g.sortedWith(compareBy({ it.createdAt }, { it.id })) }
}

/** Nom d'un passager d'un groupe, ou null si le billet ne le dit pas (l'écran affiche alors « Billet 2 »). */
fun travellerName(t: Ticket): String? = t.passenger.ifBlank { null }
