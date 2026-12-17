package fr.valtapp.stoppa

import fr.valtapp.stoppa.data.Schedule
import fr.valtapp.stoppa.engine.ScheduleEngine
import fr.valtapp.stoppa.engine.SiteRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class RulesTest {

    @Test
    fun hostExtraction() {
        assertEquals("youtube.com", SiteRules.hostFrom("https://www.YouTube.com/watch?v=1"))
        assertEquals("m.youtube.com", SiteRules.hostFrom("m.youtube.com"))
        assertEquals("tiktok.com", SiteRules.normalizeDomain("http://tiktok.com/@user"))
        assertEquals("example.co.uk", SiteRules.hostFrom("example.co.uk:8080/path"))
        assertNull(SiteRules.hostFrom("bonjour"))
        assertNull(SiteRules.hostFrom("1.2"))
        assertNull(SiteRules.hostFrom(""))
    }

    @Test
    fun domainMatching() {
        assertTrue(SiteRules.hostMatches("m.youtube.com", "youtube.com"))
        assertTrue(SiteRules.hostMatches("youtube.com", "https://www.youtube.com/"))
        assertFalse(SiteRules.hostMatches("notyoutube.com", "youtube.com"))
        assertTrue(SiteRules.isAdultHost("www.pornhub.com"))
        assertFalse(SiteRules.isAdultHost("wikipedia.org"))
    }

    @Test
    fun keywordMatching() {
        assertTrue(SiteRules.keywordInUrl("porn", "https://www.pornhub.com"))
        assertTrue(SiteRules.keywordInUrl("casino", "https://example.com/casino-en-ligne"))
        assertFalse(SiteRules.keywordInUrl("casino", "https://example.com/musee"))
        assertTrue(SiteRules.keywordInText("casino", "Meilleurs CASINOS en ligne"))
        assertFalse(SiteRules.keywordInText("sexe", "Un sextant et son analyse"))
        assertFalse(SiteRules.keywordInText("porn", "Pornographie"))
    }

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        val c = Calendar.getInstance()
        c.set(year, month - 1, day, hour, minute, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    @Test
    fun scheduleDayAndTime() {
        // 2026-12-17 est un jeudi (index 3).
        val thu = at(2026, 12, 17, 10, 0)
        val weekday9to18 = Schedule(name = "Bureau", profileId = 1, daysMask = 0x1F, startMinute = 9 * 60, endMinute = 18 * 60)
        assertTrue(ScheduleEngine.isActive(weekday9to18, thu, null))
        assertFalse(ScheduleEngine.isActive(weekday9to18, at(2026, 12, 17, 19, 0), null))
        assertFalse(ScheduleEngine.isActive(weekday9to18, at(2026, 12, 19, 10, 0), null)) // samedi

        val disabled = weekday9to18.copy(enabled = false)
        assertFalse(ScheduleEngine.isActive(disabled, thu, null))
    }

    @Test
    fun scheduleOvernight() {
        // Nuit : 22:00 -> 07:00, tous les jours.
        val night = Schedule(name = "Nuit", profileId = 1, daysMask = 0x7F, startMinute = 22 * 60, endMinute = 7 * 60)
        assertTrue(ScheduleEngine.isActive(night, at(2026, 12, 17, 23, 30), null))
        assertTrue(ScheduleEngine.isActive(night, at(2026, 12, 18, 6, 30), null))
        assertFalse(ScheduleEngine.isActive(night, at(2026, 12, 18, 12, 0), null))

        // Vendredi seulement, 22:00 -> 07:00 : actif vendredi soir et samedi matin.
        val fridayNight = night.copy(daysMask = 1 shl 4)
        assertTrue(ScheduleEngine.isActive(fridayNight, at(2026, 12, 18, 23, 0), null))
        assertTrue(ScheduleEngine.isActive(fridayNight, at(2026, 12, 19, 6, 0), null))
        assertFalse(ScheduleEngine.isActive(fridayNight, at(2026, 12, 19, 23, 0), null))
    }

    @Test
    fun scheduleDatesAndWifi() {
        val exam = Schedule(
            name = "Examens", profileId = 1, daysMask = 0x7F,
            startMinute = 0, endMinute = 0, dateStart = "2026-12-10", dateEnd = "2026-12-20"
        )
        assertTrue(ScheduleEngine.isActive(exam, at(2026, 12, 17, 14, 0), null))
        assertFalse(ScheduleEngine.isActive(exam, at(2026, 12, 21, 14, 0), null))
        assertFalse(ScheduleEngine.isActive(exam, at(2026, 12, 9, 14, 0), null))

        val atWork = Schedule(
            name = "Bureau", profileId = 1, daysMask = 0x7F, startMinute = 0, endMinute = 0,
            wifiMode = "only", wifiSsids = mutableListOf("BureauWiFi")
        )
        assertTrue(ScheduleEngine.isActive(atWork, at(2026, 12, 17, 10, 0), "BureauWiFi"))
        assertTrue(ScheduleEngine.isActive(atWork, at(2026, 12, 17, 10, 0), "bureauwifi"))
        assertFalse(ScheduleEngine.isActive(atWork, at(2026, 12, 17, 10, 0), "Maison"))
        assertFalse(ScheduleEngine.isActive(atWork, at(2026, 12, 17, 10, 0), null))

        val exceptHome = atWork.copy(wifiMode = "except", wifiSsids = mutableListOf("Maison"))
        assertFalse(ScheduleEngine.isActive(exceptHome, at(2026, 12, 17, 10, 0), "Maison"))
        assertTrue(ScheduleEngine.isActive(exceptHome, at(2026, 12, 17, 10, 0), "BureauWiFi"))
        assertTrue(ScheduleEngine.isActive(exceptHome, at(2026, 12, 17, 10, 0), null))
    }
}
