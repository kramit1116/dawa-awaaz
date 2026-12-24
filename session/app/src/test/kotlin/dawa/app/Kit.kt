package dawa.app

import android.app.Activity
import android.app.AlarmManager
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import dawa.core.Meal
import dawa.core.Medicine
import dawa.core.Plan
import dawa.core.Slot
import dawa.core.Stock
import dawa.core.tumbler
import dawa.core.wav
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.io.FileOutputStream
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

val ZONE: ZoneId = ZoneId.of("Asia/Kolkata")

fun instant(date: String, time: String): Instant = LocalDate.parse(date).atTime(LocalTime.parse(time)).atZone(ZONE).toInstant()

/** The test's own clock; Android's follows it. */
object Now {
    var at: Instant = instant("2027-01-05", "07:00")
    /** Time passing: the phone's own count of seconds goes forward with the clock on the wall. */
    fun set(time: String, date: String = "2027-01-05") {
        val next = instant(date, time)
        if (next.isAfter(at)) ShadowSystemClock.advanceBy(Duration.between(at, next))
        wall(time, date)
    }

    /** Only the clock on the wall changes: somebody set it, or the phone was off. */
    fun wall(time: String, date: String = "2027-01-05") {
        at = instant(date, time)
        Clock.now = { at }
        Clock.zone = { ZONE }
    }

    fun pass(millis: Long) {
        at = at.plusMillis(millis)
        ShadowSystemClock.advanceBy(Duration.ofMillis(millis))
        shadowOf(android.os.Looper.getMainLooper()).idle()
    }
}

val app: Application get() = RuntimeEnvironment.getApplication()

/** A made-up strip of pills, so that pictures show what a photo would do in the layout. */
fun strip(file: File, pill: Int, across: Int = 3) {
    file.parentFile!!.mkdirs()
    val b = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
    val c = Canvas(b)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    c.drawColor(Color.parseColor("#b07c4a"))
    c.rotate(-8f, 320f, 240f)
    p.color = Color.parseColor("#c9ced3")
    c.drawRoundRect(RectF(90f, 90f, 550f, 390f), 24f, 24f, p)
    for (row in 0..1) for (i in 0 until across) {
        val x = 320f + (i - (across - 1) / 2f) * 130f
        val y = 170f + row * 140f
        p.color = Color.parseColor("#8d959c")
        c.drawCircle(x, y, 52f, p)
        p.color = pill
        c.drawCircle(x, y, 46f, p)
    }
    FileOutputStream(file).use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
}

fun medicine(id: String, words: String, vararg slots: Slot, meal: Meal = Meal.WITH, quarters: Int = 4, stock: Int? = null) =
    Medicine(id, words, quarters, slots.toSet(), meal, since = instant("2027-01-01", "00:00"), stock = stock?.let { Stock(it, instant("2027-01-01", "00:00")) })

/** A household as a family would leave it. */
fun household(hindi: Boolean = true, vararg medicines: Medicine = arrayOf(medicine("white", if (hindi) "सफ़ेद वाली" else "the white one", Slot.NIGHT), medicine("pink", if (hindi) "गुलाबी वाली" else "the pink one", Slot.MORNING, Slot.NIGHT, meal = Meal.AFTER, quarters = 2))) {
    // There are no packaged assets here, so the font is read from the source tree.
    val font = File("../../app/src/main/assets/fonts/anek.ttf")
    check(font.exists())
    Look.fontBuilder = { android.graphics.Typeface.Builder(font) }
    val store = Store(app)
    store.save(Plan(medicines.toList(), Plan.DEFAULT_TIMES), Family(name = if (hindi) "रिंकू" else "Rinku", phone = "9800000000", hindi = hindi, trialDone = true))
    medicines.forEachIndexed { i, m ->
        strip(store.photo(m.id), listOf(Color.parseColor("#f7f7f2"), Color.parseColor("#e58a9c"), Color.parseColor("#e2b23c"))[i % 3], if (i == 0) 3 else 2)
        store.voice(m.id).writeBytes(wav(tumbler(seconds = 2.0)))
    }
    // What USE_EXACT_ALARM gives on a real phone, and a user who said yes to the rest.
    ShadowAlarmManager.setCanScheduleExactAlarms(true)
    Health.fullScreen = { true }
}

fun Activity.root(): ViewGroup = window.decorView as ViewGroup

fun View.all(): List<View> = listOf(this) + if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).all() } else emptyList()

fun Activity.words(): List<String> = root().all().filter { it.isShown || it.visibility == View.VISIBLE }.filterIsInstance<TextView>().map { it.text.toString() }

fun Activity.view(id: Int): View? = root().findViewById(id)

/** Lay the screen out and draw it to a file. */
fun Activity.shot(name: String): Bitmap {
    val d = resources.displayMetrics
    val v = root()
    v.measure(View.MeasureSpec.makeMeasureSpec(d.widthPixels, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(d.heightPixels, View.MeasureSpec.EXACTLY))
    v.layout(0, 0, d.widthPixels, d.heightPixels)
    shadowOf(android.os.Looper.getMainLooper()).idle()
    val b = Bitmap.createBitmap(d.widthPixels, d.heightPixels, Bitmap.Config.ARGB_8888)
    v.draw(Canvas(b))
    System.getProperty("shots.dir")?.let {
        File(it).mkdirs()
        FileOutputStream(File(it, "$name.png")).use { out -> b.compress(Bitmap.CompressFormat.PNG, 100, out) }
    }
    return b
}
