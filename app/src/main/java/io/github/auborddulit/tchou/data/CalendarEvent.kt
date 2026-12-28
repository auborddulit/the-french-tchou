package io.github.auborddulit.tchou.data

import java.time.Duration
import java.time.LocalDateTime

/** L'événement d'agenda d'un billet, prêt à remettre à l'appli de calendrier. */
data class CalendarEvent(
    val title: String,
    /** Le train, la voiture et la place : « OUIGO 7882 · Voiture 6 · Place 652 ». */
    val location: String,
    /** Heures de Paris ; null si le billet n'a pas de date. */
    val start: LocalDateTime?,
    val end: LocalDateTime?,
    val description: String,
)

/** Les textes de l'événement, dans la langue de l'appli. */
interface CalendarTexts {
    fun coach(coach: String): String
    fun seat(seat: String): String
    /** Plusieurs places dans la même voiture : « Places 652, 653 ». */
    fun seats(seats: String): String
    val firstClass: String
    val secondClass: String
    /** Une classe saisie à la main, autre que 1 ou 2. */
    fun otherClass(travelClass: String): String
    fun passenger(name: String): String
    /** Passager dont le billet ne dit pas le nom, dans un groupe : « Billet 2 ». */
    fun unnamedPassenger(number: Int): String
    fun reference(reference: String): String
    /** Correspondance après ce train. */
    fun nextTrain(station: String, wait: Duration, train: String): String
    /** Le train suivant avec son départ, sa gare d'arrivée et, si on la connaît, son heure d'arrivée. */
    fun nextTrainTimes(train: String, departure: String, station: String, arrival: String?): String
    /** Correspondance avant ce train. */
    fun previousTrain(train: String, station: String, wait: Duration): String
    /** La ligne qui précède le lien du billet. */
    val openInTchou: String
}

/**
 * Un événement pour le train de [ticket], du départ à l'arrivée. [all] sont tous les billets enregistrés :
 * on y trouve les autres passagers du même train (voir [travellersOf]) et les trains en correspondance
 * (voir [journeyOf]).
 */
fun calendarEvent(ticket: Ticket, all: List<Ticket>, texts: CalendarTexts): CalendarEvent {
    val travellers = travellersOf(ticket, all).ifEmpty { listOf(ticket) }
    val blocks = buildList {
        add(trainAndPassengers(ticket, travellers, texts))
        add(connections(ticket, journeyOf(ticket, all), texts))
        add(listOfNotNull(texts.openInTchou, TchouLink.of(ticket)))
    }
    val description = blocks.filter { it.isNotEmpty() }.joinToString("\n\n") { it.joinToString("\n") }
    return CalendarEvent(
        "${ticket.from} → ${ticket.to}", location(travellers, ticket, texts),
        ticket.departure, ticket.arrival, description,
    )
}

/**
 * Seul : voiture et place, à défaut la classe. À plusieurs : les places si tout le monde est dans la même
 * voiture, sinon le train seul (le détail est dans la note).
 */
private fun location(travellers: List<Ticket>, ticket: Ticket, texts: CalendarTexts): String {
    val details = if (travellers.size == 1) {
        buildList {
            if (ticket.coach.isNotBlank()) add(texts.coach(ticket.coach))
            if (ticket.seat.isNotBlank()) add(texts.seat(ticket.seat))
            if (isEmpty() && ticket.travelClass.isNotBlank()) add(travelClass(ticket, texts))
        }
    } else {
        val coach = travellers.map { it.coach.trim() }.distinct().singleOrNull().orEmpty()
        buildList {
            if (coach.isNotEmpty()) {
                add(texts.coach(coach))
                if (travellers.all { it.seat.isNotBlank() }) {
                    val seats = travellers.map { it.seat.trim() }.distinct()
                        .sortedWith(compareBy<String>({ it.toIntOrNull() ?: Int.MAX_VALUE }, { it }))
                    add(seats.singleOrNull()?.let(texts::seat) ?: texts.seats(seats.joinToString(", ")))
                }
            }
        }
    }
    return (listOf(ticket.title) + details).joinToString(" · ")
}

private fun travelClass(t: Ticket, texts: CalendarTexts): String = when (t.travelClass.trim()) {
    "1" -> texts.firstClass
    "2" -> texts.secondClass
    else -> texts.otherClass(t.travelClass.trim())
}

/** « Voiture 6 · Place 652 · 2e classe », ou rien. */
private fun seatLine(t: Ticket, texts: CalendarTexts): String? = buildList {
    if (t.coach.isNotBlank()) add(texts.coach(t.coach))
    if (t.seat.isNotBlank()) add(texts.seat(t.seat))
    if (t.travelClass.isNotBlank()) add(travelClass(t, texts))
}.joinToString(" · ").ifEmpty { null }

/** Le train et sa durée, puis les passagers : un bloc chacun s'ils sont plusieurs. */
private fun trainAndPassengers(ticket: Ticket, travellers: List<Ticket>, texts: CalendarTexts): List<String> = buildList {
    // Sans les deux heures, la durée calculée serait fausse.
    val duration = ticket.duration?.takeIf { ticket.depTime != null && ticket.arrTime != null }
    add(listOfNotNull(ticket.title, duration?.pretty()).joinToString(" · "))
    fun referenceLine(t: Ticket) = t.reference.takeIf { it.isNotBlank() }?.let(texts::reference)
    if (travellers.size == 1) {
        addAll(listOfNotNull(seatLine(ticket, texts), travellerName(ticket)?.let(texts::passenger), referenceLine(ticket)))
    } else {
        travellers.forEachIndexed { i, t ->
            add("")
            add(travellerName(t) ?: texts.unnamedPassenger(i + 1))
            addAll(listOfNotNull(seatLine(t, texts), referenceLine(t)))
        }
    }
}

/** La correspondance avec le train précédent et avec le suivant, s'il y en a. */
private fun connections(ticket: Ticket, journey: List<Ticket>, texts: CalendarTexts): List<String> {
    val i = journey.indexOfFirst { it.id == ticket.id }
    if (i < 0) return emptyList()
    val previous = journey.getOrNull(i - 1)
    val next = journey.getOrNull(i + 1)
    return buildList {
        if (previous != null) {
            connectionWait(previous, ticket)?.let { add(texts.previousTrain(previous.title, ticket.from, it)) }
        }
        if (next != null) {
            connectionWait(ticket, next)?.let { wait ->
                val departure = next.depTime
                val train = if (departure == null || next.to.isBlank()) next.title else texts.nextTrainTimes(
                    next.title, Ticket.formatTime(departure), next.to, next.arrTime?.let(Ticket::formatTime),
                )
                add(texts.nextTrain(next.from, wait, train))
            }
        }
    }
}
