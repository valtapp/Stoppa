package fr.valtapp.stoppa.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import fr.valtapp.stoppa.data.Formatters
import fr.valtapp.stoppa.data.Profile
import fr.valtapp.stoppa.data.StoppaStore
import fr.valtapp.stoppa.engine.Prefs
import fr.valtapp.stoppa.service.StoppaAccessibilityService
import fr.valtapp.stoppa.util.Permissions
import fr.valtapp.stoppa.util.SettingsIntents

class BlockFragment : Fragment(), Refreshable {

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
        val activity = requireActivity() as AppCompatActivity
        val store = StoppaStore.get(ctx)
        val profiles = store.getProfiles()
        val session = Prefs.session(ctx)
        val locked = session.isStrict

        col.addView(Ui.screenTitle(ctx, "Bloquer"))
        col.addView(Ui.screenSubtitle(ctx, "Choisissez un profil, puis les applis et les sites à bloquer."))

        if (locked) {
            val banner = Ui.card(ctx, pad = 16).apply {
                setCardBackgroundColor(Ui.ACCENT_SOFT)
                setStrokeColor(Ui.ACCENT)
            }
            banner.addView(Ui.tv(
                ctx,
                "Mode strict actif jusqu'à ${Formatters.clock(session.endAt)}. Les profils, applis, sites et limites sont verrouillés jusqu'à la fin.",
                14f, Ui.TEXT, bold = true
            ))
            col.addView(banner)
        }

        if (profiles.isEmpty()) {
            val empty = Ui.card(ctx)
            empty.addView(Ui.tv(ctx, "Aucun profil", 17f, Ui.TEXT, bold = true))
            empty.addView(Ui.tv(ctx, "Créez-en un ci-dessous pour choisir vos applis et sites à bloquer.", 14f, Ui.MUTED).apply {
                setPadding(0, Ui.dp(ctx, 6f), 0, 0)
            })
            col.addView(empty)
            val newBtn = Ui.button(ctx, "＋ Nouveau profil")
            newBtn.setOnClickListener { newProfileDialog(activity) }
            col.addView(newBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            return
        }

        var selectedId = Prefs.selectedProfile(ctx)
        if (profiles.none { it.id == selectedId }) {
            selectedId = profiles.first().id
            Prefs.setSelectedProfile(ctx, selectedId)
        }
        val selected = profiles.first { it.id == selectedId }

        // ----- Sélecteur de profils -----
        val hscroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
        }
        val chips = Ui.hbox(ctx)
        for (p in profiles) {
            val chip = Ui.pill(ctx, p.name, p.id == selected.id)
            chip.setOnClickListener {
                if (locked) {
                    Toast.makeText(ctx, "Réglages verrouillés par le mode strict.", Toast.LENGTH_SHORT).show()
                } else {
                    Prefs.setSelectedProfile(ctx, p.id)
                    refresh()
                }
            }
            chip.setOnLongClickListener {
                if (locked) {
                    Toast.makeText(ctx, "Réglages verrouillés par le mode strict.", Toast.LENGTH_SHORT).show()
                } else {
                    editProfileDialog(activity, p, profiles.size)
                }
                true
            }
            chips.addView(chip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = Ui.dp(ctx, 8f)
            })
        }
        val addChip = Ui.pill(ctx, "＋ Nouveau", false).apply {
            setOnClickListener {
                if (locked) Toast.makeText(ctx, "Réglages verrouillés par le mode strict.", Toast.LENGTH_SHORT).show()
                else newProfileDialog(activity)
            }
        }
        chips.addView(addChip)
        hscroll.addView(chips)
        col.addView(hscroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(ctx, 2f)
            bottomMargin = Ui.dp(ctx, 14f)
        })

        // ----- Carte du profil sélectionné -----
        val card = Ui.card(ctx)
        card.addView(Ui.label(ctx, "Profil sélectionné"))
        card.addView(Ui.tv(ctx, selected.name, 24f, Ui.TEXT, bold = true).apply {
            setPadding(0, Ui.dp(ctx, 4f), 0, Ui.dp(ctx, 4f))
        })
        val siteWord = if (selected.siteMode == "whitelist") "site(s) autorisé(s)" else "site(s) bloqué(s)"
        val summary = "${selected.blockedApps.size} appli(s) bloquée(s) · ${selected.sites.size} $siteWord · ${selected.keywords.size} mot(s)-clé(s)" +
            if (selected.adultFilter) " · filtre adulte activé" else ""
        card.addView(Ui.tv(ctx, summary, 13.5f, Ui.MUTED).apply {
            setPadding(0, 0, 0, Ui.dp(ctx, 16f))
        })

        val appBtn = Ui.button(ctx, "Applis bloquées (${selected.blockedApps.size})", primary = true)
        appBtn.isEnabled = !locked
        appBtn.alpha = if (locked) 0.5f else 1f
        appBtn.setOnClickListener {
            startActivity(Intent(ctx, AppPickerActivity::class.java).putExtra(AppPickerActivity.EXTRA_PROFILE, selected.id))
        }
        card.addView(appBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = Ui.dp(ctx, 10f)
        })

        val sitesBtn = Ui.button(ctx, "Sites, mots-clés et contenu adulte", primary = false)
        sitesBtn.isEnabled = !locked
        sitesBtn.alpha = if (locked) 0.5f else 1f
        sitesBtn.setOnClickListener {
            startActivity(Intent(ctx, SitesActivity::class.java).putExtra(SitesActivity.EXTRA_PROFILE, selected.id))
        }
        card.addView(sitesBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = Ui.dp(ctx, 10f)
        })

        val limitsBtn = Ui.button(ctx, "Limites d'écran (temps, temps d'affilé, ouvertures)", primary = false)
        limitsBtn.isEnabled = !locked
        limitsBtn.alpha = if (locked) 0.5f else 1f
        limitsBtn.setOnClickListener {
            startActivity(Intent(ctx, LimitsActivity::class.java))
        }
        card.addView(limitsBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = Ui.dp(ctx, 10f)
        })

        val nowBtn = Ui.button(ctx, "Bloquer maintenant avec « ${selected.name} »", primary = true)
        nowBtn.isEnabled = !locked
        nowBtn.alpha = if (locked) 0.5f else 1f
        nowBtn.setOnClickListener {
            if (!Permissions.isAccessibilityEnabled(ctx)) {
                Toast.makeText(ctx, "Activez d'abord le service d'accessibilité.", Toast.LENGTH_LONG).show()
                SettingsIntents.openAccessibility(ctx)
            } else {
                SessionDialogs.show(activity, selected.id)
            }
        }
        card.addView(nowBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(ctx, 4f)
        })
        col.addView(card)

        // ----- Aide -----
        val help = Ui.card(ctx)
        help.addView(Ui.tv(ctx, "Comment ça marche", 17f, Ui.TEXT, bold = true))
        help.addView(Ui.tv(
            ctx,
            "• Un profil regroupe les applis et les sites à bloquer.\n" +
                "• « Bloquer maintenant » applique le profil tout de suite, pour la durée choisie. Le mode strict empêche l'arrêt avant la fin.\n" +
                "• Les plannings (onglet Plannings) appliquent automatiquement un profil selon l'heure, les jours, les dates ou le Wi-Fi.\n" +
                "• Pour les sites, Stoppa lit l'adresse dans le navigateur (Chrome, Firefox, Brave, Samsung Internet, Opera, Edge…) grâce au service d'accessibilité. Le navigateur doit être ouvert normalement, pas en navigation privée si celle-ci masque l'adresse.\n" +
                "• Limites d'écran : le temps d'écran, le temps d'affilé et le nombre d'ouvertures sont mesurés avec l'accès à l'usage. L'appli est bloquée dès que la limite est atteinte : jusqu'au lendemain pour le temps du jour et les ouvertures, jusqu'à ce que vous quittiez l'appli pour le temps d'affilé.\n" +
                "• Appui long sur un profil : renommer ou supprimer.",
            13.5f, Ui.MUTED
        ).apply { setPadding(0, Ui.dp(ctx, 8f), 0, 0) })
        col.addView(help)

        // Stoppa doit rester à jour si l'accessibilité a été activée entre-temps.
        if (Permissions.isAccessibilityEnabled(ctx)) StoppaAccessibilityService.refresh()
    }

    private fun newProfileDialog(activity: AppCompatActivity) {
        val ctx = activity
        val edit = Ui.editText(ctx, "Nom du profil (ex. Réseaux sociaux)")
        val wrap = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 20f), Ui.dp(ctx, 8f), Ui.dp(ctx, 20f), 0)
        }
        wrap.addView(edit)
        MaterialAlertDialogBuilder(ctx)
            .setTitle("Nouveau profil")
            .setView(wrap)
            .setPositiveButton("Créer") { _, _ ->
                val name = edit.text.toString().trim()
                if (name.isEmpty()) {
                    Toast.makeText(ctx, "Donnez un nom au profil.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val id = StoppaStore.get(ctx).saveProfile(Profile(name = name))
                Prefs.setSelectedProfile(ctx, id)
                refresh()
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    private fun editProfileDialog(activity: AppCompatActivity, profile: Profile, count: Int) {
        val ctx = activity
        val edit = Ui.editText(ctx, "Nom du profil")
        edit.setText(profile.name)
        val wrap = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 20f), Ui.dp(ctx, 8f), Ui.dp(ctx, 20f), 0)
        }
        wrap.addView(edit)
        val builder = MaterialAlertDialogBuilder(ctx)
            .setTitle("Modifier le profil")
            .setView(wrap)
            .setPositiveButton("Enregistrer") { _, _ ->
                val name = edit.text.toString().trim()
                if (name.isNotEmpty()) {
                    StoppaStore.get(ctx).saveProfile(profile.copy(name = name))
                    refresh()
                }
            }
            .setNegativeButton("Annuler", null)
        if (count > 1) {
            builder.setNeutralButton("Supprimer") { _, _ ->
                val store = StoppaStore.get(ctx)
                store.deleteProfile(profile.id)
                if (Prefs.selectedProfile(ctx) == profile.id) Prefs.setSelectedProfile(ctx, 0)
                refresh()
            }
        }
        builder.show()
    }
}
