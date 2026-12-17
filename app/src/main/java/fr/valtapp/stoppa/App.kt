package fr.valtapp.stoppa

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import fr.valtapp.stoppa.data.StoppaStore

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        StoppaStore.get(this)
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

    companion object {
        const val CHANNEL_STATUS = "stoppa_status"
        const val CHANNEL_ALERT = "stoppa_alert"
    }
}
