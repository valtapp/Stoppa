package fr.valtapp.stoppa.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import fr.valtapp.stoppa.data.Formatters
import fr.valtapp.stoppa.data.Schedule
import fr.valtapp.stoppa.data.StoppaStore
import fr.valtapp.stoppa.engine.Prefs
import fr.valtapp.stoppa.engine.ScheduleEngine
import fr.valtapp.stoppa.engine.WifiHelper
import fr.valtapp.stoppa.util.Permissions

class SchedulesFragment : Fragment(), Refreshable {

    private var container: LinearLayout? = null
    private var pendingSsidEdit: EditText? = null

    private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val ctx = context ?: return@registerForActivityResult
        val edit = pendingSsidEdit
        pendingSsidEdit = null
        if (granted && edit != null) {
            val ssid = WifiHelper.currentSsid(ctx)
            if (ssid != null) {
                edit.setText(ssid)
            } else {
                Toast.makeText(ctx, "Aucun Wi-Fi nommé détecté. Activez la localisation (GPS) puis réessayez.", Toast.LENGTH_LONG).show()
            }
        } else if (!granted) {
            Toast.makeText(ctx, "Sans autorisation de localisation, Android masque le nom du Wi-Fi. Vous pouvez le saisir à la main.", Toast.LENGTH_LONG).show()
        }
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
        val activity = requireActivity() as AppCompatActivity
        val store = StoppaStore.get(ctx)
        val schedules = store.getSchedules()
        val profiles = store.getProfiles().associateBy { it.id }
        val locked = Prefs.isStrictActive(ctx)

        col.addView(Ui.screenTitle(ctx, "Plannings"))
        col.addView(Ui.screenSubtitle(ctx, "Bloquez automatiquement selon l'heure, les jours, des dates précises (examens, vacances) ou le réseau Wi-Fi."))

        if (locked) {
            val banner = Ui.card(ctx, pad = 16).apply {
                setCardBackgroundColor(Ui.ACCENT_SOFT)
                setStrokeColor(Ui.ACCENT)
            }
            banner.addView(Ui.tv(ctx, "Mode strict actif : les plannings sont verrouillés jusqu'à la fin.", 14f, Ui.TEXT, bold = true))
            col.addView(banner)
        }

        val addBtn = Ui.button(ctx, "＋ Nouveau planning")
        addBtn.isEnabled = !locked
        if (locked) addBtn.alpha = 0.5f
        addBtn.setOnClickListener {
            if (profiles.isEmpty()) {
                Toast.makeText(ctx, "Créez d'abord un profil.", Toast.LENGTH_SHORT).show()
            } else {
                editDialog(activity, null, profiles.keys.toList())
            }
        }
        col.addView(addBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = Ui.dp(ctx, 14f)
        })

        if (schedules.isEmpty()) {
            val empty = Ui.card(ctx)
            empty.addView(Ui.tv(ctx, "Aucun planning", 17f, Ui.TEXT, bold = true))
            empty.addView(Ui.tv(
                ctx,
                "Exemples :\n" +
                    "• « Travail » : lundi au vendredi, 9 h – 18 h, profil Travail, sur le Wi-Fi du bureau.\n" +
                    "• « Révisions » : du 1er au 20 juin, en continu, profil Étude.\n" +
                    "• « Nuit » : tous les jours de 22 h à 7 h, profil Nuit.",
                14f, Ui.MUTED
            ).apply { setPadding(0, Ui.dp(ctx, 8f), 0, 0) })
            col.addView(empty)
            return
        }

        val now = System.currentTimeMillis()
        val ssid = WifiHelper.currentSsid(ctx)
        for (s in schedules) {
            val activeNow = ScheduleEngine.isActive(s, now, ssid)
            val card = Ui.card(ctx)
            val top = Ui.hbox(ctx)
            val titles = Ui.vbox(ctx)
            val nameRow = Ui.hbox(ctx)
            nameRow.addView(Ui.tv(ctx, s.name, 17f, Ui.TEXT, bold = true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            if (activeNow) {
                nameRow.addView(Ui.badge(ctx, "EN COURS", Ui.GREEN, Ui.GREEN_SOFT).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        marginStart = Ui.dp(ctx, 8f)
                    }
                })
            }
            titles.addView(nameRow)
            titles.addView(Ui.tv(
                ctx, ScheduleEngine.describe(s, profiles[s.profileId]?.name ?: "Profil supprimé"),
                13f, Ui.MUTED
            ).apply { setPadding(0, Ui.dp(ctx, 4f), 0, 0) })
            top.addView(titles, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = Ui.dp(ctx, 10f)
            })
            val sw = Ui.switch(ctx, s.enabled)
            sw.isEnabled = !locked
            sw.setOnCheckedChangeListener { _, checked ->
                if (locked) {
                    sw.isChecked = !checked
                    Toast.makeText(ctx, "Réglages verrouillés par le mode strict.", Toast.LENGTH_SHORT).show()
                } else {
                    store.saveSchedule(s.copy(enabled = checked))
                    refresh()
                }
            }
            top.addView(sw)
            card.addView(top)

            val actions = Ui.hbox(ctx).apply { setPadding(0, Ui.dp(ctx, 14f), 0, 0) }
            val edit = Ui.button(ctx, "Modifier", primary = false, small = true)
            edit.isEnabled = !locked
            if (locked) edit.alpha = 0.4f
            edit.setOnClickListener {
                if (locked) Toast.makeText(ctx, "Réglages verrouillés par le mode strict.", Toast.LENGTH_SHORT).show()
                else editDialog(activity, s, profiles.keys.toList())
            }
            actions.addView(edit, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = Ui.dp(ctx, 8f)
            })
            val del = Ui.button(ctx, "Supprimer", primary = false, small = true)
            del.isEnabled = !locked
            if (locked) del.alpha = 0.4f
            del.setOnClickListener {
                if (locked) Toast.makeText(ctx, "Réglages verrouillés par le mode strict.", Toast.LENGTH_SHORT).show()
                else {
                    MaterialAlertDialogBuilder(ctx)
                        .setTitle("Supprimer « ${s.name} » ?")
                        .setPositiveButton("Supprimer") { _, _ ->
                            store.deleteSchedule(s.id)
                            refresh()
                        }
                        .setNegativeButton("Annuler", null)
                        .show()
                }
            }
            actions.addView(del, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            card.addView(actions)
            col.addView(card)
        }
    }

    private fun editDialog(activity: AppCompatActivity, existing: Schedule?, profileIds: List<Long>) {
        val ctx = activity
        val store = StoppaStore.get(ctx)
        val profiles = profileIds.mapNotNull { store.getProfile(it) }
        if (profiles.isEmpty()) return
        val editable = existing ?: Schedule(name = "", profileId = profiles.first().id, daysMask = 0x1F, startMinute = 9 * 60, endMinute = 18 * 60)

        var daysMask = editable.daysMask
        var startMin = editable.startMinute
        var endMin = editable.endMinute
        var dateStart: String? = editable.dateStart
        var dateEnd: String? = editable.dateEnd

        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 20f), Ui.dp(ctx, 8f), Ui.dp(ctx, 20f), Ui.dp(ctx, 8f))
        }

        val nameEdit = Ui.editText(ctx, "Nom (ex. Travail, Révisions, Nuit)")
        nameEdit.setText(editable.name)
        col.addView(Ui.fieldLabel(ctx, "Nom du planning"))
        col.addView(nameEdit)

        col.addView(Ui.fieldLabel(ctx, "Profil à appliquer"))
        val profileSpinner = Spinner(ctx)
        profileSpinner.adapter = spinnerAdapter(ctx, profiles.map { it.name })
        profileSpinner.setSelection(profiles.indexOfFirst { it.id == editable.profileId }.coerceAtLeast(0))
        col.addView(profileSpinner)

        col.addView(Ui.fieldLabel(ctx, "Jours de la semaine"))
        val daysScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
        }
        val daysRow = Ui.hbox(ctx)
        val dayNames = listOf("L", "M", "M", "J", "V", "S", "D")
        for (i in 0..6) {
            val cb = android.widget.CheckBox(ctx).apply {
                text = dayNames[i]
                textSize = 14f
                setTextColor(Ui.TEXT)
                buttonTintList = android.content.res.ColorStateList.valueOf(Ui.ACCENT)
                isChecked = ScheduleEngine.dayEnabled(editable.daysMask, i)
                setPadding(Ui.dp(ctx, 4f), Ui.dp(ctx, 4f), Ui.dp(ctx, 8f), Ui.dp(ctx, 4f))
                setOnCheckedChangeListener { _, checked ->
                    daysMask = if (checked) daysMask or (1 shl i) else daysMask and (1 shl i).inv()
                }
            }
            daysRow.addView(cb, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        daysScroll.addView(daysRow, android.widget.FrameLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        col.addView(daysScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // Heures
        col.addView(Ui.fieldLabel(ctx, "Plage horaire (début = fin : toute la journée)"))
        val startBtn = Ui.button(ctx, "Début ${Formatters.timeHm(startMin)}", primary = false, small = true)
        val endBtn = Ui.button(ctx, "Fin ${Formatters.timeHm(endMin)}", primary = false, small = true)
        startBtn.setOnClickListener {
            TimePickerDialog(ctx, { _, h, m ->
                startMin = h * 60 + m
                startBtn.text = "Début ${Formatters.timeHm(startMin)}"
            }, startMin / 60, startMin % 60, true).show()
        }
        endBtn.setOnClickListener {
            TimePickerDialog(ctx, { _, h, m ->
                endMin = h * 60 + m
                endBtn.text = "Fin ${Formatters.timeHm(endMin)}"
            }, endMin / 60, endMin % 60, true).show()
        }
        col.addView(startBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(ctx, 4f)
            bottomMargin = Ui.dp(ctx, 6f)
        })
        col.addView(endBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // Dates précises
        col.addView(Ui.fieldLabel(ctx, "Période de dates précise (facultatif : examens, vacances)"))
        val startDateBtn = Ui.button(ctx, if (dateStart != null) "Du ${Formatters.dateFr(dateStart)}" else "À partir du…", primary = false, small = true)
        val endDateBtn = Ui.button(ctx, if (dateEnd != null) "Au ${Formatters.dateFr(dateEnd)}" else "Jusqu'au…", primary = false, small = true)
        fun pickDate(target: String?, onPicked: (String) -> Unit) {
            val cal = java.util.Calendar.getInstance()
            if (target != null) {
                try {
                    val d = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(target)
                    if (d != null) cal.time = d
                } catch (_: Exception) {
                }
            }
            DatePickerDialog(ctx, { _, y, m, d ->
                onPicked(String.format(java.util.Locale.US, "%04d-%02d-%02d", y, m + 1, d))
            }, cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH)).show()
        }
        startDateBtn.setOnClickListener {
            pickDate(dateStart) { v ->
                dateStart = v
                startDateBtn.text = "Du ${Formatters.dateFr(v)}"
            }
        }
        endDateBtn.setOnClickListener {
            pickDate(dateEnd) { v ->
                dateEnd = v
                endDateBtn.text = "Au ${Formatters.dateFr(v)}"
            }
        }
        col.addView(startDateBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(ctx, 4f)
            bottomMargin = Ui.dp(ctx, 6f)
        })
        col.addView(endDateBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val clearDates = Ui.tv(ctx, "Effacer la période de dates", 13f, Ui.ACCENT, bold = true).apply {
            setPadding(0, Ui.dp(ctx, 10f), 0, 0)
            setOnClickListener {
                dateStart = null
                dateEnd = null
                startDateBtn.text = "À partir du…"
                endDateBtn.text = "Jusqu'au…"
            }
        }
        col.addView(clearDates)

        // Wi-Fi
        col.addView(Ui.fieldLabel(ctx, "Lieu / réseau Wi-Fi"))
        val wifiSpinner = Spinner(ctx)
        val wifiModes = listOf("Partout (aucune condition de Wi-Fi)", "Seulement sur ces réseaux Wi-Fi", "Sauf sur ces réseaux Wi-Fi")
        wifiSpinner.adapter = spinnerAdapter(ctx, wifiModes)
        wifiSpinner.setSelection(when (editable.wifiMode) { "only" -> 1; "except" -> 2; else -> 0 })
        col.addView(wifiSpinner)
        val ssidEdit = Ui.editText(ctx, "Noms des Wi-Fi séparés par des virgules")
        ssidEdit.setText(editable.wifiSsids.joinToString(", "))
        col.addView(ssidEdit)
        val currentWifiBtn = Ui.button(ctx, "Utiliser le Wi-Fi actuel", primary = false, small = true)
        currentWifiBtn.setOnClickListener {
            if (!Permissions.hasLocationPermission(ctx)) {
                pendingSsidEdit = ssidEdit
                locationPermission.launch(android.Manifest.permission.ACCESS_FINE_LOCATION)
            } else {
                val ssid = WifiHelper.currentSsid(ctx)
                if (ssid == null) {
                    Toast.makeText(ctx, "Aucun Wi-Fi nommé détecté. Vérifiez que le Wi-Fi et la localisation sont activés.", Toast.LENGTH_LONG).show()
                } else {
                    val existingSsids = ssidEdit.text.toString().split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    if (existingSsids.none { it.equals(ssid, true) }) {
                        ssidEdit.setText((existingSsids + ssid).joinToString(", "))
                    }
                }
            }
        }
        col.addView(currentWifiBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        col.addView(Ui.tv(
            ctx, "Android exige l'autorisation de localisation pour lire le nom du Wi-Fi. Aucune position n'est enregistrée par Stoppa.",
            12f, Ui.MUTED
        ).apply { setPadding(0, Ui.dp(ctx, 6f), 0, 0) })

        val scroll = ScrollView(ctx).apply {
            addView(col, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }

        MaterialAlertDialogBuilder(ctx)
            .setTitle(if (existing == null) "Nouveau planning" else "Modifier le planning")
            .setView(scroll)
            .setPositiveButton("Enregistrer") { _, _ ->
                val name = nameEdit.text.toString().trim().ifEmpty { "Planning" }
                val profileId = profiles[profileSpinner.selectedItemPosition.coerceIn(0, profiles.size - 1)].id
                val ssids = ssidEdit.text.toString().split(",", ";").map { it.trim().trim('"') }.filter { it.isNotEmpty() }
                val wifiMode = when (wifiSpinner.selectedItemPosition) { 1 -> "only"; 2 -> "except"; else -> "any" }
                if (daysMask == 0) {
                    Toast.makeText(ctx, "Cochez au moins un jour.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (dateStart != null && dateEnd != null && dateStart!! > dateEnd!!) {
                    Toast.makeText(ctx, "La date de début doit être avant la date de fin.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (wifiMode != "any" && ssids.isEmpty()) {
                    Toast.makeText(ctx, "Indiquez au moins un nom de Wi-Fi, ou choisissez « Partout ».", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                store.saveSchedule(
                    editable.copy(
                        name = name,
                        profileId = profileId,
                        daysMask = daysMask,
                        startMinute = startMin,
                        endMinute = endMin,
                        dateStart = dateStart,
                        dateEnd = dateEnd,
                        wifiMode = wifiMode,
                        wifiSsids = ssids.toMutableList()
                    )
                )
                refresh()
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    private fun spinnerAdapter(ctx: android.content.Context, items: List<String>): ArrayAdapter<String> {
        return object : ArrayAdapter<String>(ctx, android.R.layout.simple_spinner_item, items) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getView(position, convertView, parent) as TextView
                v.setTextColor(Ui.TEXT)
                v.textSize = 15f
                v.isSingleLine = false
                v.maxLines = 2
                v.setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 12f), Ui.dp(ctx, 12f), Ui.dp(ctx, 12f))
                val bg = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = Ui.dp(ctx, 12f).toFloat()
                    setColor(Ui.SURFACE2)
                    setStroke(Ui.dp(ctx, 1f), Ui.OUTLINE)
                }
                v.background = bg
                return v
            }

            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getDropDownView(position, convertView, parent) as TextView
                v.setTextColor(Ui.TEXT)
                v.textSize = 15f
                v.setPadding(Ui.dp(ctx, 14f), Ui.dp(ctx, 12f), Ui.dp(ctx, 14f), Ui.dp(ctx, 12f))
                v.setBackgroundColor(Ui.SURFACE)
                return v
            }
        }.apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
    }
}
