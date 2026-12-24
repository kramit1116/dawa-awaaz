package dawa.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import java.util.concurrent.TimeUnit

/** With no voice recorded, the person who cannot read still hears which medicine it is. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SpeechTest {
    @Before fun setUp() {
        ShadowTextToSpeech.reset()
        ShadowTextToSpeech.addLanguageAvailability(java.util.Locale("hi", "IN"))
        Now.set("08:00")
        household()
    }

    // The ringing voice itself, not the service: the pretend audio plays a whole minute in no time.
    private fun ring() = Caller(app, Store(app), "pink").start {}

    private fun hear(): String? {
        val tts = ShadowTextToSpeech.getLastTextToSpeechInstance() ?: return null
        shadowOf(tts).onInitListener.onInit(android.speech.tts.TextToSpeech.SUCCESS)
        shadowOf(android.os.Looper.getMainLooper()).idleFor(10, TimeUnit.SECONDS)
        return shadowOf(tts).lastSpokenText
    }

    @Test fun thePhoneReadsTheFamilysWordsWhenThereIsNoRecording() {
        Store(app).voice("pink").delete()
        ring()
        assertEquals("गुलाबी वाली, खाने के बाद", hear())
    }

    @Test fun aRecordedVoiceIsNeverSpokenOver() {
        ring()
        assertNull(ShadowTextToSpeech.getLastTextToSpeechInstance())
    }
}
