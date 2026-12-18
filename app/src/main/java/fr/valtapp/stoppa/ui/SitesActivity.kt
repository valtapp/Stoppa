package fr.valtapp.stoppa.ui

import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import fr.valtapp.stoppa.data.Profile
import fr.valtapp.stoppa.data.StoppaStore
import fr.valtapp.stoppa.engine.Prefs
import fr.valtapp.stoppa.engine.SiteRules

/** Gestion des sites, de la liste blanche, des mots-clés et du filtre adulte d'un profil. */
class SitesActivity : AppCompatActivity() {

    private var profile: Profile? = null
    private lateinit var container: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val profileId = intent.getLongExtra(EXTRA_PROFILE, 0)
        profile = StoppaStore.get(this).getProfile(profileId) ?: run {
            finish()
            return
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.BG)
        }
        root.addView(Ui.topBar(this, "Sites et mots-clés") { finish() })
        container = Ui.vbox(this)
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(container, android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }
        container.setPadding(Ui.dp(this, 18f), 0, Ui.dp(this, 18f), Ui.dp(this, 28f))
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        rebuild()
    }

    private fun rebuild() {
        val ctx = this
        val p = profile ?: return
        val locked = Prefs.isStrictActive(ctx)
        container.removeAllViews()

        container.addView(Ui.tv(ctx, "Profil · ${p.name}", 14f, Ui.MUTED).apply {
            setPadding(0, Ui.dp(ctx, 4f), 0, Ui.dp(ctx, 12f))
        })
        if (locked) {
            val banner = Ui.card(ctx, pad = 16).apply {
                setCardBackgroundColor(Ui.ACCENT_SOFT)
                setStrokeColor(Ui.ACCENT)
            }
            banner.addView(Ui.tv(ctx, "Mode strict actif : les règles de sites sont verrouillées jusqu'à la fin.", 14f, Ui.TEXT, bold = true))
            container.addView(banner)
        }

        // ----- Mode liste blanche / liste noire -----
        val modeCard = Ui.card(ctx)
        val modeRow = Ui.hbox(ctx)
        val modeTexts = Ui.vbox(ctx)
        modeTexts.addView(Ui.tv(ctx, "Liste blanche", 16f, Ui.TEXT, bold = true))
        modeTexts.addView(Ui.tv(
            ctx,
            if (p.siteMode == "whitelist") "Seuls les sites de la liste sont autorisés. Tous les autres sont bloqués."
            else "Les sites de la liste sont bloqués. Tous les autres sont autorisés.",
            13f, Ui.MUTED
        ).apply { setPadding(0, Ui.dp(ctx, 3f), 0, 0) })
        modeRow.addView(modeTexts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = Ui.dp(ctx, 10f)
        })
        val modeSwitch = Ui.switch(ctx, p.siteMode == "whitelist")
        modeSwitch.isEnabled = !locked
        modeSwitch.setOnCheckedChangeListener { _, checked ->
            val updated = p.copy(siteMode = if (checked) "whitelist" else "blacklist")
            profile = updated
            StoppaStore.get(ctx).saveProfile(updated)
            rebuild()
        }
        modeRow.addView(modeSwitch)
        modeCard.addView(modeRow)
        container.addView(modeCard)

        // ----- Filtre adulte -----
        val adultCard = Ui.card(ctx)
        val adultRow = Ui.hbox(ctx)
        val adultTexts = Ui.vbox(ctx)
        adultTexts.addView(Ui.tv(ctx, "Filtrer le contenu adulte", 16f, Ui.TEXT, bold = true))
        adultTexts.addView(Ui.tv(
            ctx, "Bloque une liste de sites adultes connus et les mots-clés adultes dans l'adresse ou le titre des pages.",
            13f, Ui.MUTED
        ).apply { setPadding(0, Ui.dp(ctx, 3f), 0, 0) })
        adultRow.addView(adultTexts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = Ui.dp(ctx, 10f)
        })
        val adultSwitch = Ui.switch(ctx, p.adultFilter)
        adultSwitch.isEnabled = !locked
        adultSwitch.setOnCheckedChangeListener { _, checked ->
            val updated = p.copy(adultFilter = checked)
            profile = updated
            StoppaStore.get(ctx).saveProfile(updated)
        }
        adultRow.addView(adultSwitch)
        adultCard.addView(adultRow)
        container.addView(adultCard)

        // ----- Sites -----
        val whitelist = p.siteMode == "whitelist"
        container.addView(Ui.sectionTitle(ctx, if (whitelist) "Sites autorisés (${p.sites.size})" else "Sites bloqués (${p.sites.size})"))
        addEntryBox(
            ctx, locked, hint = "ex. tiktok.com ou https://www.youtube.com",
            addLabel = "Ajouter",
            onAdd = { raw ->
                val host = SiteRules.normalizeDomain(raw)
                if (host == null) {
                    Toast.makeText(ctx, "Adresse invalide. Exemple : tiktok.com", Toast.LENGTH_SHORT).show()
                } else if (p.sites.any { it.equals(host, true) }) {
                    Toast.makeText(ctx, "Ce site est déjà dans la liste.", Toast.LENGTH_SHORT).show()
                } else {
                    p.sites.add(host)
                    StoppaStore.get(ctx).saveProfile(p)
                    rebuild()
                }
            }
        )
        if (p.sites.isEmpty()) {
            container.addView(Ui.tv(
                ctx,
                if (whitelist) "Aucun site autorisé pour l'instant : tant que la liste est vide, tous les sites sont bloqués quand ce profil est actif. Ajoutez les sites dont vous avez besoin (ex. wikipedia.org, leroymerlin.fr)."
                else "Aucun site bloqué pour l'instant. Ajoutez par exemple instagram.com, tiktok.com, youtube.com.",
                13.5f, Ui.MUTED
            ).apply { setPadding(0, Ui.dp(ctx, 6f), 0, Ui.dp(ctx, 10f)) })
        } else {
            val listCard = Ui.card(ctx, pad = 10)
            for (i in p.sites.indices) {
                if (i > 0) listCard.addView(Ui.divider(ctx))
                listCard.addView(entryRow(ctx, p.sites[i], locked) {
                    p.sites.removeAt(i)
                    StoppaStore.get(ctx).saveProfile(p)
                    rebuild()
                })
            }
            container.addView(listCard)
        }

        // ----- Mots-clés -----
        container.addView(Ui.sectionTitle(ctx, "Mots-clés bloqués (${p.keywords.size})"))
        container.addView(Ui.tv(
            ctx, "Une page est bloquée si son adresse ou son titre contient l'un de ces mots (ex. « streaming », « paris sportifs »).",
            13f, Ui.MUTED
        ).apply { setPadding(0, 0, 0, Ui.dp(ctx, 8f)) })
        addEntryBox(
            ctx, locked, hint = "ex. casino",
            addLabel = "Ajouter",
            onAdd = { raw ->
                val kw = raw.trim().lowercase()
                if (kw.length < 2) {
                    Toast.makeText(ctx, "Mot-clé trop court.", Toast.LENGTH_SHORT).show()
                } else if (p.keywords.any { it.equals(kw, true) }) {
                    Toast.makeText(ctx, "Ce mot-clé est déjà dans la liste.", Toast.LENGTH_SHORT).show()
                } else {
                    p.keywords.add(kw)
                    StoppaStore.get(ctx).saveProfile(p)
                    rebuild()
                }
            }
        )
        if (p.keywords.isNotEmpty()) {
            val listCard = Ui.card(ctx, pad = 10)
            for (i in p.keywords.indices) {
                if (i > 0) listCard.addView(Ui.divider(ctx))
                listCard.addView(entryRow(ctx, p.keywords[i], locked) {
                    p.keywords.removeAt(i)
                    StoppaStore.get(ctx).saveProfile(p)
                    rebuild()
                })
            }
            container.addView(listCard)
        }

        val info = Ui.card(ctx)
        info.addView(Ui.tv(ctx, "Bon à savoir", 16f, Ui.TEXT, bold = true))
        info.addView(Ui.tv(
            ctx,
            "• Le blocage des sites fonctionne dans les navigateurs (Chrome, Firefox, Brave, Samsung Internet, Opera, Edge, DuckDuckGo…) grâce au service d'accessibilité, qui lit l'adresse et le titre affichés.\n" +
                "• Un site bloqué l'est aussi avec ses sous-domaines (ex. « youtube.com » bloque « m.youtube.com »).\n" +
                "• Les navigateurs qui cachent l'adresse (navigation privée, certains modes) et les applis qui affichent des pages sans barre d'adresse peuvent limiter la détection. Ajoutez alors l'appli dans « Applis bloquées ».\n" +
                "• Le filtre adulte n'est pas parfait à 100 % : c'est une aide, pas un contrôle parental infaillible.",
            13.5f, Ui.MUTED
        ).apply { setPadding(0, Ui.dp(ctx, 8f), 0, 0) })
        container.addView(info)
    }

    /** Champ et bouton empilés : reste lisible sur écran étroit et avec une grande police. */
    private fun addEntryBox(ctx: android.content.Context, locked: Boolean, hint: String, addLabel: String, onAdd: (String) -> Unit) {
        val box = Ui.vbox(ctx)
        val edit = Ui.editText(ctx, hint, android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI)
        edit.isEnabled = !locked
        box.addView(edit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = 0
            bottomMargin = 0
        })
        val btn = Ui.button(ctx, addLabel)
        btn.isEnabled = !locked
        if (locked) btn.alpha = 0.5f
        btn.setOnClickListener {
            onAdd(edit.text.toString())
        }
        box.addView(btn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(ctx, 8f)
        })
        container.addView(box, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = Ui.dp(ctx, 10f)
        })
    }

    private fun entryRow(ctx: android.content.Context, text: String, locked: Boolean, onDelete: () -> Unit): LinearLayout {
        val row = Ui.hbox(ctx).apply {
            setPadding(Ui.dp(ctx, 8f), Ui.dp(ctx, 6f), Ui.dp(ctx, 0f), Ui.dp(ctx, 6f))
            minimumHeight = Ui.dp(ctx, 48f)
        }
        row.addView(Ui.tv(ctx, text, 15f, Ui.TEXT), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = Ui.dp(ctx, 8f)
        })
        val del = Ui.tv(ctx, "✕", 18f, Ui.MUTED, bold = true).apply {
            gravity = Gravity.CENTER
            minimumWidth = Ui.dp(ctx, 44f)
            minimumHeight = Ui.dp(ctx, 44f)
            if (locked) alpha = 0.3f
            setOnClickListener {
                if (locked) Toast.makeText(ctx, "Réglages verrouillés par le mode strict.", Toast.LENGTH_SHORT).show()
                else onDelete()
            }
        }
        row.addView(del, LinearLayout.LayoutParams(Ui.dp(ctx, 44f), Ui.dp(ctx, 44f)))
        return row
    }

    companion object {
        const val EXTRA_PROFILE = "profile_id"
    }
}
