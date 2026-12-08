package io.github.auborddulit.tchou.ui

/**
 * Signalement d'un billet mal lu : un simple lien vers les tickets du dépôt, ouvert par l'utilisateur
 * dans son navigateur. Rien n'est envoyé par l'appli, et le billet n'est jamais joint.
 */
object FormatReport {
    const val URL = "https://github.com/auborddulit/the-french-tchou/issues/new/choose"

    const val LINK_LABEL = "Signaler ce format"

    /** Texte affiché à côté du lien, dans l'écran d'import. */
    const val ADVICE =
        "Tchou n'a pas reconnu ce billet : complète-le à la main, le PDF d'origine reste consultable. " +
            "Pour qu'il soit lu automatiquement un jour, signale-le : décris le type de billet (OUIGO, TGV INOUI, TER, " +
            "Intercités…), où tu l'as acheté et ce qui est mal lu. Ne joins jamais ton billet : il contient ton nom et un " +
            "code d'accès. Rien n'est envoyé par l'appli."
}
