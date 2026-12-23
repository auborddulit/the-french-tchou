package io.github.auborddulit.tchou.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Lecture du journal des versions pour l'écran « Quoi de neuf » (journal fictif, puis le vrai fichier du dépôt). */
class ChangelogTest {
    private val journal = """
        # Quoi de neuf · What's new

        Une phrase d'introduction, hors de toute version.

        ## 0.11 — janvier 2027

        ### Français

        - Première nouveauté.
        - Une ligne **en gras**, du `code` et un [lien](https://example.org/page).
        - Une phrase longue,
          qui continue à la ligne.

        ### English

        - First new thing.
        - Second new thing.

        ## 0.10 — décembre 2026

        ### Français

        - Ancienne nouveauté.

        ### English

        - Old new thing.

        ## Versions précédentes · Earlier versions

        Les versions d'avant sont sur la page des versions.
    """.trimIndent()

    @Test fun uneEntreeParVersionDansLOrdreDuFichier() {
        val fr = Changelog.parse(journal, french = true)
        assertEquals(listOf("0.11 — janvier 2027", "0.10 — décembre 2026"), fr.map { it.title })
        assertEquals(listOf("Ancienne nouveauté."), fr[1].changes)
    }

    @Test fun laLangueChoisitLaListe() {
        val en = Changelog.parse(journal, french = false)
        assertEquals(listOf("First new thing.", "Second new thing."), en[0].changes)
        assertEquals(listOf("Old new thing."), en[1].changes)
        assertEquals("Première nouveauté.", Changelog.parse(journal, french = true)[0].changes.first())
    }

    @Test fun leMoisDuTitreEstTraduitEnAnglais() {
        assertEquals(listOf("0.11 — January 2027", "0.10 — December 2026"), Changelog.parse(journal, french = false).map { it.title })
        assertEquals("0.12 — August 2027", Changelog.title("0.12 — août 2027", french = false))
        assertEquals("0.12 — February 2027", Changelog.title("0.12 — Février 2027", french = false))
        assertEquals("0.12 — août 2027", Changelog.title("0.12 — août 2027", french = true))
    }

    @Test fun unTitreDUneAutreFormeResteTelQuel() {
        assertEquals("1.0", Changelog.title("1.0", french = false))
        assertEquals("1.0 — bientôt", Changelog.title("1.0 — bientôt", french = false))
        assertEquals("1.0 — printemps 2027", Changelog.title("1.0 — printemps 2027", french = false))
        assertEquals("", Changelog.title("", french = false))
    }

    @Test fun miseEnFormeRetireeEtLigneContinuee() {
        val changes = Changelog.parse(journal, french = true)[0].changes
        assertEquals("Une ligne en gras, du code et un lien.", changes[1])
        assertEquals("Une phrase longue, qui continue à la ligne.", changes[2])
        assertEquals(3, changes.size)
    }

    @Test fun lesPartiesSansListeNeSontPasRendues() {
        // « Versions précédentes » et l'introduction ne sont pas des versions.
        assertEquals(2, Changelog.parse(journal, french = true).size)
        assertFalse(Changelog.parse(journal, french = false).any { "Earlier" in it.title })
    }

    @Test fun uneVersionDansUneSeuleLangueEstDonneeDansCelleLa() {
        val text = "## 0.11 — janvier 2027\n### Français\n- Seulement en français.\n"
        assertEquals(listOf(ChangelogEntry("0.11 — January 2027", listOf("Seulement en français."))), Changelog.parse(text, french = false))
    }

    @Test fun fichierMalFormeSansErreur() {
        assertTrue(Changelog.parse("", french = true).isEmpty())
        assertTrue(Changelog.parse("n'importe quoi\n\n- une liste sans version\n", french = true).isEmpty())
        // Une liste sans titre de langue, un titre de langue sans version, un titre vide : rien, mais pas d'erreur.
        assertTrue(Changelog.parse("### Français\n- orpheline\n## \n- sans langue\n###\n##\n#", french = true).isEmpty())
        // Une langue inconnue est ignorée, la suite reste lue.
        val text = "## 0.11\n### Deutsch\n- Etwas.\n### English\n- Something.\n- \n"
        assertEquals(listOf(ChangelogEntry("0.11", listOf("Something."))), Changelog.parse(text, french = true))
        assertEquals(1, Changelog.parse("\r\n## 0.11\r\n### English\r\n- Windows line endings.\r\n", french = false).size)
    }

    // ---------------------------------------------------------------- le vrai fichier du dépôt

    /** `CHANGELOG.md` à la racine du dépôt, que les tests soient lancés depuis `app/` ou `outils/tests-jvm/`. */
    private fun depot(): File = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "CHANGELOG.md").isFile && File(it, "app").isDirectory }

    @Test fun leVraiJournalALaFormeAttendue() {
        val text = File(depot(), "CHANGELOG.md").readText()
        val fr = Changelog.parse(text, french = true)
        val en = Changelog.parse(text, french = false)
        assertTrue(fr.isNotEmpty())
        assertEquals(fr.size, en.size)
        // La première partie est la version en cours, datée, traduite en anglais.
        assertTrue(Regex("""\d+\.\d+ — \p{L}+ \d{4}""").matches(fr[0].title))
        assertTrue(fr[0].title != en[0].title)
        // Chaque changement est écrit dans les deux langues, sans marque de mise en forme oubliée.
        fr.zip(en).forEach { (f, e) ->
            assertEquals("${f.title} : autant de lignes en français qu'en anglais", f.changes.size, e.changes.size)
            (f.changes + e.changes).forEach { assertFalse(it, it.isBlank() || "**" in it || "](" in it) }
        }
    }
}
