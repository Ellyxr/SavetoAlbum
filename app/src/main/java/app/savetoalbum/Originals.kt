package app.savetoalbum

import android.annotation.TargetApi
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore

/** A picture whose exact copy is in one of this app's albums. */
class Original(val uri: Uri, val bytes: Long)

/**
 * Finds the originals of images saved to an album, by comparing contents and not only names or sizes.
 * [isScreenshot] and [isElsewhere] get a picture's folder and the app that made it.
 * Needs photo permission and Android 11, because earlier versions have no trash.
 */
@TargetApi(30)
class Originals(
    private val context: Context,
    private val isElsewhere: (folder: String, owner: String?) -> Boolean = { _, owner -> owner != context.packageName },
    private val isScreenshot: (folder: String, owner: String?) -> Boolean = { folder, owner ->
        albumName(folder).equals("Screenshots", ignoreCase = true) && owner != context.packageName
    },
) {
    private class Picture(
        val id: Long,
        val uri: Uri,
        val folder: String,
        val owner: String?,
        val bytes: Long,
        val changed: Long,
    )

    private val images = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    private val store = AlbumStore(context)

    /** Screenshots that also have a copy in an album. Call from a background thread. */
    fun saved(): List<Original> {
        val (screenshots, others) = pictures().partition { isScreenshot(it.folder, it.owner) }
        val hashes = Hashes()
        return matching(screenshots, others.filter { it.owner == context.packageName }, hashes)
            .also { hashes.keep() }
    }

    /** Pictures of other apps that are identical to one of [photos]. Call from a background thread. */
    fun of(photos: List<Uri>): List<Original> {
        val ids = photos.map(ContentUris::parseId).toSet()
        val (chosen, others) = pictures().partition { it.id in ids }
        return matching(others.filter { isElsewhere(it.folder, it.owner) }, chosen, Hashes())
    }

    /** Those of [candidates] that are identical to one of [copies]. */
    private fun matching(candidates: List<Picture>, copies: List<Picture>, hashes: Hashes): List<Original> {
        val sizes = copies.groupBy { it.bytes }
        return candidates.filter { candidate ->
            val sameSize = sizes[candidate.bytes] ?: return@filter false
            val hash = hashes.of(candidate) ?: return@filter false
            sameSize.any { hashes.of(it) == hash }
        }.map { Original(it.uri, it.bytes) }
    }

    private fun pictures(): List<Picture> = buildList {
        context.contentResolver.query(images, COLUMNS, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val bytes = cursor.getLong(3)
                if (bytes <= 0) continue
                add(
                    Picture(
                        id = id,
                        uri = ContentUris.withAppendedId(images, id),
                        folder = cursor.getString(1).orEmpty().trimEnd('/'),
                        owner = cursor.getString(2),
                        bytes = bytes,
                        changed = cursor.getLong(4),
                    ),
                )
            }
        }
    }

    /** Those of [uris] that are in the phone's trash. */
    fun inTrash(uris: Collection<Uri>): List<Uri> {
        if (uris.isEmpty()) return emptyList()
        val options = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, null)
        }
        val trashed = HashSet<Long>()
        context.contentResolver.query(images, arrayOf(MediaStore.Images.Media._ID), options, null)?.use {
            while (it.moveToNext()) trashed += it.getLong(0)
        }
        return uris.filter { ContentUris.parseId(it) in trashed }
    }

    /** Remembers each picture's hash, so opening the app does not read unchanged pictures again. */
    private inner class Hashes {
        private val saved = context.getSharedPreferences("hashes", Context.MODE_PRIVATE)
        private val used = HashMap<String, String>()
        private var changed = false

        fun of(picture: Picture): String? {
            val key = picture.id.toString()
            val version = "${picture.bytes}:${picture.changed}:"
            val known = used[key] ?: saved.getString(key, null)?.takeIf { it.startsWith(version) }
            val value = known ?: runCatching { version + store.fingerprint(picture.uri).second }.getOrNull()
                ?.also { changed = true } ?: return null
            used[key] = value
            return value.removePrefix(version)
        }

        /** Forgets pictures that are no longer compared. */
        fun keep() {
            if (!changed && used.size == saved.all.size) return
            saved.edit().clear().apply { used.forEach { (key, value) -> putString(key, value) } }.apply()
        }
    }

    private companion object {
        val COLUMNS = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.OWNER_PACKAGE_NAME,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_MODIFIED,
        )
    }
}
