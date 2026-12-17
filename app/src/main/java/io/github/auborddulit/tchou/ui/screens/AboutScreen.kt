package io.github.auborddulit.tchou.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.auborddulit.tchou.BuildConfig
import io.github.auborddulit.tchou.ui.FormatReport
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.LigneReglage
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection

private const val SOURCE_URL = "https://github.com/auborddulit/the-french-tchou"
private const val LICENCE_URL = "https://www.gnu.org/licenses/gpl-3.0.fr.html"
private const val OPEN_DATA_URL = "https://transport.data.gouv.fr"

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val c = Kit.couleurs
    val open: (String) -> Unit = { url ->
        // Pas de navigateur installé : on ne fait rien plutôt que de planter.
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    Column(
        Modifier.fillMaxSize().background(c.fond).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        EnTeteSecondaire("À propos", onRetour = onBack)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {

            Carte {
                Text("The French Tchou", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.texte)
                Text(
                    "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    fontSize = 14.sp, color = c.texteSecondaire,
                )
                Paragraph("Tes billets de train SNCF dans ta poche : le code à présenter au contrôle, les arrêts et le temps réel.")
            }

            TitreSection("Logiciel libre")
            Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Paragraph(
                        "The French Tchou est un logiciel libre, distribué sous la licence GNU GPL version 3 : " +
                            "tu peux l'utiliser, l'étudier, le modifier et le redistribuer. Il est fourni sans aucune garantie.",
                    )
                }
                Separateur()
                AboutLink("Code source") { open(SOURCE_URL) }
                Separateur()
                AboutLink(FormatReport.LINK_LABEL) { open(FormatReport.URL) }
                Separateur()
                AboutLink("Texte de la licence GPL-3.0") { open(LICENCE_URL) }
            }

            TitreSection("Vie privée")
            Carte {
                Paragraph("Pas de compte, pas de publicité, pas de mesure d'audience, aucun service Google.")
                Paragraph(
                    "Tes billets restent sur ce téléphone : ils ne sont envoyés nulle part, et ils sont exclus des sauvegardes " +
                        "dans le nuage d'Android. Seule la sauvegarde que tu exportes toi-même depuis les réglages les contient.",
                )
                Paragraph(
                    "L'appli ne se connecte à Internet que pour les horaires : elle télécharge les horaires publics de la SNCF, " +
                        "ou, si tu as saisi une clé, interroge l'API SNCF avec le numéro et la date de tes trains et les gares consultées. " +
                        "Le jour d'un voyage, l'écran d'accueil actualise aussi le retard de ce train (au plus toutes les 2 minutes, tant qu'il est affiché) : " +
                        "à partir de 4 h avec l'API SNCF, 1 h 30 avant le départ avec les horaires publics, dont le flux ne contient un train qu'à moins d'une heure de son départ ; " +
                        "les autres jours, il ne télécharge rien.",
                )
                Paragraph(
                    "Dans Réglages, tu peux passer le temps réel en actualisation manuelle : rien n'est alors téléchargé sans ton appui " +
                        "sur « Actualiser ». Le volume téléchargé pour le temps réel est compté sur le téléphone, pour l'alerte données mobiles ; " +
                        "ce compteur n'est envoyé nulle part.",
                )
            }

            TitreSection("Horaires et temps réel")
            Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Paragraph(
                        "Les horaires et le temps réel viennent des données ouvertes de la SNCF, publiées sous licence ODbL " +
                            "et diffusées par transport.data.gouv.fr, ou de l'API SNCF si tu l'as choisie.",
                    )
                    Paragraph("Ces informations sont données à titre indicatif : en gare, l'affichage de la SNCF fait foi.")
                }
                Separateur()
                AboutLink("transport.data.gouv.fr") { open(OPEN_DATA_URL) }
            }

            TitreSection("Composants")
            Carte {
                Component("PdfBox-Android", "lecture des PDF · licence Apache 2.0")
                Component("ZXing", "lecture des codes-barres et QR codes · licence Apache 2.0")
                Component("AndroidX, Jetpack Compose et Kotlin", "interface · licence Apache 2.0")
                Component("Police Outfit", "SIL Open Font License 1.1")
            }

            Text(
                "The French Tchou n'est pas une appli officielle : elle n'est ni éditée ni approuvée par la SNCF.",
                fontSize = 12.sp, lineHeight = 18.sp, color = c.texteSecondaire,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 24.dp),
            )
        }
    }
}

@Composable
private fun Paragraph(text: String) {
    Text(text, fontSize = 14.sp, lineHeight = 20.sp, color = Kit.couleurs.texte)
}

@Composable
private fun Component(name: String, detail: String) {
    val c = Kit.couleurs
    Column {
        Text(name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.texte)
        Text(detail, fontSize = 12.sp, lineHeight = 17.sp, color = c.texteSecondaire)
    }
}

@Composable
private fun AboutLink(label: String, onClick: () -> Unit) = LigneReglage(label, onClick = onClick)
