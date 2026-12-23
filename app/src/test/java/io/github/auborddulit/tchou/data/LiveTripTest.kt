package io.github.auborddulit.tchou.data

import io.github.auborddulit.tchou.net.RealtimeInfo
import io.github.auborddulit.tchou.net.StopUpdate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

class LiveTripTest {
    private val t = Ticket(id = "a", date = "2026-12-08", departureTime = "10:00", arrivalTime = "12:00", from = "Gare A", to = "Gare B")
    private fun at(s: String) = LocalDateTime.parse(if (s.length <= 5) "2026-12-08T$s" else s)
    private fun time(s: String) = LocalTime.parse(s)

    private fun rt(
        depTo: String? = null, arrTo: String? = null, cancelled: Boolean = false, known: Boolean = true,
    ) = RealtimeInfo(
        disrupted = cancelled || depTo != null || arrTo != null, cancelled = cancelled, message = null, cause = null,
        stops = listOfNotNull(
            depTo?.let { StopUpdate("Gare A", "x", null, time("10:00"), null, time(it), false) },
            arrTo?.let { StopUpdate("Gare B", "y", time("12:00"), null, time(it), null, false) },
        ),
        known = known,
    )

    // ---------------------------------------------------------------- lecture du temps réel

    @Test fun sansInformation() {
        assertNull(LiveTrip.of(t, null))
        assertNull(LiveTrip.of(t, rt(known = false)))
    }

    @Test fun aLHeure() {
        val l = LiveTrip.of(t, rt())!!
        assertTrue(l.onTime)
        assertEquals(at("10:00"), l.departure)
        assertEquals(at("12:00"), l.arrival)
    }

    @Test fun retard() {
        val l = LiveTrip.of(t, rt(depTo = "10:05", arrTo = "12:07"))!!
        assertFalse(l.onTime)
        assertEquals(5, l.departureDelay)
        assertEquals(7, l.arrivalDelay)
        assertEquals(at("10:05"), l.departure)
        assertEquals(at("12:07"), l.arrival)
    }

    @Test fun retardAuDepartSeulementSePropageALArrivee() {
        val l = LiveTrip.of(t, rt(depTo = "10:20"))!!
        assertEquals(20, l.departureDelay)
        assertEquals(20, l.arrivalDelay)
        assertEquals(at("12:20"), l.arrival)
    }

    @Test fun retardQuiFranchitMinuit() {
        val n = t.copy(departureTime = "23:50", arrivalTime = "01:30")
        val r = RealtimeInfo(true, false, null, null, listOf(StopUpdate("Gare A", "x", null, time("23:50"), null, time("00:05"), false)))
        val l = LiveTrip.of(n, r)!!
        assertEquals(15, l.departureDelay)
        assertEquals(15, l.arrivalDelay)
        assertEquals(LocalDateTime.parse("2026-12-09T00:05"), l.departure)
        assertEquals(LocalDateTime.parse("2026-12-09T01:45"), l.arrival)
    }

    @Test fun supprime() {
        val l = LiveTrip.of(t, rt(cancelled = true))!!
        assertTrue(l.cancelled)
        assertFalse(l.onTime)
    }

    // ---------------------------------------------------------------- retard au départ et retard à l'arrivée (ticket 62)

    /** Temps réel avec l'arrêt de montée et, si [arrTo] est donné, l'arrêt de descente (même à l'heure). */
    private fun delays(depTo: String, arrTo: String?) = RealtimeInfo(
        disrupted = true, cancelled = false, message = null, cause = null,
        stops = listOfNotNull(
            StopUpdate("Gare A", "x", null, time("10:00"), null, time(depTo), false),
            arrTo?.let { StopUpdate("Gare B", "y", time("12:00"), null, time(it), null, false) },
        ),
    )

    @Test fun departEtArriveeEnRetardChacunLeSien() {
        val r = delays("10:05", "12:12")
        val l = LiveTrip.of(t, r)!!
        assertEquals(5, l.departureDelay)
        assertEquals(12, l.arrivalDelay)
        assertEquals(at("10:05"), l.departure)
        assertEquals(at("12:12"), l.arrival)
        // Écran du billet : « départ +5 min (10:05) · arrivée +12 min (12:12) ».
        val s = (l.status as RealtimeStatus.Delayed).shown(t, r)
        assertEquals(DelayAt(5, time("10:05")), s.departure)
        assertEquals(DelayAt(12, time("12:12")), s.arrival)
    }

    @Test fun arriveeSeuleEnRetard() {
        val r = delays("10:00", "12:08")
        val l = LiveTrip.of(t, r)!!
        // Un retard chiffré, plus une « perturbation » : « À l'heure » au départ, « +8 min » à l'arrivée.
        assertEquals(RealtimeStatus.Delayed(0, 8), l.status)
        assertEquals(0, l.departureDelay)
        assertEquals(8, l.arrivalDelay)
        assertFalse(l.onTime)
        assertEquals(at("10:00"), l.departure)
        assertEquals(at("12:08"), l.arrival)
        // Écran du billet : seulement « arrivée +8 min (12:08) ».
        val s = (l.status as RealtimeStatus.Delayed).shown(t, r)
        assertNull(s.departure)
        assertEquals(DelayAt(8, time("12:08")), s.arrival)
    }

    @Test fun heureDArriveeInconnueLeRetardDuDepartEstReporte() {
        val r = delays("10:05", null)
        val l = LiveTrip.of(t, r)!!
        assertEquals(5, l.departureDelay)
        assertEquals(5, l.arrivalDelay)
        assertEquals(at("12:05"), l.arrival)
        // Écran du billet : l'heure d'arrivée estimée est l'heure du billet plus le retard.
        val s = (l.status as RealtimeStatus.Delayed).shown(t, r)
        assertEquals(DelayAt(5, time("10:05")), s.departure)
        assertEquals(DelayAt(5, time("12:05")), s.arrival)
    }

    @Test fun retardRattrapeALArrivee() {
        val r = delays("10:10", "12:00")
        val l = LiveTrip.of(t, r)!!
        assertEquals(10, l.departureDelay)
        assertEquals(0, l.arrivalDelay)
        assertEquals(at("10:10"), l.departure)
        assertEquals(at("12:00"), l.arrival)
        // Écran du billet : seulement « départ +10 min (10:10) ».
        val s = (l.status as RealtimeStatus.Delayed).shown(t, r)
        assertEquals(DelayAt(10, time("10:10")), s.departure)
        assertNull(s.arrival)
    }

    @Test fun avanceOuRetardNulSansMention() {
        // En avance au départ et à l'arrivée : aucun retard, pas de « +0 min ».
        val l = LiveTrip.of(t, delays("09:58", "11:55"))!!
        assertEquals(RealtimeStatus.Disrupted, l.status)
        assertEquals(0, l.departureDelay)
        assertEquals(0, l.arrivalDelay)
        // En avance au départ, en retard à l'arrivée : seul le retard compte.
        assertEquals(RealtimeStatus.Delayed(0, 4), LiveTrip.of(t, delays("09:58", "12:04"))!!.status)
    }

    @Test fun arriveeEstimeeSansHeureConnue() {
        // Billet sans heure d'arrivée, et source muette sur l'arrivée : « arrivée +5 min », sans heure.
        val n = t.copy(arrivalTime = "")
        val r = delays("10:05", null)
        val s = (RealtimeStatus.of(r, n.from, n.to) as RealtimeStatus.Delayed).shown(n, r)
        assertEquals(DelayAt(5, null), s.arrival)
    }

    @Test fun compteAReboursEtPassesSuiventToujoursLesHeuresReelles() {
        // Arrivée seule en retard : le train reste « À venir » jusqu'à 12 h 08, et le départ n'est pas décalé.
        val l = LiveTrip.of(t, delays("10:00", "12:08"))!!
        assertEquals(TripHighlight.Countdown(30), TripHighlight.of(t, at("09:30"), l))
        assertEquals(TripHighlight.InProgress, TripHighlight.of(t, at("12:05"), l))
        assertFalse(t.isPast(at("12:05"), l))
        assertTrue(t.isPast(at("12:09"), l))
    }

    // ---------------------------------------------------------------- fenêtre d'actualisation

    private fun window(ticket: Ticket, s: String, live: LiveTrip? = null) = LiveTrip.shouldRefresh(ticket, at(s), live)

    @Test fun veille() = assertFalse(window(t, "2026-12-07T23:59:59"))
    @Test fun jourMemeAvant4h() = assertFalse(window(t, "03:59"))
    @Test fun a4h() = assertTrue(window(t, "04:00"))
    @Test fun jourMemeAvantLeDepart() = assertTrue(window(t, "09:30"))
    @Test fun pendantLeTrajet() = assertTrue(window(t, "11:00"))
    @Test fun alArriveePrevue() = assertTrue(window(t, "12:00"))
    @Test fun apresLArriveePrevueSansInformation() = assertFalse(window(t, "12:01"))
    @Test fun lendemain() = assertFalse(window(t, "2026-12-09T08:00"))

    @Test fun trainDe4h30() {
        val n = t.copy(departureTime = "04:30", arrivalTime = "06:30")
        assertFalse(window(n, "03:29"))
        assertTrue(window(n, "03:30"))
        assertTrue(window(n, "04:00"))
    }

    @Test fun trainDe5hCommenceA4h() {
        val n = t.copy(departureTime = "05:00", arrivalTime = "07:00")
        assertFalse(window(n, "03:59"))
        assertTrue(window(n, "04:00"))
    }

    // Open data : le flux ne contient le train qu'à moins d'1 h du départ, on commence 1 h 30 avant.
    private fun windowOd(ticket: Ticket, s: String) = LiveTrip.shouldRefresh(ticket, at(s), null, openData = true)

    @Test fun openDataLeMatinPourUnTrainDeLApresMidi() {
        val n = t.copy(departureTime = "15:00", arrivalTime = "17:00")
        assertFalse(windowOd(n, "04:00"))
        assertFalse(windowOd(n, "13:29"))
        assertTrue(windowOd(n, "13:30"))
        assertTrue(window(n, "04:00")) // API SNCF : inchangé
    }

    @Test fun openDataTrainDuMatin() {
        assertFalse(windowOd(t, "08:29"))
        assertTrue(windowOd(t, "08:30"))
        assertTrue(windowOd(t, "12:00"))
        assertFalse(windowOd(t, "12:01"))
    }

    @Test fun openDataTrainDeNuit() {
        val n = t.copy(departureTime = "23:30", arrivalTime = "01:45")
        assertFalse(windowOd(n, "21:59"))
        assertTrue(windowOd(n, "22:00"))
        assertTrue(windowOd(n, "2026-12-09T01:00"))
        assertFalse(windowOd(n, "2026-12-09T01:46"))
    }

    @Test fun openDataTrainDeTresTot() {
        val n = t.copy(departureTime = "04:30", arrivalTime = "06:30")
        assertFalse(windowOd(n, "02:59"))
        assertTrue(windowOd(n, "03:00"))
    }

    @Test fun apresLArriveePrevueMaisAvantLArriveeReelle() {
        val l = LiveTrip.of(t, rt(depTo = "10:10", arrTo = "12:15"))!!
        assertTrue(window(t, "12:10", l))
        assertTrue(window(t, "12:15", l))
    }

    @Test fun apresLArriveeReelle() {
        val l = LiveTrip.of(t, rt(depTo = "10:10", arrTo = "12:15"))!!
        assertFalse(window(t, "12:16", l))
    }

    @Test fun trainSupprimeNeDureQueJusquAL_ArriveePrevue() {
        val l = LiveTrip.of(t, rt(cancelled = true))!!
        assertTrue(window(t, "09:00", l))
        assertFalse(window(t, "12:01", l))
    }

    @Test fun billetSansHeure() = assertFalse(window(t.copy(departureTime = "", arrivalTime = ""), "09:00"))

    @Test fun voyageApresMinuit() {
        val n = t.copy(departureTime = "23:30", arrivalTime = "00:40")
        assertTrue(window(n, "2026-12-09T00:20"))
        assertFalse(window(n, "2026-12-09T00:41"))
    }

    // ---------------------------------------------------------------- mise en avant et « Passés »

    @Test fun compteAReboursSuitLHeureReelle() {
        val l = LiveTrip.of(t, rt(depTo = "10:20", arrTo = "12:20"))!!
        assertNull(TripHighlight.of(t, at("09:15"), l))
        assertEquals(TripHighlight.Countdown(45), TripHighlight.of(t, at("09:35"), l))
        assertEquals(TripHighlight.Countdown(10), TripHighlight.of(t, at("10:10"), l))
        // Sans temps réel, la carte garde les horaires du billet.
        assertEquals(TripHighlight.InProgress, TripHighlight.of(t, at("10:10")))
    }

    @Test fun enCoursJusquALArriveeReelle() {
        val l = LiveTrip.of(t, rt(depTo = "10:10", arrTo = "12:15"))!!
        assertEquals(TripHighlight.Countdown(5), TripHighlight.of(t, at("10:05"), l))
        assertEquals(TripHighlight.InProgress, TripHighlight.of(t, at("12:10"), l))
        assertNull(TripHighlight.of(t, at("12:16"), l))
    }

    @Test fun supprimeSansCompteARebours() {
        val l = LiveTrip.of(t, rt(cancelled = true))!!
        assertNull(TripHighlight.of(t, at("09:30"), l))
        assertNull(TripHighlight.of(t, at("10:30"), l))
    }

    @Test fun unTrainSupprimeNePrendPasLaPlaceDuSuivant() {
        val a = t.copy(id = "a", departureTime = "09:30", arrivalTime = "10:30")
        val b = t.copy(id = "b", departureTime = "10:00", arrivalTime = "11:00")
        val lives = mapOf("a" to LiveTrip.of(a, rt(cancelled = true))!!)
        val f = TripHighlight.featured(listOf(listOf(a), listOf(b)), at("09:40")) { lives[it.id] }
        assertNotNull(f)
        assertEquals(1, f!!.first)
    }

    @Test fun trainEnRetardPasseDansPassesApresSonArriveeReelle() {
        val l = LiveTrip.of(t, rt(depTo = "10:10", arrTo = "12:15"))!!
        assertFalse(t.isPast(at("12:10"), l))
        assertTrue(t.isPast(at("12:16"), l))
        assertTrue(t.isPast(at("12:10"), null))
    }

    @Test fun trainSupprimePasseDansPassesApresSonArriveePrevue() {
        val l = LiveTrip.of(t, rt(cancelled = true))!!
        assertFalse(t.isPast(at("11:59"), l))
        assertTrue(t.isPast(at("12:01"), l))
    }

    // ---------------------------------------------------------------- temps réel trop ancien

    private fun ago(r: RealtimeInfo, minutes: Long) = r.copy(fetchedAt = at("10:30").minusMinutes(minutes))

    @Test fun informationDeNeufMinutesAffichee() {
        assertNotNull(LiveTrip.of(t, ago(rt(depTo = "10:05"), 9), at("10:30")))
    }

    @Test fun informationDOnzeMinutesIgnoree() {
        assertNull(LiveTrip.of(t, ago(rt(depTo = "10:05"), 11), at("10:30")))
        assertNull(LiveTrip.of(t, ago(rt(), 11), at("10:30")))
    }

    @Test fun informationAncienneLisibleSansLimiteDAge() {
        assertNotNull(LiveTrip.of(t, ago(rt(depTo = "10:05"), 11), at("10:30"), maxAge = null))
    }

    @Test fun trainSupprimeConserveMemeAncien() {
        val l = LiveTrip.of(t, ago(rt(cancelled = true), 120), at("10:30"))!!
        assertTrue(l.cancelled)
    }

    // ---------------------------------------------------------------- l'heure avance sans nouvelle information (accueil)

    /** Ce que l'accueil affiche à [now] pour le billet [t], avec la même information [r]. */
    private fun shownAt(r: RealtimeInfo, now: String, manual: Boolean = false) =
        LiveTrip.shown(listOf(t), mapOf(t.id to r), at(now), manual)[t.id]

    @Test fun memeInformationRelueNeufPuisOnzeMinutesPlusTard() {
        // Dernière actualisation à 10 h 30, puis plus de réseau : aucune nouvelle information n'arrive.
        val r = rt(depTo = "10:05").copy(fetchedAt = at("10:30"))
        assertEquals(at("10:05"), shownAt(r, "10:30")!!.departure)
        assertEquals(at("10:05"), shownAt(r, "10:39")!!.departure)
        assertNotNull(shownAt(r, "10:40"))
        // Onze minutes après : le retard n'est plus affiché, la carte revient aux horaires du billet.
        assertNull(shownAt(r, "10:41"))
    }

    @Test fun aLHeureAncienNEstPlusAffiche() {
        val r = rt().copy(fetchedAt = at("10:30"))
        assertTrue(shownAt(r, "10:39")!!.onTime)
        assertNull(shownAt(r, "10:41"))
    }

    @Test fun actualisationManuelleGardeLeRetardAncien() {
        // En manuelle, la règle des 10 minutes ne joue pas : l'accueil affiche l'heure de l'information.
        val r = rt(depTo = "10:05").copy(fetchedAt = at("10:30"))
        assertEquals(at("10:05"), shownAt(r, "10:41", manual = true)!!.departure)
        assertEquals(at("10:05"), shownAt(r, "11:45", manual = true)!!.departure)
    }

    @Test fun supprimeResteAfficheQuandLHeureAvance() {
        val r = rt(cancelled = true).copy(fetchedAt = at("10:30"))
        assertTrue(shownAt(r, "10:41")!!.cancelled)
        assertTrue(shownAt(r, "11:45")!!.cancelled)
        assertTrue(shownAt(r, "11:45", manual = true)!!.cancelled)
    }

    @Test fun accueilSansInformation() {
        assertTrue(LiveTrip.shown(listOf(t), emptyMap(), at("10:30"), manual = false).isEmpty())
    }

    @Test fun billetPasseSansMention() {
        // À 12 h 30, le train de 12 h est passé : son temps réel est retiré.
        assertFalse(LiveTrip.keep(t, rt(depTo = "10:05"), at("12:30")))
        assertFalse(LiveTrip.keep(t, rt(), at("12:30")))
        assertTrue(LiveTrip.keep(t, rt(), at("11:00")))
    }

    @Test fun billetPasseSupprimeResteSupprime() {
        assertTrue(LiveTrip.keep(t, rt(cancelled = true), at("12:30")))
    }
}
