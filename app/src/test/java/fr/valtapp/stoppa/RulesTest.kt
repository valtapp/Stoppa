package fr.valtapp.stoppa

import fr.valtapp.stoppa.data.Schedule
import fr.valtapp.stoppa.engine.ScheduleEngine
import fr.valtapp.stoppa.engine.SiteRules
import fr.valtapp.stoppa.engine.UsageAnalyzer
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

    @Test
    fun usageOpensStreakAndTotal() {
        val a = UsageAnalyzer(0L)
        a.onEvent(1_000, UsageAnalyzer.RESUMED, "com.launcher")
        a.onEvent(2_000, UsageAnalyzer.PAUSED, "com.launcher")
        // 1re ouverture de l'appli.
        a.onEvent(10_000, UsageAnalyzer.RESUMED, "com.app")
        // Changement d'écran interne (pause < 2 s) : même session d'affilé, pas une nouvelle ouverture.
        a.onEvent(20_000, UsageAnalyzer.PAUSED, "com.app")
        a.onEvent(20_300, UsageAnalyzer.RESUMED, "com.app")
        a.onEvent(50_000, UsageAnalyzer.PAUSED, "com.app")
        // Retour à l'accueil, puis 2e ouverture de l'appli.
        a.onEvent(50_100, UsageAnalyzer.RESUMED, "com.launcher")
        a.onEvent(100_000, UsageAnalyzer.RESUMED, "com.app")
        val day = a.finish(160_000)
        val s = day.statsFor("com.app", 160_000)
        assertEquals(2, s.opens)
        assertEquals(60_000L, s.streakMs)
        assertEquals(100_000L, s.totalMs)
        // L'appli au premier plan est bien celle en cours.
        assertEquals("com.app", day.foregroundPkg)
        assertFalse(day.foregroundPaused)
        // Les autres applis gardent leurs propres compteurs (le lanceur a été ouvert 2 fois).
        assertEquals(2, day.opens["com.launcher"])
    }

    @Test
    fun usageStreakResetsWhenLeavingOrLocking() {
        // Appli quittée : le temps d'affilé retombe à zéro.
        val a = UsageAnalyzer(0L)
        a.onEvent(1_000, UsageAnalyzer.RESUMED, "com.app")
        a.onEvent(9_000, UsageAnalyzer.PAUSED, "com.app")
        a.onEvent(9_100, UsageAnalyzer.RESUMED, "com.launcher")
        val dayA = a.finish(20_000)
        val left = dayA.statsFor("com.app", 20_000)
        assertEquals(0L, left.streakMs)
        assertEquals(8_000L, left.totalMs)
        assertEquals(1, left.opens)
        assertEquals("com.launcher", dayA.foregroundPkg)

        // Écran verrouillé : la session en cours se termine.
        val b = UsageAnalyzer(0L)
        b.onEvent(1_000, UsageAnalyzer.RESUMED, "com.app")
        b.onEvent(5_000, UsageAnalyzer.SCREEN_OFF, null)
        val dayB = b.finish(20_000)
        val locked = dayB.statsFor("com.app", 20_000)
        assertEquals(0L, locked.streakMs)
        assertEquals(4_000L, locked.totalMs)
        assertEquals(1, locked.opens)
        assertNull(dayB.foregroundPkg)

        // Appli mise en pause sans retour : pas de temps d'affilé en cours.
        val c = UsageAnalyzer(0L)
        c.onEvent(1_000, UsageAnalyzer.RESUMED, "com.app")
        c.onEvent(9_000, UsageAnalyzer.PAUSED, "com.app")
        val dayC = c.finish(20_000)
        val paused = dayC.statsFor("com.app", 20_000)
        assertEquals(0L, paused.streakMs)
        assertEquals(8_000L, paused.totalMs)
        assertEquals(1, paused.opens)
        assertTrue(dayC.foregroundPaused)
    }

    @Test
    fun usageLongResumeAfterPauseIsNewOpening() {
        val a = UsageAnalyzer(0L)
        a.onEvent(1_000, UsageAnalyzer.RESUMED, "com.app")
        a.onEvent(10_000, UsageAnalyzer.PAUSED, "com.app")
        // Reprise de la même appli plus de 2 s après, sans autre appli tracée (écran rallumé).
        a.onEvent(30_000, UsageAnalyzer.RESUMED, "com.app")
        val s = a.finish(35_000).statsFor("com.app", 35_000)
        assertEquals(2, s.opens)
        assertEquals(5_000L, s.streakMs)
        assertEquals(14_000L, s.totalMs)
    }

    @Test
    fun usageMidnightCountsOnlyTimeAfterMidnight() {
        val day = 1_000_000L
        val a = UsageAnalyzer(day)
        // Session commencée 10 min avant minuit et toujours active à minuit.
        a.onEvent(day - 600_000, UsageAnalyzer.RESUMED, "com.other")
        a.onEvent(day + 120_000, UsageAnalyzer.PAUSED, "com.other")
        a.onEvent(day + 120_500, UsageAnalyzer.RESUMED, "com.app")
        a.onEvent(day + 300_000, UsageAnalyzer.PAUSED, "com.app")
        a.onEvent(day + 300_500, UsageAnalyzer.RESUMED, "com.other")
        val d = a.finish(day + 400_000)
        // 2 min après minuit, puis 1 min 39,5 s en fin de journée ; la session d'avant minuit ne compte pas.
        assertEquals(219_500L, d.totals["com.other"])
        // La session d'avant minuit n'est pas une ouverture du jour.
        assertEquals(1, d.opens["com.other"])
        assertEquals("com.other", d.foregroundPkg)
        assertEquals(99_500L, d.statsFor("com.other", day + 400_000).streakMs)
        // L'appli ouverte dans la journée est comptée normalement.
        assertEquals(179_500L, d.totals["com.app"])
        assertEquals(1, d.opens["com.app"])
        assertEquals(0L, d.statsFor("com.app", day + 400_000).streakMs)
    }
}
