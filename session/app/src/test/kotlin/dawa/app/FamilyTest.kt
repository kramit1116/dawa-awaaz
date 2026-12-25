package dawa.app

import android.app.AlarmManager
import android.content.Intent
import android.widget.EditText
import android.widget.TextView
import dawa.core.Meal
import dawa.core.Slot
import dawa.core.VoiceFault
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FamilyTest {
    @Before fun setUp() {
        Now.set("15:00")
        household(true)
    }

    private fun words(a: FamilyActivity) = a.words()

    private fun open(): FamilyActivity {
        val a = Robolectric.buildActivity(FamilyActivity::class.java).setup().get()
        val gate = a.view(Gated.ID_GATE_WORDS) as TextView
        val names = listOf("शून्य", "एक", "दो", "तीन", "चार", "पाँच", "छह", "सात", "आठ", "नौ")
        val digits = gate.text.toString().split(", ").joinToString("") { names.indexOf(it).toString() }
        (a.view(Gated.ID_GATE_BOX) as EditText).setText(digits)
        a.view(Gated.ID_GATE_OPEN)!!.performClick()
        return a
    }

    private fun FamilyActivity.press(label: String) {
        val v = root().all().filterIsInstance<TextView>().firstOrNull { it.text.toString().removePrefix("✓ ").startsWith(label) && it.isClickable }
        assertNotNull("no button $label in ${words()}", v)
        v!!.performClick()
    }

    @Test fun hearingARecordingBackLeavesTheAlarmVolumeAsItWas() {
        val audio = app.getSystemService(android.media.AudioManager::class.java)
        audio.setStreamVolume(android.media.AudioManager.STREAM_ALARM, 1, 0)
        val store = Store(app)
        store.voice("draft").writeBytes(store.voice("pink").readBytes())
        val a = open()
        val caller = Caller(a, store, "draft")
        var finished = false
        caller.start { a.runOnUiThread { caller.stop(); finished = true } }
        repeat(100) {
            if (!finished) { Thread.sleep(50); shadowOf(android.os.Looper.getMainLooper()).idle() }
        }
        assertTrue("the playback never ended", finished)
        assertEquals(1, audio.getStreamVolume(android.media.AudioManager.STREAM_ALARM))
    }

    @Test fun theGateKeepsAStrayThumbOut() {
        val a = Robolectric.buildActivity(FamilyActivity::class.java).setup().get()
        a.shot("gate")
        (a.view(Gated.ID_GATE_BOX) as EditText).setText("0")
        a.view(Gated.ID_GATE_OPEN)!!.performClick()
        assertNotNull(a.view(Gated.ID_GATE_BOX))
    }

    @Test fun aWholeSetUpByScriptInBothLanguages() {
        for (hindi in listOf(true, false)) {
            Store(app).dir.deleteRecursively()
            Store(app).save(Store(app).family().copy(hindi = hindi))
            val store = Store(app)
            val a = if (hindi) open() else {
                val b = Robolectric.buildActivity(FamilyActivity::class.java).setup().get()
                val names = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine")
                (b.view(Gated.ID_GATE_BOX) as EditText).setText((b.view(Gated.ID_GATE_WORDS) as TextView).text.split(", ").joinToString("") { names.indexOf(it).toString() })
                b.view(Gated.ID_GATE_OPEN)!!.performClick()
                b
            }
            val l = if (hindi) "hi" else "en"
            a.shot("family-home-empty-$l")
            // Before the first medicine: who is speaking, and what they call the person it is for.
            a.view(FamilyActivity.ID_ADD)!!.performClick()
            val boxes = a.root().all().filterIsInstance<EditText>()
            boxes[0].setText(if (hindi) "रिंकू" else "Rinku")
            boxes[1].setText("9800000000")
            boxes[2].setText(if (hindi) "नानी" else "Nani")
            a.shot("step-you-$l")
            a.view(FamilyActivity.ID_NEXT)!!.performClick()
            assertEquals("9800000000", store.family().phone)
            a.shot("step-photo-$l")
            a.view(FamilyActivity.ID_NEXT)!!.performClick()
            assertTrue("no photo, no next page", a.words().any { it == Words(hindi).photoTitle })
            strip(store.photo("draft"), 0xfff7f7f2.toInt())
            a.view(FamilyActivity.ID_NEXT)!!.performClick()
            (a.view(FamilyActivity.ID_WORDS) as EditText).setText(if (hindi) "सफ़ेद वाली" else "the white one")
            a.view(FamilyActivity.ID_NEXT)!!.performClick()
            a.shot("step-count-$l")
            a.press(Words(hindi).count(2))
            a.view(FamilyActivity.ID_NEXT)!!.performClick()
            a.view(FamilyActivity.ID_SLOT + Slot.NIGHT.ordinal)!!.performClick()
            a.press(Words(hindi).meal(Meal.AFTER))
            a.shot("step-when-$l")
            a.view(FamilyActivity.ID_NEXT)!!.performClick()
            a.view(FamilyActivity.ID_NEXT)!!.performClick()
            (a.view(FamilyActivity.ID_STOCK) as EditText).setText("10.5")
            a.view(FamilyActivity.ID_NEXT)!!.performClick()
            a.shot("step-voice-$l")
            assertTrue(a.words().any { it.startsWith(if (hindi) "“नानी," else "“Nani,") })
            a.view(FamilyActivity.ID_NEXT)!!.performClick()

            val m = store.plan().medicines.single()
            assertEquals(2, m.quartersPerDose)
            assertEquals(setOf(Slot.NIGHT), m.slots)
            assertEquals(Meal.AFTER, m.meal)
            assertEquals(42, m.stock!!.quarters)
            assertTrue(store.photo(m.id).exists())
            assertFalse(store.voice(m.id).exists())
            a.shot("trial-$l")

            a.view(FamilyActivity.ID_TRIAL)!!.performClick()
            val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
            assertTrue(alarms.scheduledAlarms.any { it.alarmClockInfo?.triggerTime == Now.at.plusSeconds(120).toEpochMilli() })
            AlarmReceiver().onReceive(app, Intent(Alarms.ACTION_TRIAL))
            val ring = Robolectric.buildActivity(RingActivity::class.java, Intent(app, RingActivity::class.java).putExtra(RingService.EXTRA_TRIAL, true)).setup().get()
            Now.pass(1000)
            ring.view(RingActivity.ID_TAKEN)!!.performClick()
            assertTrue(store.family().trialDone)
            assertTrue("a trial is not a dose", store.journal().allTaken().isEmpty())
            a.home()
            a.shot("family-home-$l")
        }
    }

    @Test fun healthAndAboutAndMonthPagesDraw() {
        val a = open()
        a.view(FamilyActivity.ID_MENU + 2)!!.performClick()
        a.shot("health")
        assertTrue(a.words().any { it.startsWith("अभी तक कोई घंटी नहीं") })
        a.press("धीमी")
        assertEquals(55, Store(app).family().volume)
        a.home()
        assertTrue(a.words().toString(), a.words().any { it.startsWith("पिछली जाँच") && it.endsWith("घंटी ठीक है।") })
        a.home()
        a.view(FamilyActivity.ID_MENU + 3)!!.performClick()
        a.shot("month-screen")
        a.home()
        a.view(FamilyActivity.ID_MENU)!!.performClick()
        a.shot("you")
    }

    @Test fun backupGoesToANewPhoneAndRubbishChangesNothing() {
        val store = Store(app)
        Now.set("21:00")
        Alarms.wake(app, Now.at)
        store.add(dawa.core.Event.Taken(dawa.core.DoseId("white", java.time.LocalDate.parse("2027-01-05"), Slot.NIGHT), Now.at, 4))
        val plan = store.plan()
        val bytes = ByteArrayOutputStream().also { Backup.write(store, it) }.toByteArray()

        store.dir.deleteRecursively()
        assertTrue(Backup.read(store, ByteArrayInputStream(bytes)))
        assertEquals(plan, store.plan())
        assertEquals(1, store.journal().allTaken().size)
        assertTrue(store.photo("white").exists() && store.voice("white").exists())

        val evil = ByteArrayOutputStream()
        ZipOutputStream(evil).use { z ->
            for (name in listOf("dawa-awaaz.txt", "../../evil.txt", "media/../../x.jpg", "plan.json")) {
                z.putNextEntry(ZipEntry(name))
                z.write("{}".toByteArray())
                z.closeEntry()
            }
        }
        for (bad in listOf(evil.toByteArray(), ByteArray(100) { 3 }, bytes.copyOf(bytes.size / 3))) {
            assertFalse(Backup.read(store, ByteArrayInputStream(bad)))
            assertEquals(plan, store.plan())
        }
        assertFalse(java.io.File(store.dir.parentFile!!.parentFile, "evil.txt").exists())
    }

    @Test fun aSilentOrBrokenVoiceIsNotKept() {
        val store = Store(app)
        val before = store.voice("white").readBytes()
        assertEquals(VoiceFault.TOO_QUIET, Voice.keep(dawa.core.Clip(FloatArray(48_000), 16_000), store.voice("white")))
        assertTrue(before.contentEquals(store.voice("white").readBytes()))
        val rubbish = java.io.File(app.cacheDir, "x").apply { writeText("not sound") }
        assertEquals(null, Voice.decode(rubbish))
    }

    @Test fun theMonthPageWithManyMedicinesAndLongNames() {
        household(true, *Array(9) { medicine("m$it", "बहुत लंबे नाम वाली सफ़ेद और गुलाबी दवा नंबर ${it + 1}", Slot.MORNING, Slot.NIGHT) })
        Now.set("22:00", "2027-01-20")
        val store = Store(app)
        for (day in 1..19) store.add(dawa.core.Event.Taken(dawa.core.DoseId("m0", java.time.LocalDate.of(2027, 1, day), Slot.MORNING), Now.at, 4))
        store.add(dawa.core.Event.Off(instant("2027-01-10", "00:00"), instant("2027-01-12", "00:00")))
        val painter = MonthPainter(app, java.time.YearMonth.of(2027, 1))
        assertEquals(18, painter.rows.size)
        painter.png(java.io.File(System.getProperty("shots.dir"), "month.png"))
        val pdf = java.io.File(System.getProperty("shots.dir"), "month.pdf")
        runCatching { painter.pdf(pdf) }.onFailure { println("PDF cannot be made under Robolectric: $it") }
    }
}
