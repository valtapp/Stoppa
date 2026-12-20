package fr.valtapp.stoppa.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import fr.valtapp.stoppa.App
import fr.valtapp.stoppa.R
import fr.valtapp.stoppa.data.Formatters
import fr.valtapp.stoppa.data.StoppaStore
import fr.valtapp.stoppa.engine.BlockEngine
import fr.valtapp.stoppa.engine.Prefs
import fr.valtapp.stoppa.engine.ScheduleEngine
import fr.valtapp.stoppa.engine.Session
import fr.valtapp.stoppa.engine.UsageTracker
import fr.valtapp.stoppa.engine.WifiHelper
import fr.valtapp.stoppa.ui.MainActivity
import fr.valtapp.stoppa.util.Permissions

/**
 * Service de premier plan : garde Stoppa en vie, surveille la fin du mode strict,
 * et affiche l'état du blocage dans une notification discrète.
 *
 * Il sert aussi de secours quand le service d'accessibilité est coupé par Android
 * (souvent après une mise à jour ou un arrêt forcé) : il lit l'appli au premier plan
 * avec l'accès à l'usage et affiche l'écran de blocage par-dessus les autres applis
 * pour les profils et les limites. Le blocage des sites reste assuré par le service
 * d'accessibilité.
 */
class StoppaMonitorService : Service() {

    private val handler = Handler(Looper.getMainLooper())

    private var fallbackOverlay: BlockOverlay? = null
    private var fallbackPkg: String? = null
    private var fallbackReason: String? = null

    private val ticker = object : Runnable {
        override fun run() {
            try {
                doTick()
            } catch (_: Exception) {
            } finally {
                handler.postDelayed(this, 5000)
            }
        }
    }

    /** Vérification rapide de l'appli au premier plan, en complément du service d'accessibilité. */
    private val guardTicker = object : Runnable {
        override fun run() {
            try {
                fallbackTick()
            } catch (_: Exception) {
            } finally {
                handler.postDelayed(this, 1000)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        try {
            ServiceCompat.startForeground(
                this,
                NOTIF_ID,
                buildNotification("Protection active"),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
            )
        } catch (e: Exception) {
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        doTick()
        handler.removeCallbacks(ticker)
        handler.postDelayed(ticker, 5000)
        handler.removeCallbacks(guardTicker)
        handler.postDelayed(guardTicker, 1000)
        return START_STICKY
    }

    private fun doTick() {
        val strictJustEnded = Prefs.clearExpired(this)
        if (strictJustEnded) {
            deactivateAdmin()
            StoppaAccessibilityService.dismissBlock()
        }
        val text = statusText()
        try {
            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(NOTIF_ID, buildNotification(text))
        } catch (_: Exception) {
        }
    }

    /**
     * Blocage en continu, en complément du service d'accessibilité : lit l'appli réellement
     * au premier plan avec l'accès à l'usage et affiche l'écran de blocage par-dessus les
     * autres applis. Il tourne même quand le service d'accessibilité est connecté, au cas où
     * celui-ci ne reçoive plus ses événements ou n'arrive pas à afficher sa superposition
     * (fréquent sur Xiaomi/HyperOS et après une mise à jour). Si la superposition est
     * impossible, l'appli est renvoyée à l'accueil.
     */
    private fun fallbackTick() {
        if (!Permissions.hasUsageAccess(this)) {
            hideFallback()
            return
        }
        val now = System.currentTimeMillis()
        val pkg = UsageTracker.foregroundPkg(this, now)
        if (pkg == null || pkg == packageName) {
            hideFallback()
            return
        }
        // Le service d'accessibilité affiche déjà le blocage pour cette appli.
        if (StoppaAccessibilityService.isOverlayShowingFor(pkg)) {
            hideFallback()
            return
        }
        val decision = try {
            BlockEngine.evaluate(this, pkg, null, now)
        } catch (_: Exception) {
            hideFallback()
            return
        }
        if (!decision.blocked) {
            hideFallback()
            return
        }
        if (Permissions.canDrawOverlays(this)) {
            val overlay = fallbackOverlay ?: BlockOverlay(this) { goHome() }.also { o ->
                o.onTick = {
                    try {
                        fallbackTick()
                    } catch (_: Exception) {
                    }
                }
                fallbackOverlay = o
            }
            if (overlay.show(decision)) {
                val isNewBlock = fallbackPkg != pkg || fallbackReason != decision.reason
                fallbackPkg = pkg
                fallbackReason = decision.reason
                if (isNewBlock) {
                    try {
                        StoppaStore.get(this).logEvent(pkg, decision.title.ifEmpty { "Appli bloquée" }, decision.reason)
                    } catch (_: Exception) {
                    }
                }
                return
            }
        }
        // Écran de blocage impossible à afficher : retour forcé à l'accueil.
        goHome()
    }

    private fun hideFallback() {
        try {
            fallbackOverlay?.let { if (it.visible()) it.hide() }
        } catch (_: Exception) {
        }
        fallbackPkg = null
        fallbackReason = null
    }

    private fun goHome() {
        hideFallback()
        try {
            val home = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(home)
        } catch (_: Exception) {
        }
    }

    private fun statusText(): String {
        val session = Prefs.session(this)
        val profiles = StoppaStore.get(this).getProfiles().associateBy { it.id }
        if (session.isActive) {
            val name = profiles[session.profileId]?.name ?: "Profil"
            return if (session.type == Session.STRICT) {
                "Mode strict · $name · fin à ${Formatters.clock(session.endAt)}"
            } else {
                "Blocage en cours · $name · fin à ${Formatters.clock(session.endAt)}"
            }
        }
        val ssid = WifiHelper.currentSsid(this)
        val now = System.currentTimeMillis()
        val active = StoppaStore.get(this).getSchedules().filter { ScheduleEngine.isActive(it, now, ssid) }
        if (active.isNotEmpty()) {
            val names = active.mapNotNull { profiles[it.profileId]?.name }.distinct()
            return "Planning actif · ${names.joinToString(", ").ifEmpty { "Blocage" }}"
        }
        if (BlockEngine.activeProfiles(this, now).isNotEmpty()) return "Blocage actif"
        return "Aucun blocage actif"
    }

    private fun buildNotification(text: String): Notification {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, App.CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle("Stoppa")
            .setContentText(text)
            .setOngoing(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setContentIntent(pi)
            .build()
    }

    private fun deactivateAdmin() {
        try {
            val dpm = getSystemService(android.app.admin.DevicePolicyManager::class.java)
            val comp = android.content.ComponentName(this, StoppaDeviceAdminReceiver::class.java)
            if (dpm.isAdminActive(comp)) dpm.removeActiveAdmin(comp)
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        try {
            fallbackOverlay?.destroy()
        } catch (_: Exception) {
        }
        fallbackOverlay = null
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Relance le service si l'utilisateur balaie Stoppa de la liste des applis récentes.
        handler.postDelayed({ start(this) }, 800)
        super.onTaskRemoved(rootIntent)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val NOTIF_ID = 1001

        fun start(ctx: Context) {
            try {
                ContextCompat.startForegroundService(ctx.applicationContext, Intent(ctx.applicationContext, StoppaMonitorService::class.java))
            } catch (_: Exception) {
            }
        }
    }
}
