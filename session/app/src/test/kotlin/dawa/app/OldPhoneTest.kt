package dawa.app

import android.content.Intent
import android.widget.EditText
import android.widget.TextView
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Android 8, the oldest we claim: a call that does not exist there fails here. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26], qualifiers = "w360dp-h640dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OldPhoneTest {
    @Test fun itRingsIsAnsweredAndTheFamilyPagesOpen() {
        Now.set("06:00")
        household()
        Alarms.wake(app)
        Now.set("21:00")
        AlarmReceiver().onReceive(app, Intent(Alarms.ACTION_RING).putExtra(Alarms.EXTRA_AT, Now.at.toEpochMilli()))
        Robolectric.buildService(RingService::class.java, Intent(app, RingService::class.java)).create().startCommand(0, 1).destroy()
        val ring = Robolectric.buildActivity(RingActivity::class.java).setup().get()
        Now.pass(1000)
        ring.view(RingActivity.ID_TAKEN)!!.performClick()
        assertNotNull(Store(app).journal().allTaken().singleOrNull())
        Robolectric.buildActivity(MainActivity::class.java).setup()
        val family = Robolectric.buildActivity(FamilyActivity::class.java).setup().get()
        val names = listOf("शून्य", "एक", "दो", "तीन", "चार", "पाँच", "छह", "सात", "आठ", "नौ")
        (family.view(Gated.ID_GATE_BOX) as EditText).setText((family.view(Gated.ID_GATE_WORDS) as TextView).text.split(", ").joinToString("") { names.indexOf(it).toString() })
        family.view(Gated.ID_GATE_OPEN)!!.performClick()
        for (item in 0..5) {
            family.home()
            family.view(FamilyActivity.ID_MENU + item)!!.performClick()
        }
    }
}
