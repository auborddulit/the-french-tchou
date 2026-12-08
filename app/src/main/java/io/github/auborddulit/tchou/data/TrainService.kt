package io.github.auborddulit.tchou.data

import io.github.auborddulit.tchou.net.RealtimeInfo
import io.github.auborddulit.tchou.net.SncfApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap

/**
 * Tout ce qui demande Internet : arrêts des trains (récupérés une fois, puis gardés
 * dans le billet), temps réel et tableaux des gares. Sans clé API, rien ne se passe.
 */
class TrainService(private val settings: SettingsRepository, private val tickets: TicketRepository) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val realtimeCache = ConcurrentHashMap<String, RealtimeInfo>()

    fun api(): SncfApi? = settings.settings.value.apiKey.takeIf { it.isNotBlank() }?.let { SncfApi(it) }

    /** Après un import : va chercher les arrêts sans faire attendre l'utilisateur. */
    fun fetchStopsInBackground(ticketId: String) {
        scope.launch { runCatching { ensureStops(ticketId) } }
    }

    /** Récupère et enregistre les arrêts du billet s'ils manquent. Renvoie true s'ils sont disponibles. */
    suspend fun ensureStops(ticketId: String): Boolean {
        val t = tickets.get(ticketId) ?: return false
        if (t.stops != null) return true
        val api = api() ?: return false
        val date = t.localDate ?: return false
        if (t.trainNumber.isBlank()) return false
        val run = api.trainStops(t.trainNumber, date, t.from, t.to, t.depTime) ?: return false
        if (run.isEmpty()) return false
        val fresh = tickets.get(ticketId) ?: return false
        tickets.save(
            fresh.copy(stops = run.map { TrainStop(it.name, it.stationId, it.arrival?.toString().orEmpty(), it.departure?.toString().orEmpty()) })
        )
        return true
    }

    /** Le temps réel n'a de sens que la veille, le jour même et le lendemain du voyage. */
    fun realtimeUseful(t: Ticket, today: LocalDate = LocalDate.now(Ticket.ZONE)): Boolean {
        val d = t.localDate ?: return false
        return !d.isBefore(today.minusDays(1)) && !d.isAfter(today.plusDays(1)) && !t.isPast()
    }

    /** Temps réel du train (gardé 2 minutes en mémoire). */
    suspend fun realtime(t: Ticket, force: Boolean = false): RealtimeInfo? {
        val api = api() ?: return null
        val date = t.localDate ?: return null
        if (t.trainNumber.isBlank()) return null
        val key = "${t.trainNumber}-$date"
        val cached = realtimeCache[key]
        if (!force && cached != null && Duration.between(cached.fetchedAt, LocalDateTime.now()).toMinutes() < 2) return cached
        val info = api.realtime(t.trainNumber, date, t.from, t.depTime) ?: return null
        realtimeCache[key] = info
        return info
    }
}
