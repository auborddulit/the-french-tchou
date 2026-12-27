package io.github.auborddulit.tchou.pdf

import java.text.Normalizer
import java.time.LocalDate

/** Ce que l'analyseur a pu lire dans le texte d'un billet. Tout reste modifiable à l'écran. */
data class ParsedTicket(
    val operator: String = "",
    val trainNumber: String = "",
    val date: LocalDate? = null,
    val departureTime: String = "",
    val arrivalTime: String = "",
    val from: String = "",
    val to: String = "",
    val coach: String = "",
    val seat: String = "",
    val travelClass: String = "",
    val reference: String = "",
    val passenger: String = "",
    val price: String = "",
)

/**
 * Lecture « à l'heuristique » des billets SNCF (OUIGO, TGV INOUI, TER, Intercités).
 * Le texte vient de PDFBox, trié par position (ordre de lecture, une zone par ligne).
 */
object TicketParser {

    private val MONTHS = listOf(
        "janvier", "fevrier", "mars", "avril", "mai", "juin",
        "juillet", "aout", "septembre", "octobre", "novembre", "decembre",
    )

    private val STOP_WORDS = setOf("le", "la", "les", "de", "du", "des", "sur", "en", "et", "sous", "lès", "d", "l")

    fun parse(raw: String): ParsedTicket {
        val text = raw.replace(' ', ' ').replace(' ', ' ').replace("\r", "")
        val lines = text.lines().map { it.trim().replace(Regex("\\s+"), " ") }.filter { it.isNotEmpty() }
        val flat = lines.joinToString("\n")

        val operator = detectOperator(flat)
        val (dep, arr) = times(lines)
        val (from, to) = stations(lines, dep, arr)
        val (coach, seat) = coachAndSeat(lines)

        return ParsedTicket(
            operator = operator,
            trainNumber = trainNumber(flat),
            date = date(lines),
            departureTime = dep,
            arrivalTime = arr,
            from = prettyStation(from),
            to = prettyStation(to),
            coach = coach,
            seat = seat,
            travelClass = travelClass(flat),
            reference = reference(lines, flat),
            passenger = passenger(lines),
            price = price(flat),
        )
    }

    // ---------------------------------------------------------------- transporteur, train

    fun detectOperator(flat: String): String = when {
        Regex("""\bOUIGO\b""", RegexOption.IGNORE_CASE).containsMatchIn(flat) -> "OUIGO"
        Regex("""\bINOUI\b""", RegexOption.IGNORE_CASE).containsMatchIn(flat) -> "TGV INOUI"
        Regex("""\bliO\b""").containsMatchIn(flat) -> "TER liO"
        Regex("""\bINTERCIT""", RegexOption.IGNORE_CASE).containsMatchIn(flat) -> "Intercités"
        Regex("""\bTER\b""").containsMatchIn(flat) -> "TER"
        Regex("""\bTGV\b""").containsMatchIn(flat) -> "TGV"
        else -> ""
    }

    fun trainNumber(flat: String): String {
        val patterns = listOf(
            Regex("""Train\s*n\s*[°ºo]\s*:?\s*(\d{3,6})""", RegexOption.IGNORE_CASE),
            Regex("""n\s*[°ºo]\s*(?:de\s+)?train\s*:?\s*(\d{3,6})""", RegexOption.IGNORE_CASE),
            Regex("""\bTRAIN\s+(?:liO|TER|TGV|INOUI|OUIGO|INTERCIT\S*)?\s*(\d{3,6})\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(?:OUIGO|INOUI|liO|TER|TGV|INTERCIT\S*)\s+(?:N\s*[°º]\s*)?(\d{3,6})\b""", RegexOption.IGNORE_CASE),
        )
        for (p in patterns) p.find(flat)?.let { return it.groupValues[1] }
        return ""
    }

    // ---------------------------------------------------------------- date

    fun date(lines: List<String>): LocalDate? {
        // 1. Date écrite en toutes lettres : « Mardi 08 Décembre 2026 »
        val wordDate = Regex("""\b(\d{1,2})(?:er)?\s+([A-Za-zÀ-ÿ]+)\s+(\d{4})\b""")
        for (l in lines) {
            if (isPurchaseLine(l)) continue
            for (m in wordDate.findAll(l)) {
                val month = MONTHS.indexOf(fold(m.groupValues[2]))
                if (month >= 0) return safeDate(m.groupValues[3].toInt(), month + 1, m.groupValues[1].toInt())
            }
        }
        // 2. « Aller le 08/12/2026 », « Départ le … », puis toute date jj/mm/aaaa qui n'est
        //    ni une date d'achat ni une date de naissance (la plus tardive gagne).
        val numeric = Regex("""\b(\d{2})[/.](\d{2})[/.](\d{4})\b""")
        val candidates = mutableListOf<LocalDate>()
        for (l in lines) {
            if (isPurchaseLine(l)) continue
            for (m in numeric.findAll(l)) {
                val d = safeDate(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt()) ?: continue
                if (Regex("""\b(aller|retour|d[ée]part|voyage)\b""", RegexOption.IGNORE_CASE).containsMatchIn(l)) return d
                candidates += d
            }
        }
        return candidates.maxOrNull()
    }

    private fun isPurchaseLine(l: String) =
        Regex("""achet|émis|emis le|naissance|valable jusqu|edit[ée] le""", RegexOption.IGNORE_CASE).containsMatchIn(l)

    private fun safeDate(y: Int, m: Int, d: Int): LocalDate? = runCatching { LocalDate.of(y, m, d) }.getOrNull()

    // ---------------------------------------------------------------- heures

    private val TIME = Regex("""(?<![\d,.])(\d{1,2})\s?[hH:]\s?(\d{2})(?![\d€])""")

    fun times(lines: List<String>): Pair<String, String> {
        val found = mutableListOf<String>()
        val written = mutableListOf<String>() // les heures telles qu'écrites (« 08 », « 1 »)
        for (l in lines) {
            if (isPurchaseLine(l)) continue
            if (Regex("""ferme|minutes avant|ouvert|horaires? d'ouverture""", RegexOption.IGNORE_CASE).containsMatchIn(l)) continue
            for (m in TIME.findAll(l)) {
                val h = m.groupValues[1].toInt()
                val min = m.groupValues[2].toInt()
                if (h > 23 || min > 59) continue
                found += "%02d:%02d".format(h, min)
                written += m.groupValues[1]
            }
            if (found.size >= 3) break
        }
        // Une durée (« 1h52 ») a la même forme qu'une heure. Écrite entre le départ et l'arrivée,
        // elle se reconnaît : heure à un seul chiffre, et départ + durée = arrivée.
        if (found.size >= 3 && written[1].length == 1 &&
            (minutes(found[0]) + minutes(found[1])) % (24 * 60) == minutes(found[2])
        ) return found[0] to found[2]
        return (found.getOrElse(0) { "" }) to (found.getOrElse(1) { "" })
    }

    private fun minutes(time: String) = time.substring(0, 2).toInt() * 60 + time.substring(3, 5).toInt()

    // ---------------------------------------------------------------- gares

    fun stations(lines: List<String>, dep: String, arr: String): Pair<String, String> {
        // a) « DE : X » / « À : Y » sur la même ligne
        val deColon = Regex("""^(?:DE|Départ|Depart)\s*:\s*(.+)$""", RegexOption.IGNORE_CASE)
        val aColon = Regex("""^(?:À|A|Arrivée|Arrivee|Vers)\s*:\s*(.+)$""", RegexOption.IGNORE_CASE)
        val f1 = lines.firstNotNullOfOrNull { deColon.find(it)?.groupValues?.get(1) }
        val t1 = lines.firstNotNullOfOrNull { aColon.find(it)?.groupValues?.get(1) }
        if (!f1.isNullOrBlank() && !t1.isNullOrBlank()) return f1.trim() to t1.trim()

        // b) Libellés « DE » et « À » seuls, suivis des deux gares (billets OUIGO)
        val deIdx = lines.indexOfFirst { it.equals("DE", true) }
        if (deIdx >= 0) {
            val after = lines.drop(deIdx + 1)
                .filterNot { it.equals("À", true) || it.equals("A", true) }
                .filter { looksLikeStation(it) }
            if (after.size >= 2) return after[0] to after[1]
        }

        // c) La première ligne « gare » après chaque heure
        fun stationAfterTime(time: String): String {
            if (time.isBlank()) return ""
            val h = time.substring(0, 2).trimStart('0').ifEmpty { "0" }
            val mm = time.substring(3, 5)
            val re = Regex("""(?<!\d)0?$h\s?[hH:]\s?$mm(?!\d)""")
            val i = lines.indexOfFirst { re.containsMatchIn(it) }
            if (i < 0) return ""
            // Gare sur la même ligne que l'heure ?
            val rest = re.replace(lines[i], "").trim()
            if (looksLikeStation(rest)) return rest
            return lines.drop(i + 1).take(4).firstOrNull { looksLikeStation(it) } ?: ""
        }
        return stationAfterTime(dep) to stationAfterTime(arr)
    }

    private fun looksLikeStation(s: String): Boolean {
        if (s.length < 3 || s.length > 45) return false
        if (s.any { it.isDigit() || it == '?' || it == '!' }) return false // « PRÊTS ? EMBARQUEZ ! »
        if (LAST_NAME.matches(s) || FIRST_NAME.matches(s)) return false
        val letters = s.filter { it.isLetter() }
        if (letters.length < 3) return false
        val upperRatio = letters.count { it.isUpperCase() }.toDouble() / letters.length
        if (upperRatio < 0.8) return false
        val f = fold(s)
        val banned = listOf(
            "billet", "voiture", "place", "classe", "train", "date", "depart", "arrivee", "voyage",
            "adulte", "enfant", "aller", "retour", "itineraire", "sncf", "ouigo", "inoui", "tarif",
            "bagage", "reservation", "passager", "internet", "connexion", "salle", "grande vitesse",
            "objets", "conditions", "preparer", "mon billet", "votre", "non echangeable", "simple",
            "embarquez", "bon a savoir",
        )
        return banned.none { f.contains(it) }
    }

    fun prettyStation(s: String): String {
        if (s.isBlank()) return ""
        val words = s.trim().lowercase().split(Regex("""\s+"""))
        return words.mapIndexed { i, w ->
            w.split("-").joinToString("-") { part ->
                when {
                    i > 0 && part in STOP_WORDS -> part
                    part == "st" -> "St"
                    part == "ste" -> "Ste"
                    part == "tgv" -> "TGV"
                    else -> part.replaceFirstChar { it.titlecase() }
                }
            }
        }.joinToString(" ")
    }

    // ---------------------------------------------------------------- voiture, place, classe

    fun coachAndSeat(lines: List<String>): Pair<String, String> {
        var coach = ""
        var seat = ""
        val sameLineCoach = Regex("""\bVoiture\s*:?\s*(\d{1,3}(?:\s*-\s*[A-Za-zÀ-ÿ ]+)?)""", RegexOption.IGNORE_CASE)
        val sameLineSeat = Regex("""\bPlace\s*(?:n\s*[°º])?\s*:?\s*(\d{1,3})\b""", RegexOption.IGNORE_CASE)
        lines.forEach { l ->
            if (coach.isEmpty()) sameLineCoach.find(l)?.let { coach = it.groupValues[1].trim() }
            if (seat.isEmpty()) sameLineSeat.find(l)?.let { seat = it.groupValues[1] }
        }
        if (coach.isEmpty()) {
            // Libellés seuls (« VOITURE », « NUMÉRO DE PLACE ») puis les valeurs dans le même ordre.
            val i = lines.indexOfFirst { it.equals("VOITURE", true) }
            if (i >= 0) {
                val values = lines.drop(i + 1).filterNot { fold(it).contains("place") }.take(6)
                    .filter { Regex("""^\d{1,3}\b""").containsMatchIn(it) }
                coach = values.getOrNull(0)?.trim() ?: ""
                if (seat.isEmpty()) seat = values.getOrNull(1)?.let { Regex("""^\d{1,3}""").find(it)?.value } ?: ""
            }
        }
        return prettyCoach(coach) to seat
    }

    private fun prettyCoach(c: String): String =
        c.replace(Regex("""\s*-\s*"""), " · ").lowercase().replaceFirstChar { it.titlecase() }

    fun travelClass(flat: String): String {
        Regex("""\bClasse\s*:?\s*(\d)\b""", RegexOption.IGNORE_CASE).find(flat)?.let { return it.groupValues[1] }
        Regex("""\b(\d)\s*(?:re|ère|e|nde|de)\s+classe\b""", RegexOption.IGNORE_CASE).find(flat)?.let { return it.groupValues[1] }
        // « 2 CLASSE » : sur les billets « Mon billet », le « e » en exposant tombe sur une autre ligne à
        // l'extraction. Seul un 1 ou un 2 isolé, sur la même ligne, compte.
        Regex("""(?<![\p{L}\d.,])([12])[ \t]+classe\b""", RegexOption.IGNORE_CASE).find(flat)?.let { return it.groupValues[1] }
        return ""
    }

    // ---------------------------------------------------------------- référence, passager, prix

    fun reference(lines: List<String>, flat: String): String {
        val labelled = listOf(
            Regex("""\bR[ÉE]F(?:[ÉE]RENCE)?\s*(?:DE\s+DOSSIER)?\s*:?\s*([A-Z0-9]{6})\b"""),
            Regex("""\bN\s*[°º]\s*DV\s*:?\s*([A-Z0-9]{6})\b"""),
            Regex("""\bDossier\s*(?:voyage)?\s*:?\s*([A-Z0-9]{6})\b""", RegexOption.IGNORE_CASE),
            Regex("""r[ée]servation\s*(?:est)?\s*:?\s*([A-Z0-9]{6})\b"""),
        )
        for (p in labelled) p.find(flat)?.let { if (isRef(it.groupValues[1])) return it.groupValues[1] }
        return lines.firstOrNull { Regex("""^[A-Z0-9]{6}$""").matches(it) && isRef(it) } ?: ""
    }

    private fun isRef(s: String) = s.any { it.isLetter() } && s.any { it.isDigit() }

    private val LAST_NAME = Regex("""^Nom\s*:\s*(.+)$""", RegexOption.IGNORE_CASE)
    private val FIRST_NAME = Regex("""^Pr[éÉeE]nom\s*:\s*(.+)$""", RegexOption.IGNORE_CASE)
    private val CATEGORY = Regex("""^(?:adulte|enfant|jeune|senior|bebe)s?\b""")

    fun passenger(lines: List<String>): String {
        // « Nom : DUPONT » et « Prénom : Marie » (TGV INOUI) : le nom reste en capitales, comme sur le billet
        val last = lines.firstNotNullOfOrNull { LAST_NAME.find(it)?.groupValues?.get(1) }
        val first = lines.firstNotNullOfOrNull { FIRST_NAME.find(it)?.groupValues?.get(1) }
        if (last != null) return listOfNotNull(first?.let { prettyName(it) }, last.trim()).joinToString(" ")
        // « DUPONT MARIE - Adulte »
        val withCategory = Regex("""^([A-ZÀ-Ÿ'’ -]{3,}?)\s+-\s+(?:Adulte|Enfant|Jeune|Senior|Bébé|Bebe)""")
        lines.firstNotNullOfOrNull { withCategory.find(it)?.groupValues?.get(1) }?.let { return prettyName(it) }
        // « MON BILLET » puis NOM / PRÉNOM sur deux lignes (TER)
        val i = lines.indexOfFirst { fold(it) == "mon billet" }
        if (i >= 0) {
            val names = lines.drop(i + 1).take(3).takeWhile { Regex("""^[A-ZÀ-Ÿ'’ -]{2,}$""").matches(it) }
            if (names.isNotEmpty()) return prettyName(names.joinToString(" "))
        }
        Regex("""(?:Passager|Voyageur)\s*:?\s*([A-ZÀ-Ÿ][A-Za-zÀ-ÿ'’ -]{2,})""").let { re ->
            lines.firstNotNullOfOrNull { l ->
                // « Voyageur : Adulte » donne une catégorie, pas un nom
                re.find(l)?.groupValues?.get(1)?.takeUnless { CATEGORY.containsMatchIn(fold(it)) }
            }?.let { return prettyName(it) }
        }
        return ""
    }

    private fun prettyName(s: String) = s.trim().lowercase().split(Regex("""\s+""")).joinToString(" ") { w ->
        w.split("-").joinToString("-") { it.replaceFirstChar { c -> c.titlecase() } }
    }

    fun price(flat: String): String {
        // « Prix du billet : 42,00 EUR » d'abord : les conditions citent d'autres montants
        val m = Regex("""Prix du billet\s*:?\s*(\d{1,4}[.,]\d{2})\s?(?:€|EUR\b)""", RegexOption.IGNORE_CASE).find(flat)
            ?: Regex("""(\d{1,4}[.,]\d{2})\s?€""").find(flat) ?: return ""
        return m.groupValues[1].replace('.', ',') + " €"
    }

    // ---------------------------------------------------------------- outils

    /** Minuscules, sans accents. */
    private val MARKS = Regex("""\p{Mn}+""")

    fun fold(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(MARKS, "")
}
