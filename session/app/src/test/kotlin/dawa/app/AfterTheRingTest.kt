package dawa.app

import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.media.AudioManager
import android.widget.TextView
import android.widget.EditText
import dawa.core.Slot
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
import java.time.LocalTime

/** What is left behind by a ring: the phone's volume, the system's own ring, a voice, the four times. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AfterTheRingTest {
    @Before fun setUp() {
        Now.set("06:00")
        household()
    }

    private fun audio() = app.getSystemService(AudioManager::class.java)
    private fun volume() = audio().getStreamVolume(AudioManager.STREAM_ALARM)

    @Test fun aRingThatDiedGivesTheAlarmVolumeBack() {
        audio().setStreamVolume(AudioManager.STREAM_ALARM, 2, 0)
        // As a process that died mid-ring leaves things: our level on the phone, the owner's written down.
        audio().setStreamVolume(AudioManager.STREAM_ALARM, 6, 0)
        Store(app).update { put("volumeBefore", 2); put("volumeSet", 6) }
        Alarms.wake(app)
        assertEquals(2, volume())
        assertFalse(Store(app).status.has("volumeBefore"))
    }

    @Test fun aVolumeSomebodyChangedSinceIsLeftAlone() {
        audio().setStreamVolume(AudioManager.STREAM_ALARM, 4, 0)
        Store(app).update { put("volumeBefore", 2); put("volumeSet", 6) }
        Alarms.wake(app)
        assertEquals(4, volume())
    }

    @Test fun ringingAndStoppingLeavesTheVolumeAsItWas() {
        audio().setStreamVolume(AudioManager.STREAM_ALARM, 1, 0)
        val caller = Caller(app, Store(app), "white")
        caller.start {}
        assertTrue(Store(app).status.has("volumeBefore"))
        caller.stop()
        assertEquals(1, volume())
        assertFalse(Store(app).status.has("volumeBefore"))
    }

    @Test fun theSystemsOwnRingEndsAfterItsMinute() {
        val refusing = object : android.content.ContextWrapper(app) {
            override fun startForegroundService(service: Intent): android.content.ComponentName = throw IllegalStateException("not allowed")
        }
        RingService.start(refusing)
        val note = shadowOf(app.getSystemService(NotificationManager::class.java)).getNotification(RingService.NOTE)
        assertTrue(note.flags and Notification.FLAG_INSISTENT != 0)
        assertEquals(RingService.MINUTE_MS, note.timeoutAfter)
    }

    private fun family(): FamilyActivity {
        val a = Robolectric.buildActivity(FamilyActivity::class.java).setup().get()
        val names = listOf("शून्य", "एक", "दो", "तीन", "चार", "पाँच", "छह", "सात", "आठ", "नौ")
        (a.view(Gated.ID_GATE_BOX) as EditText).setText((a.view(Gated.ID_GATE_WORDS) as TextView).text.split(", ").joinToString("") { names.indexOf(it).toString() })
        a.view(Gated.ID_GATE_OPEN)!!.performClick()
        return a
    }

    @Test fun aVoiceIsPutAwayInTwoTouchesAndNeverDestroyed() {
        val store = Store(app)
        val before = store.voice("white").readBytes()
        val a = family()
        a.edit(store.plan().medicine("white"))
        a.view(FamilyActivity.ID_VOICE_AWAY)!!.performClick()
        assertFalse(store.voice("white").exists())
        assertEquals(1, store.awayVoices("white").size)
        a.view(FamilyActivity.ID_VOICE_BACK)!!.performClick()
        assertTrue(store.voice("white").readBytes().contentEquals(before))
    }

    private fun recording(n: Int) = ByteArray(64) { n.toByte() }
    private fun Store.kept() = awayVoices("white").map { it.readBytes()[0].toInt() }

    @Test fun puttingAwayASecondVoiceKeepsTheFirst() {
        val store = Store(app)
        val a = family()
        for (n in 1..2) {
            store.voice("white").writeBytes(recording(n))
            a.edit(store.plan().medicine("white"))
            a.view(FamilyActivity.ID_VOICE_AWAY)!!.performClick()
        }
        assertEquals(listOf(2, 1), store.kept())
    }

    @Test fun recordingOverAVoiceKeepsItAndItCanBeChosenAgain() {
        val store = Store(app)
        store.voice("white").writeBytes(recording(1))
        val a = family()
        a.edit(store.plan().medicine("white"))
        // What a new recording leaves behind before Save.
        store.voice("draft").writeBytes(recording(2))
        a.saveDraft()
        assertEquals(listOf(1), store.kept())
        assertEquals(2, store.voice("white").readBytes()[0].toInt())

        a.edit(store.plan().medicine("white"))
        repeat(FamilyActivity.STEPS.size - 1) { a.view(FamilyActivity.ID_NEXT)!!.performClick() }
        a.view(FamilyActivity.ID_EARLIER_USE)!!.performClick()
        assertEquals(1, store.voice("white").readBytes()[0].toInt())
        assertEquals(listOf(2), store.kept())
    }

    @Test fun changingTheMedicineLeavesTheVoiceItsDate() {
        val store = Store(app)
        store.voice("white").writeBytes(recording(1))
        val recorded = instant("2026-03-01", "10:00").toEpochMilli()
        store.voice("white").setLastModified(recorded)
        val a = family()
        a.edit(store.plan().medicine("white"))
        a.saveDraft()
        assertEquals(recorded, store.voice("white").lastModified())
        assertEquals(emptyList<Int>(), store.kept())
    }

    @Test fun putAwayVoicesGoIntoTheBackup() {
        val store = Store(app)
        for (n in 1..2) {
            store.voice("white").writeBytes(recording(n))
            store.putAway("white", store.voice("white"))
        }
        val recorded = instant("2026-03-01", "10:00").toEpochMilli()
        store.awayVoices("white").last().setLastModified(recorded)
        val zip = java.io.ByteArrayOutputStream()
        Backup.write(store, zip)
        store.awayVoices("white").forEach { it.delete() }
        assertTrue(Backup.read(store, zip.toByteArray().inputStream()))
        assertEquals(listOf(2, 1), store.kept())
        // Zip files keep time to two seconds.
        assertTrue(kotlin.math.abs(store.awayVoices("white").last().lastModified() - recorded) <= 2000)
    }

    @Test fun aTryOutThatEndsDuringARingLeavesTheRingLoud() {
        audio().setStreamVolume(AudioManager.STREAM_ALARM, 1, 0)
        val ring = Caller(app, Store(app), "white")
        val tryOut = Caller(app, Store(app), "white", once = true)
        ring.start {}
        val loud = volume()
        tryOut.start {}
        tryOut.stop()
        assertEquals(loud, volume())
        ring.stop()
        assertEquals(1, volume())
    }

    @Test fun listeningIsOnceThroughAndCanBeStopped() {
        val once = Caller(app, Store(app), "white", once = true)
        val whole = Caller(app, Store(app), "white")
        assertTrue(once.beats.sumOf { it.seconds } < whole.beats.sumOf { it.seconds } / 2)
        assertEquals(1, once.beats.count { it.part == dawa.core.Part.VOICE })
    }

    @Test fun aTimeOutOfOrderIsRefused() {
        val a = family()
        a.setTime(Slot.NIGHT, LocalTime.of(12, 0))
        assertEquals(LocalTime.of(21, 0), Store(app).plan().time(Slot.NIGHT))
        a.setTime(Slot.NIGHT, LocalTime.of(0, 0))
        assertEquals(LocalTime.of(0, 0), Store(app).plan().time(Slot.NIGHT))
    }
}
