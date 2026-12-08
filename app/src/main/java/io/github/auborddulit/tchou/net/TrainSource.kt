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
    suspend fun realtime(number: String, date: LocalDate, from: String, to: String, departure: LocalTime?): RealtimeInfo?
    suspend fun board(stationId: String, arrivals: Boolean, from: LocalDateTime, count: Int = 20): List<BoardRow>
    suspend fun searchStation(name: String): List<StationHit>
}
