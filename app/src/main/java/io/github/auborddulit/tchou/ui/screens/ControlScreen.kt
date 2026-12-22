package io.github.auborddulit.tchou.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import android.view.WindowManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.KitTheme
import io.github.auborddulit.kit.ModeTheme
import io.github.auborddulit.tchou.R
import io.github.auborddulit.tchou.app
import io.github.auborddulit.tchou.data.Ticket
import io.github.auborddulit.tchou.data.travellersOf
import io.github.auborddulit.tchou.ui.TravellerSwitch
import io.github.auborddulit.tchou.ui.dateFormat
import io.github.auborddulit.tchou.ui.travellerLabel
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun ControlScreen(id: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val repo = ctx.app.tickets
    val tickets by repo.tickets.collectAsStateWithLifecycle()
    val settings by ctx.app.settings.settings.collectAsStateWithLifecycle()
    val first = tickets.firstOrNull { it.id == id } ?: return
    // Plusieurs passagers sur ce train : une page par billet, à faire défiler ou à changer par les flèches.
    val travellers = remember(first, tickets) { travellersOf(first, tickets) }
    val pager = rememberPagerState(initialPage = travellers.indexOfFirst { it.id == id }.coerceAtLeast(0)) { travellers.size }
    val scope = rememberCoroutineScope()

    // Luminosité au maximum, écran allumé, icônes de barre d'état sombres (fond blanc).
    DisposableEffect(settings.maxBrightness, settings.keepScreenOn) {
        val window = ctx.findActivity()?.window
        val oldBrightness = window?.attributes?.screenBrightness
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val oldLightStatus = controller?.isAppearanceLightStatusBars
        val oldLightNav = controller?.isAppearanceLightNavigationBars
        window?.let { w ->
            if (settings.maxBrightness) {
                w.attributes = w.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL }
            }
            if (settings.keepScreenOn) w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        controller?.isAppearanceLightStatusBars = true
        controller?.isAppearanceLightNavigationBars = true
        onDispose {
            window?.let { w ->
                w.attributes = w.attributes.apply {
                    screenBrightness = oldBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
                w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            if (oldLightStatus != null) controller?.isAppearanceLightStatusBars = oldLightStatus
            if (oldLightNav != null) controller?.isAppearanceLightNavigationBars = oldLightNav
        }
    }

    // Toujours en thème clair, quel que soit le thème choisi : le code se lit en noir sur blanc.
    // Couleurs du kit en clair, avec la couleur d'accent choisie.
    KitTheme(mode = ModeTheme.CLAIR, accent = settings.accent) {
        val c = Kit.couleurs
        Column(Modifier.fillMaxSize().background(c.fond).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (settings.maxBrightness) {
                    Icon(Icons.Outlined.LightMode, null, Modifier.size(16.dp), tint = c.accent)
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.control_brightness), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.accent)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onClose, modifier = Modifier.size(44.dp).clip(CircleShape).background(c.carte)) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close), tint = c.texte)
                }
            }

            HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth(), key = { travellers.getOrNull(it)?.id ?: it }) { page ->
                val t = travellers.getOrNull(page) ?: return@HorizontalPager
                val count = travellers.size
                ControlPage(
                    t = t, index = page, count = count, keepScreenOn = settings.keepScreenOn,
                    onStep = { step -> scope.launch { pager.animateScrollToPage((page + step + count) % count) } },
                )
            }
        }
    }
}

/** Le code d'un billet, avec le nom du passager : ils changent toujours ensemble. */
@Composable
private fun ControlPage(t: Ticket, index: Int, count: Int, keepScreenOn: Boolean, onStep: (Int) -> Unit) {
    val ctx = LocalContext.current
    val repo = ctx.app.tickets
    val c = Kit.couleurs
    val code = remember(t.id, t.barcodeImage) {
        repo.barcodeFile(t)?.let { BitmapFactory.decodeFile(it.path) }?.asImageBitmap()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Column(
            Modifier.padding(top = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                listOfNotNull(t.title, t.localDate?.format(ctx.dateFormat("EEE d MMM"))).joinToString(" · "),
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.texteSecondaire,
            )
            Text("${t.from} → ${t.to}", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = c.texte, textAlign = TextAlign.Center, lineHeight = 29.sp)
            Text("${Ticket.formatTime(t.depTime)} – ${Ticket.formatTime(t.arrTime)}", fontSize = 16.sp, color = c.texteSecondaire)
        }

        Box(Modifier.fillMaxWidth().widthIn(max = 360.dp).aspectRatio(1f), contentAlignment = Alignment.Center) {
            if (code != null) {
                Image(
                    code, contentDescription = stringResource(R.string.control_code),
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit, filterQuality = FilterQuality.None,
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.QrCode2, null, Modifier.size(64.dp), tint = c.texteSecondaire)
                    Text(stringResource(R.string.control_no_code), color = c.texteSecondaire, textAlign = TextAlign.Center)
                }
            }
        }

        if (count > 1) {
            TravellerSwitch(onPrevious = { onStep(-1) }, onNext = { onStep(1) }) {
                Text(
                    ctx.travellerLabel(t, index).uppercase(), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.texte,
                    letterSpacing = 0.5.sp, textAlign = TextAlign.Center,
                )
                Text(
                    listOfNotNull(stringResource(R.string.ticket_number_of, "${index + 1}", "$count"), t.reference.takeIf { it.isNotBlank() }?.let { stringResource(R.string.ref_value, it) }).joinToString(" · "),
                    fontSize = 14.sp, color = c.texteSecondaire, textAlign = TextAlign.Center,
                )
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (t.passenger.isNotBlank()) Text(t.passenger.uppercase(), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.texte, letterSpacing = 0.5.sp, textAlign = TextAlign.Center)
                if (t.reference.isNotBlank()) Text(stringResource(R.string.ref_value, t.reference), fontSize = 15.sp, color = c.texteSecondaire)
            }
        }

        val tiles = buildList {
            if (t.coach.isNotBlank()) add(stringResource(R.string.coach) to t.coach)
            if (t.seat.isNotBlank()) add(stringResource(R.string.seat) to t.seat)
            if (isEmpty() && t.travelClass.isNotBlank()) add(stringResource(R.string.travel_class) to t.travelClass)
        }
        if (tiles.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            tiles.forEach { (label, value) ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(c.carte).padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(label, fontSize = 12.sp, color = c.texteSecondaire)
                    Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.texte, textAlign = TextAlign.Center)
                }
            }
        }

        if (keepScreenOn) Text(
            stringResource(R.string.control_screen_on),
            fontSize = 13.sp, color = c.texteSecondaire, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 20.dp),
        )
    }
}
