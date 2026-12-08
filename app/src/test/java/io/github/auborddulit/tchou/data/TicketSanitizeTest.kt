package io.github.auborddulit.tchou.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Une sauvegarde restaurée ne doit pas pouvoir désigner un fichier hors du dossier des billets. */
class TicketSanitizeTest {

    @Test
    fun identifiants() {
        assertTrue(TicketRepository.safeId("3f2b8c1e-9a4d-4e0b-8a57-0c1d2e3f4a5b"))
        assertFalse(TicketRepository.safeId(".."))
        assertFalse(TicketRepository.safeId("a/b"))
        assertFalse(TicketRepository.safeId(""))
    }

    @Test
    fun nomsDeFichier() {
        assertTrue(TicketRepository.safeFile("billet.pdf"))
        assertTrue(TicketRepository.safeFile("code.png"))
        assertFalse(TicketRepository.safeFile(".."))
        assertFalse(TicketRepository.safeFile("../../shared_prefs/reglages.xml"))
        assertFalse(TicketRepository.safeFile(".cache"))
    }

    @Test
    fun billetsDouteuxEcartes() {
        val ok = Ticket(id = "abc-123", pdfFile = "billet.pdf", barcodeImage = "code.png")
        val kept = TicketRepository.sanitize(
            listOf(ok, Ticket(id = ".."), Ticket(id = "x/y"), Ticket(id = "def-456", pdfFile = "../billet.pdf", barcodeImage = "code.png"))
        )
        assertEquals(listOf("abc-123", "def-456"), kept.map { it.id })
        assertEquals(ok, kept[0])
        assertNull(kept[1].pdfFile)
        assertEquals("code.png", kept[1].barcodeImage)
    }
}
