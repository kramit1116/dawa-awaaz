package dawa.app

import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FontTest {
    /** The pictures looked at must be in the app's own letters. */
    @Test fun thePicturesUseTheAppsOwnFont() {
        household()
        val ours = android.graphics.Paint().apply { textSize = 100f; typeface = Look.face(app, true) }
        val system = android.graphics.Paint().apply { textSize = 100f; typeface = android.graphics.Typeface.DEFAULT_BOLD }
        assertNotEquals(system.measureText("दादी, सफ़ेद वाली, खाने के साथ"), ours.measureText("दादी, सफ़ेद वाली, खाने के साथ"))
    }
}
