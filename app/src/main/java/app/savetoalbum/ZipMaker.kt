package app.savetoalbum

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class Zip(val uri: Uri, val name: String, val size: Long)

/** Packs images into a ZIP in the Downloads folder. Needs no permission. */
class ZipMaker(context: Context) {

    private val resolver = context.contentResolver

    /** Leaves nothing behind if it fails or is cancelled. */
    fun make(photos: List<Uri>, album: String, isCancelled: () -> Boolean, onProgress: (Int) -> Unit): Zip {
        val time = SimpleDateFormat("yyyy-MM-dd HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "$album $time.zip")
            put(MediaStore.Downloads.MIME_TYPE, TYPE)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val downloads = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val target = resolver.insert(downloads, values) ?: throw IOException("No ZIP file")
        try {
            write(photos, target, isCancelled, onProgress)
            val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            if (resolver.update(target, done, null, null) != 1) throw IOException("ZIP not finished")
            return describe(target)
        } catch (e: Exception) {
            runCatching { resolver.delete(target, null, null) }
            throw e
        }
    }

    private fun write(photos: List<Uri>, target: Uri, isCancelled: () -> Boolean, onProgress: (Int) -> Unit) {
        val output = resolver.openOutputStream(target) ?: throw IOException("No ZIP file")
        ZipOutputStream(output.buffered()).use { zip ->
            // Images are already compressed, so compressing again only costs time.
            zip.setLevel(Deflater.NO_COMPRESSION)
            val used = HashSet<String>()
            val buffer = ByteArray(64 * 1024)
            photos.forEachIndexed { index, photo ->
                zip.putNextEntry(ZipEntry(uniqueName(name(photo) ?: "image_${index + 1}", used)))
                val input = resolver.openInputStream(photo) ?: throw IOException("Image is gone")
                input.use {
                    while (true) {
                        if (isCancelled()) throw IOException("Cancelled")
                        val read = input.read(buffer)
                        if (read < 0) break
                        zip.write(buffer, 0, read)
                    }
                }
                zip.closeEntry()
                onProgress(index + 1)
            }
        }
    }

    /** Images from different apps can share a name, which a ZIP does not allow. */
    private fun uniqueName(name: String, used: MutableSet<String>): String {
        val base = name.substringBeforeLast('.')
        val extension = name.substring(base.length)
        var candidate = name
        var number = 1
        while (!used.add(candidate.lowercase())) candidate = "$base (${number++})$extension"
        return candidate
    }

    private fun name(photo: Uri): String? =
        resolver.query(photo, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    private fun describe(zip: Uri): Zip {
        val columns = arrayOf(MediaStore.MediaColumns.DISPLAY_NAME)
        val name = resolver.query(zip, columns, null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
        val size = resolver.openFileDescriptor(zip, "r")?.use { it.statSize } ?: 0
        return Zip(zip, name.orEmpty(), size)
    }

    companion object {
        const val TYPE = "application/zip"
    }
}
