package dawa.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import dawa.core.VoiceFault
import java.io.File
import kotlin.concurrent.thread

/**
 * A new voice from far away: a voice note arrives by any messenger, and whoever is near shares it here
 * and picks the medicine it is for. Behind the same gate as the family side.
 */
class ShareActivity : Gated() {
    private var source: Uri? = null

    override fun onCreate(state: Bundle?) {
        @Suppress("DEPRECATION")
        source = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) else intent.getParcelableExtra(Intent.EXTRA_STREAM)
        super.onCreate(state)
        // Only a document handed to us by another app; never a path into our own files.
        if (source?.scheme != "content" || source?.authority == "$packageName.files") finish()
    }

    override fun opened() {
        val store = Store(this)
        val page = page(w.shareTitle)
        store.plan().medicines.forEach { m ->
            page.addView(medicineRow(store, m) { choose(m.id) }.lay(params(top = dp(10))))
        }
        page.addView(plain(w.cancel) { finish() }.lay(params(top = dp(24))))
        show(page)
    }

    private fun choose(medicine: String) {
        val uri = source ?: return
        thread {
            val fault = runCatching {
                val copy = File(cacheDir, "shared-voice")
                contentResolver.openInputStream(uri)!!.use { input -> copy.outputStream().use { out -> copy(input, out, LIMIT) } }
                val clip = Voice.decode(copy)
                copy.delete()
                clip?.let { Voice.keep(it, Store(this).voice(medicine)) }
            }.getOrNull()
            runOnUiThread {
                val message = when (fault) {
                    VoiceFault.NONE -> w.voiceSaved
                    VoiceFault.TOO_QUIET -> w.tooQuiet
                    VoiceFault.TOO_SHORT -> w.tooShort
                    null -> w.cannotRead
                }
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                if (fault == VoiceFault.NONE) finish()
            }
        }
    }

    private fun copy(input: java.io.InputStream, out: java.io.OutputStream, limit: Long) {
        val buffer = ByteArray(16_384)
        var all = 0L
        while (true) {
            val n = input.read(buffer)
            if (n < 0) return
            all += n
            require(all <= limit) { "too large" }
            out.write(buffer, 0, n)
        }
    }

    private companion object {
        const val LIMIT = 10L * 1024 * 1024
    }
}
