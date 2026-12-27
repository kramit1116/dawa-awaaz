package dawa.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import dawa.core.Slot
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

private fun paint(color: Int, style: Paint.Style = Paint.Style.FILL, width: Float = 0f) = Paint(Paint.ANTI_ALIAS_FLAG).also {
    it.color = color
    it.style = style
    it.strokeWidth = width
    it.strokeCap = Paint.Cap.ROUND
    it.strokeJoin = Paint.Join.ROUND
}

/** The sun or moon of one time of day, over a line of ground. */
class SkyView(context: Context, private val slot: Slot) : View(context) {
    override fun onDraw(canvas: Canvas) {
        val s = min(width / 60f, height / 52f)
        canvas.save()
        canvas.translate((width - 60 * s) / 2, (height - 52 * s) / 2)
        canvas.scale(s, s)
        when (slot) {
            Slot.MORNING -> {
                canvas.drawCircle(30f, 38f, 13f, paint(Color.parseColor("#c4461f")))
                for (x in listOf(8f to 26f, 16f to 14f, 30f to 9f, 44f to 14f, 52f to 26f)) canvas.drawLine(x.first, x.second, x.first + (30 - x.first) * 0.2f, x.second + (38 - x.second) * 0.2f, paint(Color.parseColor("#c4461f"), Paint.Style.STROKE, 3f))
            }
            Slot.NOON -> canvas.drawCircle(30f, 20f, 14f, paint(Color.parseColor("#b86e00")))
            Slot.EVENING -> canvas.drawArc(RectF(14f, 30f, 46f, 62f), 180f, 180f, true, paint(Color.parseColor("#8e2f45")))
            Slot.NIGHT -> canvas.drawPath(
                Path().apply {
                    moveTo(36f, 6f)
                    cubicTo(14f, 6f, 10f, 40f, 34f, 42f)
                    cubicTo(40f, 42f, 46f, 40f, 49f, 34f)
                    cubicTo(30f, 36f, 24f, 16f, 36f, 6f)
                },
                paint(Color.parseColor("#f4e6b0")),
            )
        }
        if (slot != Slot.NIGHT) {
            canvas.drawRect(0f, 45f, 60f, 52f, paint(Look.sky(slot)))
            canvas.drawLine(3f, 46f, 57f, 46f, paint(Look.WORDS, Paint.Style.STROKE, 4f))
        }
        canvas.restore()
    }
}

/** The creased paper the medicine lay on, empty now, with a tick. */
class EmptyPaper(context: Context, private val ink: Int) : View(context) {
    /** 0 is the paper still closed over, 1 is open: the one movement in the app. */
    var opened = 1f
        set(value) {
            field = value
            invalidate()
        }

    override fun onMeasure(w: Int, h: Int) {
        val width = MeasureSpec.getSize(w)
        val height = MeasureSpec.getSize(h)
        val side = if (MeasureSpec.getMode(h) == MeasureSpec.UNSPECIFIED) width * 3 / 4 else min(height, width * 3 / 4)
        setMeasuredDimension(width, side)
    }

    override fun onDraw(canvas: Canvas) {
        val s = min(width / 120f, height / 90f)
        canvas.save()
        canvas.translate((width - 120 * s) / 2, (height - 90 * s) / 2)
        canvas.scale(s, s)
        val half = 0.4f + 0.6f * opened
        canvas.scale(half, half, 60f, 45f)
        val sheet = Path().apply {
            moveTo(8f, 14f); lineTo(112f, 8f); lineTo(107f, 80f); lineTo(9f, 84f); close()
        }
        canvas.drawPath(sheet, paint(Look.PAPER))
        canvas.drawPath(sheet, paint(Look.WORDS, Paint.Style.STROKE, 1.6f).apply { pathEffect = DashPathEffect(floatArrayOf(5f, 4f), 0f) })
        canvas.drawLine(10f, 48f, 110f, 44f, paint(0x551c2233, Paint.Style.STROKE, 1f))
        canvas.drawLine(58f, 11f, 61f, 82f, paint(0x551c2233, Paint.Style.STROKE, 1f))
        if (opened > 0.6f) {
            val tick = Path().apply { moveTo(34f, 46f); lineTo(52f, 64f); lineTo(86f, 26f) }
            canvas.drawPath(tick, paint(ink, Paint.Style.STROKE, 11f))
        }
        canvas.restore()
    }
}

/** A clock face showing a time, for "it will ring again then". */
class ClockFace(context: Context, private val hour: Int, private val minute: Int, private val ink: Int) : View(context) {
    override fun onDraw(canvas: Canvas) {
        val r = min(width, height) / 2f * 0.92f
        val cx = width / 2f
        val cy = height / 2f
        canvas.drawCircle(cx, cy, r, paint(Look.PAPER))
        canvas.drawCircle(cx, cy, r, paint(ink, Paint.Style.STROKE, r * 0.06f))
        fun hand(turn: Float, length: Float, width: Float) {
            val a = turn * 2 * PI.toFloat() - PI.toFloat() / 2
            canvas.drawLine(cx, cy, cx + kotlin.math.cos(a) * r * length, cy + sin(a) * r * length, paint(Look.WORDS, Paint.Style.STROKE, r * width))
        }
        for (i in 0 until 12) {
            val a = i / 12f * 2 * PI.toFloat()
            canvas.drawCircle(cx + kotlin.math.cos(a) * r * 0.8f, cy + sin(a) * r * 0.8f, r * 0.035f, paint(Look.WORDS))
        }
        hand((hour % 12 + minute / 60f) / 12f, 0.48f, 0.1f)
        hand(minute / 60f, 0.7f, 0.06f)
    }
}

/** One, two, or a half: the pills themselves, drawn. */
class Pills(context: Context, private val quarters: Int) : View(context) {
    private val shown = min((quarters + 3) / 4, 4)

    override fun onMeasure(w: Int, h: Int) {
        val side = dp(34)
        setMeasuredDimension(side * shown + dp(6) * (shown - 1), side)
    }

    override fun onDraw(canvas: Canvas) {
        val side = dp(34).toFloat()
        val r = side / 2 - dp(2)
        for (i in 0 until shown) {
            val cx = i * (side + dp(6)) + side / 2
            val oval = RectF(cx - r, side / 2 - r, cx + r, side / 2 + r)
            val part = min(4, quarters - i * 4)
            canvas.drawCircle(cx, side / 2, r, paint(0x66fcf8ee))
            canvas.drawArc(oval, -90f, part * 90f, true, paint(Look.PAPER))
            canvas.drawCircle(cx, side / 2, r, paint(Color.parseColor("#6b737a"), Paint.Style.STROKE, dp(2).toFloat()))
            if (part == 4) canvas.drawLine(cx - r * 0.6f, side / 2, cx + r * 0.6f, side / 2, paint(Color.parseColor("#9aa2a9"), Paint.Style.STROKE, dp(2).toFloat()))
        }
    }
}

/** The family's face in a circle, or a simple drawn head and shoulders. */
class FaceView(context: Context, private val photo: Bitmap?) : View(context) {
    override fun onDraw(canvas: Canvas) {
        val r = min(width, height) / 2f
        val cx = width / 2f
        val cy = height / 2f
        if (photo != null) {
            val shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val scale = 2 * r / min(photo.width, photo.height)
            shader.setLocalMatrix(Matrix().apply { setScale(scale, scale); postTranslate(cx - photo.width * scale / 2, cy - photo.height * scale / 2) })
            canvas.drawCircle(cx, cy, r - dp(2), Paint(Paint.ANTI_ALIAS_FLAG).also { it.shader = shader })
        } else {
            canvas.drawCircle(cx, cy, r - dp(2), paint(Color.parseColor("#7fb0a5")))
            canvas.drawCircle(cx, cy - r * 0.15f, r * 0.32f, paint(Look.PAPER))
            canvas.drawArc(RectF(cx - r * 0.55f, cy + r * 0.25f, cx + r * 0.55f, cy + r * 1.3f), 180f, 180f, true, paint(Look.PAPER))
        }
        canvas.drawCircle(cx, cy, r - dp(2), paint(Look.PAPER, Paint.Style.STROKE, dp(3).toFloat()))
    }
}

/** Bars that move while the voice plays. Still when motion is turned down. */
class VoiceBars(context: Context, private val ink: Int, private val moving: Boolean) : View(context) {
    override fun onDraw(canvas: Canvas) {
        val t = if (moving) SystemClock.uptimeMillis() / 140.0 else 2.0
        val step = dp(11).toFloat()
        for (i in 0 until 9) {
            val h = height * (0.3f + 0.7f * abs(sin(t + i * 1.7)).toFloat())
            canvas.drawLine(dp(4) + i * step, (height - h) / 2 + dp(3), dp(4) + i * step, (height + h) / 2 - dp(3), paint(ink, Paint.Style.STROKE, dp(6).toFloat()))
        }
        if (moving) postInvalidateDelayed(120)
    }
}

/** A small loudspeaker: what carries it says its line aloud when touched. */
class SpeakerView(context: Context, private val ink: Int) : View(context) {
    override fun onDraw(canvas: Canvas) {
        val s = min(width, height) / 40f
        canvas.save()
        canvas.translate((width - 40 * s) / 2, (height - 40 * s) / 2)
        canvas.scale(s, s)
        val horn = Path().apply { moveTo(5f, 15f); lineTo(12f, 15f); lineTo(22f, 7f); lineTo(22f, 33f); lineTo(12f, 25f); lineTo(5f, 25f); close() }
        canvas.drawPath(horn, paint(ink))
        val wave = paint(ink, Paint.Style.STROKE, 3f)
        wave.strokeCap = Paint.Cap.ROUND
        canvas.drawArc(RectF(17f, 13f, 30f, 27f), -50f, 100f, false, wave)
        canvas.drawArc(RectF(14f, 7f, 37f, 33f), -50f, 100f, false, wave)
        canvas.restore()
    }
}

/** A stop sign drawn here, so that it is the same on every phone, in front of words about what is wrong. */
fun stopSign(context: Context, words: String): CharSequence {
    val side = context.dp(22)
    val sign = object : android.graphics.drawable.Drawable() {
        override fun draw(canvas: Canvas) {
            val r = side / 2f
            val eight = Path()
            for (i in 0 until 8) {
                val a = (i + 0.5) * PI / 4
                val x = r + r * kotlin.math.cos(a).toFloat()
                val y = r + r * sin(a).toFloat()
                if (i == 0) eight.moveTo(x, y) else eight.lineTo(x, y)
            }
            eight.close()
            canvas.drawPath(eight, paint(Look.BROKEN))
            canvas.drawRect(r * 0.45f, r * 0.82f, r * 1.55f, r * 1.18f, paint(Look.PAPER))
        }
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(filter: android.graphics.ColorFilter?) {}
        @Deprecated("needed by Drawable")
        override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
    }
    sign.setBounds(0, 0, side, side)
    return android.text.SpannableString("   $words").apply {
        setSpan(android.text.style.ImageSpan(sign, android.text.style.ImageSpan.ALIGN_BASELINE), 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
}
