package dawa.app

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.os.Bundle
import android.widget.EditText
import android.widget.TextView
import dawa.core.DoseId
import dawa.core.Slot
import dawa.core.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import java.time.LocalDate

/** Every message the system can send, and whether the next ring is still set afterwards. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlwaysRingsTest {
    private val night = DoseId("white", LocalDate.parse("2027-01-05"), Slot.NIGHT)

    @Before fun setUp() {
        Now.set("06:00")
        household()
    }

    private fun alarms() = shadowOf(app.getSystemService(AlarmManager::class.java))
    private fun ringTimes() = alarms().scheduledAlarms.mapNotNull { it.alarmClockInfo?.triggerTime }.sorted()
    private fun at(time: String, date: String = "2027-01-05") = instant(date, time).toEpochMilli()
    private fun clearAlarms() {
        val am = app.getSystemService(AlarmManager::class.java)
        alarms().scheduledAlarms.toList().forEach { it.operation?.let(am::cancel) }
    }

    private fun send(action: String) = SystemReceiver().onReceive(app, Intent(action))

    @Test fun theAppIsOpenedAndTheNextRingsAreSetEachOnItsOwn() {
        Alarms.wake(app)
        assertEquals(Alarms.RINGS, ringTimes().size)
        assertEquals(at("08:00"), ringTimes().first())
        Alarms.wake(app)
        assertEquals("planning twice does not double them", Alarms.RINGS, ringTimes().size)
    }

    @Test fun afterARestartBeforeUnlockingEverythingIsPlannedAgain() {
        Alarms.wake(app)
        clearAlarms()
        Now.set("07:00")
        send(Intent.ACTION_LOCKED_BOOT_COMPLETED)
        assertEquals(at("08:00"), ringTimes().first())
        send(Intent.ACTION_BOOT_COMPLETED)
        assertEquals(at("08:00"), ringTimes().first())
    }

    /** A restart, with the phone's count of uptime beginning again. */
    private fun restart(time: String, date: String = "2027-01-05") {
        clearAlarms()
        Now.wall(time, date)
        android.provider.Settings.Global.putInt(app.contentResolver, android.provider.Settings.Global.BOOT_COUNT, ++boots)
        send(Intent.ACTION_LOCKED_BOOT_COMPLETED)
    }

    private var boots = 0

    @Test fun aPhoneThatSaidItWasShuttingDownIsNotBlamedAndTheOldDoseIsNotChased() {
        Alarms.wake(app)
        Now.set("06:30")
        Alarms.shuttingDown(app)
        // Off until two in the afternoon.
        restart("14:00")
        assertEquals(at("21:00"), ringTimes().first())
        assertFalse(Store(app).status.has("missedAt"))
        assertTrue(Store(app).doses(came = false).isEmpty())
    }

    @Test fun aShutdownNoteWithNoBootMessageDoesNotForgiveLaterRings() {
        Alarms.wake(app)
        Now.set("06:30")
        Alarms.shuttingDown(app)
        // It comes up again, but no word of that reaches us; the next day somebody opens the app.
        clearAlarms()
        Now.wall("10:00", "2027-01-06")
        android.provider.Settings.Global.putInt(app.contentResolver, android.provider.Settings.Global.BOOT_COUNT, ++boots)
        Alarms.wake(app)
        assertFalse(Store(app).status.has("shutdown"))
        assertFalse("off overnight, as it said", Store(app).status.has("missedAt"))
        // Then three silent days, and a restart that is announced.
        restart("10:00", "2027-01-09")
        assertTrue(Store(app).status.has("missedAt"))
        assertTrue(Store(app).doses(came = false).keys.any { "2027-01-07" in it })
    }

    /** Two restarts since we last ran: the phone was up in between, and nothing rang. */
    @Test fun aShutdownNoteDoesNotExcuseTwoRestarts() {
        Alarms.wake(app)
        Now.set("06:30")
        Alarms.shuttingDown(app)
        boots++
        restart("10:00", "2027-01-09")
        assertTrue(Store(app).status.has("missedAt"))
        assertTrue(Store(app).doses(came = false).keys.any { "2027-01-07" in it })
    }

    @Test fun aShutdownNoteDoesNotExcuseTwoRestartsWhenNoBootMessageCame() {
        Alarms.wake(app)
        Now.set("06:30")
        Alarms.shuttingDown(app)
        clearAlarms()
        Now.wall("10:00", "2027-01-09")
        boots += 2
        android.provider.Settings.Global.putInt(app.contentResolver, android.provider.Settings.Global.BOOT_COUNT, boots)
        Alarms.wake(app)
        assertTrue(Store(app).status.has("missedAt"))
    }

    @Test fun aShutdownThatNeverHappenedIsForgotten() {
        Alarms.wake(app)
        Now.set("06:30")
        Alarms.shuttingDown(app)
        Now.set("06:40")
        Alarms.wake(app)
        assertFalse(Store(app).status.has("shutdown"))
    }

    @Test fun aRestartDoesNotWipeOutThatRingsWereMissed() {
        Alarms.wake(app)
        // No code of ours runs for three days, then somebody worried restarts the phone.
        restart("10:00", "2027-01-08")
        assertTrue(Store(app).status.has("missedAt"))
        assertTrue(Health.broken(app))
        assertEquals("every dose of the three days, not only the first day's alarms", 10, Store(app).doses(came = false).size)
        val rows = dawa.core.month(Store(app).plan(), Store(app).journal(), java.time.YearMonth.of(2027, 1), Now.at, ZONE)
        assertTrue("the month page says no ring came", rows.first().marks[5] == dawa.core.Mark.PHONE_OFF)
        assertTrue(Words(false).legendOff.contains("app stopped"))
    }

    @Test fun aClockTheNetworkSetsRightForgivesOnlyWhatItJumpedOver() {
        Alarms.wake(app)
        // The eight o'clock rings never came. At half past nine the network corrects the clock by a minute.
        Now.set("09:30")
        Now.wall("09:31")
        send(Intent.ACTION_TIME_CHANGED)
        assertTrue(Store(app).status.has("missedAt"))
    }

    @Test fun aClockMovedOverARingIsNotAMissedRing() {
        Alarms.wake(app)
        Now.set("07:50")
        Alarms.wake(app)
        // Somebody moves the clock from ten to eight to noon: eight o'clock never had its time.
        Now.wall("12:00")
        send(Intent.ACTION_TIME_CHANGED)
        assertFalse(Store(app).status.has("missedAt"))
    }

    @Test fun theOverdueAlarmOfAClockMovedForwardDoesNotCryWolf() {
        Alarms.wake(app)
        Now.wall("12:00")
        // Android fires what is now overdue at once, before it says that the time changed.
        AlarmReceiver().onReceive(app, Intent(Alarms.ACTION_RING).putExtra(Alarms.EXTRA_AT, at("08:00")))
        send(Intent.ACTION_TIME_CHANGED)
        assertFalse(Store(app).status.has("missedAt"))
    }

    @Test fun oneGoodRingDoesNotWipeTheFamilysCount() {
        Alarms.wake(app)
        Now.set("09:30")
        Alarms.wake(app)
        Now.set("21:00")
        Alarms.wake(app, Now.at)
        assertFalse("the strip on her page is gone", Health.broken(app))
        val line = Health.checks(app).first { it.name.contains("30") }
        assertFalse(line.ok)
        assertEquals(1, Store(app).doses(came = false).size)
        assertEquals("the two night medicines", 2, Store(app).doses(came = true).size)
        Now.set("21:00", "2027-02-10")
        assertTrue("forgotten after thirty days", Store(app).doses(came = false).values.none { it < at("09:00") })
    }

    @Test fun aRingThatNeverCameIsSaidToBothSides() {
        Alarms.wake(app)
        Now.set("09:30")
        Alarms.wake(app)
        assertTrue(Store(app).status.has("missedAt"))
        assertTrue(Health.broken(app))
        val day = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        assertNotNull(day.view(MainActivity.ID_BROKEN))
        // The next ring that comes on time takes the complaint away.
        Now.set("21:00")
        Alarms.wake(app, Now.at)
        assertFalse(Store(app).status.has("missedAt"))
    }

    @Test fun movingTheClockIsNotAMissedRingAndAsksNothingTwice() {
        Alarms.wake(app)
        Now.set("08:00")
        Alarms.wake(app, Now.at)
        Store(app).add(dawa.core.Event.Taken(DoseId("pink", LocalDate.parse("2027-01-05"), Slot.MORNING), Now.at, 2))
        Alarms.wake(app)
        Now.set("21:00")
        Alarms.wake(app, Now.at)
        Store(app).add(dawa.core.Event.Taken(night, Now.at, 4))
        Now.wall("22:00", "2027-01-08")
        send(Intent.ACTION_TIME_CHANGED)
        assertFalse(Store(app).status.has("missedAt"))
        Now.wall("20:59")
        send(Intent.ACTION_TIME_CHANGED)
        assertEquals(State.TAKEN, schedule(Store(app)).state(night, Now.at))
        assertTrue(ringTimes().all { it > Now.at.toEpochMilli() })
    }

    @Test fun updateTimeZoneAndPermissionPlanAgain() {
        for (action in listOf(Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIMEZONE_CHANGED, AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED)) {
            clearAlarms()
            send(action)
            assertEquals(action, at("08:00"), ringTimes().first())
        }
    }

    @Test fun ifTheSoundServiceMayNotStartTheSystemRings() {
        shadowOf(app).checkActivities(false)
        Alarms.wake(app)
        Now.set("08:00")
        val refusing = object : android.content.ContextWrapper(app) {
            override fun startForegroundService(service: Intent): android.content.ComponentName = throw IllegalStateException("not allowed")
        }
        RingService.start(refusing)
        val note = shadowOf(app.getSystemService(NotificationManager::class.java)).getNotification(RingService.NOTE)
        assertEquals(RingService.LOUD, note.channelId)
        assertTrue(note.flags and android.app.Notification.FLAG_INSISTENT != 0)
    }

    @Test fun aHalfWrittenFileLosesNothing() {
        val store = Store(app)
        val plan = store.plan()
        store.save(store.family().copy(volume = 90))
        java.io.File(store.dir, "plan.json").writeText("{\"medic")
        assertEquals(plan, store.plan())
        java.io.File(store.dir, "journal.log").appendText("{\"at\":1,\"ki")
        store.add(dawa.core.Event.Taken(night, Now.at, 4))
        assertNotNull(store.journal().taken(night))
    }

    @Test fun theSetUpSurvivesBeingThrownAwayWhileTheCameraIsOpen() {
        val first = Robolectric.buildActivity(FamilyActivity::class.java).setup()
        val a = first.get()
        val names = listOf("शून्य", "एक", "दो", "तीन", "चार", "पाँच", "छह", "सात", "आठ", "नौ")
        (a.view(Gated.ID_GATE_BOX) as EditText).setText((a.view(Gated.ID_GATE_WORDS) as TextView).text.split(", ").joinToString("") { names.indexOf(it).toString() })
        a.view(Gated.ID_GATE_OPEN)!!.performClick()
        a.view(FamilyActivity.ID_ADD)!!.performClick()
        strip(Store(app).photo("draft"), 0xffffffff.toInt())
        a.view(FamilyActivity.ID_NEXT)!!.performClick()
        (a.view(FamilyActivity.ID_WORDS) as EditText).setText("लाल वाली")
        val state = Bundle()
        first.saveInstanceState(state).pause().stop().destroy()
        val again = Robolectric.buildActivity(FamilyActivity::class.java).create(state).start().resume().visible().get()
        assertEquals("लाल वाली", (again.view(FamilyActivity.ID_WORDS) as EditText).text.toString())
        assertNull(again.view(Gated.ID_GATE_BOX))
    }
}
