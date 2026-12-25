package dawa.app

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Everything, as one ordinary zip file, and back again on a new phone. */
object Backup {
    private val MEDIA = Regex("media/(family|[a-z0-9]{1,24})\\.(jpg|wav|away\\d{1,6}\\.wav)")
    private const val MARK = "dawa-awaaz.txt"
    private const val MAX_FILE = 30L * 1024 * 1024
    private const val MAX_ALL = 300L * 1024 * 1024

    fun write(store: Store, out: OutputStream) {
        ZipOutputStream(out).use { zip ->
            fun put(name: String, bytes: ByteArray, changed: Long? = null) {
                // A recording keeps its date: it is how one voice is told from another.
                zip.putNextEntry(ZipEntry(name).apply { if (changed != null) time = changed })
                zip.write(bytes)
                zip.closeEntry()
            }
            put(MARK, "Dawa Awaaz backup, version 1\n".toByteArray())
            listOf("plan.json", "journal.log").map { File(store.dir, it) }.filter { it.exists() }.forEach { put(it.name, it.readBytes()) }
            store.media.listFiles().orEmpty().sortedBy { it.name }.filter { MEDIA.matches("media/${it.name}") }.forEach { put("media/${it.name}", it.readBytes(), it.lastModified()) }
        }
    }

    /**
     * Unpacks beside the data, checks that it loads, and only then takes its place. Names are matched
     * against a short list, so nothing can be written anywhere else. False leaves everything as it was.
     */
    fun read(store: Store, input: InputStream): Boolean {
        val fresh = File(store.dir.path + ".incoming").apply { deleteRecursively(); mkdirs() }
        val ok = runCatching {
            var marked = false
            var all = 0L
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name
                    if (name == MARK) marked = true
                    if (name != "plan.json" && name != "journal.log" && !MEDIA.matches(name)) continue
                    val file = File(fresh, name).apply { parentFile!!.mkdirs() }
                    var size = 0L
                    file.outputStream().use { out ->
                        val buffer = ByteArray(16_384)
                        while (true) {
                            val n = zip.read(buffer)
                            if (n < 0) break
                            size += n
                            all += n
                            require(size <= MAX_FILE && all <= MAX_ALL) { "too large" }
                            out.write(buffer, 0, n)
                        }
                    }
                    if (entry.time > 0) file.setLastModified(entry.time)
                }
            }
            marked && Store(fresh).loads()
        }.getOrDefault(false)
        if (!ok) {
            fresh.deleteRecursively()
            return false
        }
        val old = File(store.dir.path + ".old").apply { deleteRecursively() }
        if (store.dir.exists()) check(store.dir.renameTo(old))
        if (!fresh.renameTo(store.dir)) {
            old.renameTo(store.dir)
            return false
        }
        old.deleteRecursively()
        return true
    }
}
