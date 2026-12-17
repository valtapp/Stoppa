package fr.valtapp.stoppa.engine

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import fr.valtapp.stoppa.data.Formatters
import java.util.Calendar

/** Temps d'écran par appli à partir de l'accès à l'usage Android. */
object UsageTracker {

    data class AppUsage(val pkg: String, val ms: Long)

    data class DayTotal(val dayStart: Long, val ms: Long)

    /** Temps d'utilisation aujourd'hui, par appli. */
    fun todayUsage(ctx: Context): Map<String, Long> {
        val usm = ctx.getSystemService(UsageStatsManager::class.java) ?: return emptyMap()
        val now = System.currentTimeMillis()
        val start = Formatters.startOfDay(now)
        val events: UsageEvents = try {
            usm.queryEvents(start, now)
        } catch (e: Exception) {
            return emptyMap()
        }
        val totals = HashMap<String, Long>()
        val event = UsageEvents.Event()
        var currentPkg: String? = null
        var currentStart = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val type = event.eventType
            val pkg = event.packageName ?: continue
            when (type) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (currentPkg != null && currentPkg != pkg) {
                        totals[currentPkg] = (totals[currentPkg] ?: 0L) + (event.timeStamp - currentStart).coerceAtLeast(0)
                    }
                    if (currentPkg != pkg) {
                        currentPkg = pkg
                        currentStart = event.timeStamp
                    }
                }
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> {
                    if (currentPkg == pkg) {
                        totals[pkg] = (totals[pkg] ?: 0L) + (event.timeStamp - currentStart).coerceAtLeast(0)
                        currentPkg = null
                    }
                }
            }
        }
        if (currentPkg != null) {
            totals[currentPkg] = (totals[currentPkg] ?: 0L) + (now - currentStart).coerceAtLeast(0)
        }
        return totals
    }

    fun todayUsageMs(ctx: Context, pkg: String): Long = todayUsage(ctx)[pkg] ?: 0L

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

        fun addInterval(startTs: Long, endTs: Long) {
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
                        addInterval(currentStart, event.timeStamp)
                    }
                    if (currentPkg != pkg) {
                        currentPkg = pkg
                        currentStart = event.timeStamp
                    }
                }
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> {
                    if (currentPkg == pkg) {
                        addInterval(currentStart, event.timeStamp)
                        currentPkg = null
                    }
                }
            }
        }
        if (currentPkg != null) addInterval(currentStart, now)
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
