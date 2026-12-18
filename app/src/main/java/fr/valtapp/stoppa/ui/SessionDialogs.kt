package fr.valtapp.stoppa.ui

import android.content.Context
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import fr.valtapp.stoppa.data.Formatters
import fr.valtapp.stoppa.data.StoppaStore
import fr.valtapp.stoppa.engine.Prefs
import fr.valtapp.stoppa.service.StoppaAccessibilityService
import fr.valtapp.stoppa.service.StoppaMonitorService
import fr.valtapp.stoppa.util.Permissions
import fr.valtapp.stoppa.util.SettingsIntents

/** Boîte de dialogue « Bloquer maintenant » : profil, durée, mode strict. */
object SessionDialogs {

    const val REQ_ADMIN = 7101

    private var pendingStrict = false
    private var pendingProfile = 0L
    private var pendingEndAt = 0L

    private val durations = listOf(
        15 to "15 minutes",
        30 to "30 minutes",
        60 to "1 heure",
        120 to "2 heures",
        240 to "4 heures",
        480 to "8 heures",
        1440 to "24 heures"
    )

    fun show(activity: AppCompatActivity, preselect: Long? = null) {
        val profiles = StoppaStore.get(activity).getProfiles()
        if (profiles.isEmpty()) {
            Toast.makeText(activity, "Créez d'abord un profil dans l'onglet Bloquer.", Toast.LENGTH_LONG).show()
            return
        }
        val ctx: Context = activity
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 20f), Ui.dp(ctx, 8f), Ui.dp(ctx, 20f), Ui.dp(ctx, 8f))
        }

        col.addView(Ui.tv(ctx, "Profil de blocage", 13f, Ui.MUTED, bold = true))
        val profileGroup = RadioGroup(ctx).apply { orientation = RadioGroup.VERTICAL }
        val selectedProfile = preselect ?: Prefs.selectedProfile(activity).takeIf { id -> profiles.any { it.id == id } } ?: profiles.first().id
        for (p in profiles) {
            val rb = RadioButton(ctx).apply {
                id = View.generateViewId()
                text = p.name
                textSize = 15f
                setTextColor(Ui.TEXT)
                buttonTintList = android.content.res.ColorStateList.valueOf(Ui.ACCENT)
                tag = p.id
                isChecked = p.id == selectedProfile
            }
            profileGroup.addView(rb)
        }
        col.addView(profileGroup)

        col.addView(Ui.tv(ctx, "Durée", 13f, Ui.MUTED, bold = true).apply {
            setPadding(0, Ui.dp(ctx, 12f), 0, 0)
        })
        val durationGroup = RadioGroup(ctx).apply { orientation = RadioGroup.VERTICAL }
        val durationIds = ArrayList<Pair<Int, Long>>()
        for ((i, d) in durations.withIndex()) {
            val rb = RadioButton(ctx).apply {
                id = View.generateViewId()
                text = d.second
                textSize = 15f
                setTextColor(Ui.TEXT)
                buttonTintList = android.content.res.ColorStateList.valueOf(Ui.ACCENT)
                tag = d.first * 60_000L
                isChecked = i == 1
            }
            durationGroup.addView(rb)
            durationIds.add(d.first to d.first * 60_000L)
        }
        val unlimitedId = View.generateViewId()
        val unlimitedRb = RadioButton(ctx).apply {
            id = unlimitedId
            text = "Jusqu'à désactivation"
            textSize = 15f
            setTextColor(Ui.TEXT)
            buttonTintList = android.content.res.ColorStateList.valueOf(Ui.ACCENT)
            tag = Long.MAX_VALUE
        }
        durationGroup.addView(unlimitedRb)
        col.addView(durationGroup)

        val strictRow = Ui.hbox(ctx).apply {
            setPadding(0, Ui.dp(ctx, 10f), 0, 0)
        }
        val strictSwitch = Ui.switch(ctx, false)
        strictRow.addView(strictSwitch)
        strictRow.addView(Ui.tv(ctx, " Mode strict", 16f, Ui.TEXT, bold = true).apply {
            setPadding(Ui.dp(ctx, 8f), 0, 0, 0)
            setOnClickListener { strictSwitch.toggle() }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        col.addView(strictRow)

        val strictInfo = Ui.tv(
            ctx,
            "Mode strict : impossible d'arrêter le blocage avant la fin. Les réglages de Stoppa sont verrouillés et l'application ne peut pas être désinstallée pendant la session (protection administrateur Android).",
            13f, Ui.MUTED
        ).apply {
            setPadding(0, Ui.dp(ctx, 8f), 0, Ui.dp(ctx, 4f))
            visibility = View.GONE
        }
        col.addView(strictInfo)

        strictSwitch.setOnCheckedChangeListener { _, checked ->
            strictInfo.visibility = if (checked) View.VISIBLE else View.GONE
            unlimitedRb.isEnabled = !checked
            unlimitedRb.alpha = if (checked) 0.4f else 1f
            if (checked && durationGroup.checkedRadioButtonId == unlimitedId) {
                durationGroup.check(durationGroup.getChildAt(1).id)
            }
        }

        val scroll = ScrollView(ctx).apply {
            addView(col, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle("Bloquer maintenant")
            .setView(scroll)
            .setPositiveButton("Démarrer", null)
            .setNegativeButton("Annuler", null)
            .create()
        dialog.show()
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val checkedProfile = profileGroup.findViewById<RadioButton>(profileGroup.checkedRadioButtonId)
            val profileId = checkedProfile?.tag as? Long ?: selectedProfile
            val checkedDuration = durationGroup.findViewById<RadioButton>(durationGroup.checkedRadioButtonId)
            val durationMs = checkedDuration?.tag as? Long ?: 1_800_000L
            val strict = strictSwitch.isChecked
            Prefs.setSelectedProfile(activity, profileId)
            val endAt = if (durationMs == Long.MAX_VALUE) Long.MAX_VALUE else System.currentTimeMillis() + durationMs
            dialog.dismiss()
            start(activity, profileId, endAt, strict)
        }
    }

    fun start(activity: AppCompatActivity, profileId: Long, endAt: Long, strict: Boolean) {
        if (strict && !Permissions.isDeviceAdminActive(activity)) {
            pendingStrict = true
            pendingProfile = profileId
            pendingEndAt = endAt
            val intent = SettingsIntents.deviceAdminIntent(
                Permissions.adminComponent(activity),
                "Stoppa demande cette protection pour le mode strict : elle empêche la désinstallation de l'application pendant la session. Sans cette protection, le mode strict reste actif mais peut être contourné."
            )
            try {
                @Suppress("DEPRECATION")
                activity.startActivityForResult(intent, REQ_ADMIN)
            } catch (e: Exception) {
                pendingStrict = false
                Toast.makeText(activity, "Impossible d'ouvrir l'écran de protection administrateur sur ce téléphone.", Toast.LENGTH_LONG).show()
            }
            return
        }
        applySession(activity, profileId, endAt, strict)
    }

    private fun applySession(activity: AppCompatActivity, profileId: Long, endAt: Long, strict: Boolean) {
        Prefs.startSession(activity, profileId, endAt, strict)
        StoppaMonitorService.start(activity)
        StoppaAccessibilityService.refresh()
        val msg = if (strict) {
            "Mode strict activé jusqu'à ${Formatters.clock(endAt)}"
        } else if (endAt == Long.MAX_VALUE) {
            "Blocage activé jusqu'à désactivation"
        } else {
            "Blocage activé jusqu'à ${Formatters.clock(endAt)}"
        }
        Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()
        (activity as? MainActivity)?.onSessionChanged()
    }

    /** Appelé par MainActivity après l'écran d'activation de l'administrateur d'appareil. */
    fun onAdminResult(activity: AppCompatActivity) {
        if (!pendingStrict) return
        val profile = pendingProfile
        val endAt = pendingEndAt
        pendingStrict = false
        if (Permissions.isDeviceAdminActive(activity)) {
            applySession(activity, profile, endAt, true)
        } else {
            Toast.makeText(
                activity,
                "Protection administrateur refusée : le mode strict n'a pas démarré. Réessayez en acceptant l'activation.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun stopSession(activity: AppCompatActivity) {
        val session = Prefs.session(activity)
        if (session.isStrict) {
            Toast.makeText(activity, "Mode strict : impossible d'arrêter avant la fin.", Toast.LENGTH_SHORT).show()
            return
        }
        Prefs.stopSession(activity)
        StoppaAccessibilityService.dismissBlock()
        StoppaAccessibilityService.refresh()
        Toast.makeText(activity, "Blocage arrêté", Toast.LENGTH_SHORT).show()
        (activity as? MainActivity)?.onSessionChanged()
    }
}
