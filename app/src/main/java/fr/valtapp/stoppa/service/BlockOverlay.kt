package fr.valtapp.stoppa.service

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import fr.valtapp.stoppa.R
import fr.valtapp.stoppa.engine.BlockEngine
import fr.valtapp.stoppa.ui.Ui

/**
 * Écran de blocage affiché par-dessus l'application bloquée.
 * Il sert au service d'accessibilité (TYPE_ACCESSIBILITY_OVERLAY) et au service de surveillance
 * (TYPE_APPLICATION_OVERLAY) quand le service d'accessibilité est coupé.
 * Il ne peut pas être fermé par le bouton Retour : seul le retour à l'accueil le fait disparaître.
 */
class BlockOverlay(private val ctx: Context, private val goHome: () -> Unit) {

    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var root: View? = null
    private var titleView: TextView? = null
    private var reasonView: TextView? = null
    private var badgeView: TextView? = null
    private var countdownView: TextView? = null
    private var shown = false
    private var strict = false

    /** Appelé chaque seconde pendant que l'écran de blocage est affiché (pour rafraîchir l'état). */
    var onTick: (() -> Unit)? = null

    private val ticker = object : Runnable {
        override fun run() {
            if (!shown) return
            onTick?.invoke()
            handler.postDelayed(this, 1000)
        }
    }

    private fun build(ctx: Context): View {
        val density = ctx.resources.displayMetrics.density
        fun d(v: Float) = (v * density + 0.5f).toInt()

        val frame = FrameLayout(ctx).apply {
            setBackgroundResource(R.drawable.bg_overlay)
            isClickable = true
            // Consomme le bouton Retour pour que l'écran ne se ferme pas.
            isFocusable = true
            setOnKeyListener { _, keyCode, event ->
                keyCode == android.view.KeyEvent.KEYCODE_BACK && event.action == android.view.KeyEvent.ACTION_UP
            }
        }

        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(d(30f), d(30f), d(30f), d(30f))
        }

        val badge = TextView(ctx).apply {
            text = "STOPPA"
            textSize = 13f
            letterSpacing = 0.32f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Ui.ACCENT)
            setPadding(d(14f), d(6f), d(14f), d(6f))
            background = Ui.roundBg(Ui.ACCENT_SOFT, 20f, ctx)
        }
        col.addView(badge)

        val icon = ImageView(ctx).apply {
            setImageResource(R.drawable.ic_shield)
            imageTintList = ColorStateList.valueOf(Ui.ACCENT)
        }
        col.addView(icon, LinearLayout.LayoutParams(d(92f), d(92f)).apply {
            topMargin = d(26f)
        })

        titleView = TextView(ctx).apply {
            textSize = 26f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Ui.TEXT)
            gravity = Gravity.CENTER
        }
        col.addView(titleView, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = d(20f) })

        reasonView = TextView(ctx).apply {
            textSize = 16f
            setTextColor(Ui.MUTED)
            gravity = Gravity.CENTER
            setLineSpacing(0f, 1.2f)
        }
        col.addView(reasonView, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = d(12f) })

        badgeView = TextView(ctx).apply {
            textSize = 13.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Ui.TEXT)
            gravity = Gravity.CENTER
            setPadding(d(14f), d(7f), d(14f), d(7f))
            background = Ui.roundBg(Ui.SURFACE2, 16f, ctx)
        }
        val badgeParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = d(18f) }
        col.addView(badgeView, badgeParams)

        countdownView = TextView(ctx).apply {
            textSize = 17f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Ui.ACCENT)
            gravity = Gravity.CENTER
        }
        col.addView(countdownView, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = d(18f) })

        val backHome = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Retour à l'accueil"
            isAllCaps = false
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            cornerRadius = d(16f)
            backgroundTintList = ColorStateList.valueOf(Ui.ACCENT)
            setTextColor(android.graphics.Color.WHITE)
            strokeWidth = 0
            insetTop = 0
            insetBottom = 0
            minHeight = d(52f)
            setOnClickListener {
                hide()
                goHome()
            }
        }
        col.addView(backHome, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = d(34f) })

        // Défilable pour rester lisible sur écran étroit et avec une grande taille de texte.
        val scroll = android.widget.ScrollView(ctx).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(col, android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }
        frame.addView(scroll, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        return frame
    }

    private fun applyContent(decision: BlockEngine.Decision) {
        titleView?.text = decision.title.ifEmpty { "Bloqué" }
        reasonView?.text = decision.reason
        strict = decision.strict
        if (decision.profileName.isNotEmpty() && !decision.strict) {
            badgeView?.text = "Profil · ${decision.profileName}"
            badgeView?.visibility = View.VISIBLE
        } else if (decision.strict) {
            badgeView?.text = "🔒 Mode strict"
            badgeView?.visibility = View.VISIBLE
        } else {
            badgeView?.visibility = View.GONE
        }
        countdownView?.visibility = if (decision.strict) View.VISIBLE else View.GONE
        renderCountdown(decision.strictRemainingMs)
    }

    /** Affiche (ou met à jour) l'écran de blocage. Retourne true s'il est bien visible. */
    fun show(decision: BlockEngine.Decision): Boolean {
        if (shown) {
            applyContent(decision)
            return true
        }
        val types = ArrayList<Int>()
        if (ctx is android.accessibilityservice.AccessibilityService) {
            types.add(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
            // Certains téléphones (Xiaomi, etc.) refusent la superposition d'accessibilité :
            // on réessaie avec la superposition classique si l'autorisation est accordée.
            if (android.provider.Settings.canDrawOverlays(ctx)) {
                types.add(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
            }
        } else {
            types.add(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
        }
        for (type in types) {
            val view = root ?: build(ctx).also { root = it }
            applyContent(decision)
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                type,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            try {
                wm.addView(view, params)
                shown = true
                handler.removeCallbacks(ticker)
                handler.postDelayed(ticker, 1000)
                return true
            } catch (_: Exception) {
                // La vue peut rester marquée comme attachée après un échec : on la reconstruit.
                root = null
                titleView = null
                reasonView = null
                badgeView = null
                countdownView = null
            }
        }
        return false
    }

    fun updateStrict(remainingMs: Long) {
        strict = remainingMs > 0
        countdownView?.visibility = if (strict) View.VISIBLE else View.GONE
        renderCountdown(remainingMs)
    }

    private fun renderCountdown(remainingMs: Long) {
        if (!strict) return
        val total = (remainingMs / 1000).coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        countdownView?.text = String.format(java.util.Locale.FRANCE, "Déblocage dans %02d:%02d:%02d", h, m, s)
    }

    fun visible(): Boolean = shown

    fun hide() {
        handler.removeCallbacks(ticker)
        if (shown && root != null) {
            try {
                wm.removeView(root)
            } catch (_: Exception) {
            }
        }
        shown = false
    }

    fun destroy() {
        hide()
        root = null
    }
}
