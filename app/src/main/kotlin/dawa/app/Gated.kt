package dawa.app

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import dawa.core.Medicine

/**
 * The family's side. In front of it, two numbers written as words, to be typed as digits: not a
 * secret, only a gate against a stray thumb, and it works with a screen reader.
 */
abstract class Gated : Activity() {
    protected lateinit var w: Words
    protected var passed = false
    private var code = 0 to 0

    override fun onCreate(state: Bundle?) {
        bare()
        super.onCreate(state)
        w = words(this)
        passed = state?.getBoolean("passed") == true
        code = state?.getInt("a", -1)?.takeIf { it >= 0 }?.let { it to state.getInt("b") } ?: ((1..9).random() to (1..9).random())
        window.statusBarColor = Look.PAPER
        window.navigationBarColor = Look.PAPER
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        if (passed) opened() else gate()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putBoolean("passed", passed)
        out.putInt("a", code.first)
        out.putInt("b", code.second)
    }

    abstract fun opened()

    private fun gate() {
        val page = page(w.gateTitle)
        page.addView(text(w.gateWords(code.first, code.second), 34, bold = true).apply { id = ID_GATE_WORDS }.lay(params(top = dp(8))))
        val box = field("", w.gateTitle, InputType.TYPE_CLASS_NUMBER).apply { id = ID_GATE_BOX }
        page.addView(box.lay(params(top = dp(12))))
        page.addView(
            main(w.open) {
                val digits = box.text.toString().map { Character.digit(it, 10) }
                if (digits == listOf(code.first, code.second)) {
                    passed = true
                    opened()
                } else {
                    box.text.clear()
                }
            }.apply { id = ID_GATE_OPEN }.lay(params(top = dp(16))),
        )
        page.addView(plain(w.cancel) { finish() }.lay(params(top = dp(12))))
        show(page)
    }

    // ---- the parts every family page is made of ----
    protected fun page(title: String): LinearLayout = column(text(title, 28, bold = true).apply { if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true })
        .padded(dp(18), dp(18))

    protected fun show(page: LinearLayout) {
        setContentView(scroller(page).apply { setBackgroundColor(Look.PAPER) })
    }

    protected fun say(value: String, sp: Int = 18): TextView = text(value, sp)

    protected fun main(label: String, click: () -> Unit) = button(label, 22, Look.WORDS, Look.PAPER, border = Look.WORDS, height = 60, click = click)

    protected fun plain(label: String, click: () -> Unit) = button(label, 20, 0, Look.WORDS, height = 52, click = click)

    /** One choice among several: filled, ticked and announced when chosen, not told by colour alone. */
    protected fun choice(label: String, chosen: Boolean, click: () -> Unit) =
        button((if (chosen) "✓ " else "") + label, 20, if (chosen) Look.WORDS else 0, if (chosen) Look.PAPER else Look.WORDS, border = Look.WORDS, height = 52, click = click)
            .apply { isSelected = chosen }

    protected fun field(value: String, hint: String, type: Int = InputType.TYPE_CLASS_TEXT) = EditText(this).apply {
        setText(value)
        this.hint = hint
        inputType = type
        textSize = 22f
        typeface = Look.face(context, false)
        setTextColor(Look.WORDS)
        setHintTextColor(0xff5a6072.toInt())
        background = box(android.graphics.Color.WHITE, dp(12).toFloat(), Look.WORDS, dp(2))
        setPadding(dp(14), dp(12), dp(14), dp(12))
        minHeight = dp(56)
    }

    protected fun medicineRow(store: Store, m: Medicine, click: () -> Unit) = row(
        ImageView(this).apply {
            setImageBitmap(bitmap(store.photo(m.id), 300))
            scaleType = ImageView.ScaleType.FIT_CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }.lay(params(dp(88), dp(66))),
        column(
            text(m.words, 22, bold = true),
            text(m.slots.sorted().joinToString(", ") { w.slot(it) } + " · " + w.count(m.quartersPerDose), 18),
        ).lay(params(0, weight = 1f, left = dp(12))),
    ).apply {
        background = box(android.graphics.Color.WHITE, dp(14).toFloat(), Look.WORDS, dp(2))
        setPadding(dp(10), dp(10), dp(10), dp(10))
        isFocusable = true
        setOnClickListener { click() }
    }

    companion object {
        const val ID_GATE_WORDS = 3001
        const val ID_GATE_BOX = 3002
        const val ID_GATE_OPEN = 3003
    }
}
