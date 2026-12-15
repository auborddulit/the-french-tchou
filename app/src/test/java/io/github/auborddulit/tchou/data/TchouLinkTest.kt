package io.github.auborddulit.tchou.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TchouLinkTest {
    private fun t(id: String, dep: String, from: String = "Montpellier St Roch", to: String = "Paris Gare de Lyon", date: String = "2026-12-20") =
        Ticket(id = id, date = date, departureTime = dep, arrivalTime = "11:30", from = from, to = to, reference = "ABC123", passenger = "Nom Fictif")

    private fun find(link: String, vararg tickets: Ticket): Ticket? = TchouLink.parse(link)?.let { TchouLink.find(it, tickets.toList()) }
    private val link = "tchou://billet?date=2026-12-20&de=Montpellier%20St%20Roch&a=Paris%20Gare%20de%20Lyon&heure=08:12"

    @Test fun billetTrouve() {
        assertEquals("a", find(link, t("a", "08:12"), t("b", "08:12", date = "2026-12-21"))?.id)
    }

    @Test fun aucunBillet() {
        assertNull(find(link, t("a", "08:12", date = "2026-12-21"), t("b", "08:12", to = "Lille Europe")))
        assertNull(find(link))
    }

    @Test fun deuxBilletsLeMemeJourPrendLeDepartLePlusProche() {
        assertEquals("soir", find(link, t("matin", "06:00"), t("soir", "08:30"), t("nuit", "20:00"))?.id)
        assertEquals("matin", find(link.replace("08:12", "05:40"), t("soir", "08:30"), t("matin", "06:00"))?.id)
    }

    @Test fun nomsDeGareEcritsAutrement() {
        val l = "tchou://billet?date=2026-12-20&de=MONTPELLIER%20SAINT-ROCH&a=Paris%20Gare%20de%20Lyon%20Hall%201%20%26%202&heure=08:12"
        assertEquals("a", find(l, t("a", "08:12"))?.id)
        val plus = "tchou://billet?date=2026-12-20&de=Montpellier+St+Roch&a=Paris+Gare+de+Lyon&heure=08:12"
        assertEquals("a", find(plus, t("a", "08:12"))?.id)
    }

    @Test fun nomExactPasseAvantLaComparaisonSouple() {
        val l = "tchou://billet?date=2026-12-20&de=N%C3%AEmes&a=Paris%20Gare%20de%20Lyon&heure=08:12"
        assertEquals("exact", find(l, t("souple", "08:12", from = "Nîmes Centre"), t("exact", "12:00", from = "Nîmes"))?.id)
        assertEquals("souple", find(l, t("souple", "08:12", from = "Nîmes Centre"))?.id)
    }

    @Test fun lienIncompletOuIllisible() {
        assertNotNull(TchouLink.parse(link))
        for (bad in listOf(
            null, "", "tchou://billet", "tchou://billet?date=2026-12-20&de=A&a=B",
            "tchou://billet?date=2026-12-20&de=A&heure=08:12", "tchou://billet?date=demain&de=A&a=B&heure=08:12",
            "tchou://billet?date=2026-12-20&de=A&a=B&heure=tard", "tchou://billet?date=2026-12-20&de=&a=B&heure=08:12",
            "tchou://autre?date=2026-12-20&de=A&a=B&heure=08:12", "https://exemple.org/billet?date=2026-12-20&de=A&a=B&heure=08:12",
            "tchou://billet?%%%&&=",
        )) assertNull(bad, TchouLink.parse(bad))
    }
}
