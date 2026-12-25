package dawa.app

import android.widget.EditText
import android.widget.TextView
import java.time.YearMonth
import java.io.File
import android.graphics.Bitmap
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Pictures of what is said after rings did not come, and of the voice that can be put away. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AfterShotsTest {
    private fun family(): FamilyActivity {
        val a = Robolectric.buildActivity(FamilyActivity::class.java).setup().get()
        val names = a.words().let { listOf("शून्य", "एक", "दो", "तीन", "चार", "पाँच", "छह", "सात", "आठ", "नौ") }
        val english = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine")
        (a.view(Gated.ID_GATE_BOX) as EditText).setText((a.view(Gated.ID_GATE_WORDS) as TextView).text.split(", ").joinToString("") { (names.indexOf(it).takeIf { i -> i >= 0 } ?: english.indexOf(it)).toString() })
        a.view(Gated.ID_GATE_OPEN)!!.performClick()
        return a
    }

    private fun pictures(hindi: Boolean) {
        val tag = if (hindi) "hi" else "en"
        Now.set("06:00")
        household(hindi)
        Alarms.wake(app)
        Now.set("09:30")
        Alarms.wake(app)
        Store(app).add(dawa.core.Event.Off(instant("2027-01-04", "07:00"), instant("2027-01-04", "23:00")))
        Robolectric.buildActivity(MainActivity::class.java).setup().get().shot("after-day-$tag")
        val a = family()
        a.view(FamilyActivity.ID_MENU + 2)!!.performClick()
        a.shot("after-health-$tag")
        a.edit(Store(app).plan().medicine("white"))
        a.shot("after-edit-$tag")
        a.view(FamilyActivity.ID_VOICE_AWAY)!!.performClick()
        a.shot("after-edit-away-$tag")
        // Two recordings put away and a third in use: the voice page lists the earlier ones.
        val store = Store(app)
        val one = store.awayVoices("white").first().readBytes()
        store.voice("white").writeBytes(one + byteArrayOf(0, 0))
        store.putAway("white", store.voice("white"))
        store.voice("white").writeBytes(one)
        a.edit(store.plan().medicine("white"))
        repeat(FamilyActivity.STEPS.size - 1) { a.view(FamilyActivity.ID_NEXT)!!.performClick() }
        a.shot("after-voices-$tag")
        val page = MonthPainter(app, YearMonth.of(2027, 1)).picture()
        System.getProperty("shots.dir")?.let { dir -> File(dir, "after-month-$tag.png").outputStream().use { page.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    @Test fun hindi() = pictures(true)
    @Test fun english() = pictures(false)
}
