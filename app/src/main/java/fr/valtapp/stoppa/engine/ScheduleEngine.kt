package fr.valtapp.stoppa.engine

import fr.valtapp.stoppa.data.Formatters
import fr.valtapp.stoppa.data.Schedule
import java.util.Calendar

object ScheduleEngine {
    private val shortDays = listOf("Lun", "Mar", "Mer", "Jeu", "Ven", "Sam", "Dim")

    /** Index 0 = lundi ... 6 = dimanche pour l'instant donné. */
    private fun dayIndex(now: Long): Int {
        val cal = Calendar.getInstance()
        cal.timeInMillis = now
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 0
            Calendar.TUESDAY -> 1
            Calendar.WEDNESDAY -> 2
            Calendar.THURSDAY -> 3
            Calendar.FRIDAY -> 4
            Calendar.SATURDAY -> 5
            else -> 6
        }
    }

    fun dayEnabled(mask: Int, index: Int): Boolean = (mask and (1 shl index)) != 0

    fun isActive(s: Schedule, now: Long, ssid: String?): Boolean {
        if (!s.enabled) return false

        // Période de dates précises (examen, vacances…)
        val today = Formatters.dateKey(now)
        if (!s.dateStart.isNullOrEmpty() && today < s.dateStart) return false
        if (!s.dateEnd.isNullOrEmpty() && today > s.dateEnd) return false

        // Condition de réseau Wi-Fi
        when (s.wifiMode) {
            "only" -> if (ssid == null || s.wifiSsids.none { it.equals(ssid, ignoreCase = true) }) return false
            "except" -> if (ssid != null && s.wifiSsids.any { it.equals(ssid, ignoreCase = true) }) return false
        }

        val cal = Calendar.getInstance()
        cal.timeInMillis = now
        val minute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val todayIdx = dayIndex(now)
        val todayOn = dayEnabled(s.daysMask, todayIdx)

        if (s.startMinute == s.endMinute) {
            // Toute la journée (ou période de dates entière si les 7 jours sont cochés)
            return todayOn
        }
        return if (s.startMinute < s.endMinute) {
            todayOn && minute >= s.startMinute && minute < s.endMinute
        } else {
            // Passage de minuit : le début compte pour le jour coché, la fin pour le jour suivant
            (todayOn && minute >= s.startMinute) ||
                (dayEnabled(s.daysMask, (todayIdx + 6) % 7) && minute < s.endMinute)
        }
    }

    fun daysLabel(mask: Int): String {
        if (mask and 0x7F == 0x7F) return "Tous les jours"
        if (mask == 0x1F) return "Lun au ven"
        if (mask == 0x60) return "Week-end"
        val parts = ArrayList<String>()
        for (i in 0..6) if (dayEnabled(mask, i)) parts.add(shortDays[i])
        return if (parts.isEmpty()) "Aucun jour" else parts.joinToString(", ")
    }

    fun describe(s: Schedule, profileName: String, now: Long = System.currentTimeMillis()): String {
        val sb = StringBuilder()
        sb.append(profileName)
        sb.append(" · ")
        if (s.startMinute == s.endMinute) {
            if (s.daysMask and 0x7F == 0x7F && (!s.dateStart.isNullOrEmpty() || !s.dateEnd.isNullOrEmpty())) {
                sb.append("En continu")
            } else {
                sb.append("Toute la journée")
            }
        } else {
            sb.append("${Formatters.timeHm(s.startMinute)} – ${Formatters.timeHm(s.endMinute)}")
        }
        sb.append(" · ")
        if (!s.dateStart.isNullOrEmpty() || !s.dateEnd.isNullOrEmpty()) {
            sb.append("du ${Formatters.dateFr(s.dateStart).ifEmpty { "…" }} au ${Formatters.dateFr(s.dateEnd).ifEmpty { "…" }}")
        } else {
            sb.append(daysLabel(s.daysMask))
        }
        when (s.wifiMode) {
            "only" -> sb.append(" · Wi-Fi : ${s.wifiSsids.joinToString(", ").ifEmpty { "aucun réseau choisi" }}")
            "except" -> sb.append(" · sauf Wi-Fi : ${s.wifiSsids.joinToString(", ").ifEmpty { "aucun" }}")
        }
        return sb.toString()
    }
}
