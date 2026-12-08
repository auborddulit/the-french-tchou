package io.github.auborddulit.tchou.net

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Ce que l'appli demande à une source d'horaires : les arrêts d'un train, son temps réel,
 * le tableau d'une gare et la recherche de gares. Deux sources : open data (sans clé) et API SNCF.
 */
interface TrainSource {
    suspend fun trainStops(number: String, date: LocalDate, from: String, to: String, departure: LocalTime?): List<RunStop>?
    /** Temps réel du train ; [fetch] dit ce qui peut être téléchargé (null : rien de connu sans téléchargement). */
    suspend fun realtime(number: String, date: LocalDate, from: String, to: String, departure: LocalTime?, fetch: RtFetch = RtFetch.AUTO): RealtimeInfo?
    /** Tableau d'une gare ; [fetch] dit si le temps réel peut être téléchargé (l'API SNCF charge toujours : c'est un geste de la personne). */
    suspend fun board(stationId: String, arrivals: Boolean, from: LocalDateTime, count: Int = 20, fetch: RtFetch = RtFetch.AUTO): List<BoardRow>
    suspend fun searchStation(name: String): List<StationHit>
}
