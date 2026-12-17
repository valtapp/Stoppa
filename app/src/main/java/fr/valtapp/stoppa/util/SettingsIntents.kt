package fr.valtapp.stoppa.util

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import fr.valtapp.stoppa.service.StoppaAccessibilityService

/**
 * Ouvre directement le bon écran des paramètres Android pour chaque autorisation.
 * Chaque méthode tente l'écran précis, puis se replie sur l'écran général si le fabriquant ne fournit pas la page exacte.
 */
object SettingsIntents {

    private fun launch(ctx: Context, intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun launchWithFallback(ctx: Context, primary: Intent, fallback: Intent) {
        if (!launch(ctx, primary)) launch(ctx, fallback)
    }

    /** Écran de détail du service d'accessibilité Stoppa (Android 13+), sinon liste des services d'accessibilité. */
    fun openAccessibility(ctx: Context) {
        val fallback = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val component = ComponentName(ctx, StoppaAccessibilityService::class.java).flattenToString()
            val details = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
                .putExtra(Intent.EXTRA_COMPONENT_NAME, component)
            if (launch(ctx, details)) return
        }
        launch(ctx, fallback)
    }

    /** Écran « Accès à l'usage » pour Stoppa (Android 10+ ouvre la fiche de l'appli), sinon la liste. */
    fun openUsageAccess(ctx: Context) {
        val pkg = ctx.packageName
        val primary = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:$pkg"))
        val fallback = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        launchWithFallback(ctx, primary, fallback)
    }

    /** Écran « Afficher par-dessus les autres applications » pour Stoppa. */
    fun openOverlay(ctx: Context) {
        val pkg = ctx.packageName
        val primary = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$pkg"))
        val fallback = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
        launchWithFallback(ctx, primary, fallback)
    }

    /** Écran de demande « Jamais en veille » / optimisation de la batterie pour Stoppa. */
    fun openBattery(ctx: Context) {
        val pkg = ctx.packageName
        val primary = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$pkg"))
        val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        launchWithFallback(ctx, primary, fallback)
    }

    /** Écran des notifications de Stoppa. */
    fun openNotifications(ctx: Context) {
        val pkg = ctx.packageName
        val primary = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
        launchWithFallback(ctx, primary, fallback)
    }

    /** Écran de la fiche « Informations sur l'application » de Stoppa. */
    fun openAppDetails(ctx: Context) {
        launch(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
    }

    /** Écran général de localisation (nécessaire pour lire le nom du Wi-Fi). */
    fun openLocation(ctx: Context) {
        launch(ctx, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
    }

    /** Intent d'activation de l'administrateur d'appareil Stoppa (protection contre la désinstallation). */
    fun deviceAdminIntent(component: ComponentName, explanation: String): Intent {
        return Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component)
            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, explanation)
    }

    /** Écran d'une appliquée précise dans les réglages (utilisé comme secours). */
    fun openAppSettings(ctx: Context, pkg: String) {
        launch(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
    }
}
