package fr.valtapp.stoppa.ui

import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import fr.valtapp.stoppa.data.Formatters
import fr.valtapp.stoppa.data.StoppaStore
import fr.valtapp.stoppa.engine.UsageTracker
import fr.valtapp.stoppa.util.AppInfo
import fr.valtapp.stoppa.util.AppLabels
import fr.valtapp.stoppa.util.Permissions
import fr.valtapp.stoppa.util.SettingsIntents
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class StatsFragment : Fragment(), Refreshable {

    private var container: LinearLayout? = null
    private var apps: List<AppInfo> = emptyList()
    private var appsLoading = false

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
        if (apps.isEmpty() && !appsLoading) {
            appsLoading = true
            Thread {
                val list = AppLabels.launchableApps(ctx)
                activity?.runOnUiThread {
                    apps = list
                    appsLoading = false
                    if (isAdded) refresh()
                }
            }.start()
        }
        col.removeAllViews()
        val store = StoppaStore.get(ctx)
        val usageAccess = Permissions.hasUsageAccess(ctx)

        col.addView(Ui.screenTitle(ctx, "Statistiques"))
        col.addView(Ui.screenSubtitle(ctx, "Temps d'écran, limites et blocages. Tout reste sur votre téléphone."))

        if (!usageAccess) {
            val card = Ui.card(ctx).apply { setCardBackgroundColor(Ui.ACCENT_SOFT); setStrokeColor(Ui.ACCENT) }
            card.addView(Ui.tv(ctx, "Accès à l'usage requis", 16f, Ui.TEXT, bold = true))
            card.addView(Ui.tv(
                ctx, "Autorisez Stoppa dans « Accès à l'usage » pour mesurer votre temps d'écran et appliquer les limites quotidiennes.",
                13.5f, Ui.TEXT
            ).apply { setPadding(0, Ui.dp(ctx, 6f), 0, Ui.dp(ctx, 12f)) })
            val btn = Ui.button(ctx, "Ouvrir l'accès à l'usage")
            btn.setOnClickListener { SettingsIntents.openUsageAccess(ctx) }
            card.addView(btn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            col.addView(card)
        }

        val usageMap: Map<String, Long> = if (usageAccess) UsageTracker.todayUsage(ctx) else emptyMap()
        val totalToday = usageMap.values.sum()
        val week = if (usageAccess) UsageTracker.dailyTotals(ctx, 7) else emptyList()
        val blocksToday = store.countBlocksToday()
        val blocksWeek = store.countBlocksSince(System.currentTimeMillis() - 7L * 86400000L)

        // ----- Aujourd'hui -----
        col.addView(Ui.sectionTitle(ctx, "Aujourd'hui"))
        val todayCard = Ui.card(ctx)
        val row = Ui.hbox(ctx)
        val left = Ui.vbox(ctx)
        left.addView(Ui.tv(ctx, if (usageAccess) Formatters.duration(totalToday) else "—", 28f, Ui.TEXT, bold = true))
        left.addView(Ui.tv(ctx, "Temps d'écran total", 13f, Ui.MUTED).apply { setPadding(0, Ui.dp(ctx, 2f), 0, 0) })
        row.addView(left, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f).apply {
            marginEnd = Ui.dp(ctx, 10f)
        })
        val right = Ui.vbox(ctx)
        right.addView(Ui.tv(ctx, "$blocksToday", 28f, Ui.ACCENT, bold = true))
        right.addView(Ui.tv(ctx, "Blocages", 13f, Ui.MUTED).apply { setPadding(0, Ui.dp(ctx, 2f), 0, 0) })
        row.addView(right, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        todayCard.addView(row)
        col.addView(todayCard)

        // ----- 7 derniers jours -----
        if (usageAccess && week.isNotEmpty()) {
            col.addView(Ui.sectionTitle(ctx, "7 derniers jours"))
            val chartCard = Ui.card(ctx)
            val max = week.maxOfOrNull { it.ms } ?: 0L
            val bars = Ui.hbox(ctx).apply {
                gravity = Gravity.BOTTOM
            }
            val labels = SimpleDateFormat("EEE", Locale.FRANCE)
            val nowDay = Formatters.startOfDay(System.currentTimeMillis())
            for (d in week) {
                val colBar = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
                }
                val barHeight = if (max > 0) (d.ms.toFloat() / max * Ui.dp(ctx, 96f)).toInt().coerceAtLeast(if (d.ms > 0) Ui.dp(ctx, 4f) else Ui.dp(ctx, 2f)) else Ui.dp(ctx, 2f)
                val bar = View(ctx).apply {
                    background = GradientDrawable().apply {
                        cornerRadius = Ui.dp(ctx, 6f).toFloat()
                        setColor(if (d.dayStart == nowDay) Ui.ACCENT else Ui.SURFACE2)
                    }
                }
                colBar.addView(bar, LinearLayout.LayoutParams(Ui.dp(ctx, 22f), barHeight))
                val cal = Calendar.getInstance().apply { timeInMillis = d.dayStart }
                val dayLabel = labels.format(cal.time).replaceFirstChar { it.uppercase() }.take(3)
                val dayTv = Ui.tv(ctx, dayLabel, 11.5f, if (d.dayStart == nowDay) Ui.TEXT else Ui.MUTED, bold = d.dayStart == nowDay).apply {
                    gravity = Gravity.CENTER
                    setPadding(0, Ui.dp(ctx, 6f), 0, 0)
                }
                Ui.autoSize(dayTv, 9f, 12f)
                colBar.addView(dayTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                val minTv = Ui.tv(ctx, if (d.ms > 0) "${d.ms / 60000}′" else "0", 10.5f, Ui.MUTED).apply {
                    gravity = Gravity.CENTER
                    setPadding(0, Ui.dp(ctx, 1f), 0, 0)
                }
                Ui.autoSize(minTv, 9f, 11f)
                colBar.addView(minTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                bars.addView(colBar, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }
            chartCard.addView(bars)
            col.addView(chartCard)
        }

        // ----- Temps par appli -----
        col.addView(Ui.sectionTitle(ctx, "Temps par appli aujourd'hui"))
        val appsCard = Ui.card(ctx, pad = 10)
        if (!usageAccess) {
            appsCard.addView(Ui.tv(ctx, "Autorisez l'accès à l'usage pour voir le détail.", 14f, Ui.MUTED).apply {
                setPadding(Ui.dp(ctx, 6f), Ui.dp(ctx, 10f), Ui.dp(ctx, 6f), Ui.dp(ctx, 10f))
            })
        } else {
            val limits = store.getLimits()
            val byPkg = usageMap.entries.filter { it.value >= 1000 && !isSystemPkg(it.key) }.sortedByDescending { it.value }
            val listed = ArrayList<Triple<String, String, Long>>()
            val known = apps.associateBy { it.pkg }
            for (e in byPkg) {
                val label = known[e.key]?.label ?: AppLabels.label(ctx, e.key)
                listed.add(Triple(e.key, label, e.value))
            }
            if (listed.isEmpty()) {
                appsCard.addView(Ui.tv(ctx, "Aucune utilisation enregistrée aujourd'hui pour l'instant.", 14f, Ui.MUTED).apply {
                    setPadding(Ui.dp(ctx, 6f), Ui.dp(ctx, 10f), Ui.dp(ctx, 6f), Ui.dp(ctx, 10f))
                })
            }
            for ((i, item) in listed.take(15).withIndex()) {
                if (i > 0) appsCard.addView(Ui.divider(ctx))
                val rowApp = Ui.hbox(ctx).apply {
                    setPadding(Ui.dp(ctx, 6f), Ui.dp(ctx, 8f), Ui.dp(ctx, 6f), Ui.dp(ctx, 8f))
                }
                val info = known[item.first]
                if (info != null) {
                    val icon = ImageView(ctx).apply { setImageDrawable(info.icon) }
                    rowApp.addView(icon, LinearLayout.LayoutParams(Ui.dp(ctx, 36f), Ui.dp(ctx, 36f)).apply { marginEnd = Ui.dp(ctx, 12f) })
                }
                val colApp = Ui.vbox(ctx)
                colApp.addView(Ui.tv(ctx, item.second, 15f, Ui.TEXT, bold = true))
                val fraction = if (totalToday > 0) (item.third.toFloat() / totalToday).coerceIn(0.02f, 1f) else 0f
                val barRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, Ui.dp(ctx, 6f), 0, 0)
                }
                val fill = View(ctx).apply {
                    background = GradientDrawable().apply {
                        cornerRadius = Ui.dp(ctx, 4f).toFloat()
                        setColor(if (limits[item.first]?.hasAny == true) Ui.ACCENT else Ui.GREEN)
                    }
                }
                barRow.addView(fill, LinearLayout.LayoutParams(0, Ui.dp(ctx, 6f), fraction))
                barRow.addView(View(ctx), LinearLayout.LayoutParams(0, Ui.dp(ctx, 6f), (1f - fraction).coerceAtLeast(0.001f)))
                colApp.addView(barRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                val limit = limits[item.first]
                if (limit != null && limit.hasAny) {
                    val parts = ArrayList<String>()
                    if (limit.minutes > 0) parts.add("Jour : ${limit.minutes} min")
                    if (limit.streakMinutes > 0) parts.add("Affilé : ${limit.streakMinutes} min")
                    if (limit.opens > 0) parts.add("${limit.opens} ouvertures/jour")
                    colApp.addView(Ui.tv(ctx, "Limites : " + parts.joinToString(" · "), 11.5f, Ui.ACCENT).apply {
                        setPadding(0, Ui.dp(ctx, 4f), 0, 0)
                    })
                }
                rowApp.addView(colApp, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = Ui.dp(ctx, 8f)
                })
                rowApp.addView(Ui.tv(ctx, Formatters.duration(item.third), 13.5f, Ui.TEXT, bold = true))
                appsCard.addView(rowApp)
            }
        }
        col.addView(appsCard)

        // ----- Blocages -----
        col.addView(Ui.sectionTitle(ctx, "Blocages"))
        val blocksCard = Ui.card(ctx)
        blocksCard.addView(Ui.tv(ctx, "$blocksToday blocage(s) aujourd'hui · $blocksWeek sur 7 jours", 15f, Ui.TEXT, bold = true))
        val top = store.topBlockedSince(System.currentTimeMillis() - 7L * 86400000L, 5)
        if (top.isEmpty()) {
            blocksCard.addView(Ui.tv(ctx, "Aucun blocage enregistré pour l'instant. Stoppa compte chaque fois qu'une appli ou une page bloquée a été interceptée.", 13.5f, Ui.MUTED).apply {
                setPadding(0, Ui.dp(ctx, 6f), 0, 0)
            })
        } else {
            for (t in top) {
                val r = Ui.hbox(ctx).apply { setPadding(0, Ui.dp(ctx, 8f), 0, 0) }
                r.addView(Ui.tv(ctx, t.label, 14f, Ui.TEXT), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = Ui.dp(ctx, 8f)
                })
                r.addView(Ui.tv(ctx, "${t.count}×", 14f, Ui.ACCENT, bold = true))
                blocksCard.addView(r)
            }
        }
        col.addView(blocksCard)
    }

    private fun isSystemPkg(pkg: String): Boolean {
        return pkg == "com.android.systemui" || pkg == requireContext().packageName || pkg == "android" ||
            pkg.contains("launcher", true) || pkg.contains("inputmethod", true)
    }
}
