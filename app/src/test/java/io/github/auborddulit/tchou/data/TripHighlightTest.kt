package io.github.auborddulit.tchou.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class TripHighlightTest {
    private val t = Ticket(id = "a", date = "2026-12-08", departureTime = "10:00", arrivalTime = "12:00", from = "A", to = "B")
    private fun at(s: String) = LocalDateTime.parse("2026-12-08T$s")
    private fun highlight(t: Ticket, s: String) = TripHighlight.of(t, at(s))

    @Test fun plusDUneHeureAvant() = assertNull(highlight(t, "08:59"))
    @Test fun uneHeurePile() = assertEquals(TripHighlight.Countdown(60), highlight(t, "09:00"))
    @Test fun trenteCinqMinutes() = assertEquals(TripHighlight.Countdown(35), highlight(t, "09:25"))
    @Test fun uneMinute() = assertEquals(TripHighlight.Countdown(1), highlight(t, "09:59"))
    @Test fun sousLaMinute() = assertEquals(TripHighlight.Countdown(0), TripHighlight.of(t, at("09:59:30")))
    @Test fun alHeureDuDepart() = assertEquals(TripHighlight.InProgress, highlight(t, "10:00"))
    @Test fun uneMinuteAvantLArrivee() = assertEquals(TripHighlight.InProgress, highlight(t, "11:59"))
    @Test fun aLArrivee() = assertEquals(TripHighlight.InProgress, highlight(t, "12:00"))
    @Test fun apresLArrivee() = assertNull(highlight(t, "12:01"))
    @Test fun veille() = assertNull(TripHighlight.of(t, LocalDateTime.parse("2026-12-07T10:00")))

    @Test fun arriveApresMinuit() {
        val n = t.copy(departureTime = "23:30", arrivalTime = "00:40")
        assertEquals(TripHighlight.InProgress, highlight(n, "23:50"))
        assertEquals(TripHighlight.InProgress, TripHighlight.of(n, LocalDateTime.parse("2026-12-09T00:20")))
        assertNull(TripHighlight.of(n, LocalDateTime.parse("2026-12-09T00:41")))
    }

    @Test fun billetSansHeure() {
        val n = t.copy(departureTime = "", arrivalTime = "")
        assertNull(highlight(n, "00:00"))
        assertNull(highlight(n, "09:30"))
    }

    @Test fun seulLeTrainDuMoment() {
        val a = t.copy(id = "a", departureTime = "09:00", arrivalTime = "10:00")
        val b = t.copy(id = "b", departureTime = "10:20", arrivalTime = "11:30")
        val f = TripHighlight.featured(listOf(listOf(a), listOf(b)), at("09:45"))!!
        assertEquals(0, f.first)
        assertEquals(TripHighlight.InProgress, f.second)
        val g = TripHighlight.featured(listOf(listOf(a), listOf(b)), at("10:05"))!!
        assertEquals(1, g.first)
        assertEquals(TripHighlight.Countdown(15), g.second)
        assertNull(TripHighlight.featured(listOf(listOf(a), listOf(b)), at("12:00")))
    }
}
