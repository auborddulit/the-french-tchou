package io.github.auborddulit.tchou.data

/** Une version du journal : son titre (« 0.10 — décembre 2026 ») et ses changements, dans une seule langue. */
data class ChangelogEntry(val title: String, val changes: List<String>)

/**
 * Lecture de `CHANGELOG.md`, le journal des versions à la racine du dépôt, copié dans l'APK à la fabrication :
 * l'écran « Quoi de neuf » affiche ce que rend [parse]. Forme du fichier (guide du kit, § 13) :
 *
 *     ## 0.10 — décembre 2026
 *     ### Français
 *     - Une phrase courte.
 *     ### English
 *     - A short sentence.
 *
 * Tout le reste (titre du fichier, phrases hors liste, partie sans liste) est ignoré. Un fichier mal formé
 * donne une liste plus courte ou vide, jamais une erreur.
 */
object Changelog {
    /** Nom de la copie dans les fichiers embarqués de l'APK. */
    const val ASSET = "CHANGELOG.md"

    private val FRENCH_MONTHS = listOf(
        "janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre",
    )
    private val ENGLISH_MONTHS = listOf(
        "January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December",
    )

    /** Titre « version — mois année », le mois écrit en français dans le fichier. */
    private val DATED_TITLE = Regex("""^(.*\s)(\p{L}+)(\s+\d{4})$""")

    private val LINK = Regex("""\[([^\]]*)]\([^)]*\)""")

    /**
     * Les versions de [markdown], la plus récente d'abord (l'ordre du fichier), avec la liste « Français »
     * si [french], « English » sinon. Une version écrite dans une seule langue est donnée dans celle-là.
     * Les parties sans liste (« Versions précédentes ») ne sont pas rendues.
     */
    fun parse(markdown: String, french: Boolean): List<ChangelogEntry> {
        class Part(val title: String) {
            val fr = ArrayList<String>()
            val en = ArrayList<String>()
        }
        val parts = ArrayList<Part>()
        var list: ArrayList<String>? = null   // la liste en cours : celle de la langue du dernier « ### »
        var open = false                      // une ligne de liste peut encore se continuer à la ligne suivante
        for (raw in markdown.lines()) {
            val line = raw.trim()
            when {
                line.startsWith("### ") -> {
                    val part = parts.lastOrNull()
                    list = when (line.removePrefix("### ").trim().lowercase()) {
                        "français", "francais" -> part?.fr
                        "english" -> part?.en
                        else -> null
                    }
                    open = false
                }
                line.startsWith("## ") -> {
                    parts += Part(line.removePrefix("## ").trim())
                    list = null
                    open = false
                }
                line.startsWith("#") -> { list = null; open = false }
                line.startsWith("- ") || line.startsWith("* ") -> {
                    val text = clean(line.drop(2))
                    open = list != null && text.isNotEmpty()
                    if (open) list!!.add(text)
                }
                line.isEmpty() -> open = false
                // Suite d'une ligne de liste, écrite en retrait à la ligne suivante.
                open && raw.startsWith(" ") && list != null && list.isNotEmpty() -> list[list.lastIndex] = list.last() + " " + clean(line)
                else -> open = false
            }
        }
        return parts.mapNotNull { p ->
            val changes = (if (french) p.fr.ifEmpty { p.en } else p.en.ifEmpty { p.fr })
            if (changes.isEmpty()) null else ChangelogEntry(title(p.title, french), changes.toList())
        }
    }

    /**
     * Le titre d'une version dans la langue affichée : le fichier écrit le mois en français
     * (« 0.10 — décembre 2026 »), l'anglais le traduit (« 0.10 — December 2026 »).
     * Un titre d'une autre forme est rendu tel quel.
     */
    fun title(raw: String, french: Boolean): String {
        if (french) return raw
        val m = DATED_TITLE.matchEntire(raw) ?: return raw
        val month = FRENCH_MONTHS.indexOf(m.groupValues[2].lowercase())
        return if (month < 0) raw else m.groupValues[1] + ENGLISH_MONTHS[month] + m.groupValues[3]
    }

    /** Le texte d'une ligne sans les marques de mise en forme : gras, code, lien (on garde son texte). */
    private fun clean(text: String): String =
        LINK.replace(text, "$1").replace("**", "").replace("`", "").trim()
}
