package io.github.auborddulit.tchou

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.auborddulit.kit.KitTheme
import io.github.auborddulit.tchou.data.TchouLink
import io.github.auborddulit.tchou.ui.OpenRequest
import io.github.auborddulit.tchou.ui.TchouNav

class MainActivity : ComponentActivity() {

    /** Incrémenté à chaque PDF reçu, pour que l'interface ouvre l'écran d'import. */
    private var importRequests by mutableIntStateOf(0)

    /** Billet demandé par un lien `tchou://billet…` (id du billet, ou null s'il n'y en a pas) ; neuf à chaque lien. */
    private var openRequest by mutableStateOf<OpenRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            val settings by app.settings.settings.collectAsStateWithLifecycle()
            KitTheme(mode = settings.theme, accent = settings.accent) {
                TchouNav(importRequests = importRequests, openRequest = openRequest)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        // Lien de Dirty Hurry (ou de Padpermi, son ancien nom) : on ouvre le billet ou la liste, sans rien renvoyer à l'appli qui l'a envoyé.
        if (intent?.action == Intent.ACTION_VIEW && intent.data?.scheme == "tchou") {
            val request = TchouLink.parse(intent.data?.toString())
            val ticket = request?.let { TchouLink.find(it, app.tickets.tickets.value) }
            // La liste s'ouvre, avec le message en bandeau.
            if (request != null && ticket == null) app.bandeaux.erreur(getString(R.string.link_no_ticket))
            openRequest = OpenRequest(ticket?.id)
            return
        }
        val uris: List<Uri> = when (intent?.action) {
            Intent.ACTION_VIEW -> listOfNotNull(intent.data)
            Intent.ACTION_SEND -> listOfNotNull(
                if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else @Suppress("DEPRECATION") intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            )
            Intent.ACTION_SEND_MULTIPLE -> (
                if (Build.VERSION.SDK_INT >= 33) intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else @Suppress("DEPRECATION") intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
            ).orEmpty().filterNotNull()
            else -> emptyList()
        }
        if (uris.isNotEmpty()) {
            app.importSession.start(uris)
            importRequests++
        }
    }
}
