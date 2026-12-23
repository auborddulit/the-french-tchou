package io.github.auborddulit.tchou.opendata

import io.github.auborddulit.tchou.data.RealtimeStatus
import io.github.auborddulit.tchou.net.RealtimeInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

/** Ce que la source open data garde du flux temps réel pour un train (gares et numéros fictifs). */
class OpenDataStopUpdatesTest {
    private fun s(h: Int, m: Int) = h * 3600 + m * 60
    private fun time(x: String) = LocalTime.parse(x)

    // Gare A 10:00 → Gare B 11:00 / 11:02 → Gare C 12:00
    private val stops = listOf(
        GtfsStop(1, "87000001", "Gare A", s(10, 0), s(10, 0)),
        GtfsStop(2, "87000002", "Gare B", s(11, 0), s(11, 2)),
        GtfsStop(3, "87000003", "Gare C", s(12, 0), s(12, 0)),
    )

    /** Retards en minutes à l'arrivée et au départ d'un arrêt du flux. */
    private fun u(uic: String, arr: Int?, dep: Int?, skipped: Boolean = false) =
        RtStop(null, "StopPoint:OCETrain-$uic", arr?.let { it * 60 }, null, dep?.let { it * 60 }, null, skipped)

    private fun updates(vararg u: RtStop, canceled: Boolean = false) =
        OpenDataSource.stopUpdates(stops, RtTrip("OCESN7601F1", "20261208", canceled, u.toList()))

    private fun status(vararg u: RtStop) = RealtimeStatus.of(
        RealtimeInfo(disrupted = true, cancelled = false, message = null, cause = null, stops = updates(*u)),
        "Gare A", "Gare C",
    )

    @Test fun rienNeChangeAucunArret() {
        assertTrue(updates(u("87000001", 0, 0), u("87000002", 0, 0), u("87000003", 0, 0)).isEmpty())
        assertTrue(updates().isEmpty())
    }

    @Test fun retardRattrapeLArriveeALHeureEstGardee() {
        val list = updates(u("87000001", null, 10), u("87000002", 5, 0), u("87000003", 0, 0))
        assertEquals(listOf("Gare A", "Gare B", "Gare C"), list.map { it.name })
        assertEquals(time("10:10"), list[0].newDeparture)
        assertEquals(time("11:05"), list[1].newArrival)
        // Gare C : l'arrêt revenu à l'heure reste dans la liste, avec son heure prévue.
        assertEquals(time("12:00"), list[2].baseArrival)
        assertEquals(time("12:00"), list[2].newArrival)
        assertEquals(RealtimeStatus.Delayed(10, 0), status(u("87000001", null, 10), u("87000002", 5, 0), u("87000003", 0, 0)))
    }

    @Test fun fluxMuetApresLeDepartLeRetardEstReporte() {
        val list = updates(u("87000001", null, 10))
        assertEquals(time("12:10"), list.single { it.name == "Gare C" }.newArrival)
        assertEquals(RealtimeStatus.Delayed(10, 10), status(u("87000001", null, 10)))
    }

    @Test fun arretsALHeureAvantLePremierRetardNonGardes() {
        val list = updates(u("87000001", 0, 0), u("87000002", 4, 4), u("87000003", 8, 8))
        assertEquals(listOf("Gare B", "Gare C"), list.map { it.name })
        assertEquals(RealtimeStatus.Delayed(0, 8), status(u("87000001", 0, 0), u("87000002", 4, 4), u("87000003", 8, 8)))
    }

    @Test fun arretSupprimePuisArretsSuivantsGardes() {
        val list = updates(u("87000001", 0, 0), u("87000002", null, null, skipped = true), u("87000003", 0, 0))
        assertEquals(listOf("Gare B", "Gare C"), list.map { it.name })
        assertTrue(list[0].deleted)
        assertEquals(time("12:00"), list[1].newArrival)
    }

    @Test fun trainSupprimeTousLesArretsConnusSupprimes() {
        val list = updates(u("87000001", 0, 0), u("87000002", 0, 0), u("87000003", 0, 0), canceled = true)
        assertEquals(3, list.size)
        assertTrue(list.all { it.deleted })
    }
}
