package io.github.auborddulit.tchou.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.kit.base.R as KitR
import io.github.auborddulit.tchou.R
import io.github.auborddulit.tchou.data.Changelog
import io.github.auborddulit.tchou.ui.textLocale

/**
 * « Quoi de neuf » : le journal des versions, lu dans la copie de `CHANGELOG.md` embarquée dans l'APK
 * (hors connexion), dans la langue de l'appli. Ouvert depuis « À propos » seulement.
 */
@Composable
fun WhatsNewScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val c = Kit.couleurs
    val french = ctx.textLocale.language == "fr"
    // Fichier absent ou illisible : une liste vide, jamais un plantage.
    val entries = remember(french) {
        runCatching { ctx.assets.open(Changelog.ASSET).bufferedReader().use { it.readText() } }
            .map { Changelog.parse(it, french) }.getOrDefault(emptyList())
    }

    Column(
        Modifier.fillMaxSize().background(c.fond).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        EnTeteSecondaire(stringResource(KitR.string.kit_quoi_de_neuf), onRetour = onBack)
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            if (entries.isEmpty()) {
                Text(
                    stringResource(R.string.whats_new_empty), fontSize = 14.sp, lineHeight = 20.sp,
                    color = c.texteSecondaire, modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
            entries.forEach { entry ->
                TitreSection(entry.title)
                Carte { entry.changes.forEach { Change(it) } }
            }
        }
    }
}

/** Une ligne du journal, avec sa puce. */
@Composable
private fun Change(text: String) {
    val c = Kit.couleurs
    Row {
        // La puce n'est qu'un dessin : le lecteur d'écran lit la phrase seule.
        Text("•", fontSize = 15.sp, lineHeight = 21.sp, color = c.texte, modifier = Modifier.width(18.dp).clearAndSetSemantics { })
        Text(text, fontSize = 15.sp, lineHeight = 21.sp, color = c.texte, modifier = Modifier.weight(1f))
    }
}
