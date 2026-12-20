package fr.valtapp.stoppa.ui

import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import fr.valtapp.stoppa.data.AppLimits
import fr.valtapp.stoppa.data.Formatters
import fr.valtapp.stoppa.data.StoppaStore
import fr.valtapp.stoppa.engine.Prefs
import fr.valtapp.stoppa.engine.UsageAnalyzer
import fr.valtapp.stoppa.engine.UsageTracker
import fr.valtapp.stoppa.util.AppInfo
import fr.valtapp.stoppa.util.AppLabels
import fr.valtapp.stoppa.util.Permissions
import fr.valtapp.stoppa.util.SettingsIntents

/** Limites d'écran par appli : par jour, d'affilé et nombre d'ouvertures. */
class LimitsActivity : AppCompatActivity() {

    private lateinit var container: LinearLayout
    private var apps: List<AppInfo> = emptyList()
    private var usage: Map<String, Long> = emptyMap()
    private var dayStats: UsageAnalyzer.DayResult? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.BG)
        }
        root.addView(Ui.topBar(this, "Limites d'écran") { finish() })
        container = Ui.vbox(this)
        container.setPadding(Ui.dp(this, 18f), 0, Ui.dp(this, 18f), Ui.dp(this, 28f))
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
        }
        scroll.addView(container, android.widget.FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        Thread {
            val list = AppLabels.launchableApps(this)
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                apps = list
                rebuild()
            }
        }.start()
    }

    override fun onResume() {
        super.onResume()
        if (apps.isNotEmpty()) rebuild()
    }

    private fun rebuild() {
        val ctx = this
        container.removeAllViews()
        val locked = Prefs.isStrictActive(ctx)
        val store = StoppaStore.get(ctx)
        val limits = store.getLimits()
        val day = if (Permissions.hasUsageAccess(ctx)) UsageTracker.dayStats(ctx) else null
        dayStats = day
        usage = day?.totals ?: emptyMap()
        val now = System.currentTimeMillis()

        container.addView(Ui.tv(
            ctx,
            "Définissez vos limites par appli : temps maximal par jour, temps maximal d'affilé et nombre d'ouvertures par jour. Le temps quotidien et les ouvertures se remettent à zéro chaque jour. Le temps d'affilé repart à zéro quand vous quittez l'appli. L'accès à l'usage est nécessaire pour mesurer le temps d'écran et les ouvertures ; l'affichage par-dessus les autres applis permet de bloquer les limites même si le service d'accessibilité est coupé.",
            14f, Ui.MUTED
        ).apply { setPadding(0, Ui.dp(ctx, 4f), 0, Ui.dp(ctx, 14f)) })

        if (locked) {
            val banner = Ui.card(ctx, pad = 16).apply {
                setCardBackgroundColor(Ui.ACCENT_SOFT)
                setStrokeColor(Ui.ACCENT)
            }
            banner.addView(Ui.tv(ctx, "Mode strict actif : les limites sont verrouillées jusqu'à la fin.", 14f, Ui.TEXT, bold = true))
            container.addView(banner)
        }

        if (!Permissions.hasUsageAccess(ctx)) {
            val card = Ui.card(ctx).apply { setCardBackgroundColor(Ui.ACCENT_SOFT); setStrokeColor(Ui.ACCENT) }
            card.addView(Ui.tv(ctx, "Accès à l'usage requis", 16f, Ui.TEXT, bold = true))
            card.addView(Ui.tv(
                ctx, "Sans cet accès, Stoppa ne peut pas mesurer le temps d'écran ni le nombre d'ouvertures, et ne peut pas appliquer les limites. Ouvrez l'écran « Accès à l'usage » et autorisez Stoppa.",
                13.5f, Ui.TEXT
            ).apply { setPadding(0, Ui.dp(ctx, 6f), 0, Ui.dp(ctx, 12f)) })
            val btn = Ui.button(ctx, "Ouvrir l'accès à l'usage")
            btn.setOnClickListener { SettingsIntents.openUsageAccess(ctx) }
            card.addView(btn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            container.addView(card)
        }

        // Applis ayant une limite d'abord, puis les autres.
        val sorted = apps.sortedWith(
            compareByDescending<AppInfo> { limits.containsKey(it.pkg) }
                .thenByDescending { usage[it.pkg] ?: 0L }
                .thenBy { it.label.lowercase() }
        )
        val card = Ui.card(ctx, pad = 8)
        for ((i, app) in sorted.withIndex()) {
            if (i > 0) card.addView(Ui.divider(ctx))
            val row = Ui.hbox(ctx).apply {
                setPadding(Ui.dp(ctx, 6f), Ui.dp(ctx, 10f), Ui.dp(ctx, 6f), Ui.dp(ctx, 10f))
                minimumHeight = Ui.dp(ctx, 64f)
            }
            val icon = ImageView(ctx).apply { setImageDrawable(app.icon) }
            row.addView(icon, LinearLayout.LayoutParams(Ui.dp(ctx, 38f), Ui.dp(ctx, 38f)).apply { marginEnd = Ui.dp(ctx, 12f) })
            val col = Ui.vbox(ctx)
            col.addView(Ui.tv(ctx, app.label, 15f, Ui.TEXT, bold = true))
            val used = usage[app.pkg] ?: 0L
            val lim = limits[app.pkg] ?: AppLimits()
            val sub = summary(lim, day?.statsFor(app.pkg, now), day != null)
            col.addView(Ui.tv(ctx, sub, 12.5f, if (lim.hasAny) Ui.ACCENT else Ui.MUTED).apply {
                setPadding(0, Ui.dp(ctx, 3f), 0, 0)
            })
            row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = Ui.dp(ctx, 8f)
            })
            val btn = Ui.button(ctx, if (lim.hasAny) "Modifier" else "Définir", primary = !lim.hasAny, small = true)
            btn.isEnabled = !locked
            if (locked) btn.alpha = 0.4f
            btn.setOnClickListener {
                if (locked) {
                    Toast.makeText(ctx, "Réglages verrouillés par le mode strict.", Toast.LENGTH_SHORT).show()
                } else {
                    limitsDialog(app)
                }
            }
            row.addView(btn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            card.addView(row)
        }
        if (apps.isEmpty()) {
            card.addView(Ui.tv(ctx, "Chargement des applis…", 14f, Ui.MUTED).apply {
                setPadding(Ui.dp(ctx, 8f), Ui.dp(ctx, 16f), Ui.dp(ctx, 8f), Ui.dp(ctx, 16f))
            })
        }
        container.addView(card)
    }

    private fun summary(lim: AppLimits, stats: UsageAnalyzer.Stats?, usageAccess: Boolean): String {
        val parts = ArrayList<String>()
        if (usageAccess && stats != null) {
            parts.add("${Formatters.duration(stats.totalMs)} aujourd'hui")
            parts.add("${stats.opens} ouverture(s)")
            if (stats.streakMs >= 60_000L) parts.add("affilé ${Formatters.duration(stats.streakMs)}")
        }
        if (lim.minutes > 0) parts.add("Jour : ${lim.minutes} min")
        if (lim.streakMinutes > 0) parts.add("Affilé : ${lim.streakMinutes} min")
        if (lim.opens > 0) parts.add("Ouvertures : ${lim.opens}/jour")
        return if (parts.isEmpty()) "Aucune limite" else parts.joinToString(" · ")
    }

    private fun limitsDialog(app: AppInfo) {
        val ctx = this
        val store = StoppaStore.get(ctx)
        val current = store.getLimits()[app.pkg] ?: AppLimits()
        val dailyEdit = Ui.editText(ctx, "0 ou vide = pas de limite", InputType.TYPE_CLASS_NUMBER)
        val streakEdit = Ui.editText(ctx, "0 ou vide = pas de limite", InputType.TYPE_CLASS_NUMBER)
        val opensEdit = Ui.editText(ctx, "0 ou vide = pas de limite", InputType.TYPE_CLASS_NUMBER)
        if (current.minutes > 0) dailyEdit.setText(current.minutes.toString())
        if (current.streakMinutes > 0) streakEdit.setText(current.streakMinutes.toString())
        if (current.opens > 0) opensEdit.setText(current.opens.toString())

        val wrap = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 20f), Ui.dp(ctx, 8f), Ui.dp(ctx, 20f), 0)
        }
        fun addField(label: String, edit: android.widget.EditText, hint: String) {
            wrap.addView(Ui.tv(ctx, label, 14f, Ui.TEXT, bold = true).apply {
                setPadding(0, Ui.dp(ctx, 10f), 0, Ui.dp(ctx, 4f))
            })
            wrap.addView(edit)
            wrap.addView(Ui.tv(ctx, hint, 12f, Ui.MUTED).apply {
                setPadding(0, Ui.dp(ctx, 3f), 0, 0)
            })
        }
        wrap.addView(Ui.tv(ctx, app.label, 16f, Ui.ACCENT, bold = true))
        addField("Temps maximal par jour (minutes)", dailyEdit, "Bloque l'appli jusqu'au lendemain quand le temps du jour est atteint.")
        addField("Temps maximal d'affilé (minutes)", streakEdit, "Bloque l'appli quand vous l'utilisez sans interruption. Le compteur repart à zéro quand vous quittez l'appli.")
        addField("Nombre maximal d'ouvertures par jour", opensEdit, "Bloque l'appli à l'ouverture suivante, jusqu'au lendemain.")

        val scroll = ScrollView(ctx).apply {
            addView(wrap, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        val builder = MaterialAlertDialogBuilder(ctx)
            .setTitle("Limites d'écran")
            .setView(scroll)
            .setPositiveButton("Enregistrer") { _, _ ->
                val minutes = (dailyEdit.text.toString().trim().toIntOrNull() ?: 0).coerceIn(0, 1440)
                val streak = (streakEdit.text.toString().trim().toIntOrNull() ?: 0).coerceIn(0, 1440)
                val opens = (opensEdit.text.toString().trim().toIntOrNull() ?: 0).coerceIn(0, 1000)
                store.setLimits(app.pkg, minutes, streak, opens)
                rebuild()
            }
            .setNegativeButton("Annuler", null)
        if (current.hasAny) {
            builder.setNeutralButton("Supprimer les limites") { _, _ ->
                store.setLimits(app.pkg, 0, 0, 0)
                rebuild()
            }
        }
        builder.show()
    }
}
