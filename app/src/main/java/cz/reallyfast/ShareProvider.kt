package cz.reallyfast

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File

/**
 * Jednoduchy poskytovatel souboru pro sdileni obrazku (nahled klavesnice) do jinych aplikaci: vydava jen soubory ze slozky
 * cache/share, jen pro cteni a jen pres docasne povoleni od systemu. Zadny AndroidX FileProvider, zadna sit.
 */
class ShareProvider : ContentProvider() {
    companion object {
        const val AUTHORITY = "cz.reallyfast.share"
        private const val DIR = "share"

        /** Slozka cache pro sdilene soubory. */
        fun dir(ctx: android.content.Context): File = File(ctx.cacheDir, DIR).also { it.mkdirs() }

        fun uriFor(name: String): Uri = Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(name).build()
    }

    private fun fileOf(uri: Uri): File? {
        val ctx = context ?: return null
        val name = uri.lastPathSegment ?: return null
        // Jen jednoduche nazvy souboru (zadne cesty).
        if (!Regex("[A-Za-z0-9._-]{1,64}").matches(name)) return null
        val f = File(dir(ctx), name)
        return if (f.isFile) f else null
    }

    override fun onCreate() = true

    override fun getType(uri: Uri): String? = if (fileOf(uri) != null) "image/png" else null

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor? {
        val f = fileOf(uri) ?: return null
        val cols = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val c = MatrixCursor(cols)
        c.addRow(Array(cols.size) { i -> if (cols[i] == OpenableColumns.SIZE) f.length() else f.name })
        return c
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val f = fileOf(uri) ?: return null
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0
}
