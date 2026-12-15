package io.github.auborddulit.tchou.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import io.github.auborddulit.tchou.net.BoardRow
import io.github.auborddulit.tchou.net.RealtimeInfo
import io.github.auborddulit.tchou.net.RtFetch
import io.github.auborddulit.tchou.net.SncfApi
import io.github.auborddulit.tchou.net.StationHit
import io.github.auborddulit.tchou.net.TrainSource
import io.github.auborddulit.tchou.opendata.GtfsStore
import io.github.auborddulit.tchou.opendata.OpenDataSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap

/** État des horaires open data gardés sur le téléphone. */
data class OpenDataStatus(
    val ready: Boolean = false,
    /** Première et dernière date couvertes par les horaires. */
    val published: LocalDate? = null,
    val validUntil: LocalDate? = null,
    val importedAt: Instant? = null,
    val sizeBytes: Long = 0,
    val running: Boolean = false,
    val progress: String? = null,
    val error: String? = null,
)

/**
 * Arrêts des trains (récupérés une fois, puis gardés dans le billet), temps réel et tableaux
 * des gares, depuis la source choisie dans les réglages : open data (par défaut) ou API SNCF.
 */
class TrainService(
    private val context: Context,
    private val settings: SettingsRepository,
    private val tickets: TicketRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val realtimeCache = ConcurrentHashMap<String, RealtimeInfo>()

    private val store = GtfsStore(context)

    /** Compteur du volume téléchargé pour le temps réel (données mobiles / Wi-Fi). */
    val usage = UsageMeter(context)

    /** Ajoute au compteur une réponse temps réel, classée selon le réseau du moment. */
    private val countBytes: (Long) -> Unit = { n -> usage.record(n, onCellular()) }

    private val openData = OpenDataSource(store, countBytes)

    private val _openDataStatus = MutableStateFlow(OpenDataStatus())
    val openDataStatus: StateFlow<OpenDataStatus> = _openDataStatus.asStateFlow()

    init {
        scope.launch { refreshStatus() }
    }

    private suspend fun refreshStatus() {
        val s = withContext(Dispatchers.IO) {
            val info = store.info()
            OpenDataStatus(
                ready = info != null,
                published = info?.first,
                validUntil = info?.second,
                importedAt = store.importedAt().takeIf { it > 0 }?.let { Instant.ofEpochMilli(it) },
                sizeBytes = context.getDatabasePath("horaires-sncf.db").length(),
            )
        }
        _openDataStatus.update { s.copy(running = it.running, progress = it.progress, error = it.error) }
    }

    private var apiClient: Pair<String, SncfApi>? = null

    /** Le client de l'API SNCF, gardé tant que la clé ne change pas : ses caches (gares, provenances) servent d'un écran à l'autre. */
    @Synchronized
    fun api(): SncfApi? {
        val key = settings.settings.value.apiKey.takeIf { it.isNotBlank() } ?: return null
        apiClient?.let { if (it.first == key) return it.second }
        return SncfApi(key, countBytes).also { apiClient = key to it }
    }

    /** Données mobiles = réseau cellulaire seulement : tout Wi-Fi, même un partage de connexion, compte comme Wi-Fi. */
    private fun onCellular(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        return cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
    }

    /** La source choisie, si elle peut servir (clé réglée, ou horaires téléchargés). */
    fun source(s: Settings = settings.settings.value): TrainSource? = when (s.source) {
        DataSource.OPEN_DATA -> openData.takeIf { _openDataStatus.value.ready }
        DataSource.API -> api()
    }

    /** Pour l'interface : arrêts, temps réel et tableaux sont-ils disponibles ? */
    fun available(s: Settings, status: OpenDataStatus): Boolean = when (s.source) {
        DataSource.OPEN_DATA -> status.ready
        DataSource.API -> s.hasApiKey
    }

    // ------------------------------------------------------------------ horaires open data

    /** Télécharge et importe les horaires open data (en arrière-plan). */
    fun updateOpenData() {
        if (_openDataStatus.value.running) return
        _openDataStatus.update { it.copy(running = true, progress = "Préparation…", error = null) }
        scope.launch {
            val error = runCatching {
                store.update { p -> _openDataStatus.update { it.copy(progress = p) } }
            }.exceptionOrNull()
            _openDataStatus.update {
                it.copy(running = false, progress = null, error = error?.let { e -> networkMessage(e) })
            }
            refreshStatus()
            realtimeCache.clear()
            if (error == null) fillMissingStops()
        }
    }

    /**
     * Au lancement : mise à jour hebdomadaire des horaires open data, seulement sur un réseau
     * non facturé (Wi-Fi) et si l'option est active. Les horaires sont aussi mis à jour
     * quand ils ne couvrent plus les 30 prochains jours.
     */
    fun autoUpdateIfDue() {
        scope.launch {
            refreshStatus()
            val s = settings.settings.value
            if (s.source != DataSource.OPEN_DATA || !s.autoUpdate) return@launch
            val st = _openDataStatus.value
            val old = st.importedAt?.let { Duration.between(it, Instant.now()).toDays() >= 7 } ?: true
            val ending = st.validUntil?.isBefore(LocalDate.now(Ticket.ZONE).plusDays(30)) ?: true
            if (!(old || ending)) return@launch
            // Pas plus d'une fois par jour, même si les horaires publiés couvrent moins de 30 jours.
            if (st.importedAt?.let { Duration.between(it, Instant.now()).toHours() < 24 } == true) return@launch
            val cm = context.getSystemService(ConnectivityManager::class.java)
            val online = cm?.activeNetwork != null
            if (online && cm?.isActiveNetworkMetered == false) updateOpenData()
        }
    }

    private fun networkMessage(e: Throwable): String = when (e) {
        is java.net.UnknownHostException -> "Pas de réseau (ou Tchou bloquée par le pare-feu)."
        is java.net.SocketTimeoutException -> "Le serveur des horaires ne répond pas. Réessaie plus tard."
        else -> e.message ?: "Mise à jour impossible."
    }

    /** Après une mise à jour : complète les billets à venir qui n'ont pas encore leurs arrêts. */
    private suspend fun fillMissingStops() {
        for (t in tickets.tickets.value) if (t.stops == null && !t.isPast()) runCatching { ensureStops(t.id) }
    }

    // ------------------------------------------------------------------ billets

    /** Après un import : va chercher les arrêts sans faire attendre l'utilisateur. */
    fun fetchStopsInBackground(ticketId: String) {
        scope.launch { runCatching { ensureStops(ticketId) } }
    }

    /** Récupère et enregistre les arrêts du billet s'ils manquent. Renvoie true s'ils sont disponibles. */
    suspend fun ensureStops(ticketId: String): Boolean {
        val t = tickets.get(ticketId) ?: return false
        if (t.stops != null) return true
        val src = source() ?: return false
        val date = t.localDate ?: return false
        if (t.trainNumber.isBlank()) return false
        val run = src.trainStops(t.trainNumber, date, t.from, t.to, t.depTime) ?: return false
        if (run.isEmpty()) return false
        val stops = run.map { TrainStop(it.name, it.stationId, it.arrival?.toString().orEmpty(), it.departure?.toString().orEmpty()) }
        tickets.update(ticketId) { it.copy(stops = stops) } ?: return false
        return true
    }

    /** Le temps réel n'a de sens que la veille, le jour même et le lendemain du voyage. */
    fun realtimeUseful(t: Ticket, today: LocalDate = LocalDate.now(Ticket.ZONE)): Boolean {
        val d = t.localDate ?: return false
        return !d.isBefore(today.minusDays(1)) && !d.isAfter(today.plusDays(1)) && !t.isPast()
    }

    /** Le dernier temps réel du billet déjà en mémoire, sans rien télécharger (null s'il n'y en a pas). */
    fun knownRealtime(t: Ticket): RealtimeInfo? {
        val date = t.localDate ?: return null
        return realtimeCache["${settings.settings.value.source}-${t.trainNumber}-$date"]
    }

    /**
     * Temps réel du train. [asked] : appui sur « Actualiser ». En actualisation automatique, gardé
     * 2 minutes en mémoire ; en manuelle, rien n'est téléchargé sans appui : le dernier temps réel
     * connu (en mémoire seulement) est rendu.
     */
    suspend fun realtime(t: Ticket, asked: Boolean = false): RealtimeInfo? {
        val s = settings.settings.value
        val src = source(s) ?: return null
        val date = t.localDate ?: return null
        if (t.trainNumber.isBlank()) return null
        val key = "${s.source}-${t.trainNumber}-$date"
        val cached = realtimeCache[key]
        val fetch = s.realtimeFetch(asked)
        if (fetch == RtFetch.OFFLINE) {
            // Open data : recalculé depuis le dernier flux, qui a pu être actualisé depuis un autre écran.
            val info = src.realtime(t.trainNumber, date, t.from, t.to, t.depTime, RtFetch.OFFLINE) ?: return cached
            if (cached != null && cached.fetchedAt.isAfter(info.fetchedAt)) return cached
            realtimeCache[key] = info
            return info
        }
        if (fetch == RtFetch.AUTO && cached != null &&
            Duration.between(cached.fetchedAt, LocalDateTime.now(Ticket.ZONE)).toMinutes() < 2
        ) return cached
        val info = src.realtime(t.trainNumber, date, t.from, t.to, t.depTime, fetch) ?: return null
        realtimeCache[key] = info
        return info
    }

    private val _live = MutableStateFlow<Map<String, RealtimeInfo>>(emptyMap())

    /** Dernier temps réel connu des trains du jour, par billet, pour l'accueil. */
    val live: StateFlow<Map<String, RealtimeInfo>> = _live.asStateFlow()

    /** Les billets dont l'accueil actualise le temps réel à [now] (voir [LiveTrip.shouldRefresh]). */
    fun homeTrains(list: List<Ticket>, now: LocalDateTime): List<Ticket> =
        settings.settings.value.source.let { src ->
            list.filter { LiveTrip.shouldRefresh(it, now, LiveTrip.of(it, _live.value[it.id], now, maxAge = null), openData = src == DataSource.OPEN_DATA) }
        }

    /**
     * Accueil : actualise le temps réel des billets dont la fenêtre est ouverte à [now] (voir [LiveTrip.shouldRefresh]).
     * Aucune requête un jour sans voyage. Même cache que l'écran du billet, et même règle : en actualisation
     * manuelle, rien n'est téléchargé sans appui ([asked]). Sans réseau ni information, le dernier temps réel
     * connu est gardé, sans message (l'affichage l'ignore au-delà de [LiveTrip.MAX_AGE]). Les entrées des billets
     * passés sont retirées, sauf un train supprimé. Renvoie false si une actualisation demandée a échoué.
     */
    suspend fun refreshHome(list: List<Ticket>, now: LocalDateTime, asked: Boolean = false): Boolean {
        pruneLive(list, now)
        if (source() == null) return !asked
        var ok = true
        for (t in homeTrains(list, now)) {
            val info = try {
                realtime(t, asked)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ok = false
                null
            } ?: continue
            _live.update { it + (t.id to info) }
        }
        return ok
    }

    /** Retire le temps réel des billets passés (ou disparus) ; un train supprimé reste « Supprimé ». */
    internal fun pruneLive(list: List<Ticket>, now: LocalDateTime) {
        _live.update { m ->
            m.filter { (id, info) ->
                val t = list.firstOrNull { it.id == id } ?: return@filter false
                LiveTrip.keep(t, info, now)
            }
        }
    }

    // ------------------------------------------------------------------ gares

    /**
     * Tableau d'une gare. Une gare enregistrée avec une source (favori, arrêt d'un billet)
     * s'ouvre avec cette source si elle est disponible, sinon avec la source choisie,
     * en retrouvant la gare par son nom.
     */
    suspend fun board(stationId: String, name: String, arrivals: Boolean, from: LocalDateTime, count: Int = 20, asked: Boolean = false): List<BoardRow> {
        val fetch = settings.settings.value.realtimeFetch(asked)
        val own: TrainSource? =
            if (stationId.startsWith(OpenDataSource.PREFIX)) openData.takeIf { _openDataStatus.value.ready } else api()
        if (own != null) return own.board(stationId, arrivals, from, count, fetch)
        val src = source() ?: throw java.io.IOException(noSourceMessage())
        val hits = src.searchStation(name)
        val hit = hits.firstOrNull { sameStation(it.name, name) } ?: hits.firstOrNull { OpenDataSource.looseSame(it.name, name) }
            ?: throw java.io.IOException("Gare introuvable : $name")
        return src.board(hit.id, arrivals, from, count, fetch)
    }

    /** Heure du dernier flux temps réel open data (heure de Paris), null s'il n'y en a pas encore. */
    fun openDataFeedAt(): LocalDateTime? = openData.feedAt()

    suspend fun searchStation(name: String): List<StationHit> = source()?.searchStation(name).orEmpty()

    fun noSourceMessage(s: Settings = settings.settings.value): String = when (s.source) {
        DataSource.OPEN_DATA -> "Les horaires open data ne sont pas encore téléchargés (Réglages)."
        DataSource.API -> "Aucune clé API SNCF n'est réglée."
    }
}
