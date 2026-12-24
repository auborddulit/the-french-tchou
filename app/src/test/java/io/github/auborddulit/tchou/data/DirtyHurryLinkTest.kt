package io.github.auborddulit.tchou.data

import io.github.auborddulit.tchou.data.DirtyHurryLink.App
import io.github.auborddulit.tchou.net.RealtimeInfo
import io.github.auborddulit.tchou.net.StopUpdate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDateTime
import java.time.LocalTime

class DirtyHurryLinkTest {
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

    private fun find(vararg installed: App) = DirtyHurryLink.find { it in installed }

    @Test fun seuleLaNouvelleAppli() = assertEquals(App.DIRTY_HURRY, find(App.DIRTY_HURRY))

    @Test fun seuleLAncienneAppli() = assertEquals(App.PADPERMI, find(App.PADPERMI))

    @Test fun lesDeuxApplis() = assertEquals(App.DIRTY_HURRY, find(App.PADPERMI, App.DIRTY_HURRY))

    @Test fun aucuneAppli() = assertNull(find())

    @Test fun identifiantsEtLiens() {
        assertEquals("io.github.auborddulit.dirtyhurry", App.DIRTY_HURRY.id)
        assertEquals("dirtyhurry://itineraire", App.DIRTY_HURRY.base)
        assertEquals("io.github.auborddulit.padpermi", App.PADPERMI.id)
        assertEquals("padpermi://itineraire", App.PADPERMI.base)
    }

    /** Sans `<queries>`, Android cache l'appli à Tchou. */
    @Test fun applisDeclareesDansLeManifeste() {
        val manifest = generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "app/src/main/AndroidManifest.xml") }.first { it.isFile }.readText()
        val queries = manifest.substringAfter("<queries>").substringBefore("</queries>")
        App.entries.forEach { assertTrue(it.id, queries.contains("<package android:name=\"${it.id}\" />")) }
    }

    /** Padpermi reçoit les mêmes paramètres que Dirty Hurry, avec son ancien lien. */
    @Test fun memesParametresPourLAncienneAppli() {
        val nouveau = DirtyHurryLink.actions(App.DIRTY_HURRY, listOf(t), at("2026-12-20T06:00"))
        val ancien = DirtyHurryLink.actions(App.PADPERMI, listOf(t), at("2026-12-20T06:00"))
        assertEquals("padpermi://itineraire?gare=Montpellier%20St%20Roch&heure=2026-12-20T08:02&sens=arriver", ancien[0].link)
        assertEquals(nouveau.map { it.link.substringAfter("://") }, ancien.map { it.link.substringAfter("://") })
    }

    @Test fun departMoinsDixMinutes() {
        val a = DirtyHurryLink.actions(App.DIRTY_HURRY, listOf(t), at("2026-12-20T06:00"))
        assertEquals(DirtyHurryLink.Kind.JOIN, a[0].kind)
        assertEquals("dirtyhurry://itineraire?gare=Montpellier%20St%20Roch&heure=2026-12-20T08:02&sens=arriver", a[0].link)
        assertEquals(DirtyHurryLink.Kind.CONTINUE, a[1].kind)
        assertEquals("dirtyhurry://itineraire?gare=Paris%20Gare%20de%20Lyon&heure=2026-12-20T11:30&sens=partir", a[1].link)
    }

    @Test fun departApresMinuitEtQuart() {
        val n = t.copy(departureTime = "00:05", arrivalTime = "03:00")
        val a = DirtyHurryLink.actions(App.DIRTY_HURRY, listOf(n), at("2026-12-19T22:00"))
        assertTrue(a[0].link.contains("heure=2026-12-19T23:55&sens=arriver"))
    }

    @Test fun retardConnuALArrivee() {
        val a = DirtyHurryLink.actions(App.DIRTY_HURRY, listOf(t), at("2026-12-20T06:00")) { live(it, depTo = "08:32", arrTo = "11:50") }
        assertTrue(a[0].link.contains("heure=2026-12-20T08:02")) // la marge se compte sur l'heure prévue
        assertTrue(a[1].link.contains("heure=2026-12-20T11:50&sens=partir"))
    }

    @Test fun correspondances() {
        val b = t.copy(id = "b", departureTime = "12:00", arrivalTime = "14:00", from = "Paris Gare de Lyon", to = "Lyon Part-Dieu")
        val a = DirtyHurryLink.actions(App.DIRTY_HURRY, listOf(t, b), at("2026-12-20T06:00"))
        assertTrue(a[0].link.contains("gare=Montpellier%20St%20Roch"))
        assertTrue(a[1].link.contains("gare=Lyon%20Part-Dieu") && a[1].link.contains("heure=2026-12-20T14:00"))
    }

    @Test fun nomOfficielDesArrets() {
        val s = t.copy(stops = listOf(TrainStop("Montpellier Saint-Roch"), TrainStop("Paris Gare de Lyon")))
        val a = DirtyHurryLink.actions(App.DIRTY_HURRY, listOf(s), at("2026-12-20T06:00"))
        assertTrue(a[0].link.contains("gare=Montpellier%20Saint-Roch"))
    }

    @Test fun trainSupprimeOuUnDesTrains() {
        val b = t.copy(id = "b", departureTime = "12:00", arrivalTime = "14:00", from = "Paris Gare de Lyon", to = "Lyon Part-Dieu")
        val now = at("2026-12-20T06:00")
        assertTrue(DirtyHurryLink.actions(App.DIRTY_HURRY, listOf(t), now) { live(it, cancelled = true) }.isEmpty())
        assertTrue(DirtyHurryLink.actions(App.DIRTY_HURRY, listOf(t, b), now) { if (it.id == "b") live(it, cancelled = true) else null }.isEmpty())
    }

    @Test fun trainPartiPuisBilletPasse() {
        val parti = DirtyHurryLink.actions(App.DIRTY_HURRY, listOf(t), at("2026-12-20T09:00"))
        assertEquals(listOf(DirtyHurryLink.Kind.CONTINUE), parti.map { it.kind })
        assertTrue(DirtyHurryLink.actions(App.DIRTY_HURRY, listOf(t), at("2026-12-20T11:31")).isEmpty())
        // En retard : « Continuer » reste jusqu'à l'arrivée réelle.
        assertEquals(1, DirtyHurryLink.actions(App.DIRTY_HURRY, listOf(t), at("2026-12-20T11:40")) { live(it, depTo = "08:32", arrTo = "11:50") }.size)
    }

    @Test fun rienDePersonnelDansLeLien() {
        DirtyHurryLink.actions(App.DIRTY_HURRY, listOf(t), at("2026-12-20T06:00")).forEach {
            assertTrue(!it.link.contains("ABC123") && !it.link.contains("Fictif"))
        }
    }
}
