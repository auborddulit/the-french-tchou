package io.github.auborddulit.tchou.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import io.github.auborddulit.tchou.ui.theme.LocalTchou

@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, backLabel: String = "Retour", actions: @Composable RowScope.() -> Unit = {}) {
    val c = LocalTchou.current
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.padding(start = 0.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = backLabel, tint = c.text)
            }
        }
        Text(
            title, style = androidx.compose.material3.MaterialTheme.typography.titleMedium, color = c.text,
            modifier = Modifier.weight(1f).padding(start = if (onBack == null) 4.dp else 0.dp),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

/** Carte blanche (ou gris foncé) à bord fin, comme dans la maquette. */
@Composable
fun TCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Dp = 16.dp,
    radius: Dp = 18.dp,
    borderWidth: Dp = 1.dp,
    accentBorder: Boolean = false,
    /** Contour de 2 dp d'une autre couleur que l'accent (ex. train supprimé). */
    warnBorder: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalTchou.current
    val shape = RoundedCornerShape(radius)
    Column(
        modifier
            .clip(shape)
            .background(c.surface)
            .border(
                BorderStroke(
                    if (accentBorder || warnBorder) 2.dp else borderWidth,
                    if (warnBorder) c.late else if (accentBorder) c.accent else c.border,
                ),
                shape,
            )
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
fun Pill(text: String, soft: Boolean = true, icon: ImageVector? = null) {
    val c = LocalTchou.current
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(if (soft) c.accentSoft else c.bg).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(15.dp), tint = if (soft) c.accentText else c.muted)
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (soft) c.accentText else c.muted)
    }
}

/** Sélecteur à segments (À venir / Passés, Système / Clair / Sombre…). */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, onCard: Boolean = true) {
    val c = LocalTchou.current
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (onCard) c.surface else c.bg)
            .border(1.dp, if (onCard) c.border else c.bg, RoundedCornerShape(14.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (value, label) ->
            val sel = value == selected
            Box(
                Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (sel) c.accent else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(value) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (sel) c.onAccent else c.muted)
            }
        }
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    val c = LocalTchou.current
    Button(
        onClick = onClick, enabled = enabled,
        modifier = modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(10.dp)) }
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val c = LocalTchou.current
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, c.border),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = c.surface, contentColor = c.text),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(10.dp)) }
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SectionLabel(text: String) {
    val c = LocalTchou.current
    Text(
        text.uppercase(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp, color = c.muted,
        modifier = Modifier.padding(top = 6.dp, start = 2.dp),
    )
}

@Composable
fun InfoCell(label: String, value: String, modifier: Modifier = Modifier) {
    val c = LocalTchou.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, fontSize = 12.sp, color = c.muted)
        Text(value.ifBlank { "—" }, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.text)
    }
}

@Composable
fun Dot(size: Dp, filled: Boolean) {
    val c = LocalTchou.current
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(if (filled) c.accent else androidx.compose.ui.graphics.Color.Transparent)
            .border(2.dp, c.accent, CircleShape)
    )
}

/** Couleurs des champs de saisie sur une carte (clé API, recherche de gare). */
@Composable
fun tchouFieldColors(): androidx.compose.material3.TextFieldColors {
    val c = LocalTchou.current
    return androidx.compose.material3.OutlinedTextFieldDefaults.colors(
        focusedBorderColor = c.accent, unfocusedBorderColor = c.border,
        focusedLabelColor = c.accentText, unfocusedLabelColor = c.muted, cursorColor = c.accent,
        focusedTextColor = c.text, unfocusedTextColor = c.text,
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
    buttonColor: androidx.compose.ui.graphics.Color,
    iconColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        IconButton(onClick = onPrevious, modifier = Modifier.size(48.dp).clip(CircleShape).background(buttonColor)) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Passager précédent", tint = iconColor)
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, content = content)
        IconButton(onClick = onNext, modifier = Modifier.size(48.dp).clip(CircleShape).background(buttonColor)) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Passager suivant", tint = iconColor)
        }
    }
}

/**
 * Actualisation manuelle du temps réel : « Temps réel de 15:12 » et le bouton « Actualiser ».
 * [at] : heure du dernier temps réel connu (null s'il n'y en a pas encore).
 */
@Composable
fun ManualRefreshRow(at: java.time.LocalDateTime?, refreshing: Boolean, onRefresh: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalTchou.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            io.github.auborddulit.tchou.data.realtimeAtLabel(at, java.time.LocalDateTime.now(io.github.auborddulit.tchou.data.Ticket.ZONE)),
            fontSize = 13.sp, color = c.muted, modifier = Modifier.weight(1f),
        )
        androidx.compose.material3.TextButton(onClick = onRefresh, enabled = !refreshing) {
            Text(if (refreshing) "Actualisation…" else "Actualiser", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.accentText)
        }
    }
}
