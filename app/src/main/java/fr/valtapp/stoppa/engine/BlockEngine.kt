package fr.valtapp.stoppa.engine

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import fr.valtapp.stoppa.data.Profile
import fr.valtapp.stoppa.data.StoppaStore
import fr.valtapp.stoppa.util.AppLabels
import java.util.concurrent.ConcurrentHashMap

/**
 * Cœur du blocage : décide si une application (ou une page de navigateur) doit être bloquée,
 * selon la session en cours, les plannings actifs, les profils et les limites d'écran.
 */
object BlockEngine {

    data class PageInfo(val url: String?, val title: String)

    data class Decision(
        val blocked: Boolean,
        val title: String = "",
        val reason: String = "",
        val profileName: String = "",
        val strict: Boolean = false,
        val strictRemainingMs: Long = 0
    )

    private val browserCache = ConcurrentHashMap<String, Boolean>()

    private val strictTargets = setOf(
        "com.android.settings",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.samsung.android.packageinstaller",
        "com.miui.packageinstaller",
        "com.android.settings.intelligence"
    )

    private val alwaysAllowed = setOf(
        "android",
        "com.android.systemui",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.incallui",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.samsung.android.incallui",
        "com.android.localtransport",
        "com.android.providers.downloads.ui"
    )

    fun isStrictTarget(pkg: String): Boolean = pkg in strictTargets

    /** Fenêtres qui ne sont pas des applis : barre d'état, clavier, Stoppa lui-même. */
    fun isSystemWindow(ctx: Context, pkg: String): Boolean {
        if (pkg == ctx.packageName || pkg == "android" || pkg == "com.android.systemui") return true
        return try {
            val imm = ctx.getSystemService(InputMethodManager::class.java)
            imm.enabledInputMethodList.any { it.packageName == pkg }
        } catch (_: Exception) {
            false
        }
    }

    fun isNeverBlocked(ctx: Context, pkg: String): Boolean {
        if (pkg == ctx.packageName) return true
        if (pkg in alwaysAllowed) return true
        // Lanceur (écran d'accueil)
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val homePkgs = ctx.packageManager.queryIntentActivities(home, PackageManager.MATCH_DEFAULT_ONLY)
        if (homePkgs.any { it.activityInfo.packageName == pkg }) return true
        // Claviers
        return try {
            val imm = ctx.getSystemService(InputMethodManager::class.java)
            val enabled = imm.enabledInputMethodList
            if (enabled.any { it.packageName == pkg }) return true
            val defaultIm = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            defaultIm != null && defaultIm.startsWith("$pkg/")
        } catch (e: Exception) {
            false
        }
    }

    fun isBrowser(ctx: Context, pkg: String): Boolean {
        browserCache[pkg]?.let { return it }
        var result = false
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("http://example.com"))
            val list = ctx.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            result = list.any { it.activityInfo.packageName == pkg }
        } catch (_: Exception) {
        }
        if (!result) {
            result = pkg.contains("browser", true) || pkg.contains("chrome", true) ||
                pkg.contains("firefox", true) || pkg.contains("opera", true) || pkg.contains("brave", true)
        }
        browserCache[pkg] = result
        return result
    }

    /** Profils actuellement appliqués (session manuelle + plannings actifs). */
    fun activeProfiles(ctx: Context, now: Long = System.currentTimeMillis()): List<Profile> {
        val store = StoppaStore.get(ctx)
        val profiles = store.getProfiles().associateBy { it.id }
        val active = LinkedHashMap<Long, Profile>()

        val session = Prefs.session(ctx)
        if (session.isActive && now < session.endAt) {
            profiles[session.profileId]?.let { active[it.id] = it }
        }
        val ssid by lazy { WifiHelper.currentSsid(ctx) }
        for (s in store.getSchedules()) {
            if (ScheduleEngine.isActive(s, now, ssid)) {
                profiles[s.profileId]?.let { active.putIfAbsent(it.id, it) }
            }
        }
        return active.values.toList()
    }

    fun evaluate(
        ctx: Context,
        pkg: String,
        page: PageInfo? = null,
        now: Long = System.currentTimeMillis()
    ): Decision {
        Prefs.clearExpired(ctx)
        if (pkg == ctx.packageName) return Decision(false)
        if (isNeverBlocked(ctx, pkg)) return Decision(false)

        val session = Prefs.session(ctx)
        val strictActive = session.isStrict && now < session.endAt

        if (strictActive && isStrictTarget(pkg)) {
            return Decision(
                blocked = true,
                title = AppLabels.label(ctx, pkg),
                reason = "Le mode strict est actif. Les réglages sont verrouillés jusqu'à la fin.",
                profileName = profileNameOf(ctx, session.profileId),
                strict = true,
                strictRemainingMs = session.remainingMs
            )
        }

        val profiles = activeProfiles(ctx, now)
        val label = AppLabels.label(ctx, pkg)

        // 1. Applis bloquées par un profil actif
        for (p in profiles) {
            if (pkg in p.blockedApps) {
                return Decision(
                    blocked = true,
                    title = label,
                    reason = "Cette application est bloquée par le profil « ${p.name} ».",
                    profileName = p.name,
                    strict = strictActive,
                    strictRemainingMs = if (strictActive) session.remainingMs else 0
                )
            }
        }

        // 2. Sites, mots-clés et contenu adulte dans un navigateur
        if (page != null && isBrowser(ctx, pkg)) {
            val siteDecision = evaluatePage(page, profiles)
            if (siteDecision != null) {
                return Decision(
                    blocked = true,
                    title = siteDecision.first,
                    reason = siteDecision.second,
                    profileName = siteDecision.third.name,
                    strict = strictActive,
                    strictRemainingMs = if (strictActive) session.remainingMs else 0
                )
            }
        }

        // 3. Limites d'écran : temps du jour, nombre d'ouvertures, temps d'affilé
        val limits = StoppaStore.get(ctx).getLimits()[pkg]
        if (limits != null && limits.hasAny && PermissionsUsage.hasUsageAccess(ctx)) {
            val stats = UsageTracker.todayAppStats(ctx, pkg, now)
            if (limits.minutes > 0 && stats.totalMs >= limits.minutes * 60_000L) {
                return Decision(
                    blocked = true,
                    title = label,
                    reason = "Limite du jour atteinte (${limits.minutes} min). Revenez demain.",
                    profileName = "Limite quotidienne",
                    strict = false
                )
            }
            if (limits.opens > 0 && stats.opens > limits.opens) {
                return Decision(
                    blocked = true,
                    title = label,
                    reason = "Nombre d'ouvertures du jour atteint (${limits.opens}). Revenez demain.",
                    profileName = "Limite d'ouvertures",
                    strict = false
                )
            }
            if (limits.streakMinutes > 0 && stats.streakMs >= limits.streakMinutes * 60_000L) {
                return Decision(
                    blocked = true,
                    title = label,
                    reason = "Temps d'affilé atteint (${limits.streakMinutes} min). Retournez à l'accueil : le compteur repart à zéro.",
                    profileName = "Temps d'affilé",
                    strict = false
                )
            }
        }

        return Decision(false)
    }

    /** Retourne (titre, raison, profil) si la page doit être bloquée. */
    private fun evaluatePage(page: PageInfo, profiles: List<Profile>): Triple<String, String, Profile>? {
        if (profiles.isEmpty()) return null
        val url = page.url?.trim()
        val title = page.title?.trim()
        val host = SiteRules.hostFrom(url) ?: SiteRules.hostFrom(title)

        for (p in profiles) {
            // Filtre adulte
            if (p.adultFilter) {
                if (host != null && SiteRules.isAdultHost(host)) {
                    return Triple("Contenu adulte bloqué", "Ce site fait partie du filtre « Contenu adulte » (profil « ${p.name} »).", p)
                }
                val adultKeyword = SiteRules.ADULT_KEYWORDS.firstOrNull {
                    SiteRules.keywordInUrl(it, url) || SiteRules.keywordInText(it, title)
                }
                if (adultKeyword != null) {
                    return Triple("Contenu adulte bloqué", "La page contient un terme du filtre adulte (« $adultKeyword »).", p)
                }
            }

            // Mots-clés personnalisés
            val keyword = p.keywords.firstOrNull {
                SiteRules.keywordInUrl(it, url) || SiteRules.keywordInText(it, title) ||
                    (host != null && host.contains(it.trim().lowercase()))
            }
            if (keyword != null) {
                return Triple("Page bloquée", "Cette page contient le mot-clé « $keyword » (profil « ${p.name} »).", p)
            }

            if (host != null) {
                if (p.siteMode == "whitelist") {
                    val allowed = p.sites.any { SiteRules.hostMatches(host, it) }
                    if (!allowed) {
                        return Triple("Site non autorisé", "Seuls les sites de la liste blanche du profil « ${p.name} » sont autorisés.", p)
                    }
                } else {
                    val hit = p.sites.firstOrNull { SiteRules.hostMatches(host, it) }
                    if (hit != null) {
                        return Triple("Site bloqué", "Le site « ${hit.trim().lowercase()} » est bloqué par le profil « ${p.name} ».", p)
                    }
                }
            }
        }
        return null
    }

    private fun profileNameOf(ctx: Context, id: Long): String {
        return StoppaStore.get(ctx).getProfile(id)?.name ?: ""
    }

    /** Petit objet interne pour éviter une dépendance circulaire avec util.Permissions. */
    private object PermissionsUsage {
        fun hasUsageAccess(ctx: Context): Boolean = fr.valtapp.stoppa.util.Permissions.hasUsageAccess(ctx)
    }
}
