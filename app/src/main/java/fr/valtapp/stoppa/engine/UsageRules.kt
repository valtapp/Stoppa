package fr.valtapp.stoppa.engine

/**
 * Analyse des événements d'usage Android pour une appli : temps total du jour,
 * temps d'affilé en cours et nombre d'ouvertures du jour.
 * Fonctions pures (sans dépendance Android) pour être testées sur JVM.
 */
class UsageAnalyzer(private val pkg: String) {

    data class Stats(val totalMs: Long, val streakMs: Long, val opens: Int)

    private var currentPkg: String? = null
    private var currentStart = 0L
    private var pausedAt: Long? = null
    private var totalMs = 0L
    private var opens = 0

    fun onEvent(ts: Long, type: Int, eventPkg: String?) {
        when (type) {
            RESUMED -> {
                val p = eventPkg ?: return
                when {
                    currentPkg == null -> startSession(p, ts)
                    p != currentPkg -> {
                        closeCurrent(ts)
                        startSession(p, ts)
                    }
                    else -> {
                        // Même appli relancée juste après une pause : simple changement d'écran interne.
                        val pause = pausedAt
                        if (pause != null && ts - pause > BRIEF_GAP_MS) {
                            closeCurrent(ts)
                            startSession(p, ts)
                        } else {
                            pausedAt = null
                        }
                    }
                }
            }
            PAUSED, STOPPED -> {
                if (eventPkg != null && eventPkg == currentPkg && pausedAt == null) pausedAt = ts
            }
            SCREEN_OFF, KEYGUARD_SHOWN -> closeCurrent(pausedAt ?: ts)
        }
    }

    private fun startSession(p: String, ts: Long) {
        currentPkg = p
        currentStart = ts
        pausedAt = null
        if (p == pkg) opens++
    }

    private fun closeCurrent(endTs: Long) {
        val p = currentPkg ?: return
        // Le temps d'utilisation s'arrête à la pause réelle, pas au lancement de l'appli suivante.
        val pause = pausedAt
        val end = when {
            pause == null -> endTs
            pause < currentStart -> currentStart
            pause > endTs -> endTs
            else -> pause
        }
        if (p == pkg) totalMs += (end - currentStart).coerceAtLeast(0)
        currentPkg = null
        currentStart = 0L
        pausedAt = null
    }

    fun finish(now: Long): Stats {
        var streak = 0L
        if (currentPkg == pkg) {
            val pause = pausedAt
            if (pause == null) {
                val d = (now - currentStart).coerceAtLeast(0)
                totalMs += d
                streak = d
            } else {
                totalMs += (pause - currentStart).coerceAtLeast(0)
            }
        }
        return Stats(totalMs, streak, opens)
    }

    companion object {
        /** Une pause plus courte est considérée comme un changement d'écran dans la même appli. */
        const val BRIEF_GAP_MS = 2_000L

        // Valeurs de android.app.usage.UsageEvents.Event.
        const val RESUMED = 1
        const val PAUSED = 2
        const val STOPPED = 23
        const val SCREEN_OFF = 16
        const val KEYGUARD_SHOWN = 17
    }
}
