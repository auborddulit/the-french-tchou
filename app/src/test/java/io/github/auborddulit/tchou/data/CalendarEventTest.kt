package io.github.auborddulit.tchou.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

class CalendarEventTest {

    private val texts = object : CalendarTexts {
        override val heading = "Ton voyage"
        override fun departure(date: LocalDate, time: String) = "Départ le $date, $time"
        override fun arrival(time: String) = "Arrivée à $time"
        override fun duration(duration: Duration) = "Durée : ${duration.pretty()}"
        override fun seat(ticket: Ticket) =
            listOf(ticket.coach, ticket.seat).filter { it.isNotBlank() }
        override fun nextTrain(station: String, wait: Duration, train: String) =
            "Correspondance à $station : ${wait.pretty()}, puis $train"
        override fun previousTrain(train: String, station: String, wait: Duration) =
            "Après $train, correspondance à $station : ${wait.pretty()}"
        override fun reference(reference: String) = "Référence : $reference"
    }

    private val ouigo = Ticket(
        id = "a", operator = "OUIGO", trainNumber = "7882", date = "2026-12-08",
        departureTime = "16:02", arrivalTime = "16:41", from = "Perpignan", to = "Narbonne",
        coach = "6", seat = "52", reference = "ABCDEF",
    )
    private val ter = Ticket(
        id = "b", operator = "TER", trainNumber = "876543", date = "2026-12-08",
        departureTime = "17:06", arrivalTime = "18:01", from = "Narbonne", to = "Montpellier",
        reference = "GHIJKL",
    )
    private val third = Ticket(
        id = "c", operator = "TER", trainNumber = "111", date = "2026-12-08",
        departureTime = "18:31", arrivalTime = "19:00", from = "Montpellier", to = "Nîmes",
    )

    private fun event(t: Ticket, all: List<Ticket>) = calendarEvent(t, journeyOf(t, all), texts)

    private fun at(h: Int, m: Int) = LocalDateTime.of(2026, 12, 8, h, m)

    @Test
    fun premierBilletDUnVoyage() {
        val e = event(ouigo, listOf(ouigo, ter))
        assertEquals("Perpignan → Narbonne", e.title)
        assertEquals("Perpignan", e.location)
        assertEquals(at(16, 2), e.start)
        assertEquals(at(16, 41), e.end)
        assertEquals(
            """
            Ton voyage
            Perpignan → Narbonne
            Départ le 2026-12-08, 16:02
            Arrivée à 16:41
            Durée : 39 min

            OUIGO 7882 · 16:02 Perpignan → 16:41 Narbonne
                6 - 52
            Correspondance à Narbonne : 25 min, puis TER 876543

            Référence : ABCDEF
            """.trimIndent(),
            e.description,
        )
    }

    @Test
    fun secondBilletDUnVoyage() {
        val e = event(ter, listOf(ouigo, ter))
        assertEquals("Narbonne → Montpellier", e.title)
        assertEquals("Narbonne", e.location)
        assertEquals(at(17, 6), e.start)
        assertEquals(at(18, 1), e.end)
        assertEquals(
            """
            Ton voyage
            Narbonne → Montpellier
            Départ le 2026-12-08, 17:06
            Arrivée à 18:01
            Durée : 55 min

            Après OUIGO 7882, correspondance à Narbonne : 25 min
            TER 876543 · 17:06 Narbonne → 18:01 Montpellier

            Référence : GHIJKL
            """.trimIndent(),
            e.description,
        )
    }

    @Test
    fun billetDuMilieuALesDeuxLignes() {
        val lines = event(ter, listOf(third, ouigo, ter)).description.lines()
        assertEquals(
            listOf(
                "Après OUIGO 7882, correspondance à Narbonne : 25 min",
                "TER 876543 · 17:06 Narbonne → 18:01 Montpellier",
                "Correspondance à Montpellier : 30 min, puis TER 111",
            ),
            lines.subList(6, 9),
        )
    }

    @Test
    fun billetSeul() {
        assertEquals(
            """
            Ton voyage
            Perpignan → Narbonne
            Départ le 2026-12-08, 16:02
            Arrivée à 16:41
            Durée : 39 min

            OUIGO 7882 · 16:02 Perpignan → 16:41 Narbonne
                6 - 52

            Référence : ABCDEF
            """.trimIndent(),
            event(ouigo, listOf(ouigo)).description,
        )
    }

    @Test
    fun sansHeureDArriveeNiDate() {
        val noArrival = event(ouigo.copy(arrivalTime = ""), emptyList())
        assertEquals(at(16, 2), noArrival.start)
        assertEquals(at(16, 2), noArrival.end)

        val noDate = event(ouigo.copy(date = ""), listOf(ter))
        assertNull(noDate.start)
        assertNull(noDate.end)
        assertEquals("Perpignan → Narbonne", noDate.title)
    }
}
