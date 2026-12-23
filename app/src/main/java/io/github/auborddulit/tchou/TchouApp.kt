package io.github.auborddulit.tchou

import android.app.Application
import android.content.Context
import io.github.auborddulit.tchou.data.SettingsRepository
import io.github.auborddulit.tchou.data.TicketRepository
import io.github.auborddulit.tchou.data.TrainService
import io.github.auborddulit.tchou.ui.Bandeaux
import io.github.auborddulit.tchou.ui.ImportSession

class TchouApp : Application() {
    lateinit var tickets: TicketRepository
        private set
    lateinit var settings: SettingsRepository
        private set
    lateinit var importSession: ImportSession
        private set
    lateinit var trains: TrainService
        private set

    /** Le bandeau de bas d'écran, commun à tous les écrans. */
    val bandeaux = Bandeaux()

    override fun onCreate() {
        super.onCreate()
        tickets = TicketRepository(this)
        settings = SettingsRepository(this)
        trains = TrainService(this, settings, tickets)
        trains.autoUpdateIfDue()
        importSession = ImportSession(this, tickets, trains)
    }
}

val Context.app: TchouApp get() = applicationContext as TchouApp
