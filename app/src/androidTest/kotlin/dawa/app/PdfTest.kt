package dawa.app

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dawa.core.Medicine
import dawa.core.Plan
import dawa.core.Slot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant
import java.time.YearMonth

/** The doctor's page as a real PDF, which the cloud session cannot make. */
@RunWith(AndroidJUnit4::class)
class PdfTest {
    @Test fun theMonthPageIsOnePdfPageWithSomethingOnIt() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = Store(context)
        store.save(Plan((1..9).map { Medicine("m$it", "बहुत लंबे नाम वाली सफ़ेद दवा $it", 4, setOf(Slot.MORNING), since = Instant.EPOCH) }))
        val file = File(context.cacheDir, "page.pdf")
        MonthPainter(context, YearMonth.of(2027, 1)).pdf(file)
        PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
            assertEquals(1, pdf.pageCount)
            pdf.openPage(0).use { page ->
                val picture = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                picture.eraseColor(Color.WHITE)
                page.render(picture, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                val pixels = IntArray(picture.width * picture.height)
                picture.getPixels(pixels, 0, picture.width, 0, 0, picture.width, picture.height)
                assertTrue(pixels.count { it != Color.WHITE } > 2000)
            }
        }
        store.dir.deleteRecursively()
    }
}
