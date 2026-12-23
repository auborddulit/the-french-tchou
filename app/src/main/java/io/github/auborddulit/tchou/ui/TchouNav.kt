package io.github.auborddulit.tchou.ui

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.compose.runtime.getValue
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.auborddulit.tchou.R
import io.github.auborddulit.tchou.app
import io.github.auborddulit.tchou.ui.screens.AboutScreen
import io.github.auborddulit.tchou.ui.screens.ControlScreen
import io.github.auborddulit.tchou.ui.screens.EditScreen
import io.github.auborddulit.tchou.ui.screens.ImportScreen
import io.github.auborddulit.tchou.ui.screens.LibrariesScreen
import io.github.auborddulit.tchou.ui.screens.PrivacyScreen
import io.github.auborddulit.tchou.ui.screens.SettingsScreen
import io.github.auborddulit.tchou.ui.screens.StationScreen
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import io.github.auborddulit.tchou.ui.screens.TicketScreen
import io.github.auborddulit.tchou.ui.screens.TripsScreen
import io.github.auborddulit.tchou.ui.screens.WhatsNewScreen

object Routes {
    const val TRIPS = "voyages"
    const val IMPORT = "import"
    const val SETTINGS = "reglages"
    const val ABOUT = "a-propos"
    const val WHATS_NEW = "quoi-de-neuf"
    const val PRIVACY = "vie-privee"
    const val LIBRARIES = "bibliotheques"
    const val TICKET = "billet/{id}"
    const val CONTROL = "controle/{id}"
    const val EDIT = "modifier/{id}"
    const val STATION = "gare/{id}?nom={nom}&depuis={depuis}"
    fun ticket(id: String) = "billet/$id"
    fun control(id: String) = "controle/$id"
    fun edit(id: String) = "modifier/$id"
    fun station(id: String, name: String, from: LocalDateTime? = null): String {
        fun e(s: String) = Uri.encode(s)
        return "gare/${e(id)}?nom=${e(name)}&depuis=${e(from?.format(FROM_FMT) ?: "")}"
    }
    val FROM_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE_TIME
}

/** Demande d'ouvrir un billet venue d'un lien ; chaque lien en fait une nouvelle (égalité par référence). [ticketId] null : la liste. */
class OpenRequest(val ticketId: String?)

@Composable
fun TchouNav(importRequests: Int, openRequest: OpenRequest? = null) {
    val nav = rememberNavController()

    LaunchedEffect(importRequests) {
        if (importRequests > 0 && nav.currentDestination?.route != Routes.IMPORT) {
            nav.navigate(Routes.IMPORT) { launchSingleTop = true }
        }
    }

    LaunchedEffect(openRequest) {
        if (openRequest != null) {
            nav.popBackStack(Routes.TRIPS, inclusive = false)
            if (openRequest.ticketId != null) nav.navigate(Routes.ticket(openRequest.ticketId))
        }
    }

    // Alerte données mobiles du temps réel, par-dessus l'écran ouvert ; jamais sur l'écran du contrôle
    // (le billet d'abord) : elle attend qu'on en sorte.
    val entry by nav.currentBackStackEntryAsState()
    val onControl = entry?.destination?.route == Routes.CONTROL
    UsageAlert(enabled = !onControl)

    val bandeaux = LocalContext.current.app.bandeaux
    Box(Modifier.fillMaxSize()) {
        NavHost(navController = nav, startDestination = Routes.TRIPS) {
            composable(Routes.TRIPS) {
                TripsScreen(
                    onOpen = { nav.navigate(Routes.ticket(it)) },
                    onImport = { nav.navigate(Routes.IMPORT) { launchSingleTop = true } },
                    onSettings = { nav.navigate(Routes.SETTINGS) },
                    onStation = { sid, name -> nav.navigate(Routes.station(sid, name)) },
                )
            }
            composable(Routes.IMPORT) {
                ImportScreen(
                    onDone = { id ->
                        nav.popBackStack(Routes.TRIPS, inclusive = false)
                        if (id != null) nav.navigate(Routes.ticket(id))
                    },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(onBack = { nav.popBackStack() }, onAbout = { nav.navigate(Routes.ABOUT) })
            }
            composable(Routes.ABOUT) {
                AboutScreen(
                    onBack = { nav.popBackStack() },
                    onWhatsNew = { nav.navigate(Routes.WHATS_NEW) },
                    onPrivacy = { nav.navigate(Routes.PRIVACY) },
                    onLibraries = { nav.navigate(Routes.LIBRARIES) },
                )
            }
            composable(Routes.PRIVACY) {
                PrivacyScreen(onBack = { nav.popBackStack() })
            }
            composable(Routes.LIBRARIES) {
                LibrariesScreen(onBack = { nav.popBackStack() })
            }
            composable(Routes.WHATS_NEW) {
                WhatsNewScreen(onBack = { nav.popBackStack() })
            }
            composable(Routes.TICKET, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                val id = entry.arguments?.getString("id").orEmpty()
                TicketScreen(
                    id = id,
                    onBack = { nav.popBackStack() },
                    onControl = { nav.navigate(Routes.control(it)) },
                    onEdit = { nav.navigate(Routes.edit(it)) },
                    onStation = { sid, name, from -> nav.navigate(Routes.station(sid, name, from)) },
                )
            }
            composable(Routes.CONTROL, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                ControlScreen(id = entry.arguments?.getString("id").orEmpty(), onClose = { nav.popBackStack() })
            }
            composable(
                Routes.STATION,
                arguments = listOf(
                    navArgument("id") { type = NavType.StringType },
                    navArgument("nom") { type = NavType.StringType; defaultValue = "" },
                    navArgument("depuis") { type = NavType.StringType; defaultValue = "" },
                ),
            ) { entry ->
                val a = entry.arguments
                StationScreen(
                    stationId = a?.getString("id").orEmpty(),
                    stationName = a?.getString("nom").orEmpty().ifBlank { stringResource(R.string.station_default) },
                    from = a?.getString("depuis")?.takeIf { it.isNotBlank() }
                        ?.let { runCatching { LocalDateTime.parse(it, Routes.FROM_FMT) }.getOrNull() },
                    onBack = { nav.popBackStack() },
                )
            }
            composable(Routes.EDIT, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                EditScreen(id = entry.arguments?.getString("id").orEmpty(), onDone = { nav.popBackStack() })
            }
        }
        // Le bandeau, par-dessus tous les écrans, sauf l'écran de contrôle (le billet d'abord).
        BandeauHote(bandeaux, masque = onControl, modifier = Modifier.align(Alignment.BottomCenter))
    }
}
