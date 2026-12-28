package io.github.auborddulit.tchou.ui

import android.content.Context
import io.github.auborddulit.tchou.R
import io.github.auborddulit.tchou.data.CalendarTexts
import io.github.auborddulit.tchou.data.DataSource
import io.github.auborddulit.tchou.data.DayUsage
import io.github.auborddulit.tchou.data.DirtyHurryLink
import io.github.auborddulit.tchou.data.Problem
import io.github.auborddulit.tchou.data.RealtimeAge
import io.github.auborddulit.tchou.data.RealtimeMode
import io.github.auborddulit.tchou.data.Ticket
import io.github.auborddulit.tchou.data.TripHighlight
import io.github.auborddulit.tchou.data.pretty
import io.github.auborddulit.tchou.data.travellerName
import io.github.auborddulit.tchou.opendata.ImportStep
import java.time.Duration
import java.time.format.DateTimeFormatter
import java.util.Locale

// Le texte des valeurs rendues par les classes testées sans Android (problèmes, étapes, mises en avant…).
// Les nombres sont passés en texte (%1$s) : ils s'écrivent toujours en chiffres arabes, quelle que soit la langue du téléphone.

/** La langue des textes affichés (français ou anglais), pour écrire les dates et les nombres dans la même. */
val Context.textLocale: Locale get() = Locale.forLanguageTag(getString(R.string.text_locale))

/** Format de date [pattern] dans la langue des textes affichés. */
fun Context.dateFormat(pattern: String): DateTimeFormatter = DateTimeFormatter.ofPattern(pattern, textLocale)

fun Context.text(p: Problem): String = when (p) {
    Problem.KeyRefused -> getString(R.string.problem_key_refused)
    Problem.TooManyRequests -> getString(R.string.problem_too_many_requests)
    is Problem.SncfServer -> getString(R.string.problem_sncf_server, "${p.code}")
    is Problem.TimetableServer -> getString(R.string.problem_timetable_server, "${p.code}")
    is Problem.RealtimeServer -> getString(R.string.problem_realtime_server, "${p.code}")
    Problem.TimetableTimeout -> getString(R.string.problem_timetable_timeout)
    Problem.TimetableNotSaved -> getString(R.string.problem_timetable_not_saved)
    Problem.TimetableMissing -> getString(R.string.problem_timetable_missing)
    Problem.KeyMissing -> getString(R.string.problem_key_missing)
    Problem.NoNetwork -> getString(R.string.problem_no_network)
    Problem.UpdateFailed -> getString(R.string.problem_update_failed)
    is Problem.StationNotFound -> getString(R.string.problem_station_not_found, p.name)
    Problem.BoardOffline -> getString(R.string.station_no_network)
    Problem.BoardFailed -> getString(R.string.station_failed)
    Problem.TicketsNotSaved -> getString(R.string.problem_tickets_not_saved)
    Problem.FileNotOpened -> getString(R.string.problem_file_not_opened)
    Problem.FileForbidden -> getString(R.string.problem_file_forbidden)
    Problem.PdfUnreadableOrLocked -> getString(R.string.problem_pdf_unreadable_or_locked)
    Problem.PdfLocked -> getString(R.string.problem_pdf_locked)
    Problem.PdfUnreadable -> getString(R.string.problem_pdf_unreadable)
    Problem.PdfTooBig -> getString(R.string.problem_pdf_too_big)
    Problem.ImportFailed -> getString(R.string.problem_import_failed)
    is Problem.Raw -> p.message
}

fun Context.text(s: ImportStep): String = when (s) {
    ImportStep.Preparing -> getString(R.string.progress_preparing)
    ImportStep.Download -> getString(R.string.progress_download)
    is ImportStep.DownloadPercent -> getString(R.string.progress_download_percent, "${s.percent}")
    is ImportStep.DownloadMb -> getString(R.string.progress_download_mb, "${s.mb}")
    ImportStep.Stations -> getString(R.string.progress_stations)
    ImportStep.Trains -> getString(R.string.progress_trains)
    ImportStep.Calendar -> getString(R.string.progress_calendar)
    ImportStep.Times -> getString(R.string.progress_times)
    is ImportStep.TimesRows -> getString(R.string.progress_times_rows, "${s.thousands}")
    ImportStep.Index -> getString(R.string.progress_index)
    ImportStep.Done -> getString(R.string.progress_done)
}

/** Étiquette du train mis en avant : « Départ dans 35 min », « En cours ». */
fun Context.text(h: TripHighlight): String = when (h) {
    is TripHighlight.Countdown ->
        if (h.minutes <= 0) getString(R.string.trip_leaving_now) else getString(R.string.trip_leaves_in, "${h.minutes}")
    TripHighlight.InProgress -> getString(R.string.trip_in_progress)
}

fun Context.text(a: RealtimeAge): String = when (a) {
    RealtimeAge.Never -> getString(R.string.realtime_never)
    is RealtimeAge.Today -> getString(R.string.realtime_at, a.time)
    is RealtimeAge.Earlier -> getString(R.string.realtime_on, a.day, a.time)
}

fun Context.text(k: DirtyHurryLink.Kind): String = when (k) {
    DirtyHurryLink.Kind.JOIN -> getString(R.string.ticket_itinerary_join)
    DirtyHurryLink.Kind.CONTINUE -> getString(R.string.ticket_itinerary_continue)
}

fun Context.text(s: DataSource): String = when (s) {
    DataSource.OPEN_DATA -> getString(R.string.source_open_data)
    DataSource.API -> getString(R.string.source_api)
}

fun Context.text(m: RealtimeMode): String = when (m) {
    RealtimeMode.AUTO -> getString(R.string.usage_auto)
    RealtimeMode.MANUAL -> getString(R.string.usage_manual)
}

/** Volume en Mo, sans l'unité : « 12,4 » ou « 12.4 ». */
fun Context.megabytes(bytes: Long): String = DayUsage.formatMb(bytes, textLocale)

/** Nom affiché pour un passager d'un groupe : son nom, sinon « Billet 2 ». */
fun Context.travellerLabel(t: Ticket, index: Int): String =
    travellerName(t) ?: getString(R.string.ticket_number, "${index + 1}")

/** Voiture et place du billet, à défaut sa classe : « Voiture 6 », « Place 652 ». */
fun Context.seatDetails(t: Ticket): List<String> = buildList {
    if (t.coach.isNotBlank()) add(getString(R.string.coach_value, t.coach))
    if (t.seat.isNotBlank()) add(getString(R.string.seat_value, t.seat))
    if (isEmpty() && t.travelClass.isNotBlank()) add(getString(R.string.class_value, t.travelClass))
}

/** Les textes d'un événement d'agenda. */
fun Context.calendarTexts(): CalendarTexts = object : CalendarTexts {
    override fun coach(coach: String) = getString(R.string.coach_value, coach)
    override fun seat(seat: String) = getString(R.string.seat_value, seat)
    override fun seats(seats: String) = getString(R.string.calendar_seats, seats)
    override val firstClass = getString(R.string.calendar_class_first)
    override val secondClass = getString(R.string.calendar_class_second)
    override fun otherClass(travelClass: String) = getString(R.string.class_value, travelClass)
    override fun passenger(name: String) = getString(R.string.calendar_passenger, name)
    override fun unnamedPassenger(number: Int) = getString(R.string.ticket_number, "$number")
    override fun reference(reference: String) = getString(R.string.calendar_reference, reference)
    override fun nextTrain(station: String, wait: Duration, train: String) =
        getString(R.string.calendar_connection_next, station, wait.pretty(), train)
    override fun nextTrainTimes(train: String, departure: String, station: String, arrival: String?) =
        if (arrival == null) getString(R.string.calendar_next_train_departure, train, departure, station)
        else getString(R.string.calendar_next_train_times, train, departure, station, arrival)
    override fun previousTrain(train: String, station: String, wait: Duration) =
        getString(R.string.calendar_connection_previous, train, station, wait.pretty())
    override val openInTchou = getString(R.string.calendar_open_in_tchou)
}

/**
 * Type de train d'un tableau de gare. Les noms de la SNCF (« TER », « Intercités de nuit »…) restent tels quels ;
 * seuls « Car », « Car TER » et « Navette » se traduisent (« Car » se lirait « voiture » en anglais).
 */
fun Context.modeLabel(mode: String): String = when (mode) {
    "Car" -> getString(R.string.mode_coach)
    "Car TER" -> getString(R.string.mode_ter_coach)
    "Navette" -> getString(R.string.mode_shuttle)
    else -> mode
}
