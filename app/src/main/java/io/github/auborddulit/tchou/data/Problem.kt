package io.github.auborddulit.tchou.data

import java.io.IOException

/**
 * Un problème à expliquer à l'utilisateur, sans son texte : l'écran le choisit dans la bonne langue
 * (voir `ui/Texts.kt`). Les classes hors des écrans restent ainsi testables sans Android.
 */
sealed interface Problem {
    // API SNCF
    data object KeyRefused : Problem
    data object TooManyRequests : Problem
    data class SncfServer(val code: Int) : Problem

    // Horaires, temps réel et gares
    data class TimetableServer(val code: Int) : Problem
    data class RealtimeServer(val code: Int) : Problem
    data object TimetableTimeout : Problem
    data object TimetableNotSaved : Problem
    data object TimetableMissing : Problem
    data object KeyMissing : Problem
    data object NoNetwork : Problem
    data object UpdateFailed : Problem
    data class StationNotFound(val name: String) : Problem
    data object BoardOffline : Problem
    data object BoardFailed : Problem

    // Billets et import
    data object TicketsNotSaved : Problem
    data object FileNotOpened : Problem
    data object FileForbidden : Problem
    data object PdfUnreadableOrLocked : Problem
    data object PdfLocked : Problem
    data object PdfUnreadable : Problem
    data object PdfTooBig : Problem
    data object ImportFailed : Problem

    /** Message technique d'Android ou d'une bibliothèque, montré tel quel. */
    data class Raw(val message: String) : Problem
}

/** Erreur dont la cause est connue de Tchou. Son message ne sert qu'aux journaux techniques. */
open class ProblemException(val problem: Problem, cause: Throwable? = null) : IOException(problem.toString(), cause)

/** Le problème à expliquer pour cette erreur ; [fallback] si elle ne dit rien. */
fun Throwable.problem(fallback: Problem): Problem =
    (this as? ProblemException)?.problem ?: message?.let { Problem.Raw(it) } ?: fallback
