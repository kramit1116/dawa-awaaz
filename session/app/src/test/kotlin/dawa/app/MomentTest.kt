package dawa.app

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import dawa.core.DoseId
import dawa.core.Slot
import dawa.core.State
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MomentTest {
    private val night = DoseId("white", LocalDate.parse("2027-01-05"), Slot.NIGHT)

    @Before fun setUp() {
        Now.set("20:00")
        household()
    }

    private fun alarmFires() {
        Now.set("21:00")
        AlarmReceiver().onReceive(app, Intent(Alarms.ACTION_RING).putExtra(Alarms.EXTRA_AT, Now.at.toEpochMilli()))
    }

    private fun ringScreen() = Robolectric.buildActivity(RingActivity::class.java).setup().get()

    @Test fun eightInTheEvening() {
        Alarms.wake(app)
        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
        assertTrue(alarms.scheduledAlarms.any { it.alarmClockInfo?.triggerTime == instant("2027-01-05", "21:00").toEpochMilli() })

        alarmFires()
        val started = shadowOf(app).nextStartedService
        assertNotNull("the sound starts", started)
        val service = Robolectric.buildService(RingService::class.java, started).create().startCommand(0, 1)
        val notes = shadowOf(app.getSystemService(NotificationManager::class.java))
        assertNotNull(notes.getNotification(RingService.NOTE))
        assertNotNull("it asks for the whole screen over the lock", notes.getNotification(RingService.NOTE).fullScreenIntent)

        val screen = ringScreen()
        Now.pass(1000)
        screen.shot("ring-390-night")
        assertNotNull(screen.view(RingActivity.ID_PHOTO))
        assertTrue(screen.words().contains("ले ली"))
        assertTrue(screen.words().any { it.contains("सफ़ेद वाली") })

        screen.view(RingActivity.ID_TAKEN)!!.performClick()
        service.get().onDestroy()
        screen.shot("taken-390-night")
        assertNull("nothing left to press twice", screen.view(RingActivity.ID_TAKEN))
        assertEquals(State.TAKEN, schedule(Store(app)).state(night, Now.at))
        assertTrue(screen.words().contains("रात वाली ले ली।"))
    }

    @Test fun aHandThatLandsOnTheButtonDoesNotAnswer() {
        Alarms.wake(app)
        alarmFires()
        val screen = ringScreen()
        screen.view(RingActivity.ID_TAKEN)!!.performClick()
        Now.pass(400)
        screen.view(RingActivity.ID_TAKEN)!!.performClick()
        assertNull(Store(app).journal().taken(night))
        Now.pass(400)
        screen.view(RingActivity.ID_TAKEN)!!.performClick()
        assertNotNull(Store(app).journal().taken(night))
    }

    @Test fun twoMedicinesComeOneAfterTheOther() {
        Alarms.wake(app)
        alarmFires()
        val screen = ringScreen()
        Now.pass(1000)
        screen.view(RingActivity.ID_TAKEN)!!.performClick()
        assertNull(screen.view(RingActivity.ID_TAKEN))
        Now.pass(RingActivity.NEXT_MS + 100)
        assertTrue(screen.words().any { it.contains("गुलाबी वाली") })
        screen.shot("ring-390-second")
        Now.pass(1000)
        screen.view(RingActivity.ID_TAKEN)!!.performClick()
        Now.pass(RingActivity.UNDO_MS + 100)
        assertTrue(screen.isFinishing)
    }

    @Test fun inALittleWhileSaysWhenAndRingsThen() {
        Alarms.wake(app)
        alarmFires()
        val screen = ringScreen()
        Now.pass(1000)
        screen.view(RingActivity.ID_LATER)!!.performClick()
        screen.shot("later-390-night")
        assertTrue(screen.words().toString(), screen.words().any { it.contains("9:15") })
        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
        val again = Now.at.plusSeconds(15 * 60).toEpochMilli()
        assertTrue(alarms.scheduledAlarms.any { it.alarmClockInfo?.triggerTime == again })
    }

    @Test fun pressedByMistake() {
        Alarms.wake(app)
        alarmFires()
        val screen = ringScreen()
        Now.pass(1000)
        screen.view(RingActivity.ID_TAKEN)!!.performClick()
        screen.view(RingActivity.ID_UNDO)!!.performClick()
        screen.shot("undo-390")
        screen.view(RingActivity.ID_YES)!!.performClick()
        assertNull(Store(app).journal().taken(night))
        assertNotNull(screen.view(RingActivity.ID_TAKEN))
    }

    @Test fun theDayAnswersDidITakeIt() {
        Alarms.wake(app)
        Now.set("08:00")
        Alarms.wake(app, Now.at)
        Now.set("08:04")
        val ring = ringScreen()
        Now.pass(1000)
        ring.view(RingActivity.ID_TAKEN)!!.performClick()
        Now.set("20:30")
        val day = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        day.shot("day-390")
        assertTrue(day.words().toString(), day.words().any { it.startsWith("ले ली, ") })
        assertTrue(day.words().toString(), day.words().any { it == "रात 9:00 बजे घंटी बजेगी" })
        assertEquals(emptyList<String>(), Health.checks(app).filter { it.essential && !it.ok }.map { it.name })
        assertNull("alarms are fine, so no red strip", day.view(MainActivity.ID_BROKEN))
    }

    @Test fun aPageLeftLyingOnTheShelfGrowsLate() {
        Now.set("08:00")
        Alarms.wake(app, Now.at)
        val controller = Robolectric.buildActivity(RingActivity::class.java).setup()
        val screen = controller.get()
        assertNotNull(screen.view(RingActivity.ID_LATER))
        controller.pause().stop()
        Now.set("20:30")
        controller.restart().start().resume()
        assertNull("no \"in a little while\" for a dose of this morning", screen.view(RingActivity.ID_LATER))
        assertTrue(screen.words().toString(), screen.words().any { it.startsWith("देर हो गई है") })
        screen.view(RingActivity.ID_TAKEN)!!.performClick()
        assertNull("a hand reaching for the phone is not a press", Store(app).journal().taken(DoseId("pink", LocalDate.parse("2027-01-05"), Slot.MORNING)))
    }

    @Test fun aPageThatStaysLitGrowsLateToo() {
        Now.set("08:00")
        Alarms.wake(app, Now.at)
        val screen = ringScreen()
        assertNotNull(screen.view(RingActivity.ID_LATER))
        Now.set("14:30")
        Now.pass(RingActivity.LOOK_MS + 100)
        assertNull(screen.view(RingActivity.ID_LATER))
        assertTrue(screen.words().toString(), screen.words().any { it.startsWith("देर हो गई है") })
    }

    @Test fun aDoseFromWhenThePhoneWasOffIsStillLate() {
        Store(app).add(dawa.core.Event.Off(instant("2027-01-05", "06:00"), instant("2027-01-05", "20:00")))
        Now.set("20:00")
        val screen = Robolectric.buildActivity(
            RingActivity::class.java,
            Intent(app, RingActivity::class.java).putExtra(RingActivity.EXTRA_MEDICINE, "pink").putExtra(RingActivity.EXTRA_DATE, "2027-01-05").putExtra(RingActivity.EXTRA_SLOT, "MORNING"),
        ).setup().get()
        assertTrue(screen.words().toString(), screen.words().any { it.startsWith("देर हो गई है") })
    }

    @Test fun openingTheAppWhileItRingsShowsTheGreenButton() {
        Alarms.wake(app)
        alarmFires()
        shadowOf(app).clearNextStartedActivities()
        Robolectric.buildActivity(MainActivity::class.java).setup()
        assertEquals(RingActivity::class.java.name, shadowOf(app).nextStartedActivity?.component?.className)
    }

    @Test fun theNoteInTheHandCarriesThePictureAndTheFamilysWords() {
        Alarms.wake(app)
        alarmFires()
        val note = RingService.notification(app, RingService.QUIET, trial = false, ongoing = true)
        assertEquals("सफ़ेद वाली", note.extras.getString(android.app.Notification.EXTRA_TITLE))
        assertNotNull(note.getLargeIcon())
    }

    @Test fun lateMeansAskSomeoneFirst() {
        Alarms.wake(app)
        Now.set("10:00", "2027-01-06")
        val screen = Robolectric.buildActivity(
            RingActivity::class.java,
            Intent(app, RingActivity::class.java).putExtra(RingActivity.EXTRA_MEDICINE, "white").putExtra(RingActivity.EXTRA_DATE, "2027-01-05").putExtra(RingActivity.EXTRA_SLOT, "NIGHT"),
        ).setup().get()
        screen.shot("late-390")
        assertTrue(screen.words().toString(), screen.words().any { it.startsWith("देर हो गई है") })
    }
}
