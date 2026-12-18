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
import fr.valtapp.stoppa.data.Formatters
import fr.valtapp.stoppa.data.StoppaStore
import fr.valtapp.stoppa.engine.Prefs
import fr.valtapp.stoppa.engine.UsageTracker
import fr.valtapp.stoppa.util.AppInfo
import fr.valtapp.stoppa.util.AppLabels
import fr.valtapp.stoppa.util.Permissions
import fr.valtapp.stoppa.util.SettingsIntents

/** Limites quotidiennes de temps d'écran par appli. */
class LimitsActivity : AppCompatActivity() {

    private lateinit var container: LinearLayout
    private var apps: List<AppInfo> = emptyList()
    private var usage: Map<String, Long> = emptyMap()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.BG)
        }
        root.addView(Ui.topBar(this, "Limites quotidiennes") { finish() })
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
        usage = if (Permissions.hasUsageAccess(ctx)) UsageTracker.todayUsage(ctx) else emptyMap()

        container.addView(Ui.tv(
            ctx,
            "Définissez un temps maximum par jour pour une appli. Quand la limite est atteinte, Stoppa bloque l'appli jusqu'au lendemain. L'accès à l'usage est nécessaire pour mesurer le temps d'écran.",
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
                ctx, "Sans cet accès, Stoppa ne peut pas mesurer le temps d'écran ni appliquer les limites. Ouvrez l'écran « Accès à l'usage » et autorisez Stoppa.",
                13.5f, Ui.TEXT
            ).apply { setPadding(0, Ui.dp(ctx, 6f), 0, Ui.dp(ctx, 12f)) })
            val btn = Ui.button(ctx, "Ouvrir l'accès à l'usage")
            btn.setOnClickListener { SettingsIntents.openUsageAccess(ctx) }
            card.addView(btn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            container.addView(card)
        }

        // Applis ayant une limite d'abord, puis les autres.
        val sorted = apps.sortedWith(compareByDescending<AppInfo> { limits.containsKey(it.pkg) }.thenByDescending { usage[it.pkg] ?: 0L }.thenBy { it.label.lowercase() })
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
            val limit = limits[app.pkg] ?: 0
            val sub = when {
                limit > 0 -> "${
                    if (Permissions.hasUsageAccess(ctx)) Formatters.duration(used) + " aujourd'hui · " else ""
                }limite : $limit min/jour"
                Permissions.hasUsageAccess(ctx) -> "${Formatters.duration(used)} aujourd'hui"
                else -> "Aucune limite"
            }
            col.addView(Ui.tv(ctx, sub, 12.5f, if (limit > 0) Ui.ACCENT else Ui.MUTED).apply {
                setPadding(0, Ui.dp(ctx, 3f), 0, 0)
            })
            row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = Ui.dp(ctx, 8f)
            })
            val btn = Ui.button(ctx, if (limit > 0) "Modifier" else "Définir", primary = limit == 0, small = true)
            btn.isEnabled = !locked
            if (locked) btn.alpha = 0.4f
            btn.setOnClickListener {
                if (locked) {
                    Toast.makeText(ctx, "Réglages verrouillés par le mode strict.", Toast.LENGTH_SHORT).show()
                } else {
                    limitDialog(app)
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

    private fun limitDialog(app: AppInfo) {
        val ctx = this
        val store = StoppaStore.get(ctx)
        val current = store.getLimits()[app.pkg] ?: 0
        val edit = Ui.editText(ctx, "Minutes par jour (ex. 30)", InputType.TYPE_CLASS_NUMBER)
        if (current > 0) edit.setText(current.toString())
        val wrap = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(Ui.dp(ctx, 20f), Ui.dp(ctx, 8f), Ui.dp(ctx, 20f), 0)
        }
        wrap.addView(Ui.tv(ctx, "${app.label} — 0 ou vide = pas de limite", 13f, Ui.MUTED))
        wrap.addView(edit)
        val builder = MaterialAlertDialogBuilder(ctx)
            .setTitle("Limite quotidienne")
            .setView(wrap)
            .setPositiveButton("Enregistrer") { _, _ ->
                val minutes = edit.text.toString().trim().toIntOrNull() ?: 0
                store.setLimit(app.pkg, minutes.coerceIn(0, 1440))
                rebuild()
            }
            .setNegativeButton("Annuler", null)
        if (current > 0) {
            builder.setNeutralButton("Supprimer la limite") { _, _ ->
                store.setLimit(app.pkg, 0)
                rebuild()
            }
        }
        builder.show()
    }
}
