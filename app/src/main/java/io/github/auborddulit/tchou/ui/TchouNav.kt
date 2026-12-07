package io.github.auborddulit.tchou.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.auborddulit.tchou.ui.screens.ControlScreen
import io.github.auborddulit.tchou.ui.screens.EditScreen
import io.github.auborddulit.tchou.ui.screens.ImportScreen
import io.github.auborddulit.tchou.ui.screens.SettingsScreen
import io.github.auborddulit.tchou.ui.screens.TicketScreen
import io.github.auborddulit.tchou.ui.screens.TripsScreen

object Routes {
    const val TRIPS = "voyages"
    const val IMPORT = "import"
    const val SETTINGS = "reglages"
    const val TICKET = "billet/{id}"
    const val CONTROL = "controle/{id}"
    const val EDIT = "modifier/{id}"
    fun ticket(id: String) = "billet/$id"
    fun control(id: String) = "controle/$id"
    fun edit(id: String) = "modifier/$id"
}

@Composable
fun TchouNav(importRequests: Int) {
    val nav = rememberNavController()

    LaunchedEffect(importRequests) {
        if (importRequests > 0 && nav.currentDestination?.route != Routes.IMPORT) {
            nav.navigate(Routes.IMPORT) { launchSingleTop = true }
        }
    }

    NavHost(navController = nav, startDestination = Routes.TRIPS) {
        composable(Routes.TRIPS) {
            TripsScreen(
                onOpen = { nav.navigate(Routes.ticket(it)) },
                onImport = { nav.navigate(Routes.IMPORT) { launchSingleTop = true } },
                onSettings = { nav.navigate(Routes.SETTINGS) },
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
            SettingsScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.TICKET, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            TicketScreen(
                id = id,
                onBack = { nav.popBackStack() },
                onControl = { nav.navigate(Routes.control(id)) },
                onEdit = { nav.navigate(Routes.edit(id)) },
            )
        }
        composable(Routes.CONTROL, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            ControlScreen(id = entry.arguments?.getString("id").orEmpty(), onClose = { nav.popBackStack() })
        }
        composable(Routes.EDIT, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            EditScreen(id = entry.arguments?.getString("id").orEmpty(), onDone = { nav.popBackStack() })
        }
    }
}
