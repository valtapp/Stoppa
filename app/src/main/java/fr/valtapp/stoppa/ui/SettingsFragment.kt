package fr.valtapp.stoppa.ui

import android.app.admin.DevicePolicyManager
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import fr.valtapp.stoppa.R
import fr.valtapp.stoppa.data.Formatters
import fr.valtapp.stoppa.engine.Prefs
import fr.valtapp.stoppa.util.Permissions
import fr.valtapp.stoppa.util.SettingsIntents

class SettingsFragment : Fragment(), Refreshable {

    private var container: LinearLayout? = null
    private var pendingGrantLocation = false

    private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val ctx = context ?: return@registerForActivityResult
        if (granted) SettingsIntents.openLocation(ctx)
        else Toast.makeText(ctx, "Sans localisation, Stoppa ne peut pas lire le nom du Wi-Fi.", Toast.LENGTH_LONG).show()
        refresh()
    }

    private val adminLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        refresh()
    }

    override fun onCreateView(inflater: LayoutInflater, parent: ViewGroup?, state: Bundle?): View {
        val ctx = requireContext()
        val col = Ui.vbox(ctx)
        container = col
        return Ui.gutter(ctx, col, 14)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun refresh() {
        val ctx = context ?: return
        val col = container ?: return
        col.removeAllViews()

        col.addView(Ui.screenTitle(ctx, "Réglages"))
        col.addView(Ui.screenSubtitle(ctx, "Chaque bouton ouvre directement le bon écran des paramètres Android."))

        // ----- Accès et autorisations -----
        col.addView(Ui.sectionTitle(ctx, "Autorisations et accès"))
        val access = Ui.card(ctx, pad = 14)
        val accessibilitySet = Permissions.isAccessibilityEnabled(ctx)
        val accessibilityOn = accessibilitySet && Permissions.isAccessibilityConnected()
        access.addView(linkRow(
            ctx, "Service d'accessibilité",
            when {
                accessibilityOn -> "Actif"
                accessibilitySet -> "Déconnecté — désactivez puis réactivez le service (ou autorisez les paramètres restreints)"
                else -> "Inactif — obligatoire pour bloquer les applis"
            },
            accessibilityOn
        ) { SettingsIntents.openAccessibility(ctx) })
        access.addView(Ui.divider(ctx))
        access.addView(linkRow(
            ctx, "Accès à l'usage",
            if (Permissions.hasUsageAccess(ctx)) "Actif" else "Inactif — temps d'écran et limites",
            Permissions.hasUsageAccess(ctx)
        ) { SettingsIntents.openUsageAccess(ctx) })
        access.addView(Ui.divider(ctx))
        access.addView(linkRow(
            ctx, "Afficher par-dessus les autres applis",
            if (Permissions.canDrawOverlays(ctx)) "Actif" else "Inactif — écran de blocage et limites sans accessibilité",
            Permissions.canDrawOverlays(ctx)
        ) { SettingsIntents.openOverlay(ctx) })
        access.addView(Ui.divider(ctx))
        access.addView(linkRow(
            ctx, "Optimisation de la batterie",
            if (Permissions.isIgnoringBatteryOptimizations(ctx)) "Stoppa est sans restriction" else "Stoppa peut être mis en veille par Android",
            Permissions.isIgnoringBatteryOptimizations(ctx)
        ) { SettingsIntents.openBattery(ctx) })
        access.addView(Ui.divider(ctx))
        access.addView(linkRow(
            ctx, "Notifications",
            if (Permissions.hasNotificationPermission(ctx)) "Actives" else "Inactives",
            Permissions.hasNotificationPermission(ctx)
        ) { SettingsIntents.openNotifications(ctx) })
        access.addView(Ui.divider(ctx))
        access.addView(linkRow(
            ctx, "Localisation (nom du Wi-Fi)",
            if (Permissions.hasLocationPermission(ctx)) "Autorisée — plannings par Wi-Fi utilisables" else "Non autorisée — requise pour lire le nom du Wi-Fi",
            Permissions.hasLocationPermission(ctx)
        ) {
            if (Permissions.hasLocationPermission(ctx)) {
                SettingsIntents.openLocation(ctx)
            } else {
                locationPermission.launch(android.Manifest.permission.ACCESS_FINE_LOCATION)
            }
        })
        access.addView(Ui.divider(ctx))
        access.addView(linkRow(
            ctx, "Informations sur l'application",
            "Batterie, stockage, autorisations de Stoppa dans Android",
            true,
            showDot = false
        ) { SettingsIntents.openAppDetails(ctx) })
        col.addView(access)

        // ----- Mode strict -----
        col.addView(Ui.sectionTitle(ctx, "Mode strict"))
        val strictCard = Ui.card(ctx)
        val session = Prefs.session(ctx)
        val adminOn = Permissions.isDeviceAdminActive(ctx)
        strictCard.addView(Ui.tv(ctx, "Protections du mode strict", 17f, Ui.TEXT, bold = true))
        strictCard.addView(Ui.tv(
            ctx,
            "Pendant une session stricte, Stoppa :\n" +
                "• refuse d'être arrêtée avant la fin (le bouton Arrêter disparaît) ;\n" +
                "• verrouille ses réglages (profils, plannings, sites, limites) ;\n" +
                "• bloque l'accès aux Paramètres Android et à l'installation d'applis ;\n" +
                "• empêche sa propre désinstallation grâce à la protection administrateur ;\n" +
                "• se relance automatiquement (redémarrage, service au premier plan).\n\n" +
                "Limites d'Android : un utilisateur qui connaît très bien le système peut toujours arrêter un service d'accessibilité depuis certains écrans ou en mode sans échec. Stoppa fait de son mieux avec les moyens permis par Android.",
            13.5f, Ui.MUTED
        ).apply { setPadding(0, Ui.dp(ctx, 8f), 0, Ui.dp(ctx, 12f)) })

        if (session.isStrict) {
            strictCard.addView(Ui.tv(
                ctx, "Session stricte en cours jusqu'à ${Formatters.clock(session.endAt)} (${Formatters.countdown(session.remainingMs)})",
                14.5f, Ui.ACCENT, bold = true
            ).apply { setPadding(0, 0, 0, Ui.dp(ctx, 10f)) })
        }

        strictCard.addView(linkRow(
            ctx, "Protection administrateur",
            if (adminOn) "Active — désinstallation bloquée pendant le mode strict" else "Inactive — activée automatiquement au démarrage d'un mode strict",
            adminOn
        ) { })
        strictCard.addView(Ui.divider(ctx))

        if (!adminOn) {
            val enable = Ui.button(ctx, "Activer la protection administrateur", primary = false)
            enable.setOnClickListener {
                val intent = SettingsIntents.deviceAdminIntent(
                    Permissions.adminComponent(ctx),
                    "Stoppa utilise cette protection uniquement pour le mode strict : elle empêche la désinstallation pendant une session stricte."
                )
                try {
                    adminLauncher.launch(intent)
                } catch (e: Exception) {
                    Toast.makeText(ctx, "Écran indisponible sur ce téléphone.", Toast.LENGTH_LONG).show()
                }
            }
            strictCard.addView(enable, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        } else if (!session.isStrict) {
            val disable = Ui.button(ctx, "Désactiver la protection administrateur", primary = false)
            disable.setOnClickListener {
                try {
                    val dpm = requireContext().getSystemService(DevicePolicyManager::class.java)
                    dpm.removeActiveAdmin(Permissions.adminComponent(requireContext()))
                } catch (_: Exception) {
                }
                refresh()
            }
            strictCard.addView(disable, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        col.addView(strictCard)

        // ----- À propos -----
        col.addView(Ui.sectionTitle(ctx, "À propos"))
        val about = Ui.card(ctx)
        val versionName = try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }
        about.addView(Ui.tv(ctx, "Stoppa $versionName", 17f, Ui.TEXT, bold = true))
        about.addView(Ui.tv(
            ctx,
            "Bloqueur de distractions pour rester concentré.\n\n" +
                "Gratuit, illimité, sans publicité, sans abonnement, sans achat et sans compte. " +
                "Toutes les fonctions sont disponibles pour tout le monde.\n\n" +
                "Vos profils, plannings, statistiques et réglages restent uniquement sur ce téléphone. Aucune donnée n'est envoyée sur Internet.\n\n" +
                "Code source : github.com/valtapp/Stoppa",
            13.5f, Ui.MUTED
        ).apply { setPadding(0, Ui.dp(ctx, 8f), 0, 0) })
        col.addView(about)

        // ----- Journal du dernier plantage -----
        val crashLog = readCrashLog(ctx)
        if (crashLog != null) {
            col.addView(Ui.sectionTitle(ctx, "Journal de crash"))
            val crashCard = Ui.card(ctx)
            crashCard.addView(Ui.tv(
                ctx,
                "Le dernier plantage de Stoppa a été enregistré sur ce téléphone. Vous pouvez relire la trace complète et l'envoyer pour aider à corriger l'application.",
                13.5f, Ui.MUTED
            ))
            val shareLog = Ui.button(ctx, "Voir et partager le journal", primary = false)
            shareLog.setOnClickListener { showCrashLog(ctx, crashLog) }
            crashCard.addView(shareLog, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Ui.dp(ctx, 12f)
            })
            col.addView(crashCard)
        }

        if (pendingGrantLocation) pendingGrantLocation = false
    }

    private fun readCrashLog(ctx: android.content.Context): String? {
        val file = java.io.File(ctx.filesDir, fr.valtapp.stoppa.App.CRASH_FILE)
        if (!file.exists()) return null
        return try {
            file.readText()
        } catch (_: Exception) {
            null
        }
    }

    private fun showCrashLog(ctx: android.content.Context, log: String) {
        val scroll = android.widget.ScrollView(ctx).apply {
            setPadding(Ui.dp(ctx, 4f), Ui.dp(ctx, 4f), Ui.dp(ctx, 4f), Ui.dp(ctx, 4f))
        }
        scroll.addView(
            Ui.tv(ctx, log, 11.5f, Ui.TEXT).apply {
                setTextIsSelectable(true)
                typeface = android.graphics.Typeface.MONOSPACE
            },
            android.widget.FrameLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        com.google.android.material.dialog.MaterialAlertDialogBuilder(ctx)
            .setTitle("Journal de crash")
            .setView(scroll)
            .setPositiveButton("Partager") { _, _ ->
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_SUBJECT, "Journal de crash Stoppa")
                    putExtra(android.content.Intent.EXTRA_TEXT, log)
                }
                try {
                    ctx.startActivity(android.content.Intent.createChooser(send, "Partager le journal"))
                } catch (_: Exception) {
                    Toast.makeText(ctx, "Aucune application pour partager le journal.", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Fermer", null)
            .show()
    }

    private fun linkRow(
        ctx: android.content.Context,
        title: String,
        subtitle: String,
        ok: Boolean,
        showDot: Boolean = true,
        onClick: () -> Unit
    ): View {
        val row = Ui.hbox(ctx).apply {
            setPadding(0, Ui.dp(ctx, 9f), 0, Ui.dp(ctx, 9f))
            minimumHeight = Ui.dp(ctx, 56f)
            setOnClickListener { onClick() }
        }
        if (showDot) {
            val wrap = LinearLayout(ctx).apply { gravity = android.view.Gravity.CENTER_VERTICAL }
            wrap.addView(Ui.statusDot(ctx, ok))
            row.addView(wrap, LinearLayout.LayoutParams(Ui.dp(ctx, 18f), LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        val texts = Ui.vbox(ctx)
        texts.addView(Ui.tv(ctx, title, 15f, Ui.TEXT, bold = true))
        texts.addView(Ui.tv(ctx, subtitle, 12.5f, Ui.MUTED).apply { setPadding(0, Ui.dp(ctx, 2f), 0, 0) })
        row.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = Ui.dp(ctx, 8f)
        })
        val chevron = ImageView(ctx).apply {
            setImageResource(R.drawable.ic_chevron)
            imageTintList = ColorStateList.valueOf(Ui.MUTED)
        }
        row.addView(chevron, LinearLayout.LayoutParams(Ui.dp(ctx, 18f), Ui.dp(ctx, 18f)))
        return row
    }
}
