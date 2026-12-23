package io.github.auborddulit.tchou.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le bandeau de bas d'écran : un seul message à la fois, chacun avec sa durée. */
class BandeauxTest {
    @Test fun unNouveauMessageRemplaceLePrecedent() {
        val b = Bandeaux()
        assertNull(b.courant.value)
        b.erreur("Temps réel indisponible")
        b.info("Sauvegarde enregistrée.")
        assertEquals("Sauvegarde enregistrée.", b.courant.value!!.texte)
        assertEquals(BandeauGenre.INFO, b.courant.value!!.genre)
    }

    @Test fun laFinDUnMessageNeRetirePasLeSuivant() {
        val b = Bandeaux()
        b.erreur("Premier")
        val premier = b.courant.value!!
        b.erreur("Second")
        val second = b.courant.value!!
        // La durée du premier se termine alors que le second est affiché : le second reste.
        b.retirer(premier)
        assertSame(second, b.courant.value)
        b.retirer(second)
        assertNull(b.courant.value)
    }

    @Test fun memeTexteDeuxFoisDeuxMessages() {
        val b = Bandeaux()
        b.erreur("Temps réel indisponible")
        val premier = b.courant.value
        b.erreur("Temps réel indisponible")
        // Le second repart pour sa durée entière : ce n'est pas le même message.
        assertTrue(premier !== b.courant.value)
    }

    @Test fun retirerSansMessagePrecisRetireCeluiAffiche() {
        // Ouverture de l'écran de contrôle : le bandeau affiché est retiré et ne revient pas.
        val b = Bandeaux()
        b.info("Sauvegarde enregistrée.")
        b.retirer()
        assertNull(b.courant.value)
        b.retirer()
        assertNull(b.courant.value)
    }

    @Test fun dureesQuatreSecondesPourUneInformationHuitPourUneErreur() {
        assertEquals(4_000, BandeauGenre.INFO.dureeMs)
        assertEquals(8_000, BandeauGenre.ERREUR.dureeMs)
    }
}
