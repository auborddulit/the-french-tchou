package io.github.auborddulit.tchou.data

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** L'événement d'agenda d'un billet, prêt à remettre à l'appli de calendrier. */
data class CalendarEvent(
    val title: String,
    /** Gare de départ (vide si le billet ne la donne pas). */
    val location: String,
    /** Heures de Paris ; null si le billet n'a pas de date. */
    val start: LocalDateTime?,
    val end: LocalDateTime?,
    val description: String,
)

/** Les textes de la note, dans la langue de l'appli. */
interface CalendarTexts {
    val heading: String
    fun departure(date: LocalDate, time: String): String
    fun arrival(time: String): String
    fun duration(duration: Duration): String
    /** Voiture et place, ou à défaut la classe. */
    fun seat(ticket: Ticket): List<String>
    /** Correspondance après ce train. */
    fun nextTrain(station: String, wait: Duration, train: String): String
    /** Correspondance avant ce train. */
    fun previousTrain(train: String, station: String, wait: Duration): String
    fun reference(reference: String): String
}

/**
 * Un événement par billet, du départ à l'arrivée de son train. [journey] est le voyage dont fait partie
 * [ticket] (voir [journeyOf]) : il ne sert qu'à dire dans la note la correspondance avec le train voisin.
 */
fun calendarEvent(ticket: Ticket, journey: List<Ticket>, texts: CalendarTexts): CalendarEvent {
    val i = journey.indexOfFirst { it.id == ticket.id }
    val previous = if (i > 0) journey[i - 1] else null
    val next = if (i >= 0) journey.getOrNull(i + 1) else null
    val title = "${ticket.from} → ${ticket.to}"

    val description = buildString {
        appendLine(texts.heading)
        appendLine(title)
        ticket.departure?.let { appendLine(texts.departure(it.toLocalDate(), Ticket.formatTime(ticket.depTime))) }
        appendLine(texts.arrival(Ticket.formatTime(ticket.arrTime)))
        ticket.duration?.let { appendLine(texts.duration(it)) }
        appendLine()
        if (previous != null) {
            connectionWait(previous, ticket)?.let { appendLine(texts.previousTrain(previous.title, ticket.from, it)) }
        }
        appendLine("${ticket.title} · ${Ticket.formatTime(ticket.depTime)} ${ticket.from} → ${Ticket.formatTime(ticket.arrTime)} ${ticket.to}")
        val seat = texts.seat(ticket)
        if (seat.isNotEmpty()) appendLine("    " + seat.joinToString(" - "))
        if (next != null) {
            connectionWait(ticket, next)?.let { appendLine(texts.nextTrain(next.from, it, next.title)) }
        }
        if (ticket.reference.isNotBlank()) {
            appendLine()
            append(texts.reference(ticket.reference))
        }
    }.trim()

    return CalendarEvent(title, ticket.from, ticket.departure, ticket.arrival, description)
}
