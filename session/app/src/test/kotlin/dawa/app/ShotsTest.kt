package dawa.app

import android.content.Intent
import dawa.core.Slot
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The ringing screen and the day at the sizes, letter sizes, skies and languages that matter. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShotsTest {
    private fun house(hindi: Boolean, slot: Slot) = household(
        hindi,
        medicine("white", if (hindi) "सफ़ेद वाली" else "the white one", slot),
        medicine("pink", if (hindi) "चीनी की गुलाबी वाली" else "the pink one for sugar", Slot.MORNING, Slot.EVENING, meal = dawa.core.Meal.AFTER, quarters = 2, stock = 6),
        medicine("yellow", if (hindi) "पीली" else "the yellow one", Slot.NOON, quarters = 8),
    )

    private fun ring(name: String, hindi: Boolean, slot: Slot, time: String) {
        Now.set("06:00")
        house(hindi, slot)
        Alarms.wake(app)
        Now.set(time)
        Alarms.wake(app, Now.at)
        val screen = Robolectric.buildActivity(RingActivity::class.java).setup().get()
        Now.pass(1000)
        val picture = screen.shot(name)
        // The one large green button and the whole medicine are on the screen, not pushed off it.
        val button = screen.view(RingActivity.ID_TAKEN)!!
        assertTrue("$name: button ${button.bottom} of ${picture.height}", button.bottom <= picture.height)
        assertTrue("$name: button ${button.height}", button.height >= screen.dp(104))
        val photo = screen.view(RingActivity.ID_PHOTO)!!
        assertTrue("$name: photo ${photo.height} of ${picture.height}", photo.height >= picture.height / 5)
    }

    private fun sizes(name: String, hindi: Boolean, slot: Slot, time: String) {
        for ((size, qualifiers, font) in listOf(Triple("320", "w320dp-h568dp-xhdpi", 1f), Triple("390", "w390dp-h844dp-xhdpi", 1f), Triple("390big", "w390dp-h844dp-xhdpi", 2f), Triple("320big", "w320dp-h568dp-xhdpi", 2f))) {
            RuntimeEnvironment.setQualifiers("+$qualifiers")
            RuntimeEnvironment.setFontScale(font)
            Store(app).dir.deleteRecursively()
            ring("ring-$name-$size", hindi, slot, time)
        }
    }

    @Test fun morningHindi() = sizes("morning-hi", true, Slot.MORNING, "08:00")
    @Test fun nightEnglish() = sizes("night-en", false, Slot.NIGHT, "21:00")
    @Test fun noonHindi() = sizes("noon-hi", true, Slot.NOON, "13:00")
    @Test fun eveningEnglish() = sizes("evening-en", false, Slot.EVENING, "18:00")

    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun theDaySmall() {
        Now.set("06:00")
        house(true, Slot.NIGHT)
        Alarms.wake(app)
        Now.set("13:05")
        Robolectric.buildActivity(MainActivity::class.java).setup().get().shot("day-320-missed")
        Store(app).update { remove("missedAt") }
        Robolectric.buildActivity(MainActivity::class.java).setup().get().shot("day-320")
        RuntimeEnvironment.setFontScale(2f)
        Robolectric.buildActivity(MainActivity::class.java).setup().get().shot("day-320big")
    }
}
