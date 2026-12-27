package io.github.auborddulit.tchou.pdf

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Textes inspirés de vrais billets, avec des données fictives. */
class TicketParserTest {

    private val ouigo = """
        VOTRE BILLET OUIGO
        Votre numéro de réservation est
        DUPONT MARIE - Adulte
        SNCF Voyageurs CIV 1187
        4X7K2Q
        DATE DU VOYAGE
        Mardi 08 Décembre 2026
        DÉPART À
        ARRIVÉE À
        16H02
        17H46
        DE
        À
        PERPIGNAN
        MONTPELLIER ST ROCH
        Grande Vitesse
        Train n°7882
        VOITURE
        NUMÉRO DE PLACE
        Anticipez votre arrivée
        6 - Salle Haute
        652
        L’accès au train ferme 5
        minutes avant le départ.
        Billet échangeable sous conditions 19€ maximum de frais d'échange par
        10.00€
    """.trimIndent()

    private val ter = """
        MON BILLET
        DUPONT
        MARIE
        01/02/1990
        DE : VILLEFRANCHE VERNET LES BAINS
        À : PERPIGNAN
        AVANTAGIO' 1€
        Aller le 08/12/2026
        1 adulte
        Aller Simple
        Classe 2
        1,00 €
        ITINÉRAIRE ALLER
        MARDI 8 DÉCEMBRE 2026
        14h06
        VILLEFRANCHE VERNET LE
        TRAIN liO 877660
        Opéré par SNCF VOYAGEURS 1187
        14h56
        PERPIGNAN
        Acheté le 07/12/2026 à 22h49
        N° DV : ABCDE1
        REF : ABCDE1
    """.trimIndent()

    @Test
    fun ouigo() {
        val p = TicketParser.parse(ouigo)
        assertEquals("OUIGO", p.operator)
        assertEquals("7882", p.trainNumber)
        assertEquals(LocalDate.of(2026, 12, 8), p.date)
        assertEquals("16:02", p.departureTime)
        assertEquals("17:46", p.arrivalTime)
        assertEquals("Perpignan", p.from)
        assertEquals("Montpellier St Roch", p.to)
        assertEquals("6 · salle haute", p.coach)
        assertEquals("652", p.seat)
        assertEquals("4X7K2Q", p.reference)
        assertEquals("Dupont Marie", p.passenger)
        assertEquals("10,00 €", p.price)
    }

    @Test
    fun terLio() {
        val p = TicketParser.parse(ter)
        assertEquals("TER liO", p.operator)
        assertEquals("877660", p.trainNumber)
        assertEquals(LocalDate.of(2026, 12, 8), p.date)
        assertEquals("14:06", p.departureTime)
        assertEquals("14:56", p.arrivalTime)
        assertEquals("Villefranche Vernet les Bains", p.from)
        assertEquals("Perpignan", p.to)
        assertEquals("2", p.travelClass)
        assertEquals("ABCDE1", p.reference)
        assertEquals("Dupont Marie", p.passenger)
        assertEquals("1,00 €", p.price)
    }

    @Test
    fun sameLineLabels() {
        val p = TicketParser.parse(
            """
            TGV INOUI 6213
            Départ le 24/12/2026
            09h37 PARIS GARE DE LYON
            12h41 MARSEILLE ST CHARLES
            Voiture 12 Place 45
            2nde classe
            Référence de dossier : QWERTY
            """.trimIndent()
        )
        assertEquals("TGV INOUI", p.operator)
        assertEquals("6213", p.trainNumber)
        assertEquals(LocalDate.of(2026, 12, 24), p.date)
        assertEquals("09:37", p.departureTime)
        assertEquals("Paris Gare de Lyon", p.from)
        assertEquals("Marseille St Charles", p.to)
        assertEquals("12", p.coach)
        assertEquals("45", p.seat)
        assertEquals("2", p.travelClass)
    }

    // ---------------------------------------------------------------- TGV INOUI, « Mon billet » (ticket 59)

    /** Conditions imprimées plus bas sur le billet : leurs montants et délais ne doivent rien fausser. */
    private val inouiConditions = """
        > TGV INOUI 6604
        Tarif STANDARD SECONDE - AB12
        jusqu’à J-7. A partir de J-6 et jusqu’au départ: 19€ de frais sur TGV et 40% du prix
        (max 15€) sur Intercités. Dès 30 min avant départ, billet échangeable une seule fois
    """.trimIndent()

    /** Zones mélangées, comme les rend un lecteur par blocs. */
    private val inouiBlocs = """
        Mon billet
        Dossier voyage : QZ7KPM
        Nom : DUPONT MARTIN
        Prénom : Camille
        Voyageur : Adulte

        JEUDI 14 JANVIER 2027
        08h12

        LYON PART DIEU
        TGV INOUI 6604 - 2e CLASSE

        1h52

        Voiture 7 Haut - Place 84
        Duo Côte À Côte

        10h04

        N° e-billet : 123456789
        Prix du billet : 42,00 EUR

        PARIS GARE DE LYON

        Acheté sur

        PRÊTS ? EMBARQUEZ !
        Je télécharge mon billet sur mon smartphone
        ou je l'imprime.
    """.trimIndent()

    /** Ligne par ligne. */
    private val inouiLignes = """
        Mon billet
        JEUDI 14 JANVIER 2027
        08h12 LYON PART DIEU
        10h04 PARIS GARE DE LYON
        1h52
        TGV INOUI 6604 - 2e CLASSE
        Voiture 7 Haut - Place 84
        Duo Côte À Côte
        Dossier voyage : QZ7KPM
        Nom : DUPONT MARTIN
        Prénom : Camille
        Voyageur : Adulte
        N° e-billet : 123456789
        Prix du billet : 42,00 EUR
        Acheté sur
        PRÊTS ? EMBARQUEZ !
    """.trimIndent()

    private fun checkInoui(text: String) {
        val p = TicketParser.parse(text)
        assertEquals("TGV INOUI", p.operator)
        assertEquals("6604", p.trainNumber)
        assertEquals(LocalDate.of(2027, 1, 14), p.date)
        assertEquals("08:12", p.departureTime)
        assertEquals("Lyon Part Dieu", p.from)
        assertEquals("10:04", p.arrivalTime)
        assertEquals("Paris Gare de Lyon", p.to)
        assertEquals("7", p.coach)
        assertEquals("84", p.seat)
        assertEquals("2", p.travelClass)
        assertEquals("QZ7KPM", p.reference)
        assertEquals("Camille DUPONT MARTIN", p.passenger)
        assertEquals("42,00 €", p.price)
    }

    @Test
    fun inouiMonBilletParBlocs() {
        checkInoui(inouiBlocs)
        checkInoui(inouiBlocs + "\n" + inouiConditions)
    }

    @Test
    fun inouiMonBilletLigneParLigne() {
        checkInoui(inouiLignes)
        checkInoui(inouiLignes + "\n" + inouiConditions)
    }

    // ---------------------------------------------------------------- classe en exposant (ticket 69)

    /** Le « e » en exposant sort seul, sur la ligne d'avant celle de la classe. */
    private val interciteExposant = """
        Nom : DUPONT MARTIN
        Prénom : Camille
        Voyageur : Adulte
        JEUDI 14 JANVIER 2027
        Prix du billet : 48,00 EUR
        09h12
        LYON PART DIEU
        e
        INTERCITÉS 3854 - 2 CLASSE
        4h28
        Voiture 8 Place 36
        13h40
        NANTES
        Dossier voyage : QZ7KPM
    """.trimIndent()

    private fun checkIntercites(text: String, travelClass: String) {
        val p = TicketParser.parse(text)
        assertEquals("Intercités", p.operator)
        assertEquals("3854", p.trainNumber)
        assertEquals(LocalDate.of(2027, 1, 14), p.date)
        assertEquals("09:12", p.departureTime)
        assertEquals("Lyon Part Dieu", p.from)
        assertEquals("13:40", p.arrivalTime)
        assertEquals("Nantes", p.to)
        assertEquals("8", p.coach)
        assertEquals("36", p.seat)
        assertEquals(travelClass, p.travelClass)
        assertEquals("QZ7KPM", p.reference)
        assertEquals("Camille DUPONT MARTIN", p.passenger)
        assertEquals("48,00 €", p.price)
    }

    @Test
    fun classeAvecExposantSepare() {
        checkIntercites(interciteExposant, "2")
        checkIntercites(interciteExposant.replace("\ne\n", "\nre\n").replace("2 CLASSE", "1 CLASSE"), "1")
        checkIntercites(interciteExposant.replace("\ne\n", "\nère\n").replace("2 CLASSE", "1 CLASSE"), "1")
    }

    @Test
    fun classeAvecExposantEnPlace() {
        for ((written, expected) in listOf("2e" to "2", "1re" to "1", "1ère" to "1")) {
            checkIntercites(interciteExposant.replace("\ne\n", "\n").replace("2 CLASSE", "$written CLASSE"), expected)
        }
    }

    @Test
    fun chiffreQuiNEstPasUneClasse() {
        for (text in listOf("3854 CLASSE", "3 CLASSE", "12 CLASSE", "1,2 CLASSE", "Voiture 2", "Voiture 2\nCLASSE")) {
            assertEquals(text, "", TicketParser.travelClass(text))
        }
    }

    @Test
    fun titreJamaisPrisPourUneGare() {
        // Titres et nom du voyageur placés juste après les heures, avant les gares.
        val p = TicketParser.parse(
            """
            08h12
            PRÊTS ? EMBARQUEZ !
            LYON PART DIEU
            1h52
            10h04
            BON À SAVOIR
            MON BILLET
            Nom : DUPONT MARTIN
            PARIS GARE DE LYON
            """.trimIndent()
        )
        assertEquals("Lyon Part Dieu", p.from)
        assertEquals("Paris Gare de Lyon", p.to)
        // Sans gare d'arrivée lisible, le champ reste vide.
        assertEquals("", TicketParser.parse("08h12\nLYON PART DIEU\n10h04\nPRÊTS ? EMBARQUEZ !").to)
    }

    @Test
    fun dureeEtHeures() {
        // Arrivée après minuit
        assertEquals("22:30" to "00:22", TicketParser.times(listOf("22h30", "1h52", "00h22")))
        // Une vraie arrivée à une heure du matin n'est pas une durée
        assertEquals("23:10" to "01:52", TicketParser.times(listOf("23h10", "1h52", "10h04")))
        // Aller-retour : 08:00 + 10:00 = 18:00 par coïncidence, 10h00 reste l'arrivée
        assertEquals("08:00" to "10:00", TicketParser.times(listOf("08h00", "10h00", "18h00", "20h00")))
    }

    @Test
    fun categorieSeuleNEstPasUnNom() {
        assertEquals("", TicketParser.passenger(listOf("Voyageur : Adulte")))
        assertEquals("Dupont Marie", TicketParser.passenger(listOf("Voyageur : Adulte", "Passager : DUPONT MARIE")))
    }
}
