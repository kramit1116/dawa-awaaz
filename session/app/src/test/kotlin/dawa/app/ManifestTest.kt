package dawa.app

import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Before the first unlock after a restart, Android only runs parts that say they can. The emulator
 * showed that saying it once on the application is not enough: nothing was planned again.
 */
class ManifestTest {
    @Test fun everyPartARingNeedsMayRunBeforeTheFirstUnlock() {
        val manifest = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("../../app/src/main/AndroidManifest.xml"))
        val aware = listOf("activity", "service", "receiver").flatMap { tag ->
            val found = manifest.getElementsByTagName(tag)
            (0 until found.length).map { found.item(it) as Element }
        }.filter { it.getAttribute("android:directBootAware") == "true" }.map { it.getAttribute("android:name").substringAfterLast('.') }
        assertEquals(setOf("MainActivity", "RingActivity", "RingService", "AlarmReceiver", "SystemReceiver"), aware.toSet())
    }
}
