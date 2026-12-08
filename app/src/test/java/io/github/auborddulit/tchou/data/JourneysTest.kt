package io.github.auborddulit.tchou.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

class JourneysTest {

    private fun ticket(id: String, date: String, dep: String, arr: String, from: String, to: String) =
        Ticket(id = id, date = date, departureTime = dep, arrivalTime = arr, from = from, to = to)

    @Test
    fun memeGareMalgreLaCasseEtSaint() {
        assertTrue(sameStation("Montpellier St Roch", "MONTPELLIER SAINT-ROCH"))
        assertTrue(sameStation("Béziers", "BEZIERS"))
        assertFalse(sameStation("Narbonne", "Béziers"))
        assertFalse(sameStation("", ""))
    }

    @Test
    fun comparaisonSouple() {
        assertFalse(sameStation("Nîmes", "Nîmes Centre"))
        assertTrue(looseSameStation("Nîmes", "Nîmes Centre"))
        assertTrue(looseSameStation("Paris Gare de Lyon", "Paris Gare de Lyon Hall 1 & 2"))
        assertFalse(looseSameStation("Lyon Part Dieu", "Lyon Perrache"))
        // Trop court pour une comparaison par début de nom.
        assertFalse(looseSameStation("Sète", "Sète Ville"))
    }

    @Test
    fun positionDeLaGareDuBillet() {
        val stops = listOf("Nîmes Pont du Gard", "Nîmes Centre", "Montpellier St Roch").map { TrainStop(it) }
        // Le nom exact gagne sur la comparaison souple.
        assertEquals(1, stops.indexOfStation("Nîmes Centre"))
        assertEquals(0, stops.indexOfStation("Nîmes"))
        assertEquals(1, stops.indexOfStation("Nîmes", last = true))
        assertEquals(2, stops.indexOfStation("MONTPELLIER SAINT ROCH", last = true))
        assertEquals(-1, stops.indexOfStation("Perpignan"))
    }

    @Test
    fun correspondance() {
        val a = ticket("a", "2026-12-08", "08:00", "10:00", "Villefranche", "Perpignan")
        val b = ticket("b", "2026-12-08", "10:30", "12:14", "PERPIGNAN", "Montpellier St Roch")
        assertEquals(Duration.ofMinutes(30), connectionWait(a, b))
        // Autre gare, attente trop longue, ou départ avant l'arrivée : pas une correspondance.
        assertNull(connectionWait(a, b.copy(from = "Narbonne")))
        assertNull(connectionWait(a, b.copy(departureTime = "19:00")))
        assertNull(connectionWait(a, b.copy(departureTime = "09:30")))
    }

    @Test
    fun voyageCompletYComprisDeNuit() {
        val a = ticket("a", "2026-12-08", "21:00", "23:50", "Perpignan", "Montpellier St Roch")
        val b = ticket("b", "2026-12-09", "00:20", "03:40", "Montpellier St Roch", "Lyon Part Dieu")
        val autre = ticket("c", "2026-12-12", "09:00", "10:00", "Lyon Part Dieu", "Mâcon")
        val all = listOf(autre, b, a)
        assertEquals(listOf("a", "b"), journeyOf(b, all).map { it.id })
        assertEquals(listOf("a", "b"), journeyOf(a, all).map { it.id })
        assertEquals(listOf("c"), journeyOf(autre, all).map { it.id })
    }

    @Test
    fun arriveeApresMinuit() {
        val t = ticket("a", "2026-12-08", "23:30", "00:40", "Béziers", "Sète")
        assertEquals("2026-12-09T00:40", t.arrival.toString())
        assertEquals(Duration.ofMinutes(70), t.duration)
    }
}
