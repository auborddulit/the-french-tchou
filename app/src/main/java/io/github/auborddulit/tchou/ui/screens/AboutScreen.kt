package io.github.auborddulit.tchou.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.LigneReglage
import io.github.auborddulit.kit.Outfit
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.kit.base.R as KitR
import io.github.auborddulit.tchou.BuildConfig
import io.github.auborddulit.tchou.R
import io.github.auborddulit.tchou.ui.FormatReport

private const val SOURCE_URL = "https://github.com/auborddulit/the-french-tchou"
private const val OPEN_DATA_URL = "https://transport.data.gouv.fr"

// Noms propres, les mêmes dans toutes les langues.
private const val NAME_START = "The French "
private const val NAME_END = "Tchou"
private const val LICENCE = "GPL-3.0"
private const val SOURCE_HOST = "GitHub"
private const val AUTHOR = "auborddulit"
private const val OPEN_DATA_SITE = "transport.data.gouv.fr"

/** Ouvre [url] dans le navigateur. Pas de navigateur installé : on ne fait rien plutôt que de planter. */
private fun Context.openUrl(url: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

/**
 * « À propos », dans l'ordre du guide du kit (§ 8) : icône, nom et signature ; version et « Quoi de neuf » ;
 * ce que l'appli envoie sur Internet ; licence, code source, auteur et bibliothèques ; crédits.
 */
@Composable
fun AboutScreen(onBack: () -> Unit, onWhatsNew: () -> Unit, onPrivacy: () -> Unit, onLibraries: () -> Unit) {
    val ctx = LocalContext.current
    val c = Kit.couleurs
    val licenceUrl = stringResource(R.string.about_licence_url)

    Column(
        Modifier.fillMaxSize().background(c.fond).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        EnTeteSecondaire(stringResource(KitR.string.kit_a_propos), onRetour = onBack)
        Column(Modifier.padding(horizontal = 20.dp)) {

            // 1. Icône, nom (comme l'en-tête de l'accueil) et signature.
            Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(painterResource(R.drawable.ic_tchou_trait), contentDescription = null, tint = c.texte, modifier = Modifier.size(72.dp))
                Spacer(Modifier.height(8.dp))
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontFamily = Outfit, fontWeight = FontWeight.Light, color = c.texteSecondaire)) { append(NAME_START) }
                        withStyle(SpanStyle(fontFamily = Outfit, fontWeight = FontWeight.Bold, color = c.accent)) { append(NAME_END) }
                    },
                    fontSize = 28.sp, letterSpacing = (-0.2).sp, textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { contentDescription = NAME_START + NAME_END; heading() },
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.about_signature), fontSize = 16.sp, fontStyle = FontStyle.Italic,
                    color = c.texteSecondaire, textAlign = TextAlign.Center,
                )
            }

            // 2. Version et journal des changements.
            Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                LigneReglage(stringResource(KitR.string.kit_version), valeur = BuildConfig.VERSION_NAME)
                Separateur()
                LigneReglage(stringResource(KitR.string.kit_quoi_de_neuf), onClick = onWhatsNew)
            }

            // 3. Chaque connexion, vers quel service et pourquoi ; le texte complet est dans « En savoir plus ».
            TitreSection(stringResource(KitR.string.kit_envoi_internet))
            Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                LigneReglage(stringResource(R.string.about_net_open_data), sousTitre = stringResource(R.string.about_net_open_data_detail))
                Separateur()
                LigneReglage(stringResource(R.string.about_net_api), sousTitre = stringResource(R.string.about_net_api_detail))
                Separateur()
                LigneReglage(stringResource(R.string.about_more), onClick = onPrivacy)
            }

            // 4 et 5. Licence, code source, auteur, bibliothèques. « Signaler ce format » reste ici, après le code source.
            Spacer(Modifier.height(16.dp))
            Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                LigneReglage(stringResource(KitR.string.kit_licence), valeur = LICENCE, onClick = { ctx.openUrl(licenceUrl) })
                Separateur()
                LigneReglage(stringResource(KitR.string.kit_code_source), valeur = SOURCE_HOST, onClick = { ctx.openUrl(SOURCE_URL) })
                Separateur()
                LigneReglage(stringResource(R.string.import_report), onClick = { ctx.openUrl(FormatReport.URL) })
                Separateur()
                LigneReglage(stringResource(KitR.string.kit_auteur), valeur = AUTHOR)
                Separateur()
                LigneReglage(stringResource(KitR.string.kit_bibliotheques), valeur = "${LIBRARIES.size}", onClick = onLibraries)
            }

            // 6. Crédits : les données, et la mention « non officielle ».
            Text(
                stringResource(R.string.about_credits),
                fontSize = 12.sp, lineHeight = 18.sp, color = c.texteSecondaire, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 16.dp, bottom = 24.dp),
            )
        }
    }
}

/**
 * « En savoir plus » : tout le texte sur la vie privée, puis d'où viennent les horaires et le temps réel,
 * avec le lien vers transport.data.gouv.fr.
 */
@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val c = Kit.couleurs
    Column(
        Modifier.fillMaxSize().background(c.fond).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        EnTeteSecondaire(stringResource(R.string.about_privacy), onRetour = onBack)
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Carte {
                Paragraph(stringResource(R.string.about_privacy_none))
                Paragraph(stringResource(R.string.about_privacy_tickets))
                Paragraph(stringResource(R.string.about_privacy_network))
                Paragraph(stringResource(R.string.about_privacy_manual))
            }

            TitreSection(stringResource(R.string.settings_realtime))
            Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Paragraph(stringResource(R.string.about_data))
                    Paragraph(stringResource(R.string.about_data_indicative))
                }
                Separateur()
                LigneReglage(OPEN_DATA_SITE, onClick = { ctx.openUrl(OPEN_DATA_URL) })
            }
        }
    }
}

/** Une bibliothèque embarquée dans l'appli : son nom (un nom propre, ou un texte des ressources) et ce qu'elle fait, avec sa licence. */
internal class Library(val name: String?, val nameRes: Int?, val detail: Int)

/**
 * Ce que l'appli embarque vraiment (voir `app/build.gradle.kts`). Bouncy Castle n'y est pas écrite :
 * PdfBox-Android l'apporte. À tenir à jour avec les dépendances ; « À propos » en affiche le nombre.
 */
internal val LIBRARIES = listOf(
    Library("PdfBox-Android", null, R.string.about_pdfbox),
    Library("Bouncy Castle", null, R.string.about_bouncy_castle),
    Library("ZXing", null, R.string.about_zxing),
    Library(null, R.string.about_androidx_name, R.string.about_androidx),
    Library(null, R.string.about_kit_name, R.string.about_kit),
    Library(null, R.string.about_outfit_name, R.string.about_outfit),
)

/** « Bibliothèques » : chacune avec sa licence. */
@Composable
fun LibrariesScreen(onBack: () -> Unit) {
    val c = Kit.couleurs
    Column(
        Modifier.fillMaxSize().background(c.fond).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        EnTeteSecondaire(stringResource(KitR.string.kit_bibliotheques), onRetour = onBack)
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                LIBRARIES.forEachIndexed { i, lib ->
                    if (i > 0) Separateur()
                    LigneReglage(lib.name ?: stringResource(lib.nameRes!!), sousTitre = stringResource(lib.detail))
                }
            }
        }
    }
}

@Composable
private fun Paragraph(text: String) {
    Text(text, fontSize = 14.sp, lineHeight = 20.sp, color = Kit.couleurs.texte)
}
