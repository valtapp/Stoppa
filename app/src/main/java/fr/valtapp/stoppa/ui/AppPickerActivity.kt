package fr.valtapp.stoppa.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.checkbox.MaterialCheckBox
import fr.valtapp.stoppa.data.Profile
import fr.valtapp.stoppa.data.StoppaStore
import fr.valtapp.stoppa.engine.Prefs
import fr.valtapp.stoppa.util.AppInfo
import fr.valtapp.stoppa.util.AppLabels

/** Choix des applis bloquées dans un profil. */
class AppPickerActivity : AppCompatActivity() {

    private var profile: Profile? = null
    private var allApps: List<AppInfo> = emptyList()
    private var adapter: AppAdapter? = null
    private var countView: android.widget.TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val profileId = intent.getLongExtra(EXTRA_PROFILE, 0)
        profile = StoppaStore.get(this).getProfile(profileId) ?: run {
            finish()
            return
        }
        val ctx = this
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.BG)
        }
        root.addView(Ui.topBar(ctx, "Applis bloquées") { finish() })

        val p = profile!!
        val info = Ui.vbox(ctx)
        info.setPadding(Ui.dp(ctx, 20f), 0, Ui.dp(ctx, 20f), Ui.dp(ctx, 8f))
        countView = Ui.tv(ctx, summary(p), 14f, Ui.MUTED)
        info.addView(countView)
        if (Prefs.isStrictActive(ctx)) {
            info.addView(Ui.tv(ctx, "🔒 Mode strict actif : la liste est verrouillée.", 13f, Ui.ACCENT, bold = true).apply {
                setPadding(0, Ui.dp(ctx, 6f), 0, 0)
            })
        }
        root.addView(info)

        val search = Ui.editText(ctx, "Rechercher une appli")
        val searchWrap = FrameLayout(ctx).apply {
            setPadding(Ui.dp(ctx, 18f), Ui.dp(ctx, 4f), Ui.dp(ctx, 18f), Ui.dp(ctx, 10f))
        }
        searchWrap.addView(search)
        root.addView(searchWrap)

        val recycler = RecyclerView(ctx).apply {
            layoutManager = LinearLayoutManager(ctx)
            setBackgroundColor(Ui.BG)
        }
        root.addView(recycler, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)

        adapter = AppAdapter()
        recycler.adapter = adapter
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                applyFilter(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        Thread {
            val apps = AppLabels.launchableApps(ctx)
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                allApps = apps
                applyFilter("")
            }
        }.start()
    }

    private fun applyFilter(query: String) {
        val q = query.trim().lowercase()
        val list = if (q.isEmpty()) allApps else allApps.filter { it.label.lowercase().contains(q) || it.pkg.lowercase().contains(q) }
        adapter?.submit(list)
    }

    private fun summary(p: Profile): String {
        return "Profil « ${p.name} » · ${p.blockedApps.size} appli(s) sélectionnée(s). Cochez les applis à bloquer quand ce profil est actif."
    }

    private inner class AppAdapter : RecyclerView.Adapter<AppAdapter.VH>() {
        private var items: List<AppInfo> = emptyList()

        fun submit(list: List<AppInfo>) {
            items = list
            notifyDataSetChanged()
        }

        inner class VH(val row: LinearLayout, val icon: ImageView, val label: android.widget.TextView, val check: MaterialCheckBox) :
            RecyclerView.ViewHolder(row)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val ctx = parent.context
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(Ui.dp(ctx, 18f), Ui.dp(ctx, 10f), Ui.dp(ctx, 14f), Ui.dp(ctx, 10f))
            }
            val icon = ImageView(ctx)
            row.addView(icon, LinearLayout.LayoutParams(Ui.dp(ctx, 40f), Ui.dp(ctx, 40f)).apply { marginEnd = Ui.dp(ctx, 12f) })
            val label = Ui.tv(ctx, "", 15f, Ui.TEXT)
            row.addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            val check = MaterialCheckBox(ctx).apply {
                buttonTintList = android.content.res.ColorStateList.valueOf(Ui.ACCENT)
            }
            row.addView(check, LinearLayout.LayoutParams(Ui.dp(ctx, 44f), Ui.dp(ctx, 44f)))
            return VH(row, icon, label, check)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val app = items[position]
            val p = profile ?: return
            holder.icon.setImageDrawable(app.icon)
            holder.label.text = app.label
            holder.check.setOnCheckedChangeListener(null)
            holder.check.isChecked = app.pkg in p.blockedApps
            holder.check.isEnabled = !Prefs.isStrictActive(this@AppPickerActivity)
            holder.check.setOnCheckedChangeListener { _, checked ->
                if (checked) p.blockedApps.add(app.pkg) else p.blockedApps.remove(app.pkg)
                StoppaStore.get(this@AppPickerActivity).saveProfile(p)
                countView?.text = summary(p)
            }
            holder.row.setOnClickListener { holder.check.toggle() }
        }

        override fun getItemCount(): Int = items.size
    }

    companion object {
        const val EXTRA_PROFILE = "profile_id"
    }
}
