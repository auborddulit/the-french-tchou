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
}
