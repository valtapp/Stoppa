package fr.valtapp.stoppa.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import fr.valtapp.stoppa.R

/** Petits utilitaires d'interface pour construire les écrans en code (thème sombre Stoppa, Material 3). */
object Ui {
    val BG = Color.parseColor("#0B0F15")
    val SURFACE = Color.parseColor("#141B24")
    val SURFACE2 = Color.parseColor("#1D2632")
    val ACCENT = Color.parseColor("#FF6A3D")
    val ACCENT_SOFT = Color.parseColor("#3B2016")
    val GREEN = Color.parseColor("#3DDC97")
    val GREEN_SOFT = Color.parseColor("#113528")
    val RED = Color.parseColor("#FF5A68")
    val TEXT = Color.parseColor("#F4F6FA")
    val MUTED = Color.parseColor("#94A1B5")
    val OUTLINE = Color.parseColor("#263243")
    val BLUE = Color.parseColor("#6CB4FF")

    fun dp(ctx: Context, v: Float): Int = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    fun tv(ctx: Context, text: CharSequence, sp: Float = 15f, color: Int = TEXT, bold: Boolean = false): TextView {
        return TextView(ctx).apply {
            this.text = text
            this.textSize = sp
            this.setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setLineSpacing(0f, 1.18f)
        }
    }

    fun vbox(ctx: Context, padH: Int = 0): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        if (padH > 0) {
            setPadding(dp(ctx, padH.toFloat()), 0, dp(ctx, padH.toFloat()), 0)
        }
    }

    fun hbox(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    /**
     * Carte Material 3 avec un contenu vertical.
     * Une MaterialCardView est un FrameLayout : sans ce conteneur interne, plusieurs vues
     * ajoutées à la carte se superposeraient au même endroit.
     *
     * Toutes les surcharges addView de ViewGroup passent par addView(child, index, params) :
     * on ne surcharge donc que celle-ci. Le conteneur interne est ajouté avec un test
     * d'identité (child === content), sinon ViewGroup.addView(child, params) rappellerait
     * la surcharge avec le conteneur lui-même et le rendrait son propre enfant
     * (hiérarchie cyclique → StackOverflowError dans resetResolvedLayoutDirection).
     */
    class StoppaCard(ctx: Context, padDp: Int = 18) : MaterialCardView(ctx) {
        private val content: LinearLayout = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }

        init {
            radius = dp(ctx, 22f).toFloat()
            setCardBackgroundColor(SURFACE)
            strokeWidth = dp(ctx, 1f)
            setStrokeColor(OUTLINE)
            cardElevation = 0f
            setContentPadding(dp(ctx, padDp.toFloat()), dp(ctx, padDp.toFloat()), dp(ctx, padDp.toFloat()), dp(ctx, padDp.toFloat()))
            super.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 14f) }
        }

        override fun addView(child: View, index: Int, params: ViewGroup.LayoutParams?) {
            if (child === content || child === this) {
                super.addView(child, index, params)
            } else {
                content.addView(child, index, params)
            }
        }
    }

    fun card(ctx: Context, pad: Int = 18): StoppaCard = StoppaCard(ctx, pad)

    fun button(ctx: Context, text: String, primary: Boolean = true, small: Boolean = false): MaterialButton {
        return MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            this.text = text
            isAllCaps = false
            maxLines = 2
            gravity = Gravity.CENTER
            textSize = if (small) 13.5f else 15f
            setTypeface(typeface, Typeface.BOLD)
            cornerRadius = dp(ctx, if (small) 13f else 16f)
            insetTop = 0
            insetBottom = 0
            minWidth = 0
            minimumWidth = 0
            minHeight = dp(ctx, if (small) 40f else 50f)
            minimumHeight = dp(ctx, if (small) 40f else 50f)
            if (primary) {
                backgroundTintList = ColorStateList.valueOf(ACCENT)
                setTextColor(Color.WHITE)
                strokeWidth = 0
                rippleColor = ColorStateList.valueOf(Color.parseColor("#33FFFFFF"))
            } else {
                backgroundTintList = ColorStateList.valueOf(SURFACE2)
                setTextColor(TEXT)
                strokeColor = ColorStateList.valueOf(OUTLINE)
                strokeWidth = dp(ctx, 1f)
            }
            setPadding(dp(ctx, if (small) 14f else 18f), dp(ctx, 10f), dp(ctx, if (small) 14f else 18f), dp(ctx, 10f))
        }
    }

    fun switch(ctx: Context, checked: Boolean): MaterialSwitch {
        return MaterialSwitch(ctx).apply {
            isChecked = checked
            thumbTintList = ColorStateList.valueOf(if (checked) ACCENT else MUTED)
            trackTintList = ColorStateList.valueOf(if (checked) ACCENT_SOFT else SURFACE2)
            trackDecorationTintList = ColorStateList.valueOf(if (checked) ACCENT_SOFT else SURFACE2)
        }
    }

    fun pill(ctx: Context, text: String, selected: Boolean, accent: Int = ACCENT): TextView {
        return TextView(ctx).apply {
            this.text = text
            maxLines = 1
            textSize = 14f
            setTypeface(typeface, if (selected) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(if (selected) Color.WHITE else TEXT)
            setPadding(dp(ctx, 16f), dp(ctx, 9f), dp(ctx, 16f), dp(ctx, 9f))
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 24f).toFloat()
                setColor(if (selected) accent else SURFACE2)
                setStroke(dp(ctx, 1f), if (selected) accent else OUTLINE)
            }
        }
    }

    fun roundBg(color: Int, radiusDp: Float, ctx: Context): GradientDrawable =
        GradientDrawable().apply {
            cornerRadius = dp(ctx, radiusDp).toFloat()
            setColor(color)
        }

    fun label(ctx: Context, text: String): TextView = tv(ctx, text.uppercase(), 11.5f, MUTED, bold = true).apply {
        letterSpacing = 0.12f
        setPadding(0, dp(ctx, 6f), 0, dp(ctx, 8f))
    }

    fun sectionTitle(ctx: Context, text: String): TextView = tv(ctx, text.uppercase(), 12f, MUTED, bold = true).apply {
        letterSpacing = 0.1f
        setPadding(dp(ctx, 2f), dp(ctx, 12f), 0, dp(ctx, 10f))
    }

    fun screenTitle(ctx: Context, text: String): TextView = tv(ctx, text, 28f, TEXT, bold = true).apply {
        setPadding(0, dp(ctx, 6f), 0, dp(ctx, 4f))
    }

    fun screenSubtitle(ctx: Context, text: String): TextView = tv(ctx, text, 14f, MUTED).apply {
        setPadding(0, 0, 0, dp(ctx, 14f))
    }

    fun fieldLabel(ctx: Context, text: String): TextView = tv(ctx, text, 13f, MUTED, bold = true).apply {
        setPadding(0, dp(ctx, 10f), 0, dp(ctx, 4f))
    }

    fun divider(ctx: Context): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 1f)).apply {
            topMargin = dp(ctx, 10f)
            bottomMargin = dp(ctx, 10f)
        }
        setBackgroundColor(OUTLINE)
    }

    fun statusDot(ctx: Context, ok: Boolean): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(dp(ctx, 10f), dp(ctx, 10f)).apply {
            marginEnd = dp(ctx, 10f)
        }
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (ok) GREEN else RED)
        }
    }

    fun topBar(ctx: Context, title: String, onBack: () -> Unit): LinearLayout {
        return hbox(ctx).apply {
            setPadding(dp(ctx, 14f), dp(ctx, 12f), dp(ctx, 18f), dp(ctx, 8f))
            val back = android.widget.ImageButton(ctx).apply {
                setImageResource(R.drawable.ic_back)
                imageTintList = ColorStateList.valueOf(TEXT)
                background = null
                contentDescription = "Retour"
                setOnClickListener { onBack() }
            }
            addView(back, LinearLayout.LayoutParams(dp(ctx, 44f), dp(ctx, 44f)).apply { marginEnd = dp(ctx, 4f) })
            addView(tv(ctx, title, 20f, TEXT, bold = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    fun dialog(ctx: Context, title: String, content: View, positive: String, onPositive: () -> Unit, negative: String = "Annuler"): androidx.appcompat.app.AlertDialog {
        val d = MaterialAlertDialogBuilder(ctx)
            .setTitle(title)
            .setView(content)
            .setPositiveButton(positive) { _, _ -> onPositive() }
            .setNegativeButton(negative, null)
            .create()
        d.show()
        return d
    }

    fun editText(ctx: Context, hint: String, inputType: Int = InputType.TYPE_CLASS_TEXT): android.widget.EditText {
        return android.widget.EditText(ctx).apply {
            this.hint = hint
            this.inputType = inputType
            isSingleLine = true
            textSize = 15f
            setTextColor(TEXT)
            setHintTextColor(MUTED)
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 14f).toFloat()
                setColor(SURFACE2)
                setStroke(dp(ctx, 1f), OUTLINE)
            }
            setPadding(dp(ctx, 14f), dp(ctx, 13f), dp(ctx, 14f), dp(ctx, 13f))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 8f); bottomMargin = dp(ctx, 8f) }
        }
    }

    /** Petite étiquette arrondie (badge). */
    fun badge(ctx: Context, text: String, color: Int, bg: Int): TextView {
        return tv(ctx, text, 11.5f, color, bold = true).apply {
            setPadding(dp(ctx, 10f), dp(ctx, 4f), dp(ctx, 10f), dp(ctx, 4f))
            background = roundBg(bg, 10f, ctx)
        }
    }

    fun autoSize(tv: TextView, minSp: Float = 9f, maxSp: Float = 13f) {
        tv.setAutoSizeTextTypeUniformWithConfiguration(
            Math.round(minSp), Math.round(maxSp), 1, TypedValue.COMPLEX_UNIT_SP
        )
    }

    /** Conteneur défilant commun aux onglets. */
    fun gutter(ctx: Context, content: View, top: Int = 12): android.widget.ScrollView {
        val scroll = android.widget.ScrollView(ctx).apply {
            isFillViewport = true
            setBackgroundColor(BG)
            isVerticalScrollBarEnabled = false
        }
        val wrapper = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(ctx, 18f), dp(ctx, top.toFloat()), dp(ctx, 18f), dp(ctx, 28f))
        }
        wrapper.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        scroll.addView(wrapper)
        return scroll
    }
}
