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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.auborddulit.tchou.app
import io.github.auborddulit.tchou.data.Ticket
import java.time.format.DateTimeFormatter
import java.util.Locale

private val INK = Color(0xFF111111)
private val GREY = Color(0xFF4A5357)
private val TILE = Color(0xFFF1F3F2)
private val SHORT_DATE = DateTimeFormatter.ofPattern("EEE d MMM", Locale.FRENCH)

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
    val t = tickets.firstOrNull { it.id == id } ?: return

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

    val code = remember(t.id, t.barcodeImage) {
        repo.barcodeFile(t)?.let { BitmapFactory.decodeFile(it.path) }?.asImageBitmap()
    }

    Column(
        Modifier.fillMaxSize().background(Color.White).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (settings.maxBrightness) {
                Icon(Icons.Outlined.LightMode, null, Modifier.size(16.dp), tint = Color(0xFF0B5750))
                Spacer(Modifier.size(6.dp))
                Text("Luminosité max", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0B5750))
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onClose, modifier = Modifier.size(44.dp).clip(CircleShape).background(TILE)) {
                Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = INK)
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                listOfNotNull(t.title, t.localDate?.format(SHORT_DATE)).joinToString(" · "),
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = GREY,
            )
            Text("${t.from} → ${t.to}", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = INK, textAlign = TextAlign.Center, lineHeight = 29.sp)
            Text("${Ticket.formatTime(t.depTime)} – ${Ticket.formatTime(t.arrTime)}", fontSize = 16.sp, color = GREY)
        }

        Box(Modifier.fillMaxWidth().widthIn(max = 360.dp).aspectRatio(1f), contentAlignment = Alignment.Center) {
            if (code != null) {
                Image(
                    code, contentDescription = "Code du billet",
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit, filterQuality = FilterQuality.None,
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.QrCode2, null, Modifier.size(64.dp), tint = GREY)
                    Text("Aucun code n'a été trouvé dans ce PDF.\nOuvre le PDF d'origine depuis le billet.", color = GREY, textAlign = TextAlign.Center)
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (t.passenger.isNotBlank()) Text(t.passenger.uppercase(), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = INK, letterSpacing = 0.5.sp, textAlign = TextAlign.Center)
            if (t.reference.isNotBlank()) Text("Réf. ${t.reference}", fontSize = 15.sp, color = GREY)
        }

        val tiles = buildList {
            if (t.coach.isNotBlank()) add("Voiture" to t.coach)
            if (t.seat.isNotBlank()) add("Place" to t.seat)
            if (isEmpty() && t.travelClass.isNotBlank()) add("Classe" to t.travelClass)
        }
        if (tiles.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            tiles.forEach { (label, value) ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(TILE).padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(label, fontSize = 12.sp, color = GREY)
                    Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = INK, textAlign = TextAlign.Center)
                }
            }
        }

        if (settings.keepScreenOn) Text(
            "L'écran reste allumé tant que le code est affiché",
            fontSize = 13.sp, color = GREY, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 20.dp),
        )
    }
}
