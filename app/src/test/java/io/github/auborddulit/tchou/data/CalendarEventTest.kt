package io.github.auborddulit.tchou.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.LocalDateTime

class CalendarEventTest {

    private val texts = object : CalendarTexts {
        override fun coach(coach: String) = "Voiture $coach"
        override fun seat(seat: String) = "Place $seat"
        override fun seats(seats: String) = "Places $seats"
        override val firstClass = "1re classe"
        override val secondClass = "2e classe"
        override fun otherClass(travelClass: String) = "Classe $travelClass"
        override fun passenger(name: String) = "Passager : $name"
        override fun unnamedPassenger(number: Int) = "Billet $number"
        override fun reference(reference: String) = "Référence : $reference"
        override fun nextTrain(station: String, wait: Duration, train: String) =
            "Correspondance à $station : ${wait.pretty()},\npuis $train"
        override fun nextTrainTimes(train: String, departure: String, station: String, arrival: String?) =
            if (arrival == null) "$train ($departure → $station)" else "$train ($departure → $station, $arrival)"
        override fun previousTrain(train: String, station: String, wait: Duration) =
            "Après $train, correspondance à $station : ${wait.pretty()}"
        override val openInTchou = "Billet et code dans The French Tchou"
    }

    private val ouigo = Ticket(
        id = "a", operator = "OUIGO", trainNumber = "7882", date = "2026-12-17",
        departureTime = "16:02", arrivalTime = "16:41", from = "Perpignan", to = "Narbonne",
        coach = "6", seat = "652", travelClass = "2", reference = "4X7K2Q", passenger = "Camille Martin",
        createdAt = 1,
    )
    private val ter = Ticket(
        id = "b", operator = "TER", trainNumber = "876543", date = "2026-12-17",
        departureTime = "17:06", arrivalTime = "18:01", from = "Narbonne", to = "Montpellier",
        reference = "GHIJKL", createdAt = 2,
    )
    private val third = Ticket(
        id = "c", operator = "TER", trainNumber = "111", date = "2026-12-17",
        departureTime = "18:31", arrivalTime = "19:00", from = "Montpellier", to = "Nîmes", createdAt = 3,
    )
    private val sacha = ouigo.copy(id = "d", seat = "653", passenger = "Sacha Durand", createdAt = 4)

    private val link = "tchou://billet?date=2026-12-17&de=Perpignan&a=Narbonne&heure=16:02"

    private fun event(t: Ticket, vararg all: Ticket) = calendarEvent(t, all.toList(), texts)

    private fun at(h: Int, m: Int) = LocalDateTime.of(2026, 12, 17, h, m)

    @Test
    fun billetDeLExempleDuTicket() {
        val e = event(ouigo, ouigo, ter)
        assertEquals("Perpignan → Narbonne", e.title)
        assertEquals("OUIGO 7882 · Voiture 6 · Place 652", e.location)
        assertEquals(at(16, 2), e.start)
        assertEquals(at(16, 41), e.end)
        assertEquals(
            """
            OUIGO 7882 · 39 min
            Voiture 6 · Place 652 · 2e classe
            Passager : Camille Martin
            Référence : 4X7K2Q

            Correspondance à Narbonne : 25 min,
            puis TER 876543 (17:06 → Montpellier, 18:01)

            Billet et code dans The French Tchou
            $link
            """.trimIndent(),
            e.description,
        )
    }

    @Test
    fun secondTrainSansVoiturePlaceNiNom() {
        val e = event(ter, ouigo, ter)
        assertEquals("TER 876543", e.location)
        assertEquals(
            """
            TER 876543 · 55 min
            Référence : GHIJKL

            Après OUIGO 7882, correspondance à Narbonne : 25 min

            Billet et code dans The French Tchou
            tchou://billet?date=2026-12-17&de=Narbonne&a=Montpellier&heure=17:06
            """.trimIndent(),
            e.description,
        )
    }

    @Test
    fun billetDuMilieuALesDeuxCorrespondances() {
        val e = event(ter, third, ouigo, ter)
        assertEquals(
            "Après OUIGO 7882, correspondance à Narbonne : 25 min\n" +
                "Correspondance à Montpellier : 30 min,\npuis TER 111 (18:31 → Nîmes, 19:00)",
            e.description.split("\n\n")[1],
        )
    }

    @Test
    fun trainSuivantSansHeureDArrivee() {
        val e = event(ouigo, ouigo, ter.copy(arrivalTime = ""))
        assertEquals("puis TER 876543 (17:06 → Montpellier)", e.description.split("\n\n")[1].lines()[1])
    }

    @Test
    fun billetSeulSansBlocCorrespondance() {
        assertEquals(
            """
            OUIGO 7882 · 39 min
            Voiture 6 · Place 652 · 2e classe
            Passager : Camille Martin
            Référence : 4X7K2Q

            Billet et code dans The French Tchou
            $link
            """.trimIndent(),
            event(ouigo, ouigo).description,
        )
    }

    @Test
    fun classeSeuleDansLeLieu() {
        val noSeat = ouigo.copy(coach = "", seat = "")
        assertEquals("OUIGO 7882 · 2e classe", event(noSeat, noSeat).location)
        assertEquals("OUIGO 7882 · 1re classe", event(noSeat.copy(travelClass = "1"), noSeat).location)
        assertEquals("OUIGO 7882 · Classe Affaires", event(noSeat.copy(travelClass = "Affaires"), noSeat).location)
        assertEquals("OUIGO 7882", event(noSeat.copy(travelClass = ""), noSeat).location)
    }

    @Test
    fun deuxPassagersDansLaMemeVoiture() {
        // Le billet affiché ne change rien à l'ordre des passagers ; les places sont dans l'ordre croissant.
        val e = event(sacha, sacha, ouigo, ter)
        assertEquals("OUIGO 7882 · Voiture 6 · Places 652, 653", e.location)
        assertEquals(
            """
            OUIGO 7882 · 39 min

            Camille Martin
            Voiture 6 · Place 652 · 2e classe
            Référence : 4X7K2Q

            Sacha Durand
            Voiture 6 · Place 653 · 2e classe
            Référence : 4X7K2Q

            Correspondance à Narbonne : 25 min,
            puis TER 876543 (17:06 → Montpellier, 18:01)

            Billet et code dans The French Tchou
            $link
            """.trimIndent(),
            e.description,
        )
    }

    @Test
    fun lieuAPlusieurs() {
        fun location(other: Ticket) = event(ouigo, ouigo, other).location
        assertEquals("OUIGO 7882", location(sacha.copy(coach = "7")))
        assertEquals("OUIGO 7882", location(sacha.copy(coach = "")))
        assertEquals("OUIGO 7882 · Voiture 6", location(sacha.copy(seat = "")))
        assertEquals("OUIGO 7882 · Voiture 6 · Place 652", location(sacha.copy(seat = "652")))
        assertEquals("OUIGO 7882 · Voiture 6 · Places 99, 652", location(sacha.copy(seat = "99")))
    }

    @Test
    fun passagerSansNom() {
        assertFalse(event(ouigo.copy(passenger = ""), ouigo.copy(passenger = "")).description.contains("Passager"))
        val lines = event(ouigo, ouigo, sacha.copy(passenger = "", reference = "")).description.lines()
        assertEquals(listOf("Billet 2", "Voiture 6 · Place 653 · 2e classe", ""), lines.subList(6, 9))
    }

    @Test
    fun leLienDeLaNoteRetrouveLeBillet() {
        val t = ouigo.copy(from = "Montpellier Saint-Roch", to = "Béziers & Sète + Nîmes")
        val written = event(t, t).description.lines().last()
        val request = TchouLink.parse(written)!!
        assertEquals(t.from, request.from)
        assertEquals(t.to, request.to)
        assertEquals(t, TchouLink.find(request, listOf(ter, t)))
    }

    @Test
    fun pasDeLienQueTchouNeSauraitPasRelire() {
        listOf(
            ouigo.copy(date = ""), ouigo.copy(departureTime = ""),
            ouigo.copy(from = ""), ouigo.copy(to = " "),
        ).forEach { t ->
            assertNull(TchouLink.of(t))
            assertEquals("Billet et code dans The French Tchou", event(t, t).description.lines().last())
        }
    }

    @Test
    fun sansHeureDArriveeNiDate() {
        val noArrival = event(ouigo.copy(arrivalTime = ""))
        assertEquals(at(16, 2), noArrival.start)
        assertEquals(at(16, 2), noArrival.end)
        assertEquals("OUIGO 7882", noArrival.description.lines().first())
        assertEquals(link, noArrival.description.lines().last())

        val noDate = event(ouigo.copy(date = ""), ter)
        assertNull(noDate.start)
        assertNull(noDate.end)
        assertEquals("Perpignan → Narbonne", noDate.title)
    }
}
