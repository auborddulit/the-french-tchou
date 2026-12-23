package io.github.auborddulit.tchou.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.auborddulit.kit.Kit
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

// Variante A, contrastée (ticket n° 55) : bandeau sombre et texte clair en thème clair, l'inverse en thème
// sombre. Le kit n'a pas de couleurs « inversées » : ces quatre codes sont les seuls du bandeau.
// À reporter dans le kit, qui n'a pas encore de composant « bandeau ».
private val FondEnThemeClair = Color(0xFF1E1E1E)
private val TexteEnThemeClair = Color(0xFFFFFFFF)
private val FondEnThemeSombre = Color(0xFFF3F3F3)
private val TexteEnThemeSombre = Color(0xFF111111)

/** Marge entre le bandeau et les bords de l'écran (ou la barre de navigation du téléphone). */
private val Marge = 16.dp

/** Espace entre le haut du bandeau et le bouton flottant de l'accueil, qui remonte au-dessus de lui. */
val EcartBandeauBouton = 12.dp

/**
 * Affiche le message de [bandeaux] en bas de l'écran, au-dessus de la barre de navigation du téléphone,
 * par-dessus tous les écrans. Il disparaît seul (environ 4 s pour une information, 8 s pour une erreur ;
 * plus longtemps si le téléphone le demande, par exemple avec un lecteur d'écran) et se chasse du doigt.
 * [masque] : sur l'écran de contrôle, aucun bandeau ; celui qui était affiché est retiré et ne revient pas.
 */
@Composable
fun BandeauHote(bandeaux: Bandeaux, masque: Boolean, modifier: Modifier = Modifier) {
    val courant by bandeaux.courant.collectAsStateWithLifecycle()
    LaunchedEffect(masque, courant) {
        if (masque && courant != null) bandeaux.retirer()
    }
    val accessibilite = LocalAccessibilityManager.current
    LaunchedEffect(courant, masque) {
        val b = courant ?: return@LaunchedEffect
        if (masque) return@LaunchedEffect
        val duree = accessibilite?.calculateRecommendedTimeoutMillis(
            b.genre.dureeMs, containsIcons = false, containsText = true, containsControls = b.action != null,
        ) ?: b.genre.dureeMs
        delay(duree)
        bandeaux.retirer(b)
    }
    // Le dernier message reste dessiné pendant qu'il s'en va.
    var dernier by remember { mutableStateOf<Bandeau?>(null) }
    courant?.let { dernier = it }
    AnimatedVisibility(
        visible = courant != null && !masque,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier.navigationBarsPadding().padding(start = Marge, end = Marge, bottom = Marge),
    ) {
        val b = dernier ?: return@AnimatedVisibility
        // Un nouveau message repart de sa place, même si le précédent était en train d'être chassé.
        key(b) {
            BandeauVue(b, onChasse = { bandeaux.retirer(b) }, modifier = Modifier.onSizeChanged { bandeaux.hauteurPx.value = it.height })
        }
    }
}

/** Le bandeau lui-même : coins de 14 dp, pleine largeur. Se chasse en le faisant glisser sur le côté. */
@Composable
private fun BandeauVue(b: Bandeau, onChasse: () -> Unit, modifier: Modifier = Modifier) {
    val sombre = Kit.couleurs.sombre
    val fond = if (sombre) FondEnThemeSombre else FondEnThemeClair
    val texte = if (sombre) TexteEnThemeSombre else TexteEnThemeClair
    val forme = RoundedCornerShape(14.dp)
    var decalage by remember { mutableFloatStateOf(0f) }
    val seuil = with(LocalDensity.current) { 96.dp.toPx() }
    Row(
        modifier.fillMaxWidth()
            .offset { IntOffset(decalage.roundToInt(), 0) }
            .draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { decalage += it },
                onDragStopped = {
                    if (abs(decalage) > seuil) onChasse()
                    else animate(decalage, 0f) { valeur, _ -> decalage = valeur }
                },
            )
            // Annoncé par le lecteur d'écran, qui peut aussi le chasser.
            .semantics {
                liveRegion = LiveRegionMode.Polite
                dismiss { onChasse(); true }
            }
            .shadow(6.dp, forme)
            .background(fond, forme)
            .heightIn(min = 52.dp)
            .padding(start = 16.dp, end = if (b.action != null) 4.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            b.texte, color = texte, fontSize = 15.sp, lineHeight = 20.sp,
            modifier = Modifier.weight(1f).padding(vertical = 14.dp),
        )
        b.action?.let { action ->
            TextButton(onClick = { action.onClick(); onChasse() }) {
                Text(action.libelle, color = texte, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
