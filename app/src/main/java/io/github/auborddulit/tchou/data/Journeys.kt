package io.github.auborddulit.tchou.data

import io.github.auborddulit.tchou.pdf.TicketParser
import java.time.Duration

/** Deux noms de gare désignent-ils la même gare ? (« Montpellier St Roch » = « MONTPELLIER SAINT-ROCH ») */
fun sameStation(a: String, b: String): Boolean {
    fun n(s: String) = TicketParser.fold(s).replace(Regex("""\bsaint\b"""), "st").replace(Regex("""[^a-z0-9]"""), "")
    return a.isNotBlank() && n(a) == n(b)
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
    val sorted = all.filter { it.departure != null }.sortedBy { it.departure }
    val i = sorted.indexOfFirst { it.id == ticket.id }
    if (i < 0) return listOf(ticket)
    var start = i
    while (start > 0 && connectionWait(sorted[start - 1], sorted[start]) != null) start--
    var end = i
    while (end < sorted.lastIndex && connectionWait(sorted[end], sorted[end + 1]) != null) end++
    return sorted.subList(start, end + 1)
}
