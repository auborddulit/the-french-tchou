package io.github.auborddulit.tchou.data

import io.github.auborddulit.tchou.net.RealtimeInfo
import io.github.auborddulit.tchou.net.StopUpdate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

class PadpermiLinkTest {
    private val t = Ticket(
        id = "a", date = "2026-12-20", departureTime = "08:12", arrivalTime = "11:30",
        from = "Montpellier St Roch", to = "Paris Gare de Lyon", reference = "ABC123", passenger = "Nom Fictif",
    )
    private fun at(s: String) = LocalDateTime.parse(s)
    private fun live(t: Ticket, depTo: String? = null, arrTo: String? = null, cancelled: Boolean = false) = LiveTrip.of(
        t,
        RealtimeInfo(
            disrupted = cancelled || depTo != null, cancelled = cancelled, message = null, cause = null,
            stops = listOfNotNull(
                depTo?.let { StopUpdate(t.from, "x", null, LocalTime.parse(t.departureTime), null, LocalTime.parse(it), false) },
                arrTo?.let { StopUpdate(t.to, "y", LocalTime.parse(t.arrivalTime), null, LocalTime.parse(it), null, false) },
            ),
        ),
    )

    @Test fun departMoinsDixMinutes() {
        val a = PadpermiLink.actions(listOf(t), at("2026-12-20T06:00"))
        assertEquals("Rejoindre la gare de départ", a[0].label)
        assertEquals("padpermi://itineraire?gare=Montpellier%20St%20Roch&heure=2026-12-20T08:02&sens=arriver", a[0].link)
        assertEquals("Continuer après l'arrivée", a[1].label)
        assertEquals("padpermi://itineraire?gare=Paris%20Gare%20de%20Lyon&heure=2026-12-20T11:30&sens=partir", a[1].link)
    }

    @Test fun departApresMinuitEtQuart() {
        val n = t.copy(departureTime = "00:05", arrivalTime = "03:00")
        val a = PadpermiLink.actions(listOf(n), at("2026-12-19T22:00"))
        assertTrue(a[0].link.contains("heure=2026-12-19T23:55&sens=arriver"))
    }

    @Test fun retardConnuALArrivee() {
        val a = PadpermiLink.actions(listOf(t), at("2026-12-20T06:00")) { live(it, depTo = "08:32", arrTo = "11:50") }
        assertTrue(a[0].link.contains("heure=2026-12-20T08:02")) // la marge se compte sur l'heure prévue
        assertTrue(a[1].link.contains("heure=2026-12-20T11:50&sens=partir"))
    }

    @Test fun correspondances() {
        val b = t.copy(id = "b", departureTime = "12:00", arrivalTime = "14:00", from = "Paris Gare de Lyon", to = "Lyon Part-Dieu")
        val a = PadpermiLink.actions(listOf(t, b), at("2026-12-20T06:00"))
        assertTrue(a[0].link.contains("gare=Montpellier%20St%20Roch"))
        assertTrue(a[1].link.contains("gare=Lyon%20Part-Dieu") && a[1].link.contains("heure=2026-12-20T14:00"))
    }

    @Test fun nomOfficielDesArrets() {
        val s = t.copy(stops = listOf(TrainStop("Montpellier Saint-Roch"), TrainStop("Paris Gare de Lyon")))
        val a = PadpermiLink.actions(listOf(s), at("2026-12-20T06:00"))
        assertTrue(a[0].link.contains("gare=Montpellier%20Saint-Roch"))
    }

    @Test fun trainSupprimeOuUnDesTrains() {
        val b = t.copy(id = "b", departureTime = "12:00", arrivalTime = "14:00", from = "Paris Gare de Lyon", to = "Lyon Part-Dieu")
        val now = at("2026-12-20T06:00")
        assertTrue(PadpermiLink.actions(listOf(t), now) { live(it, cancelled = true) }.isEmpty())
        assertTrue(PadpermiLink.actions(listOf(t, b), now) { if (it.id == "b") live(it, cancelled = true) else null }.isEmpty())
    }

    @Test fun trainPartiPuisBilletPasse() {
        val parti = PadpermiLink.actions(listOf(t), at("2026-12-20T09:00"))
        assertEquals(listOf("Continuer après l'arrivée"), parti.map { it.label })
        assertTrue(PadpermiLink.actions(listOf(t), at("2026-12-20T11:31")).isEmpty())
        // En retard : « Continuer » reste jusqu'à l'arrivée réelle.
        assertEquals(1, PadpermiLink.actions(listOf(t), at("2026-12-20T11:40")) { live(it, depTo = "08:32", arrTo = "11:50") }.size)
    }

    @Test fun rienDePersonnelDansLeLien() {
        PadpermiLink.actions(listOf(t), at("2026-12-20T06:00")).forEach {
            assertTrue(!it.link.contains("ABC123") && !it.link.contains("Fictif"))
        }
    }
}
