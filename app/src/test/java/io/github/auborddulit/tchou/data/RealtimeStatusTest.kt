package io.github.auborddulit.tchou.data

import io.github.auborddulit.tchou.net.RealtimeInfo
import io.github.auborddulit.tchou.net.StopUpdate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

/** Chaque cas donne la même mention sur l'accueil ([LiveTrip]) et sur l'écran du billet ([RealtimeStatus]). */
class RealtimeStatusTest {
    private val t = Ticket(id = "a", date = "2026-12-08", departureTime = "10:00", arrivalTime = "12:00", from = "Gare A", to = "Gare B")
    private fun time(s: String) = LocalTime.parse(s)

    private fun dep(newDep: String? = "10:00", deleted: Boolean = false) =
        StopUpdate("Gare A", "x", null, time("10:00"), null, newDep?.let(::time), deleted)

    private fun arr(newArr: String) = StopUpdate("Gare B", "y", time("12:00"), null, time(newArr), null, false)

    private fun rt(
        vararg stops: StopUpdate, cancelled: Boolean = false, disrupted: Boolean = false, known: Boolean = true,
    ) = RealtimeInfo(disrupted, cancelled, null, null, stops.toList(), known)

    private fun status(r: RealtimeInfo) = RealtimeStatus.of(r, t.from, t.to)

    /** La carte de l'accueil dit la même chose que l'écran du billet. */
    private fun assertSame(expected: RealtimeStatus, r: RealtimeInfo) {
        assertEquals(expected, status(r))
        val live = LiveTrip.of(t, r)
        if (expected is RealtimeStatus.Unknown) assertNull(live) else assertEquals(expected, live!!.status)
    }

    @Test fun supprime() {
        val r = rt(cancelled = true, disrupted = true)
        assertSame(RealtimeStatus.Cancelled, r)
        assertTrue(LiveTrip.of(t, r)!!.cancelled)
    }

    @Test fun arretSupprime() {
        val r = rt(dep(newDep = null, deleted = true), disrupted = true)
        assertSame(RealtimeStatus.StopDeleted, r)
        val live = LiveTrip.of(t, r)!!
        assertTrue(live.cancelled)
        assertFalse(live.onTime)
    }

    @Test fun retardAuDepart() {
        val r = rt(dep("10:05"), arr("12:07"), disrupted = true)
        assertSame(RealtimeStatus.Delayed(5, 7), r)
        assertEquals(5, LiveTrip.of(t, r)!!.departureDelay)
        assertEquals(7, LiveTrip.of(t, r)!!.arrivalDelay)
    }

    @Test fun retardALArriveeSeulement() {
        val r = rt(dep("10:00"), arr("12:10"), disrupted = true)
        // Un retard chiffré à l'arrivée n'est plus une « perturbation » (ticket 62).
        assertSame(RealtimeStatus.Delayed(0, 10), r)
        assertFalse(LiveTrip.of(t, r)!!.onTime)
        // Même sans drapeau de perturbation, le retard à l'arrivée n'est pas « à l'heure ».
        assertSame(RealtimeStatus.Delayed(0, 10), rt(dep("10:00"), arr("12:10")))
    }

    @Test fun perturbationSansRetard() {
        val r = rt(disrupted = true)
        assertSame(RealtimeStatus.Disrupted, r)
        val live = LiveTrip.of(t, r)!!
        assertFalse(live.onTime)
        assertEquals(0, live.departureDelay)
        assertEquals(0, live.arrivalDelay)
    }

    @Test fun inconnu() {
        val r = rt(known = false)
        assertSame(RealtimeStatus.Unknown, r)
        assertFalse(status(r).problem)
    }

    @Test fun aLHeure() {
        val r = rt(dep("10:00"), arr("12:00"))
        assertSame(RealtimeStatus.OnTime, r)
        assertTrue(LiveTrip.of(t, r)!!.onTime)
    }

    @Test fun retardQuiFranchitMinuit() {
        val n = t.copy(departureTime = "23:50", arrivalTime = "01:30")
        val r = rt(StopUpdate("Gare A", "x", null, time("23:50"), null, time("00:05"), false))
        // La source ne dit rien de l'arrivée : le retard du départ y est reporté.
        assertEquals(RealtimeStatus.Delayed(15, 15), RealtimeStatus.of(r, n.from, n.to))
    }

    @Test fun avanceSansRetard() {
        // Départ et arrivée en avance, sans perturbation signalée : à l'heure, jamais un retard nul ou négatif.
        assertSame(RealtimeStatus.OnTime, rt(dep("09:58"), arr("11:55")))
    }

    @Test fun seulOnTimeEstSansProbleme() {
        assertFalse(RealtimeStatus.OnTime.problem)
        assertFalse(RealtimeStatus.Unknown.problem)
        listOf(RealtimeStatus.Cancelled, RealtimeStatus.StopDeleted, RealtimeStatus.Delayed(3, 0), RealtimeStatus.Delayed(0, 3), RealtimeStatus.Disrupted)
            .forEach { assertTrue(it.problem) }
    }

    // Le billet écrit « Gare A », la liste des arrêts et le temps réel disent « Gare A Centre » (données fictives).
    private val ecrit = t.copy(stops = listOf(TrainStop("Gare A Centre", "x", "", "10:00"), TrainStop("Gare B", "y", "12:00", "")))
    private fun depCentre(newDep: String?, deleted: Boolean = false) =
        StopUpdate("Gare A Centre", "x", null, time("10:00"), null, newDep?.let(::time), deleted)

    @Test fun retardAvecNomDeLaListeDesArrets() {
        val r = rt(depCentre("10:10"), arr("12:10"), disrupted = true)
        // Sans le nom de la liste des arrêts, le retard au départ n'est pas trouvé : seul celui de l'arrivée l'est.
        assertEquals(RealtimeStatus.Delayed(0, 10), RealtimeStatus.of(r, ecrit.from, ecrit.to))
        val live = LiveTrip.of(ecrit, r)!!
        assertEquals(RealtimeStatus.Delayed(10, 10), live.status)
        assertEquals(10, live.departureDelay)
        assertEquals(10, live.arrivalDelay)
        assertEquals(RealtimeStatus.Delayed(10, 10), RealtimeStatus.of(r, ecrit.from, ecrit.to, "Gare A Centre"))
    }

    @Test fun arretSupprimeAvecNomDeLaListeDesArrets() {
        val r = rt(depCentre(null, deleted = true), disrupted = true)
        val live = LiveTrip.of(ecrit, r)!!
        assertEquals(RealtimeStatus.StopDeleted, live.status)
        assertTrue(live.cancelled)
    }

    @Test fun sansListeDesArretsCommeAvant() {
        val r = rt(dep("10:05"), arr("12:07"), disrupted = true)
        assertEquals(RealtimeStatus.Delayed(5, 7), LiveTrip.of(t, r)!!.status)
        assertEquals(RealtimeStatus.Delayed(5, 7), LiveTrip.of(t.copy(stops = emptyList()), r)!!.status)
    }
}
