package dawa.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dawa.core.Slot
import java.io.File

/** The house itself, at four times of day. */
object Look {
    val PAPER = Color.parseColor("#fcf8ee")
    val WORDS = Color.parseColor("#1c2233")
    val TAKEN = Color.parseColor("#0f5a3a")
    val BROKEN = Color.parseColor("#9c2f1c")
    val HOUSE = Color.parseColor("#eceae2")

    fun sky(slot: Slot) = Color.parseColor(
        when (slot) {
            Slot.MORNING -> "#f7dd98"
            Slot.NOON -> "#cfe6e4"
            Slot.EVENING -> "#eeb294"
            Slot.NIGHT -> "#232d4d"
        },
    )

    fun on(slot: Slot) = if (slot == Slot.NIGHT) PAPER else WORDS

    private var heavy: Typeface? = null
    private var medium: Typeface? = null

    /** Where the font comes from: the app's assets, or a file in the build that has no assets. */
    var fontBuilder: (Context) -> Typeface.Builder = { Typeface.Builder(it.assets, "fonts/anek.ttf") }

    fun face(context: Context, bold: Boolean): Typeface {
        fun load(weight: Int) = runCatching {
            fontBuilder(context).setFontVariationSettings("'wght' $weight").build()
        }.getOrNull() ?: Typeface.create(Typeface.DEFAULT, if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)
        return if (bold) heavy ?: load(700).also { heavy = it } else medium ?: load(500).also { medium = it }
    }
}

fun Context.dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()

fun View.dp(value: Int) = context.dp(value)

fun box(fill: Int, radius: Float, stroke: Int = 0, strokeWidth: Int = 0) = GradientDrawable().apply {
    setColor(fill)
    cornerRadius = radius
    if (strokeWidth > 0) setStroke(strokeWidth, stroke)
}

fun Context.text(value: CharSequence, sp: Int, color: Int = Look.WORDS, bold: Boolean = false, centre: Boolean = false) =
    TextView(this).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp.toFloat())
        setTextColor(color)
        typeface = Look.face(context, bold)
        if (centre) gravity = Gravity.CENTER_HORIZONTAL
    }

/** How far below the middle of its line the letters must be drawn to look centred: Hindi from the top line to its foot, English a capital. */
fun sink(paint: android.graphics.Paint, label: String): Int {
    val sample = if (label.any { it in '\u0900'..'\u097F' }) "क" else "H"
    val ink = android.graphics.Rect().also { paint.getTextBounds(sample, 0, 1, it) }
    val line = paint.fontMetricsInt
    return ((line.ascent + line.descent) / 2f - ink.exactCenterY()).toInt()
}

/** A button is a word, at least 56 dp high. `fill` of 0 gives an outline in the colour of the words. */
fun Context.button(label: String, sp: Int, fill: Int, color: Int, border: Int = color, height: Int = 56, click: () -> Unit) =
    Button(this).apply {
        text = label
        isAllCaps = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp.toFloat())
        setTextColor(color)
        typeface = Look.face(context, true)
        stateListAnimator = null
        val shape = box(if (fill == 0) Color.TRANSPARENT else fill, dp(20).toFloat(), border, dp(3))
        background = RippleDrawable(ColorStateList.valueOf(0x44888888), shape, null)
        minimumHeight = dp(height)
        minHeight = dp(height)
        // The font leaves more room under the letters than over them: move the words down to the middle.
        val down = maxOf(0, sink(paint, label))
        // Centred words move by half of what top and bottom padding differ.
        setPadding(dp(16), dp(8) + down, dp(16), maxOf(0, dp(8) - down))
        setOnClickListener { click() }
    }

fun Context.column(vararg children: View) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    children.forEach { addView(it) }
}

fun Context.row(vararg children: View) = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    children.forEach { addView(it) }
}

fun params(width: Int = ViewGroup.LayoutParams.MATCH_PARENT, height: Int = ViewGroup.LayoutParams.WRAP_CONTENT, weight: Float = 0f, top: Int = 0, left: Int = 0) =
    LinearLayout.LayoutParams(width, height, weight).apply {
        topMargin = top
        leftMargin = left
    }

fun <T : View> T.lay(params: ViewGroup.LayoutParams): T {
    layoutParams = params
    return this
}

fun Context.scroller(child: View) = ScrollView(this).apply {
    isFillViewport = true
    addView(child, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
}

/** A photo from disk, no larger than needed. */
fun bitmap(file: File, maxSide: Int = 1600): Bitmap? {
    if (!file.exists()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
    return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
}

/** Padding of our own, plus whatever the system's bars and cut-outs cover. */
fun <T : View> T.padded(horizontal: Int, top: Int, bottom: Int = horizontal): T {
    setPadding(horizontal, top, horizontal, bottom)
    setOnApplyWindowInsetsListener { v, insets ->
        @Suppress("DEPRECATION")
        v.setPadding(horizontal + insets.systemWindowInsetLeft, top + insets.systemWindowInsetTop, horizontal + insets.systemWindowInsetRight, bottom + insets.systemWindowInsetBottom)
        @Suppress("DEPRECATION")
        insets.consumeSystemWindowInsets()
    }
    return this
}

/** No title bar, whatever the manifest's theme was. */
fun android.app.Activity.bare() {
    setTheme(android.R.style.Theme_Material_Light_NoActionBar)
}
