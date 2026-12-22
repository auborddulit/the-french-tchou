package io.github.auborddulit.tchou.ui

/**
 * Signalement d'un billet mal lu : un simple lien vers les tickets du dépôt, ouvert par l'utilisateur
 * dans son navigateur. Rien n'est envoyé par l'appli, et le billet n'est jamais joint
 * (le texte à côté du lien le dit : `import_report_advice`).
 */
object FormatReport {
    const val URL = "https://github.com/auborddulit/the-french-tchou/issues/new/choose"
}
