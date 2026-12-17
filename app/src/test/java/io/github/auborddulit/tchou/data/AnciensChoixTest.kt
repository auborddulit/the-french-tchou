package io.github.auborddulit.tchou.data

import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.ModeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnciensChoixTest {

    @Test
    fun `chaque ancien theme devient la cle du kit`() {
        assertEquals("systeme", AnciensChoix.theme("SYSTEM"))
        assertEquals("clair", AnciensChoix.theme("LIGHT"))
        assertEquals("sombre", AnciensChoix.theme("DARK"))
    }

    @Test
    fun `chaque ancien accent devient la cle du kit`() {
        assertEquals("systeme", AnciensChoix.accent("SYSTEM"))
        assertEquals("sarcelle", AnciensChoix.accent("SARCELLE"))
        assertEquals("bleu", AnciensChoix.accent("BLEU"))
        assertEquals("prune", AnciensChoix.accent("VIOLET"))
        assertEquals("cuivre", AnciensChoix.accent("CUIVRE"))
        assertEquals("vert", AnciensChoix.accent("VERT"))
    }

    @Test
    fun `les noms d'avant Cuivre deviennent Cuivre`() {
        assertEquals("cuivre", AnciensChoix.accent("AMBRE"))
        assertEquals("cuivre", AnciensChoix.accent("ORANGE"))
    }

    @Test
    fun `Framboise et Ardoise repassent sur Systeme`() {
        assertEquals("systeme", AnciensChoix.accent("FRAMBOISE"))
        assertEquals("systeme", AnciensChoix.accent("ARDOISE"))
    }

    @Test
    fun `une valeur inconnue donne Systeme`() {
        assertEquals("systeme", AnciensChoix.theme("NUIT"))
        assertEquals("systeme", AnciensChoix.accent("TURQUOISE"))
        assertEquals("systeme", AnciensChoix.accent(""))
    }

    @Test
    fun `une valeur absente ne donne rien a ecrire`() {
        assertNull(AnciensChoix.theme(null))
        assertNull(AnciensChoix.accent(null))
        assertTrue(AnciensChoix.aReecrire(null, null).isEmpty())
    }

    @Test
    fun `une valeur deja convertie ne change pas`() {
        ModeTheme.entries.forEach { assertEquals(it.cle, AnciensChoix.theme(it.cle)) }
        Accent.entries.forEach { assertEquals(it.cle, AnciensChoix.accent(it.cle)) }
        assertTrue(AnciensChoix.aReecrire("sombre", "ocre").isEmpty())
    }

    @Test
    fun `seuls le theme et l'accent sont reecrits`() {
        assertEquals(mapOf("theme" to "sombre", "accent" to "prune"), AnciensChoix.aReecrire("DARK", "VIOLET"))
        assertEquals(mapOf("accent" to "systeme"), AnciensChoix.aReecrire("clair", "FRAMBOISE"))
        assertEquals(mapOf("theme" to "clair"), AnciensChoix.aReecrire("LIGHT", null))
    }

    @Test
    fun `la cle convertie se relit avec les choix du kit`() {
        assertEquals(ModeTheme.SOMBRE, ModeTheme.depuisCle(AnciensChoix.theme("DARK")))
        assertEquals(ModeTheme.SYSTEME, ModeTheme.depuisCle(AnciensChoix.theme(null)))
        assertEquals(Accent.PRUNE, Accent.depuisCle(AnciensChoix.accent("VIOLET")))
        assertEquals(Accent.SYSTEME, Accent.depuisCle(AnciensChoix.accent("ARDOISE")))
        assertEquals(Accent.SYSTEME, Accent.depuisCle(AnciensChoix.accent(null)))
    }

    @Test
    fun `les reglages par defaut sont Systeme`() {
        assertEquals(ModeTheme.SYSTEME, Settings().theme)
        assertEquals(Accent.SYSTEME, Settings().accent)
    }
}
