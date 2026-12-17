package fr.valtapp.stoppa.service

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

/**
 * Administrateur d'appareil utilisé uniquement par le mode strict :
 * il empêche la désinstallation de Stoppa tant que la session stricte n'est pas terminée.
 */
class StoppaDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return "Stoppa utilise cette protection pour le mode strict. Si un mode strict est en cours, attendez la fin avant de désactiver."
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
    }
}
