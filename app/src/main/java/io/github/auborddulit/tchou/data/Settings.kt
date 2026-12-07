package io.github.auborddulit.tchou.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) { SYSTEM("Système"), LIGHT("Clair"), DARK("Sombre") }

enum class Accent(val label: String) {
    SYSTEM("Système"), BLEU("Bleu"), VIOLET("Violet"), FRAMBOISE("Framboise"),
    ORANGE("Orange"), VERT("Vert"), ARDOISE("Ardoise"), SARCELLE("Sarcelle")
}

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val accent: Accent = Accent.SYSTEM,
    val maxBrightness: Boolean = true,
    val keepScreenOn: Boolean = true,
)

class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("reglages", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private fun read() = Settings(
        theme = runCatching { ThemeMode.valueOf(prefs.getString("theme", null) ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
        accent = runCatching { Accent.valueOf(prefs.getString("accent", null) ?: "SYSTEM") }.getOrDefault(Accent.SYSTEM),
        maxBrightness = prefs.getBoolean("luminosite_max", true),
        keepScreenOn = prefs.getBoolean("ecran_allume", true),
    )

    fun update(transform: (Settings) -> Settings) {
        val s = transform(_settings.value)
        prefs.edit()
            .putString("theme", s.theme.name)
            .putString("accent", s.accent.name)
            .putBoolean("luminosite_max", s.maxBrightness)
            .putBoolean("ecran_allume", s.keepScreenOn)
            .apply()
        _settings.value = s
    }
}
