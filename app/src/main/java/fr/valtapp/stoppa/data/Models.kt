package fr.valtapp.stoppa.data

/** Profil de blocage : un ensemble d'applis, de sites et de mots-clés. */
data class Profile(
    val id: Long = 0,
    val name: String,
    val icon: String = "shield",
    val blockedApps: MutableSet<String> = mutableSetOf(),
    /** "blacklist" : les sites de [sites] sont bloqués. "whitelist" : seuls les sites de [sites] sont autorisés. */
    val siteMode: String = "blacklist",
    val sites: MutableList<String> = mutableListOf(),
    val keywords: MutableList<String> = mutableListOf(),
    val adultFilter: Boolean = false
)

/** Planning de blocage automatique. */
data class Schedule(
    val id: Long = 0,
    val name: String,
    val profileId: Long,
    val enabled: Boolean = true,
    /** bit 0 = lundi ... bit 6 = dimanche */
    val daysMask: Int = 0x7F,
    val startMinute: Int = 0,
    val endMinute: Int = 0,
    /** Format AAAA-MM-JJ, inclus. null = pas de limite. */
    val dateStart: String? = null,
    val dateEnd: String? = null,
    /** "any" : partout, "only" : seulement sur les Wi-Fi listés, "except" : sauf sur les Wi-Fi listés */
    val wifiMode: String = "any",
    val wifiSsids: MutableList<String> = mutableListOf()
)

data class BlockEvent(
    val ts: Long,
    val pkg: String,
    val label: String,
    val kind: String
)

data class TopBlocked(val label: String, val count: Int)

/** Limites d'écran d'une appli : par jour, d'affilé et en nombre d'ouvertures. 0 = pas de limite. */
data class AppLimits(
    val minutes: Int = 0,
    val streakMinutes: Int = 0,
    val opens: Int = 0
) {
    val hasAny: Boolean get() = minutes > 0 || streakMinutes > 0 || opens > 0
}
