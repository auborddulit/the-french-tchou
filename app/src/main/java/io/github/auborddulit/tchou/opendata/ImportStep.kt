package io.github.auborddulit.tchou.opendata

/** Où en est la mise à jour des horaires open data ; l'écran choisit le texte (voir `ui/Texts.kt`). */
sealed interface ImportStep {
    data object Preparing : ImportStep
    data object Download : ImportStep
    data class DownloadPercent(val percent: Long) : ImportStep

    /** Taille totale inconnue : ce qui est déjà téléchargé, en Mo. */
    data class DownloadMb(val mb: Long) : ImportStep
    data object Stations : ImportStep
    data object Trains : ImportStep
    data object Calendar : ImportStep
    data object Times : ImportStep

    /** Lignes d'horaires importées, en milliers. */
    data class TimesRows(val thousands: Int) : ImportStep
    data object Index : ImportStep
    data object Done : ImportStep
}
