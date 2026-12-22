package io.github.auborddulit.tchou.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.tchou.R
import io.github.auborddulit.tchou.data.RealtimeAge

// Le thème, les couleurs et les composants communs viennent du kit graphisme (kit-graphisme-app/).
// Ici, seulement ce qui est propre à Tchou, avec les couleurs du kit.

/**
 * Fond blanc derrière un code-barres (aperçu du billet, aperçu à l'import) : les lecteurs du contrôle
 * lisent un code noir sur blanc, même en thème sombre. C'est la seule couleur écrite en dur dans les écrans.
 */
val FondDuCode: Color = Color.White

/** Contour d'une [CarteTouchable] : aucun (par défaut), accent (trajet en cours), erreur (train supprimé). */
enum class Contour { AUCUN, ACCENT, ERREUR }

/**
 * Carte du kit (grise, coins de 16 dp, sans bordure) qui se touche en entier.
 * Sur l'accueil, un contour de 2 dp distingue le trajet en cours et le train supprimé.
 * À reporter dans le kit (la `Carte` du kit ne se touche pas et n'a pas de contour).
 */
@Composable
fun CarteTouchable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contour: Contour = Contour.AUCUN,
    interieur: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Kit.couleurs
    val forme = RoundedCornerShape(16.dp)
    val bord = when (contour) {
        Contour.AUCUN -> Modifier
        Contour.ACCENT -> Modifier.border(2.dp, c.accent, forme)
        Contour.ERREUR -> Modifier.border(2.dp, c.erreur, forme)
    }
    Column(
        modifier.fillMaxWidth().clip(forme).background(c.carte).then(bord)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(interieur),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/**
 * Pastille du kit avec une petite icône devant le texte (« OUIGO 7601 » et le train).
 * À reporter dans le kit (la `Pastille` du kit n'a pas d'icône).
 */
@Composable
fun PastilleIcone(texte: String, icone: ImageVector, modifier: Modifier = Modifier) {
    val c = Kit.couleurs
    Row(
        modifier.clip(RoundedCornerShape(50)).background(c.accentDoux).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icone, null, Modifier.size(15.dp), tint = c.texteAccentDoux)
        Text(texte, style = MaterialTheme.typography.labelMedium, color = c.texteAccentDoux)
    }
}

@Composable
fun InfoCell(label: String, value: String, modifier: Modifier = Modifier) {
    val c = Kit.couleurs
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, fontSize = 12.sp, color = c.texteSecondaire)
        Text(value.ifBlank { "—" }, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.texte)
    }
}

@Composable
fun Dot(size: Dp, filled: Boolean) {
    val c = Kit.couleurs
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(if (filled) c.accent else Color.Transparent)
            .border(2.dp, c.accent, CircleShape)
    )
}

/** Couleurs des champs de saisie sur une carte (clé API, recherche de gare). */
@Composable
fun tchouFieldColors(): androidx.compose.material3.TextFieldColors {
    val c = Kit.couleurs
    return androidx.compose.material3.OutlinedTextFieldDefaults.colors(
        focusedBorderColor = c.accent, unfocusedBorderColor = c.separateur,
        focusedLabelColor = c.texteAccentDoux, unfocusedLabelColor = c.texteSecondaire, cursorColor = c.accent,
        focusedTextColor = c.texte, unfocusedTextColor = c.texte,
    )
}

/**
 * Passage d'un passager à l'autre quand plusieurs billets sont sur le même train :
 * flèches précédent / suivant de part et d'autre du nom.
 */
@Composable
fun TravellerSwitch(
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Kit.couleurs
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        IconButton(onClick = onPrevious, modifier = Modifier.size(48.dp).clip(CircleShape).background(c.carte)) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.previous_passenger), tint = c.texte)
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, content = content)
        IconButton(onClick = onNext, modifier = Modifier.size(48.dp).clip(CircleShape).background(c.carte)) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.next_passenger), tint = c.texte)
        }
    }
}

/**
 * Actualisation manuelle du temps réel : « Temps réel de 15:12 » et le bouton « Actualiser ».
 * [at] : heure du dernier temps réel connu (null s'il n'y en a pas encore).
 */
@Composable
fun ManualRefreshRow(at: java.time.LocalDateTime?, refreshing: Boolean, onRefresh: () -> Unit, modifier: Modifier = Modifier) {
    val c = Kit.couleurs
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            LocalContext.current.text(RealtimeAge.of(at, java.time.LocalDateTime.now(io.github.auborddulit.tchou.data.Ticket.ZONE))),
            fontSize = 13.sp, color = c.texteSecondaire, modifier = Modifier.weight(1f),
        )
        androidx.compose.material3.TextButton(onClick = onRefresh, enabled = !refreshing) {
            Text(stringResource(if (refreshing) R.string.refreshing else R.string.refresh), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.texteAccentDoux)
        }
    }
}
