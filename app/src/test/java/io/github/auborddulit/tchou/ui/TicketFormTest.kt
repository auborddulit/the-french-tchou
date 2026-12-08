package io.github.auborddulit.tchou.ui

import io.github.auborddulit.tchou.data.Ticket
import io.github.auborddulit.tchou.pdf.ParsedTicket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TicketFormTest {

    @Test
    fun dates() {
        assertEquals(LocalDate.of(2026, 12, 8), TicketForm.parseDate("08/12/2026"))
        assertEquals(LocalDate.of(2026, 12, 8), TicketForm.parseDate(" 8.12.26 "))
        assertEquals(null, TicketForm.parseDate("31/02/2026"))
        assertEquals(null, TicketForm.parseDate("demain"))
    }

    @Test
    fun saisieIllisibleNonEnregistrable() {
        assertTrue(TicketForm().valid)   // champs vides : billet à compléter
        assertTrue(TicketForm(date = "08/12/2026", departureTime = "14h05", arrivalTime = "15:49").valid)
        assertFalse(TicketForm(date = "32/12/2026").valid)
        assertFalse(TicketForm(departureTime = "25h00").valid)
        assertFalse(TicketForm(arrivalTime = "bientôt").valid)
    }

    @Test
    fun versLeBilletEtRetour() {
        val base = Ticket(id = "a", pdfFile = "billet.pdf")
        val t = TicketForm(trainNumber = " 6201 ", date = "08/12/2026", departureTime = "14h05", arrivalTime = "15h49", reference = "ab12cd")
            .toTicket(base)
        assertEquals("6201", t.trainNumber)
        assertEquals("2026-12-08", t.date)
        assertEquals("14:05", t.departureTime)
        assertEquals("AB12CD", t.reference)
        assertEquals("billet.pdf", t.pdfFile)
        val back = TicketForm.from(t)
        assertEquals("08/12/2026", back.date)
        assertEquals("14h05", back.departureTime)
    }

    @Test
    fun pdfNonReconnuEnregistrableCompleteEtRouvert() {
        // Brouillon d'un PDF non reconnu : rien n'a été lu.
        val form = TicketForm.from(ParsedTicket())
        assertTrue(form.valid)
        val base = Ticket(id = "x", pdfFile = "billet.pdf")
        // Enregistré tel quel : le PDF d'origine reste lié au billet.
        assertEquals("billet.pdf", form.toTicket(base).pdfFile)
        // Complété à la main, puis rouvert pour modification.
        val saisi = form.copy(from = "Ville A", to = "Ville B", date = "08/12/2026", departureTime = "14h05", reference = "zz99zz")
        assertTrue(saisi.valid)
        val rouvert = TicketForm.from(saisi.toTicket(base))
        assertEquals("Ville A", rouvert.from)
        assertEquals("08/12/2026", rouvert.date)
        assertEquals("14h05", rouvert.departureTime)
        assertEquals("ZZ99ZZ", rouvert.reference)
        assertEquals("billet.pdf", saisi.toTicket(base).pdfFile)
    }

    @Test
    fun signalementSansEnvoiNiBillet() {
        assertEquals("https://github.com/auborddulit/the-french-tchou/issues/new/choose", FormatReport.URL)
        assertTrue(FormatReport.ADVICE.contains("Ne joins jamais"))
        assertTrue(FormatReport.ADVICE.contains("Rien n'est envoyé"))
    }
}
