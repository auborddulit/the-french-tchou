package io.github.auborddulit.tchou.data

import android.content.Context
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.ModeTheme
import io.github.auborddulit.tchou.net.RtFetch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Le thème et l'accent étaient enregistrés sous les noms de Tchou jusqu'à la 0.9.3 (« SYSTEM », « LIGHT »,
 * « VIOLET »…). Depuis la 0.10.0, ce sont les clés du kit graphisme (« systeme », « clair », « grenat »…).
 * Conversion faite au lancement ; une valeur déjà convertie ne change pas. Un accent de l'ancienne palette du kit
 * (« prune »…) donne celui qui le remplace.
 */
object AnciensChoix {
    const val CLE_THEME = "theme"
    const val CLE_ACCENT = "accent"

    private val THEMES = mapOf("SYSTEM" to ModeTheme.SYSTEME, "LIGHT" to ModeTheme.CLAIR, "DARK" to ModeTheme.SOMBRE)

    private val ACCENTS = mapOf(
        "SYSTEM" to Accent.SYSTEME,
        "SARCELLE" to Accent.TORRENT,
        "BLEU" to Accent.GENTIANE,
        // Violet s'est appelé Prune dans le kit, puis Grenat a remplacé Prune.
        "VIOLET" to Accent.GRENAT,
        // « ORANGE » est devenu « AMBRE » en 0.3.4, puis « CUIVRE » en 0.5.0 ; Abricot l'a remplacé.
        "CUIVRE" to Accent.ABRICOT, "AMBRE" to Accent.ABRICOT, "ORANGE" to Accent.ABRICOT,
        "VERT" to Accent.SAPIN,
        // Framboise et Ardoise ne sont pas dans le kit : retour à Système (décision du ticket 47).
        "FRAMBOISE" to Accent.SYSTEME, "ARDOISE" to Accent.SYSTEME,
    )

    /** Valeur enregistrée → clé du kit. Absente : null (rien à écrire). Inconnue : Système. */
    fun theme(valeur: String?): String? = when {
        valeur == null -> null
        ModeTheme.entries.any { it.cle == valeur } -> valeur
        else -> (THEMES[valeur] ?: ModeTheme.SYSTEME).cle
    }

    /** Valeur enregistrée → clé du kit. Absente : null (rien à écrire). Inconnue ou disparue : Système. */
    fun accent(valeur: String?): String? = when {
        valeur == null -> null
        Accent.entries.any { it.cle == valeur } -> valeur
        else -> (ACCENTS[valeur] ?: Accent.depuisCle(valeur)).cle
    }

    /**
     * Ce qu'il faut réécrire dans les préférences : seulement le thème et l'accent, et seulement s'ils changent.
     * Aucun autre réglage n'est touché.
     */
    fun aReecrire(theme: String?, accent: String?): Map<String, String> = buildMap {
        theme(theme)?.takeIf { it != theme }?.let { put(CLE_THEME, it) }
        accent(accent)?.takeIf { it != accent }?.let { put(CLE_ACCENT, it) }
    }
}

/** D'où viennent les arrêts, le temps réel et les tableaux des gares. */
enum class DataSource { OPEN_DATA, API }

/** Actualisation du temps réel : automatique (par défaut) ou seulement sur appui. */
enum class RealtimeMode { AUTO, MANUAL }

/** Une gare mise en favori (identifiant SNCF + nom affiché). */
@Serializable
data class FavoriteStation(val id: String, val name: String)

data class Settings(
    val theme: ModeTheme = ModeTheme.SYSTEME,
    val accent: Accent = Accent.SYSTEME,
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

    init {
        // Anciens noms du thème et de l'accent (0.9.3 et avant) → clés du kit graphisme.
        val aReecrire = AnciensChoix.aReecrire(
            prefs.getString(AnciensChoix.CLE_THEME, null), prefs.getString(AnciensChoix.CLE_ACCENT, null),
        )
        if (aReecrire.isNotEmpty()) {
            val edit = prefs.edit()
            aReecrire.forEach { (cle, valeur) -> edit.putString(cle, valeur) }
            edit.apply()
        }
    }

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private fun read() = Settings(
        theme = ModeTheme.depuisCle(prefs.getString(AnciensChoix.CLE_THEME, null)),
        accent = Accent.depuisCle(prefs.getString(AnciensChoix.CLE_ACCENT, null)),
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
            .putString(AnciensChoix.CLE_THEME, s.theme.cle)
            .putString(AnciensChoix.CLE_ACCENT, s.accent.cle)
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
