package fr.valtapp.stoppa.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import fr.valtapp.stoppa.engine.Prefs

/** Redémarre la surveillance Stoppa après un redémarrage du téléphone ou une mise à jour. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        Prefs.clearExpired(context)
        StoppaMonitorService.start(context)
    }
}
