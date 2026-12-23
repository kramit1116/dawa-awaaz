package dawa.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.text.TextPaint
import android.text.TextUtils
import dawa.core.Mark
import dawa.core.month
import java.io.File
import java.io.FileOutputStream
import java.time.YearMonth

/** The month on one A4 sheet for the doctor. Each kind of square has its own shape, not only its own colour. */
class MonthPainter(private val context: Context, private val month: YearMonth) {
    private val store = Store(context)
    private val w = words(context)
    private val plan = store.plan()
    val rows = month(plan, store.journal(), month, Clock.now(), Clock.zone())

    private fun ink(size: Float, bold: Boolean = false, color: Int = Look.WORDS) = TextPaint(Paint.ANTI_ALIAS_FLAG).also {
        it.textSize = size
        it.color = color
        it.typeface = Look.face(context, bold)
    }

    private fun line(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).also {
        it.color = color
        it.style = Paint.Style.STROKE
        it.strokeWidth = width
    }

    fun mark(c: Canvas, m: Mark, x: Float, y: Float, s: Float) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).also { it.color = Look.TAKEN }
        val r = RectF(x - s / 2, y - s / 2, x + s / 2, y + s / 2)
        when (m) {
            Mark.TAKEN -> c.drawRect(r, fill)
            Mark.NO_ANSWER -> c.drawCircle(x, y, s / 2 - 0.5f, line(Look.WORDS, 1.3f))
            Mark.NOT_DUE -> c.drawLine(x - s * 0.3f, y, x + s * 0.3f, y, line(Color.GRAY, 0.9f))
            Mark.PHONE_OFF -> {
                c.drawRect(r, line(Look.WORDS, 0.6f))
                var d = -s
                while (d <= s) {
                    c.save()
                    c.clipRect(r)
                    c.drawLine(x + d - s, y - s, x + d + s, y + s, line(Look.WORDS, 0.5f))
                    c.drawLine(x + d + s, y - s, x + d - s, y + s, line(Look.WORDS, 0.5f))
                    c.restore()
                    d += s / 2.5f
                }
            }
            Mark.AHEAD -> c.drawCircle(x, y, 0.7f, Paint().also { it.color = Color.GRAY })
        }
    }

    /** Draws on a sheet 595 points wide and 842 high. */
    fun draw(c: Canvas) {
        c.drawColor(Color.WHITE)
        val margin = 28f
        c.drawText("${w.appName} · ${w.month(month)}", margin, 48f, ink(20f, bold = true))
        val names = 118f
        val left = margin + names
        val step = (WIDTH - margin - left) / month.lengthOfMonth()
        var y = 82f
        for (d in 1..month.lengthOfMonth()) {
            val p = ink(7f).also { it.textAlign = Paint.Align.CENTER }
            c.drawText("$d", left + (d - 0.5f) * step, y, p)
        }
        y += 8f
        // Twenty-eight points a row; a long list of medicines packs closer so that it still fits.
        val high = minOf(30f, 620f / maxOf(1, rows.size))
        val small = high < 24f
        for (r in rows) {
            val m = plan.medicine(r.medicine) ?: continue
            c.drawLine(margin, y, WIDTH - margin, y, line(Color.LTGRAY, 0.6f))
            val name = ink(if (small) 8f else 10f, bold = true)
            val under = ink(if (small) 6.5f else 8f)
            // A long name takes a second line: the doctor must be able to tell them apart.
            val lines = wrap(m.words, name, names - 6)
            val second = if (lines.size > 1) TextUtils.ellipsize(lines.drop(1).joinToString(" "), name, names - 6, TextUtils.TruncateAt.END).toString() else null
            val when_ = "${w.slot(r.slot)} · ${w.fraction(m.quartersPerDose)}"
            if (second == null) {
                c.drawText(lines.first(), margin, y + high * 0.45f, name)
                c.drawText(when_, margin, y + high * 0.85f, under)
            } else {
                c.drawText(lines.first(), margin, y + high * 0.34f, name)
                c.drawText(second, margin, y + high * 0.66f, name)
                c.drawText(when_, margin, y + high * 0.96f, under)
            }
            r.marks.forEachIndexed { i, k -> mark(c, k, left + (i + 0.5f) * step, y + high / 2, minOf(step - 2.5f, high * 0.5f)) }
            y += high
        }
        c.drawLine(margin, y, WIDTH - margin, y, line(Color.LTGRAY, 0.6f))
        y += 24f
        var x = margin
        for ((k, label) in listOf(Mark.TAKEN to w.legendTaken, Mark.NO_ANSWER to w.legendNoAnswer, Mark.NOT_DUE to w.legendNot, Mark.PHONE_OFF to w.legendOff)) {
            mark(c, k, x + 5, y - 4, 10f)
            val p = ink(10f)
            c.drawText(label, x + 15, y, p)
            x += 15 + p.measureText(label) + 20
        }
        y += 24f
        val honest = ink(9f)
        for (part in wrap(w.honest, honest, WIDTH - 2 * margin)) {
            c.drawText(part, margin, y, honest)
            y += 13f
        }
    }

    private fun wrap(text: String, paint: Paint, width: Float): List<String> {
        val lines = ArrayList<String>()
        for (word in text.split(' ')) {
            val joined = if (lines.isEmpty()) word else lines.last() + " " + word
            if (lines.isNotEmpty() && paint.measureText(joined) <= width) lines[lines.size - 1] = joined else lines += word
        }
        return lines
    }

    fun picture(scale: Int = 2): Bitmap = Bitmap.createBitmap((WIDTH * scale).toInt(), (HEIGHT * scale).toInt(), Bitmap.Config.ARGB_8888).also {
        val c = Canvas(it)
        c.scale(scale.toFloat(), scale.toFloat())
        draw(c)
    }

    fun png(file: File) = FileOutputStream(file).use { picture().compress(Bitmap.CompressFormat.PNG, 100, it); Unit }

    fun pdf(file: File) {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(WIDTH.toInt(), HEIGHT.toInt(), 1).create())
        draw(page.canvas)
        doc.finishPage(page)
        FileOutputStream(file).use(doc::writeTo)
        doc.close()
    }

    companion object {
        const val WIDTH = 595f
        const val HEIGHT = 842f
    }
}
