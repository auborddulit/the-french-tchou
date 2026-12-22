package io.github.auborddulit.tchou.data

import io.github.auborddulit.tchou.net.RtFetch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class DataUsageTest {

    private val day = LocalDate.of(2026, 12, 8)
    private val mb = DayUsage.MB

    @Test fun compteurDeLaJournee() {
        val u = DayUsage(day).add(day, 1_200_000, cellular = true).add(day, 800_000, cellular = true)
        assertEquals(2_000_000, u.mobileBytes)
        assertEquals(day, u.day)
    }

    @Test fun mobileEtWifiSepares() {
        val u = DayUsage(day).add(day, 3 * mb, cellular = true).add(day, 5 * mb, cellular = false)
        assertEquals(3 * mb, u.mobileBytes)
        assertEquals(5 * mb, u.wifiBytes)
    }

    @Test fun nouveauJourAZero() {
        val yesterday = DayUsage(day.minusDays(1), mobileBytes = 70 * mb, wifiBytes = 9 * mb, alerted = true)
        val u = yesterday.add(day, 1_000, cellular = true)
        assertEquals(DayUsage(day, mobileBytes = 1_000), u)
        assertEquals(DayUsage(day), yesterday.on(day))
    }

    @Test fun relectureDuCompteur() {
        val u = DayUsage(day, 12_345_678, 42, alerted = true)
        assertEquals(u, DayUsage.decode(u.encode(), day))
        assertEquals(DayUsage(day.plusDays(1)), DayUsage.decode(u.encode(), day.plusDays(1)))
        assertEquals(DayUsage(day), DayUsage.decode(null, day))
        assertEquals(DayUsage(day), DayUsage.decode("n'importe quoi", day))
    }

    @Test fun alerteUneFoisParJour() {
        val s = Settings(alertMb = 50)
        var u = DayUsage(day).add(day, 49 * mb, cellular = true)
        assertFalse(u.alertDue(s, day))
        u = u.add(day, 1 * mb, cellular = true)
        assertTrue(u.alertDue(s, day))
        u = u.copy(alerted = true)                    // fenêtre montrée
        u = u.add(day, 10 * mb, cellular = true)
        assertFalse(u.alertDue(s, day))
        // Le lendemain, de nouveau possible.
        assertTrue(u.on(day.plusDays(1)).add(day.plusDays(1), 50 * mb, cellular = true).alertDue(s, day.plusDays(1)))
    }

    @Test fun pasDAlerteEnWifi() {
        val u = DayUsage(day).add(day, 500 * mb, cellular = false)
        assertFalse(u.alertDue(Settings(alertMb = 50), day))
    }

    @Test fun pasDAlerteSansInterrupteurNiEnManuel() {
        val u = DayUsage(day, mobileBytes = 80 * mb)
        assertFalse(u.alertDue(Settings(mobileAlert = false), day))
        assertFalse(u.alertDue(Settings(realtimeMode = RealtimeMode.MANUAL), day))
        assertFalse(u.alertDue(Settings(), day.plusDays(1)))
        assertTrue(u.alertDue(Settings(), day))
    }

    @Test fun seuilSaisi() {
        assertEquals(50, Settings.parseAlertMb("50"))
        assertEquals(1, Settings.parseAlertMb(" 1 "))
        assertEquals(9999, Settings.parseAlertMb("9999"))
        assertNull(Settings.parseAlertMb(""))
        assertNull(Settings.parseAlertMb("0"))
        assertNull(Settings.parseAlertMb("10000"))
        assertNull(Settings.parseAlertMb("-3"))
        assertNull(Settings.parseAlertMb("12,5"))
        assertEquals(50, Settings().alertMb)
    }

    @Test fun seuilEnregistreSeulementSiValideEtChange() {
        assertEquals(80, Settings.alertMbToSave("80", saved = 50))
        assertNull(Settings.alertMbToSave("50", saved = 50))
        assertNull(Settings.alertMbToSave("", saved = 50))
        assertNull(Settings.alertMbToSave("0", saved = 50))
        assertNull(Settings.alertMbToSave("10000", saved = 50))
    }

    @Test fun manuelSansAppuiHorsLigne() {
        val manual = Settings(realtimeMode = RealtimeMode.MANUAL)
        assertEquals(RtFetch.OFFLINE, manual.realtimeFetch(asked = false))
        assertEquals(RtFetch.NOW, manual.realtimeFetch(asked = true))
        assertEquals(RtFetch.AUTO, Settings().realtimeFetch(asked = false))
        assertEquals(RealtimeMode.AUTO, Settings().realtimeMode)
    }

    @Test fun volumeAffiche() {
        assertEquals("12,4", DayUsage.formatMb(12_400_000, Locale.FRANCE))
        assertEquals("0,0", DayUsage.formatMb(0, Locale.FRANCE))
        assertEquals("12.4", DayUsage.formatMb(12_400_000, Locale.UK))
    }

    @Test fun heureDuTempsReel() {
        val now = day.atTime(15, 40)
        assertEquals(RealtimeAge.Today("15:12"), RealtimeAge.of(day.atTime(15, 12), now))
        assertEquals(RealtimeAge.Earlier("07/12", "23:50"), RealtimeAge.of(day.minusDays(1).atTime(23, 50), now))
        assertEquals(RealtimeAge.Never, RealtimeAge.of(null, now))
    }
}
