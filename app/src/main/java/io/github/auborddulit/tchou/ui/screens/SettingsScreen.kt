package io.github.auborddulit.tchou.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import io.github.auborddulit.tchou.data.FavoriteStation
import io.github.auborddulit.tchou.data.DataSource
import io.github.auborddulit.tchou.data.OpenDataStatus
import io.github.auborddulit.tchou.data.DayUsage
import io.github.auborddulit.tchou.data.RealtimeMode
import io.github.auborddulit.tchou.data.Settings
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.input.KeyboardType
import io.github.auborddulit.tchou.data.Ticket
import java.time.format.DateTimeFormatter
import java.util.Locale
import io.github.auborddulit.tchou.net.SncfApi
import io.github.auborddulit.tchou.net.StationHit
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.auborddulit.tchou.BuildConfig
import io.github.auborddulit.tchou.app
import io.github.auborddulit.tchou.data.Accent
import io.github.auborddulit.tchou.data.ThemeMode
import io.github.auborddulit.tchou.ui.SectionLabel
import io.github.auborddulit.tchou.ui.Segmented
import io.github.auborddulit.tchou.ui.TCard
import io.github.auborddulit.tchou.ui.TopBar
import io.github.auborddulit.tchou.ui.tchouFieldColors
import io.github.auborddulit.tchou.ui.theme.LocalTchou
import io.github.auborddulit.tchou.ui.theme.accentSwatch
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun SettingsScreen(onBack: () -> Unit, onAbout: () -> Unit) {
    val ctx = LocalContext.current
    val c = LocalTchou.current
    val repo = ctx.app.settings
    val s by repo.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            val ok = runCatching {
                ctx.contentResolver.openOutputStream(uri)?.use { ctx.app.tickets.exportTo(it) } ?: error("flux")
            }.isSuccess
            Toast.makeText(ctx, if (ok) "Sauvegarde enregistrée." else "La sauvegarde a échoué.", Toast.LENGTH_LONG).show()
        }
    }
    val restorer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val n = runCatching {
                ctx.contentResolver.openInputStream(uri)?.use { ctx.app.tickets.importFrom(it) } ?: 0
            }.getOrNull()
            Toast.makeText(
                ctx,
                if (n == null) "Ce fichier n'est pas une sauvegarde Tchou." else "$n billet(s) restauré(s).",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    Column(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TopBar("Réglages", onBack = onBack, backLabel = "Retour à mes voyages")

        SectionLabel("Apparence")
        TCard(padding = 14.dp) {
            Text("Thème", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text)
            Segmented(
                options = ThemeMode.entries.map { it to it.label },
                selected = s.theme, onSelect = { m -> repo.update { it.copy(theme = m) } }, onCard = false,
            )
            Text("« Système » suit le mode clair ou sombre du téléphone.", fontSize = 12.sp, color = c.muted)
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
            Text("Couleur d'accent", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text)
            Accent.entries.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    row.forEach { a -> Swatch(a, selected = a == s.accent) { repo.update { it.copy(accent = a) } } }
                }
            }
            val hint = if (s.accent == Accent.SYSTEM) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "couleur du thème Android" else "sarcelle (pas de couleur système sur ce téléphone)"
            } else "palette Tchou"
            Text("${s.accent.label} · $hint", fontSize = 12.sp, color = c.muted)
        }

        SectionLabel("Au contrôle")
        TCard(padding = 0.dp) {
            ToggleRow("Luminosité au maximum", s.maxBrightness) { v -> repo.update { it.copy(maxBrightness = v) } }
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
            ToggleRow("Garder l'écran allumé", s.keepScreenOn) { v -> repo.update { it.copy(keepScreenOn = v) } }
        }

        SectionLabel("Horaires et temps réel")
        SncfSection()
        RealtimeUsageCard()

        SectionLabel("Mes données")
        TCard(padding = 0.dp) {
            LinkRow("Exporter une sauvegarde") { exporter.launch("tchou-sauvegarde-${LocalDate.now()}.zip") }
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
            LinkRow("Restaurer une sauvegarde") { restorer.launch(arrayOf("application/zip", "application/octet-stream")) }
        }

        SectionLabel("L'appli")
        TCard(padding = 0.dp) {
            LinkRow("À propos", onAbout)
        }

        Text(
            "The French Tchou ${BuildConfig.VERSION_NAME}",
            fontSize = 12.sp, color = c.muted, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp),
        )
    }
}

@Composable
private fun Swatch(a: Accent, selected: Boolean, onClick: () -> Unit) {
    val c = LocalTchou.current
    val color = accentSwatch(a, c.dark)
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .semantics { contentDescription = a.label; this.selected = selected }
            .clickable(role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape)
                .border(2.dp, if (selected) c.text else Color.Transparent, CircleShape).padding(4.dp)
                .clip(CircleShape).background(color),
            contentAlignment = Alignment.Center,
        ) {
            if (a == Accent.SYSTEM) Text("A", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (c.dark) Color(0xFF06201D) else Color.White)
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = LocalTchou.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).clickable(role = Role.Switch) { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = c.text, modifier = Modifier.weight(1f))
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = c.accent, checkedThumbColor = c.onAccent),
        )
    }
}

@Composable
private fun LinkRow(label: String, onClick: () -> Unit) {
    val c = LocalTchou.current
    Row(
        Modifier.fillMaxWidth().height(52.dp).clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = c.text, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.muted)
    }
}

private const val KEY_URL = "https://numerique.sncf.com/startup/api/token-developpeur/"

/** Clé API SNCF (arrêts, temps réel, tableaux des gares) et gares favorites. */
@Composable
private fun SncfSection() {
    val ctx = LocalContext.current
    val c = LocalTchou.current
    val repo = ctx.app.settings
    val s by repo.settings.collectAsStateWithLifecycle()
    val od by ctx.app.trains.openDataStatus.collectAsStateWithLifecycle()

    TCard(padding = 14.dp) {
        Text(
            "Arrêts de tes trains, retards en temps réel et tableaux des gares. Choisis d'où viennent ces informations.",
            fontSize = 13.sp, color = c.muted, lineHeight = 18.sp,
        )
        Segmented(
            options = DataSource.entries.map { it to it.label },
            selected = s.source, onSelect = { v -> repo.update { it.copy(source = v) } },
        )
        when (s.source) {
            DataSource.OPEN_DATA -> OpenDataFields(od, s.autoUpdate)
            DataSource.API -> ApiKeyFields()
        }

        if (ctx.app.trains.available(s, od)) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
            Text("Gares favorites", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text)
            if (s.favorites.isEmpty()) Text(
                "Aucune pour l'instant. Ajoute-en ici, ou avec l'étoile d'un tableau de gare.",
                fontSize = 13.sp, color = c.muted,
            )
            s.favorites.forEach { f ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Star, null, Modifier.size(18.dp), tint = c.accent)
                    Text(f.name, fontSize = 15.sp, color = c.text, modifier = Modifier.weight(1f).padding(start = 8.dp))
                    IconButton(onClick = { repo.toggleFavorite(f) }) { Icon(Icons.Filled.Close, "Retirer ${f.name}", tint = c.muted) }
                }
            }
            StationSearch { hit -> if (!s.isFavorite(hit.id)) repo.toggleFavorite(FavoriteStation(hit.id, hit.name)) }
        }
    }
}

private val DMY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH)

@Composable
private fun OpenDataFields(od: OpenDataStatus, autoUpdate: Boolean) {
    val ctx = LocalContext.current
    val c = LocalTchou.current
    val repo = ctx.app.settings
    Text(
        "Sans clé ni compte. Les horaires SNCF (TGV, Intercités, TER) sont téléchargés une fois (environ 6 Mo), " +
            "puis tout fonctionne hors ligne. Seuls les retards demandent le réseau (environ 1 Mo à chaque actualisation). " +
            "Les voies ne sont pas disponibles.",
        fontSize = 13.sp, color = c.muted, lineHeight = 18.sp,
    )
    val line = when {
        od.running -> od.progress ?: "Mise à jour…"
        od.ready -> buildString {
            append("Horaires jusqu'au ")
            append(od.validUntil?.format(DMY) ?: "?")
            od.importedAt?.let { append(" · mis à jour le ").append(it.atZone(Ticket.ZONE).toLocalDate().format(DMY)) }
            if (od.sizeBytes > 0) append(" · ").append(od.sizeBytes / 1_000_000).append(" Mo sur le téléphone")
        }
        else -> "Horaires pas encore téléchargés."
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (od.ready && !od.running) c.accent else c.muted))
        Text(line, fontSize = 13.sp, color = c.text, lineHeight = 18.sp, modifier = Modifier.weight(1f))
    }
    od.error?.let { Text(it, fontSize = 13.sp, color = c.text) }
    OutlinedButton(
        onClick = { ctx.app.trains.updateOpenData() },
        enabled = !od.running,
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, c.border),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = c.text),
    ) { Text(if (od.running) "Mise à jour…" else if (od.ready) "Mettre à jour maintenant" else "Télécharger les horaires") }
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Switch) { repo.update { it.copy(autoUpdate = !autoUpdate) } },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Mise à jour automatique", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = c.text)
            Text("Chaque semaine, seulement en Wi-Fi", fontSize = 13.sp, color = c.muted)
        }
        Switch(
            checked = autoUpdate, onCheckedChange = { v -> repo.update { it.copy(autoUpdate = v) } },
            colors = SwitchDefaults.colors(checkedTrackColor = c.accent, checkedThumbColor = c.onAccent),
        )
    }
}

@Composable
private fun ApiKeyFields() {
    val ctx = LocalContext.current
    val c = LocalTchou.current
    val repo = ctx.app.settings
    val s by repo.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var key by androidx.compose.runtime.saveable.rememberSaveable(s.apiKey) { mutableStateOf(s.apiKey) }
    var show by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }

    Text(
        "Avec une clé personnelle (gratuite, sur demande à la SNCF) : mêmes informations, plus les voies quand la SNCF les publie. " +
            "Chaque écran fait des demandes en ligne.",
        fontSize = 13.sp, color = c.muted, lineHeight = 18.sp,
    )
        OutlinedTextField(
            value = key, onValueChange = { key = it.trim() },
            label = { Text("Clé API SNCF") }, singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { show = !show }) {
                    Icon(if (show) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, if (show) "Masquer la clé" else "Afficher la clé", tint = c.muted)
                }
            },
            colors = tchouFieldColors(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = {
                    repo.update { it.copy(apiKey = key) }
                    if (key.isBlank()) {
                        status = "Clé effacée."
                    } else {
                    testing = true
                    scope.launch {
                        status = try {
                            SncfApi(key).check(); "Clé enregistrée et acceptée par la SNCF."
                        } catch (e: Exception) {
                            // Message précis, pour comprendre ce qui bloque (pare-feu, DNS, délai, clé…).
                            val detail = "${e.javaClass.simpleName}: ${e.message ?: "sans détail"}"
                            when (e) {
                                is java.net.UnknownHostException ->
                                    "Clé enregistrée, mais le nom api.sncf.com est introuvable (DNS ou accès réseau bloqué pour Tchou).\n$detail"
                                is java.net.SocketTimeoutException ->
                                    "Clé enregistrée, mais le serveur SNCF ne répond pas à temps.\n$detail"
                                is java.net.ConnectException, is java.net.SocketException ->
                                    "Clé enregistrée, mais la connexion au serveur SNCF est refusée ou coupée.\n$detail"
                                is javax.net.ssl.SSLException ->
                                    "Clé enregistrée, mais la connexion sécurisée a échoué.\n$detail"
                                else -> (e.message ?: "La clé n'a pas pu être vérifiée.") + "\n$detail"
                            }
                        } finally { testing = false }
                    }
                    }
                },
                enabled = !testing,
                modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, c.border),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = c.text),
            ) { Text(if (testing) "Vérification…" else "Enregistrer") }
            TextButton(
                onClick = {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(KEY_URL))) }
                },
                modifier = Modifier.weight(1f),
            ) { Text("Obtenir une clé", color = c.accentText, fontWeight = FontWeight.SemiBold) }
        }
        status?.let { Text(it, fontSize = 13.sp, color = c.text) }
}

/** Actualisation du temps réel (automatique ou manuelle), alerte données mobiles et volume du jour. */
@Composable
private fun RealtimeUsageCard() {
    val ctx = LocalContext.current
    val c = LocalTchou.current
    val repo = ctx.app.settings
    val s by repo.settings.collectAsStateWithLifecycle()
    val counted by ctx.app.trains.usage.usage.collectAsStateWithLifecycle()
    val today = remember(counted) { ctx.app.trains.usage.current() }

    TCard(padding = 14.dp) {
        Text("Actualisation du temps réel", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text)
        Segmented(
            options = RealtimeMode.entries.map { it to it.label },
            selected = s.realtimeMode, onSelect = { m -> repo.update { it.copy(realtimeMode = m) } },
        )
        Text(
            when (s.realtimeMode) {
                RealtimeMode.AUTO ->
                    "Les retards se mettent à jour tout seuls quand un écran les affiche, au plus toutes les 2 minutes. " +
                        "En open data, chaque actualisation pèse environ 1 Mo."
                RealtimeMode.MANUAL ->
                    "Rien n'est téléchargé pour le temps réel sans ton appui sur « Actualiser ». " +
                        "Tu vois le dernier temps réel connu et son heure."
            },
            fontSize = 13.sp, color = c.muted, lineHeight = 18.sp,
        )

        Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Switch) { repo.update { it.copy(mobileAlert = !s.mobileAlert) } },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Alerte données mobiles", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = c.text)
                Text("Une fenêtre te prévient une fois par jour au-delà du seuil", fontSize = 13.sp, color = c.muted)
            }
            Switch(
                checked = s.mobileAlert, onCheckedChange = { v -> repo.update { it.copy(mobileAlert = v) } },
                colors = SwitchDefaults.colors(checkedTrackColor = c.accent, checkedThumbColor = c.onAccent),
            )
        }
        // Saisie libre : enregistrée seulement à la fin de la saisie (touche « Terminé », perte du focus,
        // sortie de l'écran), et seulement si c'est un entier de 1 à 9999 différent du seuil enregistré.
        var text by rememberSaveable(s.alertMb) { mutableStateOf(s.alertMb.toString()) }
        val valid = Settings.parseAlertMb(text) != null
        val latest by rememberUpdatedState(text to s.alertMb)
        val commit = {
            val (typed, saved) = latest
            Settings.alertMbToSave(typed, saved)?.let { mb -> repo.update { it.copy(alertMb = mb) } }
        }
        DisposableEffect(Unit) { onDispose { commit() } }
        OutlinedTextField(
            value = text,
            onValueChange = { v -> text = v.filter { it.isDigit() }.take(4) },
            label = { Text("Seuil par jour") },
            suffix = { Text("Mo") },
            singleLine = true,
            enabled = s.mobileAlert,
            isError = s.mobileAlert && !valid,
            supportingText = if (s.mobileAlert && !valid) {
                { Text("Un nombre de 1 à 9999. Le seuil enregistré reste ${s.alertMb} Mo.") }
            } else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { commit() }),
            modifier = Modifier.fillMaxWidth().onFocusChanged { if (!it.isFocused) commit() },
            shape = RoundedCornerShape(10.dp),
            colors = tchouFieldColors(),
        )

        Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Aujourd'hui", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = c.text, modifier = Modifier.weight(1f))
            Text(
                "${DayUsage.formatMb(today.mobileBytes)} / ${s.alertMb} Mo",
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                color = if (today.mobileBytes >= s.alertMb * DayUsage.MB) c.late else c.text,
            )
        }
        val ratio = (today.mobileBytes.toFloat() / (s.alertMb * DayUsage.MB)).coerceIn(0f, 1f)
        Box(
            Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.border)
                .semantics { contentDescription = "${DayUsage.formatMb(today.mobileBytes)} sur ${s.alertMb} Mo" },
        ) {
            Box(
                Modifier.fillMaxWidth(ratio).height(8.dp).clip(RoundedCornerShape(4.dp))
                    .background(if (ratio >= 1f) c.late else c.accent),
            )
        }
        Text(
            "Téléchargé pour le temps réel sur données mobiles. Le Wi-Fi n'est pas compté. " +
                "Volume approximatif : sans les en-têtes ni le chiffrement, Android mesure un peu plus. " +
                "Ce compteur reste sur le téléphone ; il repart de zéro chaque jour.",
            fontSize = 12.sp, color = c.muted, lineHeight = 17.sp,
        )
    }
}

@Composable
private fun StationSearch(onPick: (StationHit) -> Unit) {
    val ctx = LocalContext.current
    val c = LocalTchou.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<StationHit>>(emptyList()) }
    var info by remember { mutableStateOf<String?>(null) }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            label = { Text("Ajouter une gare") }, modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(10.dp),
            colors = tchouFieldColors(),
        )
        IconButton(onClick = {
            if (query.isNotBlank()) scope.launch {
                info = null
                hits = runCatching { ctx.app.trains.searchStation(query) }.getOrElse { info = "Recherche impossible (réseau ?)"; emptyList() }
                if (hits.isEmpty() && info == null) info = "Aucune gare trouvée."
            }
        }) { Icon(Icons.Filled.Search, "Chercher", tint = c.text) }
    }
    info?.let { Text(it, fontSize = 13.sp, color = c.muted) }
    hits.forEach { h ->
        Text(
            h.name, fontSize = 15.sp, color = c.accentText, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onPick(h); hits = emptyList(); query = "" }
                .padding(vertical = 10.dp),
        )
    }
}
