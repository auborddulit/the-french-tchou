package io.github.auborddulit.tchou.ui

import androidx.compose.runtime.saveable.listSaver
import io.github.auborddulit.tchou.data.Ticket
import io.github.auborddulit.tchou.pdf.ParsedTicket
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Champs modifiables d'un billet, en texte libre. */
data class TicketForm(
    val operator: String = "",
    val trainNumber: String = "",
    val date: String = "",
    val departureTime: String = "",
    val arrivalTime: String = "",
    val from: String = "",
    val to: String = "",
    val coach: String = "",
    val seat: String = "",
    val travelClass: String = "",
    val reference: String = "",
    val passenger: String = "",
    val price: String = "",
) {
    val dateValid: Boolean get() = parseDate(date) != null
    val departureValid: Boolean get() = departureTime.isBlank() || Ticket.parseTime(departureTime) != null
    val arrivalValid: Boolean get() = arrivalTime.isBlank() || Ticket.parseTime(arrivalTime) != null

    /** Enregistrable : une date ou une heure remplie mais incomprise serait enregistrée vide, sans prévenir. */
    val valid: Boolean get() = (date.isBlank() || dateValid) && departureValid && arrivalValid

    fun toTicket(base: Ticket): Ticket = base.copy(
        operator = operator.trim(),
        trainNumber = trainNumber.trim(),
        date = parseDate(date)?.toString() ?: "",
        departureTime = Ticket.parseTime(departureTime)?.toString() ?: "",
        arrivalTime = Ticket.parseTime(arrivalTime)?.toString() ?: "",
        from = from.trim(),
        to = to.trim(),
        coach = coach.trim(),
        seat = seat.trim(),
        travelClass = travelClass.trim(),
        reference = reference.trim().uppercase(),
        passenger = passenger.trim(),
        price = price.trim(),
    )

    companion object {
        /** Pour garder la saisie en cours quand l'écran est recréé (rotation du téléphone…). */
        val Saver = listSaver<TicketForm, String>(
            save = {
                listOf(
                    it.operator, it.trainNumber, it.date, it.departureTime, it.arrivalTime, it.from, it.to,
                    it.coach, it.seat, it.travelClass, it.reference, it.passenger, it.price,
                )
            },
            restore = { v ->
                TicketForm(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8], v[9], v[10], v[11], v[12])
            },
        )

        private val FR = DateTimeFormatter.ofPattern("dd/MM/yyyy")

        fun parseDate(s: String): LocalDate? {
            val m = Regex("""^\s*(\d{1,2})[/.\- ](\d{1,2})[/.\- ](\d{2,4})\s*$""").find(s) ?: return null
            val y = m.groupValues[3].toInt().let { if (it < 100) 2000 + it else it }
            return runCatching { LocalDate.of(y, m.groupValues[2].toInt(), m.groupValues[1].toInt()) }.getOrNull()
        }

        private fun showTime(hhmm: String) = Ticket.parseTime(hhmm)?.let { Ticket.formatTime(it) } ?: hhmm

        fun from(p: ParsedTicket) = TicketForm(
            operator = p.operator, trainNumber = p.trainNumber, date = p.date?.format(FR) ?: "",
            departureTime = showTime(p.departureTime), arrivalTime = showTime(p.arrivalTime),
            from = p.from, to = p.to, coach = p.coach, seat = p.seat, travelClass = p.travelClass,
            reference = p.reference, passenger = p.passenger, price = p.price,
        )

        fun from(t: Ticket) = TicketForm(
            operator = t.operator, trainNumber = t.trainNumber, date = t.localDate?.format(FR) ?: "",
            departureTime = showTime(t.departureTime), arrivalTime = showTime(t.arrivalTime),
            from = t.from, to = t.to, coach = t.coach, seat = t.seat, travelClass = t.travelClass,
            reference = t.reference, passenger = t.passenger, price = t.price,
        )
    }
}
