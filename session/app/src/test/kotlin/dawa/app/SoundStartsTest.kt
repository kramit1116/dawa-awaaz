package dawa.app

import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAudioTrack

/** The app's own sound must start. If it cannot, the voice the family recorded is never heard. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SoundStartsTest {
    @Before fun setUp() {
        Now.set("08:00")
        household()
    }

    private fun channel(): String {
        Robolectric.buildService(RingService::class.java, Intent(app, RingService::class.java)).create().startCommand(0, 1)
        return shadowOf(app.getSystemService(NotificationManager::class.java)).getNotification(RingService.NOTE).channelId
    }

    /** A phone whose smallest buffer is small: half a second of 16-bit sound is then the size we ask for. */
    @Test fun onAPhoneWithASmallAudioBuffer() {
        ShadowAudioTrack.setMinBufferSize(3528)
        assertEquals(RingService.QUIET, channel())
    }

    @Test fun aRingWithoutItsOwnSoundIsSaidToTheFamilyAndForgottenWhenItWorksAgain() {
        Store(app).update { put("soundFailed", true) }
        assertTrue(Health.broken(app))
        channel()
        assertFalse(Store(app).status.has("soundFailed"))
    }

    @Test fun onAPhoneWithALargeAudioBuffer() {
        ShadowAudioTrack.setMinBufferSize(48_000)
        assertEquals(RingService.QUIET, channel())
    }

    /** In the hand, the note is all there is to see: Android must not hold it back while the phone sings. */
    @Test fun theNoteIsShownAsSoonAsTheRingBegins() {
        val note = RingService.notification(app, RingService.QUIET, trial = false, ongoing = true, medicine = "white")
        val behaviour = Notification::class.java.getDeclaredField("mFgsDeferBehavior").apply { isAccessible = true }
        assertEquals(Notification.FOREGROUND_SERVICE_IMMEDIATE, behaviour.getInt(note))
    }
}
