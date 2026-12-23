package dawa.app

import android.app.Activity
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every screen: what a screen reader can say, what a shaking finger can hit, and the smallest phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w320dp-h568dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EveryoneTest {
    private fun Activity.check(name: String) {
        shot(name)
        val faults = ArrayList<String>()
        for (v in root().all().filter { it.isClickable && it.visibility == View.VISIBLE && it.width > 0 }) {
            val said = v.contentDescription?.toString().orEmpty() +
                v.all().filterIsInstance<TextView>().joinToString { it.text.toString() + ((it as? EditText)?.hint?.toString() ?: "") }
            if (said.isBlank()) faults += "$name: ${v.javaClass.simpleName} says nothing"
            if (v.height < dp(48) || v.width < dp(48)) faults += "$name: '$said' is ${v.width}x${v.height} px"
        }
        // Nothing wider than the screen.
        for (v in root().all().filterIsInstance<TextView>()) {
            val at = IntArray(2).also { v.getLocationInWindow(it) }
            if (at[0] < 0 || at[0] + v.width > resources.displayMetrics.widthPixels) faults += "$name: '${v.text}' runs off the side"
        }
        assertEquals(emptyList<String>(), faults)
    }

    private fun ring(name: String, extra: Intent.() -> Unit = {}) =
        Robolectric.buildActivity(RingActivity::class.java, Intent(app, RingActivity::class.java).apply(extra)).setup().get().also { it.check(name) }

    private fun all(font: Float, suffix: String) {
        RuntimeEnvironment.setFontScale(font)
        Store(app).dir.deleteRecursively()
        Now.set("06:00")
        household(true, medicine("white", "चीनी वाली बड़ी सफ़ेद गोली", dawa.core.Slot.NIGHT, stock = 3))
        Alarms.wake(app)
        Now.set("21:00")
        Alarms.wake(app, Now.at)

        val screen = ring("a-ring$suffix")
        assertEquals("चीनी वाली बड़ी सफ़ेद गोली", screen.view(RingActivity.ID_PHOTO)!!.contentDescription)
        Now.pass(1000)
        screen.view(RingActivity.ID_TAKEN)!!.performClick()
        screen.check("a-done$suffix")
        screen.view(RingActivity.ID_UNDO)!!.performClick()
        screen.check("a-undo$suffix")
        screen.view(RingActivity.ID_YES)!!.performClick()
        Now.pass(1000)
        screen.view(RingActivity.ID_LATER)!!.performClick()
        screen.check("a-later$suffix")

        Now.set("10:00", "2027-01-06")
        val late = ring("a-late$suffix") {
            putExtra(RingActivity.EXTRA_MEDICINE, "white")
            putExtra(RingActivity.EXTRA_DATE, "2027-01-05")
            putExtra(RingActivity.EXTRA_SLOT, "NIGHT")
        }
        val photo = late.view(RingActivity.ID_PHOTO)!!
        assertTrue("late$suffix: photo ${photo.height}", photo.height >= late.resources.displayMetrics.heightPixels / 6)

        Robolectric.buildActivity(MainActivity::class.java).setup().get().check("a-day$suffix")
        val family = Robolectric.buildActivity(FamilyActivity::class.java).setup().get()
        family.check("a-gate$suffix")
        val names = listOf("शून्य", "एक", "दो", "तीन", "चार", "पाँच", "छह", "सात", "आठ", "नौ")
        (family.view(Gated.ID_GATE_BOX) as EditText).setText((family.view(Gated.ID_GATE_WORDS) as TextView).text.split(", ").joinToString("") { names.indexOf(it).toString() })
        family.view(Gated.ID_GATE_OPEN)!!.performClick()
        family.check("a-family$suffix")
        family.edit(Store(app).plan().medicines.first())
        for (step in FamilyActivity.STEPS) {
            family.check("a-step-$step$suffix")
            family.view(FamilyActivity.ID_NEXT)!!.performClick()
        }
        for (item in 0..5) {
            family.home()
            family.view(FamilyActivity.ID_MENU + item)!!.performClick()
            family.check("a-menu$item$suffix")
        }
    }

    @Test fun ordinaryLetters() = all(1f, "")

    @Test fun lettersTwiceAsLarge() {
        all(2f, "-big")
        assertTrue((RuntimeEnvironment.getApplication().resources.configuration.fontScale) == 2f)
    }
}
