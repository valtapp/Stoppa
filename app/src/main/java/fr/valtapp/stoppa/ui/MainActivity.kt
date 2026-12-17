package fr.valtapp.stoppa.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.google.android.material.bottomnavigation.BottomNavigationView
import fr.valtapp.stoppa.R
import fr.valtapp.stoppa.service.StoppaMonitorService

interface Refreshable {
    fun refresh()
}

class MainActivity : AppCompatActivity() {

    private var currentTag: String? = null
    private lateinit var nav: BottomNavigationView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        StoppaMonitorService.start(this)
        nav = findViewById(R.id.bottom_nav)
        nav.setOnItemSelectedListener { item ->
            showTab(item.itemId)
            true
        }
        if (savedInstanceState == null) {
            nav.selectedItemId = R.id.nav_home
        } else {
            showTab(nav.selectedItemId)
        }
        askNotificationPermission()
    }

    private fun askNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 88)
        }
    }

    private fun showTab(itemId: Int) {
        val tag = when (itemId) {
            R.id.nav_block -> "block"
            R.id.nav_schedules -> "schedules"
            R.id.nav_stats -> "stats"
            R.id.nav_settings -> "settings"
            else -> "home"
        }
        if (tag == currentTag) return
        val fm = supportFragmentManager
        val tx = fm.beginTransaction()
        for (f in fm.fragments) tx.hide(f)
        var target: Fragment? = fm.findFragmentByTag(tag)
        if (target == null) {
            target = when (tag) {
                "block" -> BlockFragment()
                "schedules" -> SchedulesFragment()
                "stats" -> StatsFragment()
                "settings" -> SettingsFragment()
                else -> HomeFragment()
            }
            tx.add(R.id.content, target, tag)
        } else {
            tx.show(target)
        }
        tx.commitNowAllowingStateLoss()
        currentTag = tag
    }

    fun onSessionChanged() {
        val f = supportFragmentManager.findFragmentByTag(currentTag ?: "home")
        (f as? Refreshable)?.refresh()
    }

    override fun onResume() {
        super.onResume()
        val f = supportFragmentManager.findFragmentByTag(currentTag ?: "home")
        (f as? Refreshable)?.refresh()
    }

    @Deprecated("Compatibilité avec l'écran d'activation de l'administrateur d'appareil")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == SessionDialogs.REQ_ADMIN) {
            SessionDialogs.onAdminResult(this)
        }
    }
}
