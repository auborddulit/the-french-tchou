package io.github.auborddulit.tchou

import android.app.Application
import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import io.github.auborddulit.tchou.data.SettingsRepository
import io.github.auborddulit.tchou.data.TicketRepository
import io.github.auborddulit.tchou.data.TrainService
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

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
        tickets = TicketRepository(this)
        settings = SettingsRepository(this)
        trains = TrainService(this, settings, tickets)
        trains.autoUpdateIfDue()
        importSession = ImportSession(this, tickets, trains)
    }
}

val Context.app: TchouApp get() = applicationContext as TchouApp
