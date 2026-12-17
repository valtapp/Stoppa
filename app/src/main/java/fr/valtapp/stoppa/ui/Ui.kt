package fr.valtapp.stoppa.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import fr.valtapp.stoppa.R

/** Petits utilitaires d'interface pour construire les écrans en code (thème sombre Stoppa). */
object Ui {
    val BG = Color.parseColor("#0D1117")
    val SURFACE = Color.parseColor("#161C26")
    val SURFACE2 = Color.parseColor("#1E2735")
    val ACCENT = Color.parseColor("#FF6A3D")
    val ACCENT_SOFT = Color.parseColor("#3A1E14")
    val GREEN = Color.parseColor("#3DDC97")
    val GREEN_SOFT = Color.parseColor("#12352A")
    val RED = Color.parseColor("#FF4D5E")
    val TEXT = Color.parseColor("#F2F5F9")
    val MUTED = Color.parseColor("#8B98AB")
    val OUTLINE = Color.parseColor("#2B3647")
    val BLUE = Color.parseColor("#5AA9FF")

    fun dp(ctx: Context, v: Float): Int = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    fun tv(ctx: Context, text: CharSequence, sp: Float = 15f, color: Int = TEXT, bold: Boolean = false): TextView {
        return TextView(ctx).apply {
            this.text = text
            this.textSize = sp
            this.setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setLineSpacing(0f, 1.15f)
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

    fun card(ctx: Context, pad: Int = 18): MaterialCardView {
        return MaterialCardView(ctx).apply {
            radius = dp(ctx, 20f).toFloat()
            setCardBackgroundColor(ColorStateList.valueOf(SURFACE))
            strokeWidth = dp(ctx, 1f)
            setStrokeColor(OUTLINE)
            cardElevation = 0f
            setContentPadding(dp(ctx, pad.toFloat()), dp(ctx, pad.toFloat()), dp(ctx, pad.toFloat()), dp(ctx, pad.toFloat()))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 14f) }
        }
    }

    fun button(ctx: Context, text: String, primary: Boolean = true, small: Boolean = false): MaterialButton {
        return MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            this.text = text
            isAllCaps = false
            textSize = if (small) 13f else 15f
            setTypeface(typeface, Typeface.BOLD)
            cornerRadius = dp(ctx, 14f)
            insetTop = 0
            insetBottom = 0
            minHeight = dp(ctx, if (small) 38f else 48f)
            if (primary) {
                backgroundTintList = ColorStateList.valueOf(ACCENT)
                setTextColor(Color.WHITE)
                strokeWidth = 0
            } else {
                backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
                setTextColor(TEXT)
                strokeColor = ColorStateList.valueOf(OUTLINE)
                strokeWidth = dp(ctx, 1f)
            }
            setPadding(dp(ctx, 18f), dp(ctx, 8f), dp(ctx, 18f), dp(ctx, 8f))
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
            textSize = 14f
            setTypeface(typeface, if (selected) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(if (selected) Color.WHITE else TEXT)
            setPadding(dp(ctx, 16f), dp(ctx, 9f), dp(ctx, 16f), dp(ctx, 9f))
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 22f).toFloat()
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

    fun sectionTitle(ctx: Context, text: String): TextView = tv(ctx, text, 19f, TEXT, bold = true).apply {
        setPadding(dp(ctx, 2f), dp(ctx, 8f), 0, dp(ctx, 10f))
    }

    fun divider(ctx: Context): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 1f)).apply {
            topMargin = dp(ctx, 10f)
            bottomMargin = dp(ctx, 10f)
        }
        setBackgroundColor(OUTLINE)
    }

    fun statusDot(ctx: Context, ok: Boolean): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(dp(ctx, 10f), dp(ctx, 10f)).apply { marginEnd = dp(ctx, 10f) }
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (ok) GREEN else RED)
        }
    }

    fun topBar(ctx: Context, title: String, onBack: () -> Unit): LinearLayout {
        return hbox(ctx).apply {
            setPadding(dp(ctx, 18f), dp(ctx, 14f), dp(ctx, 18f), dp(ctx, 8f))
            val back = android.widget.ImageButton(ctx).apply {
                setImageResource(R.drawable.ic_back)
                imageTintList = ColorStateList.valueOf(TEXT)
                background = null
                contentDescription = "Retour"
                setOnClickListener { onBack() }
            }
            addView(back, LinearLayout.LayoutParams(dp(ctx, 44f), dp(ctx, 44f)).apply { marginEnd = dp(ctx, 8f) })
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
            textSize = 15f
            setTextColor(TEXT)
            setHintTextColor(MUTED)
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 14f).toFloat()
                setColor(SURFACE2)
                setStroke(dp(ctx, 1f), OUTLINE)
            }
            setPadding(dp(ctx, 14f), dp(ctx, 12f), dp(ctx, 14f), dp(ctx, 12f))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 8f); bottomMargin = dp(ctx, 8f) }
        }
    }

    fun gutter(ctx: Context, content: View, top: Int = 12): android.widget.ScrollView {
        val scroll = android.widget.ScrollView(ctx)
        scroll.isFillViewport = true
        scroll.setBackgroundColor(BG)
        val wrapper = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(ctx, 18f), dp(ctx, top.toFloat()), dp(ctx, 18f), dp(ctx, 28f))
        }
        wrapper.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        scroll.addView(wrapper)
        return scroll
    }
}
