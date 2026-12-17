package fr.valtapp.stoppa.ui

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.google.android.material.card.MaterialCardView
import fr.valtapp.stoppa.data.Formatters
import fr.valtapp.stoppa.data.StoppaStore
import fr.valtapp.stoppa.engine.BlockEngine
import fr.valtapp.stoppa.engine.Prefs
import fr.valtapp.stoppa.engine.Session
import fr.valtapp.stoppa.engine.ScheduleEngine
import fr.valtapp.stoppa.engine.UsageTracker
import fr.valtapp.stoppa.engine.WifiHelper
import fr.valtapp.stoppa.service.StoppaAccessibilityService
import fr.valtapp.stoppa.util.Permissions
import fr.valtapp.stoppa.util.SettingsIntents

class HomeFragment : Fragment(), Refreshable {

    private var container: LinearLayout? = null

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
        build(col)
    }

    private fun build(col: LinearLayout) {
        val ctx = requireContext()
        val activity = requireActivity() as AppCompatActivity
        val session = Prefs.session(ctx)
        val strictActive = session.isStrict

        // ----- En-tête -----
        val header = Ui.hbox(ctx)
        val titleCol = Ui.vbox(ctx)
        titleCol.addView(Ui.tv(ctx, "Stoppa", 32f, Ui.TEXT, bold = true))
        titleCol.addView(Ui.tv(ctx, "Restez concentré. Le reste attend.", 14f, Ui.MUTED))
        header.addView(titleCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val logo = android.widget.ImageView(ctx).apply {
            setImageResource(fr.valtapp.stoppa.R.drawable.ic_shield)
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.ACCENT)
        }
        header.addView(logo, LinearLayout.LayoutParams(Ui.dp(ctx, 44f), Ui.dp(ctx, 44f)))
        col.addView(header, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(ctx, 6f)
            bottomMargin = Ui.dp(ctx, 18f)
        })

        // ----- Explication du service d'accessibilité -----
        val accessibilityOn = Permissions.isAccessibilityEnabled(ctx)
        if (!accessibilityOn) {
            val card = Ui.card(ctx).apply { setCardBackgroundColor(Ui.ACCENT_SOFT); setStrokeColor(Ui.ACCENT) }
            card.addView(Ui.tv(ctx, "Étape 1 · Activez le service d'accessibilité", 17f, Ui.TEXT, bold = true))
            card.addView(Ui.tv(
                ctx,
                "Stoppa a besoin de ce service Android pour savoir quelle application est affichée et afficher l'écran de blocage. " +
                    "Il ne lit pas vos messages, ne prend pas de capture d'écran et n'envoie rien sur Internet : tout reste sur votre téléphone.\n\n" +
                    "Dans l'écran qui s'ouvre, choisissez « Stoppa — bloqueur de distractions », puis activez le service. Sur certains téléphones, il faut d'abord ouvrir « Services installés » ou « Applications téléchargées ».",
                14f, Ui.TEXT
            ).apply { setPadding(0, Ui.dp(ctx, 10f), 0, Ui.dp(ctx, 14f)) })
            val btn = Ui.button(ctx, "Ouvrir le réglage d'accessibilité")
            btn.setOnClickListener { SettingsIntents.openAccessibility(ctx) }
            card.addView(btn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            col.addView(card)
        }

        // ----- Session en cours -----
        val sessionCard = Ui.card(ctx)
        if (session.isActive) {
            val profileName = StoppaStore.get(ctx).getProfile(session.profileId)?.name ?: "Profil"
            if (session.isStrict) {
                sessionCard.setCardBackgroundColor(Ui.ACCENT_SOFT)
                sessionCard.setStrokeColor(Ui.ACCENT)
                sessionCard.addView(Ui.tv(ctx, "🔒  MODE STRICT ACTIF", 13f, Ui.ACCENT, bold = true))
            } else {
                sessionCard.addView(Ui.tv(ctx, "BLOCAGE EN COURS", 13f, Ui.GREEN, bold = true))
            }
            sessionCard.addView(Ui.tv(ctx, profileName, 24f, Ui.TEXT, bold = true).apply {
                setPadding(0, Ui.dp(ctx, 6f), 0, 0)
            })
            val remaining = session.remainingMs
            val timeText = if (session.endAt == Long.MAX_VALUE) {
                "Jusqu'à désactivation"
            } else if (session.isStrict) {
                "Fin à ${Formatters.clock(session.endAt)} · déblocage dans ${Formatters.countdown(remaining)}"
            } else {
                "Fin à ${Formatters.clock(session.endAt)} · encore ${Formatters.duration(remaining)}"
            }
            sessionCard.addView(Ui.tv(ctx, timeText, 14.5f, Ui.TEXT).apply {
                setPadding(0, Ui.dp(ctx, 6f), 0, Ui.dp(ctx, 14f))
            })
            if (session.isStrict) {
                sessionCard.addView(Ui.tv(
                    ctx,
                    "Le blocage ne peut pas être arrêté avant la fin. Les réglages de Stoppa sont verrouillés et l'application ne peut pas être désinstallée pendant la session.",
                    13f, Ui.MUTED
                ).apply { setPadding(0, 0, 0, Ui.dp(ctx, 4f)) })
            } else {
                val stop = Ui.button(ctx, "Arrêter le blocage", primary = false)
                stop.setOnClickListener { SessionDialogs.stopSession(activity) }
                sessionCard.addView(stop, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
        } else {
            sessionCard.addView(Ui.tv(ctx, "AUCUN BLOCAGE EN COURS", 13f, Ui.MUTED, bold = true))
            sessionCard.addView(Ui.tv(ctx, "Prêt à vous aider à rester concentré", 18f, Ui.TEXT, bold = true).apply {
                setPadding(0, Ui.dp(ctx, 6f), 0, Ui.dp(ctx, 4f))
            })
            val now = System.currentTimeMillis()
            val ssid = WifiHelper.currentSsid(ctx)
            val activeSchedules = StoppaStore.get(ctx).getSchedules().filter { ScheduleEngine.isActive(it, now, ssid) }
            val profiles = StoppaStore.get(ctx).getProfiles().associateBy { it.id }
            if (activeSchedules.isNotEmpty()) {
                val names = activeSchedules.mapNotNull { profiles[it.profileId]?.name }.distinct().joinToString(", ")
                sessionCard.addView(Ui.tv(ctx, "Planning actif : $names", 14f, Ui.GREEN).apply {
                    setPadding(0, 0, 0, Ui.dp(ctx, 12f))
                })
            } else {
                sessionCard.addView(Ui.tv(ctx, "Lancez un blocage manuel ou créez un planning automatique.", 14f, Ui.MUTED).apply {
                    setPadding(0, 0, 0, Ui.dp(ctx, 12f))
                })
            }
            val start = Ui.button(ctx, "Bloquer maintenant")
            start.setOnClickListener {
                if (!Permissions.isAccessibilityEnabled(ctx)) {
                    Toast.makeText(ctx, "Activez d'abord le service d'accessibilité.", Toast.LENGTH_LONG).show()
                    SettingsIntents.openAccessibility(ctx)
                } else {
                    SessionDialogs.show(activity)
                }
            }
            sessionCard.addView(start, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        col.addView(sessionCard)

        // ----- État des autorisations -----
        col.addView(Ui.sectionTitle(ctx, "État de la protection"))
        val statusCard = Ui.card(ctx, pad = 14)
        val usageOn = Permissions.hasUsageAccess(ctx)
        val overlayOn = Permissions.canDrawOverlays(ctx)
        val batteryOn = Permissions.isIgnoringBatteryOptimizations(ctx)
        val notifOn = Permissions.hasNotificationPermission(ctx)

        statusCard.addView(statusRow(
            ctx, "Service d'accessibilité",
            if (accessibilityOn) "Actif : Stoppa voit l'appli affichée et peut la bloquer." else "Inactif : indispensable pour bloquer les applis et les sites.",
            accessibilityOn, if (accessibilityOn) "Gérer" else "Activer"
        ) { SettingsIntents.openAccessibility(ctx) })
        statusCard.addView(Ui.divider(ctx))
        statusCard.addView(statusRow(
            ctx, "Accès à l'usage",
            if (usageOn) "Actif : temps d'écran mesuré et limites quotidiennes appliquées." else "À autoriser pour suivre le temps d'écran et limiter les applis.",
            usageOn, if (usageOn) "Gérer" else "Autoriser"
        ) { SettingsIntents.openUsageAccess(ctx) })
        statusCard.addView(Ui.divider(ctx))
        statusCard.addView(statusRow(
            ctx, "Affichage par-dessus les autres applis",
            if (overlayOn) "Actif : l'écran de blocage peut s'afficher." else "Recommandé pour un affichage de blocage fiable.",
            overlayOn, if (overlayOn) "Gérer" else "Autoriser"
        ) { SettingsIntents.openOverlay(ctx) })
        statusCard.addView(Ui.divider(ctx))
        statusCard.addView(statusRow(
            ctx, "Batterie sans restriction",
            if (batteryOn) "Actif : Android ne met pas Stoppa en veille." else "Recommandé pour que les plannings restent actifs en permanence.",
            batteryOn, if (batteryOn) "Gérer" else "Configurer"
        ) { SettingsIntents.openBattery(ctx) })
        statusCard.addView(Ui.divider(ctx))
        statusCard.addView(statusRow(
            ctx, "Notifications",
            if (notifOn) "Actives : l'état de la protection s'affiche en permanence." else "À autoriser pour voir l'état de la protection.",
            notifOn, if (notifOn) "Gérer" else "Autoriser"
        ) {
            if (notifOn) SettingsIntents.openNotifications(ctx)
            else {
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                try {
                    startActivity(intent)
                } catch (e: Exception) {
                    SettingsIntents.openNotifications(ctx)
                }
            }
        })
        col.addView(statusCard)

        // ----- Aujourd'hui -----
        col.addView(Ui.sectionTitle(ctx, "Aujourd'hui"))
        val todayCard = Ui.card(ctx)
        val total = if (usageOn) UsageTracker.todayUsage(ctx).values.sum() else 0L
        val blocks = StoppaStore.get(ctx).countBlocksToday()
        val row = Ui.hbox(ctx)
        val left = Ui.vbox(ctx)
        left.addView(Ui.tv(ctx, if (usageOn) Formatters.duration(total) else "—", 24f, Ui.TEXT, bold = true))
        left.addView(Ui.tv(ctx, "Temps d'écran", 13f, Ui.MUTED))
        row.addView(left, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val right = Ui.vbox(ctx)
        right.addView(Ui.tv(ctx, "$blocks", 24f, Ui.ACCENT, bold = true))
        right.addView(Ui.tv(ctx, "Blocages", 13f, Ui.MUTED))
        row.addView(right, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        todayCard.addView(row)
        col.addView(todayCard)

        // ----- Total des applis bloquées dans les profils -----
        val profiles = StoppaStore.get(ctx).getProfiles()
        val blockedCount = profiles.sumOf { it.blockedApps.size }
        val sitesCount = profiles.sumOf { it.sites.size + it.keywords.size }
        val hint = Ui.card(ctx)
        hint.addView(Ui.tv(ctx, "Vos réglages", 16f, Ui.TEXT, bold = true))
        hint.addView(Ui.tv(
            ctx,
            "${profiles.size} profil(s) · $blockedCount appli(s) bloquée(s) · $sitesCount règle(s) de sites. Tout est gratuit et illimité, sans compte ni publicité.",
            14f, Ui.MUTED
        ).apply { setPadding(0, Ui.dp(ctx, 6f), 0, 0) })
        col.addView(hint)
    }

    private fun statusRow(
        ctx: android.content.Context,
        title: String,
        desc: String,
        ok: Boolean,
        action: String,
        onClick: () -> Unit
    ): View {
        val row = Ui.hbox(ctx).apply { setPadding(0, Ui.dp(ctx, 4f), 0, Ui.dp(ctx, 4f)) }
        val dotWrap = LinearLayout(ctx).apply { gravity = android.view.Gravity.CENTER_VERTICAL }
        dotWrap.addView(Ui.statusDot(ctx, ok))
        row.addView(dotWrap, LinearLayout.LayoutParams(Ui.dp(ctx, 18f), LinearLayout.LayoutParams.WRAP_CONTENT))
        val texts = Ui.vbox(ctx)
        texts.addView(Ui.tv(ctx, title, 15f, Ui.TEXT, bold = true))
        texts.addView(Ui.tv(ctx, desc, 12.5f, Ui.MUTED).apply { setPadding(0, Ui.dp(ctx, 2f), 0, 0) })
        row.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = Ui.dp(ctx, 8f)
        })
        val btn = Ui.button(ctx, action, primary = !ok, small = true)
        btn.setOnClickListener { onClick() }
        row.addView(btn)
        return row
    }
}
