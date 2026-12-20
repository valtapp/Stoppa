package fr.valtapp.stoppa.engine

/**
 * Analyse des événements d'usage Android d'une journée, pour toutes les applis :
 * temps total par appli, temps d'affilé en cours, nombre d'ouvertures du jour
 * et appli actuellement au premier plan.
 * Fonctions pures (sans dépendance Android) pour être testées sur JVM.
 *
 * [dayStart] est le début de la journée (minuit). Les événements antérieurs à
 * [dayStart] servent seulement à retrouver une session commencée la veille :
 * seule la partie après minuit compte, et elle n'ajoute pas d'ouverture.
 */
class UsageAnalyzer(private val dayStart: Long = 0L) {

    data class Stats(val totalMs: Long, val streakMs: Long, val opens: Int)

    /** Résultat d'une journée : totaux et ouvertures par appli, et appli au premier plan. */
    class DayResult(
        val totals: Map<String, Long>,
        val opens: Map<String, Int>,
        val foregroundPkg: String?,
        val foregroundStart: Long,
        val foregroundPaused: Boolean
    ) {
        /** Temps total du jour, temps d'affilé en cours et ouvertures du jour pour [pkg]. */
        fun statsFor(pkg: String, now: Long): Stats {
            val streak = if (foregroundPkg == pkg && !foregroundPaused) (now - foregroundStart).coerceAtLeast(0) else 0L
            return Stats(totals[pkg] ?: 0L, streak, opens[pkg] ?: 0)
        }
    }

    private val totals = HashMap<String, Long>()
    private val opens = HashMap<String, Int>()
    private var currentPkg: String? = null
    private var currentStart = 0L
    private var pausedAt: Long? = null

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
        // Une session déjà en cours à minuit n'est pas une ouverture du jour.
        if (ts >= dayStart) opens[p] = (opens[p] ?: 0) + 1
    }

    private fun addTime(p: String, from: Long, to: Long) {
        val a = maxOf(from, dayStart)
        if (to > a) totals[p] = (totals[p] ?: 0L) + (to - a)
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
        addTime(p, currentStart, end)
        currentPkg = null
        currentStart = 0L
        pausedAt = null
    }

    /** Instantané à l'instant [now], sans modifier l'analyse : on peut l'appeler plusieurs fois. */
    fun finish(now: Long): DayResult {
        val totalsCopy = HashMap(totals)
        val p = currentPkg
        var fgStart = 0L
        var fgPaused = false
        if (p != null) {
            fgStart = currentStart
            val pause = pausedAt
            if (pause == null) {
                val a = maxOf(currentStart, dayStart)
                if (now > a) totalsCopy[p] = (totalsCopy[p] ?: 0L) + (now - a)
            } else {
                fgPaused = true
                val a = maxOf(currentStart, dayStart)
                if (pause > a) totalsCopy[p] = (totalsCopy[p] ?: 0L) + (pause - a)
            }
        }
        return DayResult(totalsCopy, HashMap(opens), p, fgStart, fgPaused)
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
