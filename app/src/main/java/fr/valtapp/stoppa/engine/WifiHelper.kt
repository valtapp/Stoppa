package fr.valtapp.stoppa.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import fr.valtapp.stoppa.util.Permissions

object WifiHelper {

    /** Nom du réseau Wi-Fi actuel, ou null si hors Wi-Fi / permission de localisation absente. */
    @Suppress("DEPRECATION")
    fun currentSsid(ctx: Context): String? {
        if (!Permissions.hasLocationPermission(ctx)) return null
        return try {
            val info: WifiInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val cm = ctx.getSystemService(ConnectivityManager::class.java)
                val network = cm.activeNetwork ?: return null
                val caps = cm.getNetworkCapabilities(network)
                if (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return null
                caps.transportInfo as? WifiInfo
            } else {
                val wm = ctx.applicationContext.getSystemService(WifiManager::class.java)
                if (!wm.isWifiEnabled) return null
                wm.connectionInfo
            }
            val raw = info?.ssid ?: return null
            if (raw.isEmpty() || raw == WifiManager.UNKNOWN_SSID) return null
            raw.trim('"')
        } catch (e: Exception) {
            null
        }
    }

    fun isOnWifi(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val network = cm.activeNetwork ?: return false
        return cm.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }
}
