package fr.valtapp.stoppa.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import java.util.concurrent.ConcurrentHashMap

data class AppInfo(
    val pkg: String,
    val label: String,
    val icon: Drawable
)

object AppLabels {
    private val labels = ConcurrentHashMap<String, String>()

    fun label(ctx: Context, pkg: String): String {
        labels[pkg]?.let { return it }
        val result = try {
            val pm = ctx.packageManager
            val appInfo = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(appInfo).toString()
        } catch (e: Exception) {
            pkg.substringAfterLast('.')
        }
        labels[pkg] = result
        return result
    }

    /** Applis visibles dans le lanceur (hors Stoppa). */
    fun launchableApps(ctx: Context): List<AppInfo> {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved: List<ResolveInfo> = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        val seen = HashSet<String>()
        val list = ArrayList<AppInfo>()
        for (ri in resolved) {
            val pkg = ri.activityInfo.packageName
            if (pkg == ctx.packageName || !seen.add(pkg)) continue
            try {
                val appInfo = pm.getApplicationInfo(pkg, 0)
                val label = pm.getApplicationLabel(appInfo).toString()
                labels[pkg] = label
                list.add(AppInfo(pkg, label, appInfo.loadIcon(pm)))
            } catch (_: Exception) {
            }
        }
        list.sortBy { it.label.lowercase() }
        return list
    }
}
