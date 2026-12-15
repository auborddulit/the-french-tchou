package io.github.auborddulit.tchou.data

import android.content.Context
import io.github.auborddulit.tchou.net.RtFetch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class ThemeMode(val label: String) { SYSTEM("Système"), LIGHT("Clair"), DARK("Sombre") }

enum class Accent(val label: String) {
    SYSTEM("Système"), BLEU("Bleu"), VIOLET("Violet"), FRAMBOISE("Framboise"),
    CUIVRE("Cuivre"), VERT("Vert"), ARDOISE("Ardoise"), SARCELLE("Sarcelle")
}

/** D'où viennent les arrêts, le temps réel et les tableaux des gares. */
enum class DataSource(val label: String) { OPEN_DATA("Open data"), API("API SNCF") }

/** Actualisation du temps réel : automatique (par défaut) ou seulement sur appui. */
enum class RealtimeMode(val label: String) { AUTO("Automatique"), MANUAL("Manuelle") }

/** Une gare mise en favori (identifiant SNCF + nom affiché). */
@Serializable
data class FavoriteStation(val id: String, val name: String)

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val accent: Accent = Accent.SYSTEM,
    val maxBrightness: Boolean = true,
    val keepScreenOn: Boolean = true,
    /** Open data (sans clé, horaires gardés sur le téléphone) ou API SNCF (clé personnelle). */
    val source: DataSource = DataSource.OPEN_DATA,
    /** Mettre à jour les horaires open data chaque semaine, seulement en Wi-Fi. */
    val autoUpdate: Boolean = true,
    /** Clé personnelle de l'API SNCF (source « API SNCF »). */
    val apiKey: String = "",
    val favorites: List<FavoriteStation> = emptyList(),
    /** Manuelle : rien n'est téléchargé pour le temps réel sans appui sur « Actualiser ». */
    val realtimeMode: RealtimeMode = RealtimeMode.AUTO,
    /** Prévenir quand le temps réel a téléchargé plus de [alertMb] Mo sur données mobiles dans la journée. */
    val mobileAlert: Boolean = true,
    val alertMb: Int = DEFAULT_ALERT_MB,
) {
    val hasApiKey: Boolean get() = apiKey.isNotBlank()
    fun isFavorite(id: String) = favorites.any { it.id == id }

    /** Ce qu'une demande de temps réel peut télécharger ; [asked] : appui sur « Actualiser ». */
    fun realtimeFetch(asked: Boolean): RtFetch = when {
        realtimeMode == RealtimeMode.AUTO -> RtFetch.AUTO
        asked -> RtFetch.NOW
        else -> RtFetch.OFFLINE
    }

    companion object {
        const val DEFAULT_ALERT_MB = 50
        val ALERT_MB_RANGE = 1..9999

        /** Seuil saisi dans les réglages : un entier de 1 à 9999, sinon null (rien n'est enregistré). */
        fun parseAlertMb(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in ALERT_MB_RANGE }

        /** Seuil à enregistrer à la fin de la saisie : null si la saisie est invalide ou égale au seuil [saved]. */
        fun alertMbToSave(text: String, saved: Int): Int? = parseAlertMb(text)?.takeIf { it != saved }
    }
}

class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("reglages", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private fun read() = Settings(
        theme = runCatching { ThemeMode.valueOf(prefs.getString("theme", null) ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
        // « ORANGE » est devenu « AMBRE » en 0.3.4, puis « CUIVRE » en 0.5.0.
        accent = runCatching {
            Accent.valueOf((prefs.getString("accent", null) ?: "SYSTEM").let { if (it == "ORANGE" || it == "AMBRE") "CUIVRE" else it })
        }.getOrDefault(Accent.SYSTEM),
        maxBrightness = prefs.getBoolean("luminosite_max", true),
        keepScreenOn = prefs.getBoolean("ecran_allume", true),
        // Avant 0.4.0, seule l'API existait : qui avait réglé une clé la garde comme source.
        source = runCatching { DataSource.valueOf(prefs.getString("source", null)!!) }.getOrElse {
            if (prefs.getString("cle_api_sncf", "").isNullOrBlank()) DataSource.OPEN_DATA else DataSource.API
        },
        autoUpdate = prefs.getBoolean("maj_auto", true),
        apiKey = prefs.getString("cle_api_sncf", "").orEmpty(),
        favorites = runCatching {
            json.decodeFromString<List<FavoriteStation>>(prefs.getString("gares_favorites", "[]") ?: "[]")
        }.getOrDefault(emptyList()),
        realtimeMode = runCatching { RealtimeMode.valueOf(prefs.getString("temps_reel", null)!!) }.getOrDefault(RealtimeMode.AUTO),
        mobileAlert = prefs.getBoolean("alerte_mobile", true),
        alertMb = prefs.getInt("alerte_mo", Settings.DEFAULT_ALERT_MB).takeIf { it in Settings.ALERT_MB_RANGE } ?: Settings.DEFAULT_ALERT_MB,
    )

    fun update(transform: (Settings) -> Settings) {
        val s = transform(_settings.value)
        prefs.edit()
            .putString("theme", s.theme.name)
            .putString("accent", s.accent.name)
            .putBoolean("luminosite_max", s.maxBrightness)
            .putBoolean("ecran_allume", s.keepScreenOn)
            .putString("source", s.source.name)
            .putBoolean("maj_auto", s.autoUpdate)
            .putString("cle_api_sncf", s.apiKey.trim())
            .putString("gares_favorites", json.encodeToString(s.favorites))
            .putString("temps_reel", s.realtimeMode.name)
            .putBoolean("alerte_mobile", s.mobileAlert)
            .putInt("alerte_mo", s.alertMb)
            .apply()
        _settings.value = s
    }

    fun toggleFavorite(station: FavoriteStation) = update { s ->
        if (s.isFavorite(station.id)) s.copy(favorites = s.favorites.filterNot { it.id == station.id })
        else s.copy(favorites = s.favorites + station)
    }
}
