package io.github.auborddulit.tchou.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class TripHighlightTest {
    private val t = Ticket(id = "a", date = "2026-12-08", departureTime = "10:00", arrivalTime = "12:00", from = "A", to = "B")
    private fun at(s: String) = LocalDateTime.parse("2026-12-08T$s")
    private fun label(t: Ticket, s: String) = TripHighlight.of(t, at(s))?.label

    @Test fun plusDUneHeureAvant() = assertNull(label(t, "08:59"))
    @Test fun uneHeurePile() = assertEquals("Départ dans 60 min", label(t, "09:00"))
    @Test fun trenteCinqMinutes() = assertEquals("Départ dans 35 min", label(t, "09:25"))
    @Test fun uneMinute() = assertEquals("Départ dans 1 min", label(t, "09:59"))
    @Test fun sousLaMinute() = assertEquals("Départ imminent", TripHighlight.of(t, at("09:59:30"))?.label)
    @Test fun alHeureDuDepart() = assertEquals("En cours", label(t, "10:00"))
    @Test fun uneMinuteAvantLArrivee() = assertEquals("En cours", label(t, "11:59"))
    @Test fun aLArrivee() = assertEquals("En cours", label(t, "12:00"))
    @Test fun apresLArrivee() = assertNull(label(t, "12:01"))
    @Test fun veille() = assertNull(TripHighlight.of(t, LocalDateTime.parse("2026-12-07T10:00")))

    @Test fun arriveApresMinuit() {
        val n = t.copy(departureTime = "23:30", arrivalTime = "00:40")
        assertEquals("En cours", label(n, "23:50"))
        assertEquals("En cours", TripHighlight.of(n, LocalDateTime.parse("2026-12-09T00:20"))?.label)
        assertNull(TripHighlight.of(n, LocalDateTime.parse("2026-12-09T00:41")))
    }

    @Test fun billetSansHeure() {
        val n = t.copy(departureTime = "", arrivalTime = "")
        assertNull(label(n, "00:00"))
        assertNull(label(n, "09:30"))
    }

    @Test fun seulLeTrainDuMoment() {
        val a = t.copy(id = "a", departureTime = "09:00", arrivalTime = "10:00")
        val b = t.copy(id = "b", departureTime = "10:20", arrivalTime = "11:30")
        val f = TripHighlight.featured(listOf(listOf(a), listOf(b)), at("09:45"))!!
        assertEquals(0, f.first)
        assertEquals("En cours", f.second.label)
        val g = TripHighlight.featured(listOf(listOf(a), listOf(b)), at("10:05"))!!
        assertEquals(1, g.first)
        assertEquals("Départ dans 15 min", g.second.label)
        assertNull(TripHighlight.featured(listOf(listOf(a), listOf(b)), at("12:00")))
    }
}
