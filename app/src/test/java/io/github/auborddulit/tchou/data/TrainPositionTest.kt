package io.github.auborddulit.tchou.data

import io.github.auborddulit.tchou.net.RealtimeInfo
import io.github.auborddulit.tchou.net.StopUpdate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

class TrainPositionTest {

    // Train de nuit : Narbonne 23h00, Béziers 23h28/23h30, Sète 00h40/00h42, Montpellier 01h10.
    private val stops = listOf(
        TrainStop("Narbonne", departure = "23:00"),
        TrainStop("Béziers", arrival = "23:28", departure = "23:30"),
        TrainStop("Sète", arrival = "00:40", departure = "00:42"),
        TrainStop("Montpellier St Roch", arrival = "01:10"),
    )
    private val ticket = Ticket(id = "a", date = "2026-12-08", departureTime = "23:30", arrivalTime = "00:40", from = "Béziers", to = "Sète")

    private fun at(s: String) = LocalDateTime.parse(s)

    @Test
    fun heuresAbsoluesAvecPassageDeMinuit() {
        val tl = trainTimeline(ticket, stops, null)!!
        assertEquals(at("2026-12-08T23:00"), tl.departure[0])
        assertEquals(at("2026-12-08T23:28"), tl.arrival[1])
        assertEquals(at("2026-12-09T00:40"), tl.arrival[2])
        assertEquals(at("2026-12-09T01:10"), tl.arrival[3])
    }

    @Test
    fun positionDuTrain() {
        val tl = trainTimeline(ticket, stops, null)!!
        assertNull(tl.positionAt(at("2026-12-08T22:00")))
        assertEquals(TrainPosition.AtStop(1, at("2026-12-08T23:30")), tl.positionAt(at("2026-12-08T23:29")))
        val between = tl.positionAt(at("2026-12-09T00:05")) as TrainPosition.Between
        assertEquals(1, between.from)
        assertEquals(2, between.to)
        assertEquals(0.5f, between.fraction, 0.01f)
        assertNull(tl.positionAt(at("2026-12-09T02:00")))
    }

    @Test
    fun leRetardSePropageAuxArretsSuivants() {
        val rt = RealtimeInfo(
            disrupted = true, cancelled = false, message = null, cause = null,
            stops = listOf(StopUpdate("Béziers", "", LocalTime.of(23, 28), LocalTime.of(23, 30), null, LocalTime.of(23, 40), false)),
        )
        val tl = trainTimeline(ticket, stops, rt)!!
        assertEquals(at("2026-12-08T23:40"), tl.departure[1])
        assertEquals(at("2026-12-09T00:50"), tl.arrival[2])
        assertEquals(at("2026-12-09T01:20"), tl.arrival[3])
    }

    @Test
    fun trainSupprimeOuHorairesIncomplets() {
        val cancelled = RealtimeInfo(disrupted = true, cancelled = true, message = null, cause = null, stops = emptyList())
        assertNull(trainTimeline(ticket, stops, cancelled))
        assertNull(trainTimeline(ticket, stops + TrainStop("Sans horaire"), null))
    }

    @Test
    fun gareDuBilletEcriteAutrement() {
        // « Nîmes » sur le billet, « Nîmes Centre » dans les arrêts : le départ du billet sert quand même d'ancre.
        val s = listOf(
            TrainStop("Montpellier St Roch", departure = "10:00"),
            TrainStop("Nîmes Centre", arrival = "10:28", departure = "10:30"),
            TrainStop("Avignon Centre", arrival = "11:00"),
        )
        val t = Ticket(id = "b", date = "2026-12-08", departureTime = "10:30", arrivalTime = "11:00", from = "Nîmes", to = "Avignon Centre")
        val tl = trainTimeline(t, s, null)!!
        assertEquals(at("2026-12-08T10:30"), tl.departure[1])
        assertTrue(tl.positionAt(at("2026-12-08T10:45")) is TrainPosition.Between)
    }
}
