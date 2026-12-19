package fr.valtapp.stoppa

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import android.util.Log
import fr.valtapp.stoppa.data.StoppaStore
import java.io.File
import java.text.DateFormat
import java.util.Date

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        StoppaStore.get(this)
        installCrashLogger()
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_STATUS,
                    getString(R.string.channel_status_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply { description = getString(R.string.channel_status_desc) }
            )
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ALERT,
                    getString(R.string.channel_alert_name),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = getString(R.string.channel_alert_desc) }
            )
        }
    }

    /**
     * Enregistre la trace complète du dernier plantage dans un fichier lisible
     * (filesDir/last_crash.txt), puis laisse Android afficher son écran habituel.
     * Le journal peut être relu et partagé depuis les Réglages de Stoppa.
     */
    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val info = try {
                    packageManager.getPackageInfo(packageName, 0)
                } catch (_: Exception) {
                    null
                }
                val versionName = info?.versionName.orEmpty()
                val versionCode = if (info == null) 0L else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.longVersionCode
                } else {
                    @Suppress("DEPRECATION") info.versionCode.toLong()
                }
                val text = buildString {
                    append("Journal de plantage Stoppa\n")
                    append("Date : ").append(DateFormat.getDateTimeInstance().format(Date())).append("\n")
                    append("Appareil : ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append("\n")
                    append("Android : ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
                    append("Version : ").append(versionName).append(" (versionCode ").append(versionCode).append(")\n\n")
                    append(Log.getStackTraceString(throwable))
                }
                File(filesDir, CRASH_FILE).writeText(text)
            } catch (_: Exception) {
            }
            if (previous != null) {
                previous.uncaughtException(thread, throwable)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
    }

    companion object {
        const val CHANNEL_STATUS = "stoppa_status"
        const val CHANNEL_ALERT = "stoppa_alert"
        const val CRASH_FILE = "last_crash.txt"
    }
}
