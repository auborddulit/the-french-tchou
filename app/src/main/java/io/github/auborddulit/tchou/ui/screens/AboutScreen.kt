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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.auborddulit.tchou.BuildConfig
import io.github.auborddulit.tchou.R
import io.github.auborddulit.tchou.ui.FormatReport
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.LigneReglage
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.kit.base.R as KitR

private const val SOURCE_URL = "https://github.com/auborddulit/the-french-tchou"
private const val OPEN_DATA_URL = "https://transport.data.gouv.fr"

@Composable
fun AboutScreen(onBack: () -> Unit, onWhatsNew: () -> Unit) {
    val ctx = LocalContext.current
    val c = Kit.couleurs
    val licenceUrl = stringResource(R.string.about_licence_url)
    val open: (String) -> Unit = { url ->
        // Pas de navigateur installé : on ne fait rien plutôt que de planter.
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    Column(
        Modifier.fillMaxSize().background(c.fond).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        EnTeteSecondaire(stringResource(KitR.string.kit_a_propos), onRetour = onBack)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {

            Carte {
                Text("The French Tchou", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.texte)
                Paragraph(stringResource(R.string.about_summary))
            }

            // La version, avec le journal des changements (guide du kit, § 8).
            Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                LigneReglage(
                    stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                    valeur = stringResource(KitR.string.kit_quoi_de_neuf), onClick = onWhatsNew,
                )
            }

            TitreSection(stringResource(R.string.about_free))
            Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Paragraph(stringResource(R.string.about_free_text))
                }
                Separateur()
                AboutLink(stringResource(KitR.string.kit_code_source)) { open(SOURCE_URL) }
                Separateur()
                AboutLink(stringResource(R.string.import_report)) { open(FormatReport.URL) }
                Separateur()
                AboutLink(stringResource(R.string.about_licence_text)) { open(licenceUrl) }
            }

            TitreSection(stringResource(R.string.about_privacy))
            Carte {
                Paragraph(stringResource(R.string.about_privacy_none))
                Paragraph(stringResource(R.string.about_privacy_tickets))
                Paragraph(stringResource(R.string.about_privacy_network))
                Paragraph(stringResource(R.string.about_privacy_manual))
            }

            TitreSection(stringResource(R.string.settings_realtime))
            Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Paragraph(stringResource(R.string.about_data))
                    Paragraph(stringResource(R.string.about_data_indicative))
                }
                Separateur()
                AboutLink("transport.data.gouv.fr") { open(OPEN_DATA_URL) }
            }

            TitreSection(stringResource(R.string.about_components))
            Carte {
                Component("PdfBox-Android", stringResource(R.string.about_pdfbox))
                Component("ZXing", stringResource(R.string.about_zxing))
                Component(stringResource(R.string.about_androidx_name), stringResource(R.string.about_androidx))
                Component(stringResource(R.string.about_outfit_name), stringResource(R.string.about_outfit))
            }

            Text(
                stringResource(R.string.about_unofficial),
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
