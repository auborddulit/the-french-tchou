package io.github.auborddulit.tchou.ui.screens

import android.app.LocaleManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import io.github.auborddulit.tchou.data.FavoriteStation
import io.github.auborddulit.tchou.data.DataSource
import io.github.auborddulit.tchou.data.OpenDataStatus
import io.github.auborddulit.tchou.data.Problem
import io.github.auborddulit.tchou.data.problem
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.auborddulit.tchou.BuildConfig
import io.github.auborddulit.tchou.R
import io.github.auborddulit.tchou.app
import io.github.auborddulit.tchou.ui.dateFormat
import io.github.auborddulit.tchou.ui.megabytes
import io.github.auborddulit.tchou.ui.tchouFieldColors
import io.github.auborddulit.tchou.ui.text
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.LigneInterrupteur
import io.github.auborddulit.kit.LigneReglage
import io.github.auborddulit.kit.PiedDeVersion
import io.github.auborddulit.kit.SectionApparence
import io.github.auborddulit.kit.Selecteur
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.kit.base.R as KitR
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun SettingsScreen(onBack: () -> Unit, onAbout: () -> Unit) {
    val ctx = LocalContext.current
    val c = Kit.couleurs
    val repo = ctx.app.settings
    val s by repo.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            val ok = runCatching {
                ctx.contentResolver.openOutputStream(uri)?.use { ctx.app.tickets.exportTo(it) } ?: error("flux")
            }.isSuccess
            Toast.makeText(ctx, if (ok) R.string.settings_exported else R.string.settings_export_failed, Toast.LENGTH_LONG).show()
        }
    }
    val restorer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val n = runCatching {
                ctx.contentResolver.openInputStream(uri)?.use { ctx.app.tickets.importFrom(it) } ?: 0
            }.getOrNull()
            Toast.makeText(
                ctx,
                if (n == null) ctx.getString(R.string.settings_not_a_backup)
                else ctx.resources.getQuantityString(R.plurals.settings_restored, n, "$n"),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    Column(
        Modifier.fillMaxSize().background(c.fond).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        EnTeteSecondaire(stringResource(KitR.string.kit_reglages), onRetour = onBack)
        // Ordre du kit : les réglages propres à Tchou, puis Apparence, Langue, Mes données et L'appli.
        Column(Modifier.padding(horizontal = 20.dp)) {
            TitreSection(stringResource(R.string.settings_control))
            Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                LigneInterrupteur(stringResource(R.string.settings_brightness), s.maxBrightness, { v -> repo.update { it.copy(maxBrightness = v) } })
                Separateur()
                LigneInterrupteur(stringResource(R.string.settings_screen_on), s.keepScreenOn, { v -> repo.update { it.copy(keepScreenOn = v) } })
            }

            TitreSection(stringResource(R.string.settings_realtime))
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SncfSection()
                RealtimeUsageCard()
            }

            SectionApparence(
                mode = s.theme, onMode = { m -> repo.update { it.copy(theme = m) } },
                accent = s.accent, onAccent = { a -> repo.update { it.copy(accent = a) } },
            )

            // Langue par appli : Android 13 et plus. Avant, l'appli suit la langue du téléphone.
            if (Build.VERSION.SDK_INT >= 33) LanguageSection()

            TitreSection(stringResource(KitR.string.kit_section_mes_donnees))
            Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                LigneReglage(stringResource(R.string.settings_export), onClick = { exporter.launch(ctx.getString(R.string.settings_backup_file, "${LocalDate.now()}")) })
                Separateur()
                LigneReglage(stringResource(R.string.settings_restore), onClick = { restorer.launch(arrayOf("application/zip", "application/octet-stream")) })
            }

            TitreSection(stringResource(KitR.string.kit_section_l_appli))
            Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                LigneReglage(stringResource(KitR.string.kit_a_propos), onClick = onAbout)
            }

            PiedDeVersion("The French Tchou ${BuildConfig.VERSION_NAME}")
        }
    }
}

/** Langue de l'appli ; [tag] null : celle du téléphone. */
private enum class AppLanguage(val tag: String?) { SYSTEM(null), FRENCH("fr"), ENGLISH("en") }

/**
 * Choix de la langue, gardé par Android (langue par appli), pas dans les réglages de Tchou :
 * c'est le même choix que dans les réglages d'Android. Android recrée l'écran dans la nouvelle langue.
 */
@RequiresApi(33)
@Composable
private fun LanguageSection() {
    val ctx = LocalContext.current
    val manager = remember(ctx) { ctx.getSystemService(LocaleManager::class.java) }
    fun current(): AppLanguage {
        val tag = manager.applicationLocales.get(0)?.language
        return AppLanguage.entries.firstOrNull { it.tag == tag } ?: AppLanguage.SYSTEM
    }
    var chosen by remember { mutableStateOf(current()) }
    // Le choix a pu changer dans les réglages d'Android pendant que l'appli était en arrière-plan.
    LifecycleResumeEffect(manager) {
        chosen = current()
        onPauseOrDispose { }
    }

    TitreSection(stringResource(KitR.string.kit_section_langue))
    Carte {
        Selecteur(
            options = listOf(
                AppLanguage.SYSTEM to stringResource(KitR.string.kit_langue_systeme),
                AppLanguage.FRENCH to stringResource(R.string.settings_language_french),
                AppLanguage.ENGLISH to stringResource(R.string.settings_language_english),
            ),
            choisi = chosen,
            onChoix = { l ->
                chosen = l
                manager.applicationLocales = l.tag?.let { LocaleList.forLanguageTags(it) } ?: LocaleList.getEmptyLocaleList()
            },
        )
        Aide(stringResource(R.string.settings_language_help))
    }
}

private const val KEY_URL = "https://numerique.sncf.com/startup/api/token-developpeur/"

/** Clé API SNCF (arrêts, temps réel, tableaux des gares) et gares favorites. */
@Composable
private fun SncfSection() {
    val ctx = LocalContext.current
    val c = Kit.couleurs
    val repo = ctx.app.settings
    val s by repo.settings.collectAsStateWithLifecycle()
    val od by ctx.app.trains.openDataStatus.collectAsStateWithLifecycle()

    Carte {
        Text(
            stringResource(R.string.source_help),
            fontSize = 13.sp, color = c.texteSecondaire, lineHeight = 18.sp,
        )
        Selecteur(
            options = DataSource.entries.map { it to ctx.text(it) },
            choisi = s.source, onChoix = { v -> repo.update { it.copy(source = v) } },
        )
        when (s.source) {
            DataSource.OPEN_DATA -> OpenDataFields(od, s.autoUpdate)
            DataSource.API -> ApiKeyFields()
        }

        if (ctx.app.trains.available(s, od)) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.separateur))
            Text(stringResource(R.string.source_favorites), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.texte)
            if (s.favorites.isEmpty()) Text(
                stringResource(R.string.source_no_favorites),
                fontSize = 13.sp, color = c.texteSecondaire,
            )
            s.favorites.forEach { f ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Star, null, Modifier.size(18.dp), tint = c.accent)
                    Text(f.name, fontSize = 15.sp, color = c.texte, modifier = Modifier.weight(1f).padding(start = 8.dp))
                    IconButton(onClick = { repo.toggleFavorite(f) }) { Icon(Icons.Filled.Close, stringResource(R.string.source_remove, f.name), tint = c.texteSecondaire) }
                }
            }
            StationSearch { hit -> if (!s.isFavorite(hit.id)) repo.toggleFavorite(FavoriteStation(hit.id, hit.name)) }
        }
    }
}

@Composable
private fun OpenDataFields(od: OpenDataStatus, autoUpdate: Boolean) {
    val ctx = LocalContext.current
    val c = Kit.couleurs
    val repo = ctx.app.settings
    Text(
        stringResource(R.string.open_data_help),
        fontSize = 13.sp, color = c.texteSecondaire, lineHeight = 18.sp,
    )
    val line = when {
        od.running -> od.progress?.let { ctx.text(it) } ?: stringResource(R.string.open_data_updating)
        od.ready -> {
            val dmy = ctx.dateFormat("d MMMM yyyy")
            listOfNotNull(
                ctx.getString(R.string.open_data_until, od.validUntil?.format(dmy) ?: "?"),
                od.importedAt?.let { ctx.getString(R.string.open_data_imported, it.atZone(Ticket.ZONE).toLocalDate().format(dmy)) },
                if (od.sizeBytes > 0) ctx.getString(R.string.open_data_size, "${od.sizeBytes / 1_000_000}") else null,
            ).joinToString(" · ")
        }
        else -> stringResource(R.string.open_data_missing)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (od.ready && !od.running) c.accent else c.texteSecondaire))
        Text(line, fontSize = 13.sp, color = c.texte, lineHeight = 18.sp, modifier = Modifier.weight(1f))
    }
    od.error?.let { Text(ctx.text(it), fontSize = 13.sp, color = c.texte) }
    OutlinedButton(
        onClick = { ctx.app.trains.updateOpenData() },
        enabled = !od.running,
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, c.separateur),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = c.texte),
    ) { Text(stringResource(if (od.running) R.string.open_data_updating else if (od.ready) R.string.open_data_update else R.string.open_data_download)) }
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Switch) { repo.update { it.copy(autoUpdate = !autoUpdate) } },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.open_data_auto), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = c.texte)
            Text(stringResource(R.string.open_data_auto_help), fontSize = 13.sp, color = c.texteSecondaire)
        }
        Switch(
            checked = autoUpdate, onCheckedChange = { v -> repo.update { it.copy(autoUpdate = v) } },
            colors = kitSwitchColors(),
        )
    }
}

@Composable
private fun ApiKeyFields() {
    val ctx = LocalContext.current
    val c = Kit.couleurs
    val repo = ctx.app.settings
    val s by repo.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var key by androidx.compose.runtime.saveable.rememberSaveable(s.apiKey) { mutableStateOf(s.apiKey) }
    var show by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }

    Text(
        stringResource(R.string.api_help),
        fontSize = 13.sp, color = c.texteSecondaire, lineHeight = 18.sp,
    )
        OutlinedTextField(
            value = key, onValueChange = { key = it.trim() },
            label = { Text(stringResource(R.string.api_key)) }, singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { show = !show }) {
                    Icon(if (show) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, stringResource(if (show) R.string.api_key_hide else R.string.api_key_show), tint = c.texteSecondaire)
                }
            },
            colors = tchouFieldColors(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = {
                    repo.update { it.copy(apiKey = key) }
                    if (key.isBlank()) {
                        status = ctx.getString(R.string.api_key_erased)
                    } else {
                    testing = true
                    scope.launch {
                        status = try {
                            SncfApi(key).check(); ctx.getString(R.string.api_key_accepted)
                        } catch (e: Exception) {
                            // Message précis, pour comprendre ce qui bloque (pare-feu, DNS, délai, clé…).
                            val detail = "${e.javaClass.simpleName}: ${ctx.text(e.problem(Problem.Raw(ctx.getString(R.string.api_key_no_detail))))}"
                            val what = when (e) {
                                is java.net.UnknownHostException ->
                                    ctx.getString(R.string.api_key_dns)
                                is java.net.SocketTimeoutException ->
                                    ctx.getString(R.string.api_key_timeout)
                                is java.net.ConnectException, is java.net.SocketException ->
                                    ctx.getString(R.string.api_key_refused_connection)
                                is javax.net.ssl.SSLException ->
                                    ctx.getString(R.string.api_key_ssl)
                                else -> ctx.text(e.problem(Problem.Raw(ctx.getString(R.string.api_key_unchecked))))
                            }
                            "$what\n$detail"
                        } finally { testing = false }
                    }
                    }
                },
                enabled = !testing,
                modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, c.separateur),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = c.texte),
            ) { Text(stringResource(if (testing) R.string.api_key_checking else R.string.save)) }
            TextButton(
                onClick = {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(KEY_URL))) }
                },
                modifier = Modifier.weight(1f),
            ) { Text(stringResource(R.string.api_key_get), color = c.texteAccentDoux, fontWeight = FontWeight.SemiBold) }
        }
        status?.let { Text(it, fontSize = 13.sp, color = c.texte) }
}

/** Actualisation du temps réel (automatique ou manuelle), alerte données mobiles et volume du jour. */
@Composable
private fun RealtimeUsageCard() {
    val ctx = LocalContext.current
    val c = Kit.couleurs
    val repo = ctx.app.settings
    val s by repo.settings.collectAsStateWithLifecycle()
    val counted by ctx.app.trains.usage.usage.collectAsStateWithLifecycle()
    val today = remember(counted) { ctx.app.trains.usage.current() }

    Carte {
        Text(stringResource(R.string.usage_title), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.texte)
        Selecteur(
            options = RealtimeMode.entries.map { it to ctx.text(it) },
            choisi = s.realtimeMode, onChoix = { m -> repo.update { it.copy(realtimeMode = m) } },
        )
        Text(
            when (s.realtimeMode) {
                RealtimeMode.AUTO -> stringResource(R.string.usage_auto_help)
                RealtimeMode.MANUAL -> stringResource(R.string.usage_manual_help)
            },
            fontSize = 13.sp, color = c.texteSecondaire, lineHeight = 18.sp,
        )

        Box(Modifier.fillMaxWidth().height(1.dp).background(c.separateur))
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Switch) { repo.update { it.copy(mobileAlert = !s.mobileAlert) } },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.usage_alert), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = c.texte)
                Text(stringResource(R.string.usage_alert_help), fontSize = 13.sp, color = c.texteSecondaire)
            }
            Switch(
                checked = s.mobileAlert, onCheckedChange = { v -> repo.update { it.copy(mobileAlert = v) } },
                colors = kitSwitchColors(),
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
            label = { Text(stringResource(R.string.usage_threshold)) },
            suffix = { Text(stringResource(R.string.usage_mb)) },
            singleLine = true,
            enabled = s.mobileAlert,
            isError = s.mobileAlert && !valid,
            supportingText = if (s.mobileAlert && !valid) {
                { Text(stringResource(R.string.usage_invalid, "${s.alertMb}")) }
            } else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { commit() }),
            modifier = Modifier.fillMaxWidth().onFocusChanged { if (!it.isFocused) commit() },
            shape = RoundedCornerShape(10.dp),
            colors = tchouFieldColors(),
        )

        Box(Modifier.fillMaxWidth().height(1.dp).background(c.separateur))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.usage_today), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = c.texte, modifier = Modifier.weight(1f))
            Text(
                stringResource(R.string.usage_ratio, ctx.megabytes(today.mobileBytes), "${s.alertMb}"),
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                color = if (today.mobileBytes >= s.alertMb * DayUsage.MB) c.erreur else c.texte,
            )
        }
        val spoken = stringResource(R.string.usage_ratio_spoken, ctx.megabytes(today.mobileBytes), "${s.alertMb}")
        val ratio = (today.mobileBytes.toFloat() / (s.alertMb * DayUsage.MB)).coerceIn(0f, 1f)
        Box(
            Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.separateur)
                .semantics { contentDescription = spoken },
        ) {
            Box(
                Modifier.fillMaxWidth(ratio).height(8.dp).clip(RoundedCornerShape(4.dp))
                    .background(if (ratio >= 1f) c.erreur else c.accent),
            )
        }
        Text(
            stringResource(R.string.usage_help),
            fontSize = 12.sp, color = c.texteSecondaire, lineHeight = 17.sp,
        )
    }
}

@Composable
private fun StationSearch(onPick: (StationHit) -> Unit) {
    val ctx = LocalContext.current
    val c = Kit.couleurs
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<StationHit>>(emptyList()) }
    var info by remember { mutableStateOf<String?>(null) }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            label = { Text(stringResource(R.string.source_add_station)) }, modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(10.dp),
            colors = tchouFieldColors(),
        )
        IconButton(onClick = {
            if (query.isNotBlank()) scope.launch {
                info = null
                hits = runCatching { ctx.app.trains.searchStation(query) }.getOrElse { info = ctx.getString(R.string.source_search_failed); emptyList() }
                if (hits.isEmpty() && info == null) info = ctx.getString(R.string.source_no_station)
            }
        }) { Icon(Icons.Filled.Search, stringResource(R.string.source_search), tint = c.texte) }
    }
    info?.let { Text(it, fontSize = 13.sp, color = c.texteSecondaire) }
    hits.forEach { h ->
        Text(
            h.name, fontSize = 15.sp, color = c.texteAccentDoux, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onPick(h); hits = emptyList(); query = "" }
                .padding(vertical = 10.dp),
        )
    }
}

/** Couleurs des interrupteurs placés dans une carte : celles de `LigneInterrupteur` du kit. */
@Composable
private fun kitSwitchColors(): SwitchColors {
    val c = Kit.couleurs
    return SwitchDefaults.colors(
        checkedTrackColor = c.accent, checkedThumbColor = c.surAccent,
        uncheckedTrackColor = c.fond, uncheckedThumbColor = c.texteAttenue, uncheckedBorderColor = c.texteAttenue,
    )
}
