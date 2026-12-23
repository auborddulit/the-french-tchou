package io.github.auborddulit.tchou.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Genre d'un message en bandeau : il fixe sa durée d'affichage (même apparence pour les deux). */
enum class BandeauGenre(val dureeMs: Long) {
    /** Une information (« Sauvegarde enregistrée. ») : environ 4 secondes. */
    INFO(4_000),

    /** Quelque chose n'a pas marché (« Temps réel indisponible ») : environ 8 secondes. */
    ERREUR(8_000),
}

/**
 * Bouton d'un bandeau (« Annuler », quand l'action se défait). Le guide de style le prévoit ;
 * aucun message de Tchou ne s'en sert pour l'instant.
 */
class BandeauAction(val libelle: String, val onClick: () -> Unit)

/** Un message affiché en bandeau. Deux messages sont toujours distincts, même à texte égal. */
class Bandeau(val texte: String, val genre: BandeauGenre, val action: BandeauAction? = null)

/**
 * Le bandeau de l'appli, en bas de l'écran (guide de style du kit : pas de toast). Il est commun à tous
 * les écrans : un seul message à la fois, un nouveau remplace le précédent. L'affichage est dans
 * `BandeauHote` ; l'écran de contrôle n'en montre aucun.
 */
class Bandeaux {
    private val _courant = MutableStateFlow<Bandeau?>(null)

    /** Le message affiché, ou null. */
    val courant: StateFlow<Bandeau?> = _courant.asStateFlow()

    /** Hauteur du bandeau affiché, en pixels : le bouton flottant de l'accueil remonte d'autant. */
    val hauteurPx = MutableStateFlow(0)

    fun montrer(b: Bandeau) {
        _courant.value = b
    }

    fun info(texte: String) = montrer(Bandeau(texte, BandeauGenre.INFO))

    fun erreur(texte: String) = montrer(Bandeau(texte, BandeauGenre.ERREUR))

    /**
     * Retire le message [b] s'il est encore affiché : la fin de sa durée ne retire pas un message plus récent.
     * Sans [b], retire le message affiché, quel qu'il soit.
     */
    fun retirer(b: Bandeau? = null) {
        _courant.update { if (b == null || it === b) null else it }
    }
}
