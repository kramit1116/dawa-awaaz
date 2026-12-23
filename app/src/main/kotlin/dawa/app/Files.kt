package dawa.app

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException

/**
 * The only way another app touches a file of ours, and only when we hand it the address: the camera
 * writes one new photo, and a month page is read by whatever the family shares it to.
 */
class Files : ContentProvider() {
    override fun onCreate() = true

    private fun file(uri: Uri): File {
        val name = uri.lastPathSegment ?: throw FileNotFoundException("no name")
        if (name !in NAMES) throw FileNotFoundException(name)
        return out(context!!, name)
    }

    override fun getType(uri: Uri) = when (uri.lastPathSegment?.substringAfterLast('.')) {
        "pdf" -> "application/pdf"
        "png" -> "image/png"
        else -> "image/jpeg"
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val f = file(uri)
        val camera = f.name == CAMERA
        if (mode != "r" && !camera) throw FileNotFoundException("read only")
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.parseMode(mode))
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?): Cursor {
        val f = file(uri)
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(columns).apply {
            addRow(columns.map { if (it == OpenableColumns.SIZE) f.length() else f.name })
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0

    companion object {
        const val CAMERA = "camera.jpg"
        const val PDF = "month.pdf"
        const val PNG = "month.png"
        private val NAMES = setOf(CAMERA, PDF, PNG)

        fun out(context: Context, name: String) = File(context.cacheDir, "out").apply { mkdirs() }.resolve(name)

        fun uri(context: Context, name: String): Uri = Uri.parse("content://${context.packageName}.files/$name")
    }
}
