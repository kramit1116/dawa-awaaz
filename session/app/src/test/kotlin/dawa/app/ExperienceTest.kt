package dawa.app

import android.content.Intent
import dawa.core.Event
import dawa.core.DoseId
import dawa.core.Slot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** What the first review asked for, to make the app kinder. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExperienceTest {
    @Before fun setUp() {
        Now.set("07:00")
        household(true)
        Alarms.wake(app)
    }

    private fun day() = Robolectric.buildActivity(MainActivity::class.java).setup()

    @Test fun aLittleLateOpensOnTheMedicineInSilence() {
        // Rang at eight, nobody answered, and the hour of ringing is over.
        Now.set("08:00")
        Alarms.wake(app, Now.at)
        Now.set("09:30")
        shadowOf(app).clearNextStartedActivities()
        while (shadowOf(app).nextStartedService != null) Unit
        day()
        val started = shadowOf(app).nextStartedActivity
        assertEquals("pink", started.getStringExtra(RingActivity.EXTRA_MEDICINE))
        val screen = Robolectric.buildActivity(RingActivity::class.java, started).setup().get()
        screen.shot("x-little-late")
        assertNotNull(screen.view(RingActivity.ID_TAKEN))
        assertNull("no sound", shadowOf(app).nextStartedService)
    }

    @Test fun comingBackToTheDayDoesNotSendHerToTheMedicineAgain() {
        Now.set("08:00")
        Alarms.wake(app, Now.at)
        Now.set("09:30")
        val screen = day()
        shadowOf(app).clearNextStartedActivities()
        screen.pause().resume()
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test fun theEmptyPaperSaysWhichMedicine() {
        Now.set("08:00")
        Alarms.wake(app, Now.at)
        val screen = Robolectric.buildActivity(RingActivity::class.java).setup().get()
        Now.pass(1000)
        screen.view(RingActivity.ID_TAKEN)!!.performClick()
        screen.shot("x-done")
        assertEquals("गुलाबी वाली", screen.view(RingActivity.ID_WHICH)!!.contentDescription)
        day().get().shot("x-day-taken")
    }

    @Test fun theNightScreenComesUpDimAndAPressGivesItBack() {
        Now.set("21:00")
        Alarms.wake(app, Now.at)
        val screen = Robolectric.buildActivity(RingActivity::class.java).setup().get()
        val first = screen.window.attributes.screenBrightness
        assertTrue("$first", first in 0f..0.3f)
        repeat(50) { Now.pass(500) }
        assertEquals(RingActivity.BRIGHT, screen.window.attributes.screenBrightness, 0.01f)
        screen.view(RingActivity.ID_TAKEN)!!.performClick()
        assertEquals(-1f, screen.window.attributes.screenBrightness, 0f)
    }

    @Test fun theMonthPageNamesWhoseItIs() {
        val store = Store(app)
        store.save(store.family().copy(called = "नानी"))
        store.add(Event.Taken(DoseId("pink", LocalDate.parse("2027-01-05"), Slot.MORNING), instant("2027-01-05", "08:02"), 2))
        assertEquals("नानी", store.family().called)
        java.io.File(System.getProperty("shots.dir"), "x-month.png").also { it.parentFile.mkdirs() }.let { MonthPainter(app, java.time.YearMonth.of(2027, 1)).png(it) }
    }
}
