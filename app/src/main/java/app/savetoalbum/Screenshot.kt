package app.savetoalbum

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore

/** A screenshot and the folder it is in. [locked] while the phone still shows its small preview. */
class Screenshot(val id: Long, val uri: Uri, val folder: String, val locked: Boolean)

/** Finds screenshots, including ones the phone has announced but not released yet. */
object Screenshots {
    private val IMAGES = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    private const val CHECK_EVERY_MS = 150L

    fun newestImage(context: Context): Long =
        query(context, 0)?.use { if (it.moveToFirst()) it.getLong(0) else 0 } ?: 0

    /** Whether locked screenshots are listed. If not, they appear only once released. */
    val seesLocked = Build.VERSION.SDK_INT >= 30

    /**
     * Screenshots with a higher number than [last], newest first. [onNewest] gets the number of the
     * newest image of any kind, if there is one.
     */
    fun after(context: Context, last: Long, onNewest: (Long) -> Unit): List<Screenshot> = buildList {
        query(context, last)?.use { cursor ->
            while (cursor.moveToNext()) {
                if (cursor.isFirst) onNewest(cursor.getLong(0))
                val folder = cursor.getString(1).orEmpty().trimEnd('/')
                if (!albumName(folder).equals("Screenshots", ignoreCase = true)) continue
                // Skip a copy that this app itself saved into the screenshots folder.
                if (cursor.getString(2) == context.packageName) continue
                val id = cursor.getLong(0)
                add(Screenshot(id, ContentUris.withAppendedId(IMAGES, id), folder, cursor.getInt(3) == 1))
            }
        }
    }

    /**
     * Waits until the image can be read. False if it was deleted, [stop] says so, or time ran out.
     * Call from a background thread.
     */
    fun waitUntilReady(context: Context, uri: Uri, longestMs: Long, stop: () -> Boolean = { false }): Boolean {
        val id = ContentUris.parseId(uri)
        val end = SystemClock.elapsedRealtime() + longestMs
        while (!stop()) {
            val locked = query(context, id - 1)?.use { cursor ->
                var state: Boolean? = null
                while (cursor.moveToNext()) if (cursor.getLong(0) == id) state = cursor.getInt(3) == 1
                state
            } ?: return false
            if (!locked) return true
            if (SystemClock.elapsedRealtime() >= end) return false
            Thread.sleep(CHECK_EVERY_MS)
        }
        return false
    }

    private fun query(context: Context, last: Long): Cursor? {
        val options = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.Images.Media._ID} > ?")
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(last.toString()))
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${MediaStore.Images.Media._ID} DESC")
            // Android 10 has no such option. There the panel opens once the preview is gone.
            if (Build.VERSION.SDK_INT >= 30) {
                putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
            }
        }
        val columns = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.OWNER_PACKAGE_NAME,
            MediaStore.Images.Media.IS_PENDING,
        )
        return context.contentResolver.query(IMAGES, columns, options, null)
    }
}
