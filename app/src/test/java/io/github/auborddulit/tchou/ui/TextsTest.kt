package io.github.auborddulit.tchou.ui

import io.github.auborddulit.tchou.data.DirtyHurryLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/** Les deux fichiers de textes (anglais dans `values/`, français dans `values-fr/`), lus sans Android. */
class TextsTest {
    /** Le dossier `res`, que les essais partent de l'appli ou de `outils/tests-jvm`. */
    private val res: File = generateSequence(File("").absoluteFile) { it.parentFile }
        .map { File(it, "app/src/main/res") }.first { it.isDirectory }

    private val en = read("values")
    private val fr = read("values-fr")

    /** Clé → texte ; un pluriel donne une clé par quantité (« stops_hidden.other »). */
    private fun read(dir: String): Map<String, String> {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(res, "$dir/strings.xml")).documentElement
        val out = linkedMapOf<String, String>()
        fun add(key: String, e: Element) = assertEquals("clé en double : $key", null, out.put(key, unescape(e.textContent)))
        for (e in root.elements()) {
            val name = e.getAttribute("name")
            if (e.tagName == "plurals") e.elements().forEach { add("$name.${it.getAttribute("quantity")}", it) } else add(name, e)
        }
        return out
    }

    private fun Element.elements(): List<Element> = (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }

    private fun unescape(s: String): String = s.removeSurrounding("\"")
        .replace("\\n", "\n").replace("\\'", "'").replace("\\\"", "\"").replace("\\u00A0", "\u00A0")

    private fun Map<String, String>.names() = keys.map { it.substringBefore('.') }.toSortedSet()
    private fun args(s: String) = Regex("""%\d+\${'$'}[a-z]""").findAll(s).map { it.value }.toSortedSet()

    @Test fun memesClesDansLesDeuxLangues() {
        assertEquals(en.names(), fr.names())
        // Le français a en plus la quantité « many » (millions), que l'anglais n'a pas.
        assertEquals(en.keys, fr.keys.filterNot { it.endsWith(".many") }.toSet())
    }

    @Test fun aucunTexteVide() = assertTrue((en + fr).none { it.value.isBlank() })

    @Test fun memesValeursInserees() {
        for ((key, text) in en) assertEquals(key, args(text), args(fr.getValue(key)))
    }

    @Test fun apostrophesProtegees() {
        // Une apostrophe nue fait échouer la fabrication, ou disparaît du texte.
        for (dir in listOf("values", "values-fr")) File(res, "$dir/strings.xml").readLines().forEach { l ->
            val text = Regex(""">(.*)</(?:string|item)>""").find(l)?.groupValues?.get(1) ?: return@forEach
            if (!text.startsWith("\"")) assertFalse("$dir : $l", Regex("""(?<!\\)'""").containsMatchIn(text))
        }
    }

    @Test fun reprisProvisoireDuKitRetiree() = assertFalse(File(res, "values/kit_textes_fr.xml").exists())

    @Test fun languesProposeesParAndroid() {
        val config = File(res, "xml/locales_config.xml").readText()
        assertEquals(listOf("en", "fr"), Regex("""android:name="(\w+)"""").findAll(config).map { it.groupValues[1] }.toList())
        assertEquals("fr", Locale.forLanguageTag(fr.getValue("text_locale")).language)
        assertEquals("en", Locale.forLanguageTag(en.getValue("text_locale")).language)
    }

    /** Textes français d'avant le passage aux ressources : ils ne changent pas. */
    @Test fun textesFrancaisInchanges() {
        assertEquals("Départ dans 35 min", fr.getValue("trip_leaves_in").replace("%1\$s", "35"))
        assertEquals("Départ imminent", fr["trip_leaving_now"])
        assertEquals("En cours", fr["trip_in_progress"])
        assertEquals("12,4 Mo / 50 Mo", fr.getValue("usage_ratio").replace("%1\$s", "12,4").replace("%2\$s", "50"))
        assertEquals("Temps réel de 15:12", fr.getValue("realtime_at").replace("%1\$s", "15:12"))
        assertEquals("Temps réel du 07/12 à 23:50", fr.getValue("realtime_on").replace("%1\$s", "07/12").replace("%2\$s", "23:50"))
        assertEquals("Temps réel pas encore actualisé", fr["realtime_never"])
        assertEquals("Rejoindre la gare de départ", fr["ticket_itinerary_join"])
        assertEquals("Continuer après l'arrivée", fr["ticket_itinerary_continue"])
        assertEquals("Billet 2", fr.getValue("ticket_number").replace("%1\$s", "2"))
    }

    /** L'aide sous les boutons nomme l'appli trouvée : Dirty Hurry, ou Padpermi, son ancien nom. */
    @Test fun aideDeLAppliDItineraires() {
        for (app in DirtyHurryLink.App.entries) {
            assertTrue(fr.getValue("ticket_itinerary_help").replace("%1\$s", app.label).startsWith("Ouvre ${app.label} avec la gare et l'heure seulement."))
            assertTrue(en.getValue("ticket_itinerary_help").replace("%1\$s", app.label).startsWith("Opens ${app.label} with only the station and time."))
        }
    }

    @Test fun signalementSansEnvoiNiBillet() {
        assertTrue(fr.getValue("import_report_advice").contains("Ne joins jamais"))
        assertTrue(fr.getValue("import_report_advice").contains("Rien n'est envoyé"))
        assertTrue(en.getValue("import_report_advice").contains("Never attach"))
        assertTrue(en.getValue("import_report_advice").contains("sends nothing"))
    }
}
