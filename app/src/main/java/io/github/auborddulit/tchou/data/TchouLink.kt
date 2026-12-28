package io.github.auborddulit.tchou.data

import java.net.URLDecoder
import java.net.URLEncoder
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime

/**
 * Le lien `tchou://billet?date=2026-12-20&de=…&a=…&heure=08:12` envoyé par Dirty Hurry, ou par Padpermi, son ancien
 * nom (même format dans les deux applis). Tchou n'envoie rien en retour : il ouvre le billet, ou la liste des voyages.
 * Tchou écrit aussi ce lien dans la note des événements d'agenda.
 */
object TchouLink {
    /** Ce que le lien demande : le train du [date] de la gare [from] à la gare [to], parti à [time]. */
    data class Request(val date: LocalDate, val from: String, val to: String, val time: LocalTime)

    /** Lit le lien ; null s'il est incomplet ou illisible, ou si ce n'est pas un lien « billet ». */
    fun parse(link: String?): Request? {
        if (link == null) return null
        val (head, query) = link.substringBefore('#').let { it.substringBefore('?') to it.substringAfter('?', "") }
        if (!head.equals("tchou://billet", ignoreCase = true) && !head.equals("tchou://billet/", ignoreCase = true)) return null
        val params = query.split('&').filter { it.isNotEmpty() }.associate {
            decode(it.substringBefore('=')) to decode(it.substringAfter('=', ""))
        }
        val from = params["de"]?.trim().orEmpty()
        val to = params["a"]?.trim().orEmpty()
        if (from.isEmpty() || to.isEmpty()) return null
        val date = runCatching { LocalDate.parse(params["date"]?.trim().orEmpty()) }.getOrNull() ?: return null
        val time = runCatching { LocalTime.parse(params["heure"]?.trim().orEmpty()) }.getOrNull() ?: return null
        return Request(date, from, to, time)
    }

    /** Le lien qui rouvre ce billet ; null s'il manque la date, l'heure de départ ou une gare ([parse] le refuserait). */
    fun of(ticket: Ticket): String? {
        val date = ticket.localDate ?: return null
        val time = ticket.depTime ?: return null
        val from = ticket.from.trim()
        val to = ticket.to.trim()
        if (from.isEmpty() || to.isEmpty()) return null
        return "tchou://billet?date=$date&de=${encode(from)}&a=${encode(to)}&heure=${Ticket.formatTime(time)}"
    }

    private fun encode(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun decode(s: String): String = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)

    /**
     * Le billet du même jour entre les mêmes gares : les noms identiques d'abord, sinon la comparaison souple.
     * S'il y en a plusieurs, celui dont l'heure de départ est la plus proche de celle du lien.
     */
    fun find(request: Request, tickets: List<Ticket>): Ticket? {
        val sameDay = tickets.filter { it.localDate == request.date }
        fun pick(same: (String, String) -> Boolean) =
            sameDay.filter { same(it.from, request.from) && same(it.to, request.to) }
        val candidates = pick(::sameStation).ifEmpty { pick(::looseSameStation) }
        return candidates.minByOrNull { gap(it, request.time) }
    }

    private fun gap(t: Ticket, time: LocalTime): Long =
        t.depTime?.let { Duration.between(it, time).abs().toMinutes() } ?: Long.MAX_VALUE
}
