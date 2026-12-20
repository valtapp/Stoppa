package fr.valtapp.stoppa.engine

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import fr.valtapp.stoppa.data.Formatters
import java.util.Calendar

/**
 * Temps d'écran par appli à partir de l'accès à l'usage Android.
 * Toutes les mesures (statistiques, limites, appli au premier plan) viennent
 * du même calcul ([UsageAnalyzer]) pour que ce qui est affiché soit exactement
 * ce qui est appliqué.
 */
object UsageTracker {

    data class AppUsage(val pkg: String, val ms: Long)

    data class DayTotal(val dayStart: Long, val ms: Long)

    /** Heures lues avant minuit pour retrouver une session commencée la veille. */
    private const val LOOKBACK_MS = 6L * 3600_000L
    private const val CACHE_MS = 1000L

    private var cacheDay = -1L
    private var cacheAt = 0L
    private var cache: UsageAnalyzer.DayResult? = null

    /**
     * Analyse de la journée en cours : temps total et ouvertures par appli,
     * appli au premier plan. Résultat mis en cache 1 s.
     */
    @Synchronized
    fun dayStats(ctx: Context, now: Long = System.currentTimeMillis()): UsageAnalyzer.DayResult {
        val start = Formatters.startOfDay(now)
        val cached = cache
        if (cached != null && cacheDay == start && now >= cacheAt && now - cacheAt < CACHE_MS) return cached
        val usm = ctx.getSystemService(UsageStatsManager::class.java) ?: return emptyResult()
        val events: UsageEvents = try {
            usm.queryEvents(maxOf(0L, start - LOOKBACK_MS), now)
        } catch (e: Exception) {
            return emptyResult()
        }
        val analyzer = UsageAnalyzer(start)
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            analyzer.onEvent(event.timeStamp, event.eventType, event.packageName)
        }
        val result = analyzer.finish(now)
        cacheDay = start
        cacheAt = now
        cache = result
        return result
    }

    private fun emptyResult(): UsageAnalyzer.DayResult =
        UsageAnalyzer.DayResult(emptyMap(), emptyMap(), null, 0L, false)

    /** Temps d'utilisation aujourd'hui, par appli. */
    fun todayUsage(ctx: Context): Map<String, Long> = dayStats(ctx).totals

    fun todayUsageMs(ctx: Context, pkg: String): Long = dayStats(ctx).totals[pkg] ?: 0L

    /** Temps total du jour, temps d'affilé en cours et nombre d'ouvertures du jour pour une appli. */
    fun todayAppStats(ctx: Context, pkg: String, now: Long = System.currentTimeMillis()): UsageAnalyzer.Stats =
        dayStats(ctx, now).statsFor(pkg, now)

    /** Appli au premier plan d'après l'usage, ou null si l'écran est éteint ou verrouillé. */
    fun foregroundPkg(ctx: Context, now: Long = System.currentTimeMillis()): String? {
        val d = dayStats(ctx, now)
        return if (d.foregroundPaused) null else d.foregroundPkg
    }

    /** Applis système, lanceur et Stoppa : exclus du temps d'écran affiché. */
    fun isExcludedFromTotal(ctx: Context, pkg: String): Boolean {
        return pkg == ctx.packageName || pkg == "android" || pkg == "com.android.systemui" ||
            pkg.contains("launcher", true) || pkg.contains("inputmethod", true)
    }

    /** Temps d'écran du jour hors applis système, lanceur et Stoppa. */
    fun todayVisibleTotal(ctx: Context, now: Long = System.currentTimeMillis()): Long {
        return dayStats(ctx, now).totals.entries
            .filter { !isExcludedFromTotal(ctx, it.key) && it.value >= 1000L }
            .sumOf { it.value }
    }

    /** Totaux des [days] derniers jours (du plus ancien au plus récent), calculés depuis les événements d'usage. */
    fun dailyTotals(ctx: Context, days: Int = 7): List<DayTotal> {
        val usm = ctx.getSystemService(UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance()
        cal.timeInMillis = Formatters.startOfDay(now)
        cal.add(Calendar.DAY_OF_YEAR, -(days - 1))
        val from = cal.timeInMillis

        val result = LinkedHashMap<Long, Long>()
        cal.timeInMillis = from
        for (i in 0 until days) {
            result[cal.timeInMillis] = 0L
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        val lastDay = Formatters.startOfDay(now)
        if (usm == null) return result.map { DayTotal(it.key, it.value) }

        fun addInterval(pkg: String, startTs: Long, endTs: Long) {
            if (isExcludedFromTotal(ctx, pkg)) return
            var a = startTs
            while (a < endTs) {
                val day = Formatters.startOfDay(a)
                val c = Calendar.getInstance()
                c.timeInMillis = day
                c.add(Calendar.DAY_OF_YEAR, 1)
                val dayEnd = c.timeInMillis
                val segEnd = minOf(endTs, dayEnd)
                if (day >= from && day <= lastDay) {
                    result[day] = (result[day] ?: 0L) + (segEnd - a).coerceAtLeast(0)
                }
                a = segEnd
            }
        }

        val events: UsageEvents = try {
            usm.queryEvents(from, now)
        } catch (e: Exception) {
            return result.map { DayTotal(it.key, it.value) }
        }
        val event = UsageEvents.Event()
        var currentPkg: String? = null
        var currentStart = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (currentPkg != null && currentPkg != pkg) {
                        addInterval(currentPkg, currentStart, event.timeStamp)
                    }
                    if (currentPkg != pkg) {
                        currentPkg = pkg
                        currentStart = event.timeStamp
                    }
                }
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> {
                    if (currentPkg == pkg) {
                        addInterval(pkg, currentStart, event.timeStamp)
                        currentPkg = null
                    }
                }
            }
        }
        if (currentPkg != null) addInterval(currentPkg, currentStart, now)
        return result.map { DayTotal(it.key, it.value.coerceAtLeast(0)) }
    }

    /** Lance une requête de comptage simple pour rafraîchir le cache système. */
    fun peek(ctx: Context) {
        try {
            ctx.getSystemService(UsageStatsManager::class.java)
                ?.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, System.currentTimeMillis() - 60000, System.currentTimeMillis())
        } catch (_: Exception) {
        }
    }
}
