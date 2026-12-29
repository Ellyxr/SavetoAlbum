package app.savetoalbum

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A failure with a message that can be shown to the user. */
class SaveException(val messageId: Int, cause: Throwable? = null) : IOException(cause)

/** An album is a folder such as "Pictures/QR codes". [cover] is its newest image. */
data class Album(val path: String, val cover: Uri, val count: Int) {
    val name = albumName(path)
}

/** The part of an album's path that the user sees. */
fun albumName(path: String): String = path.substringAfterLast('/')

/** Where an album created by typing [name] is stored. */
fun newAlbumPath(name: String): String = "${Environment.DIRECTORY_PICTURES}/$name"

/** Saves images into albums, and lists, moves and deletes the images this app has saved. */
class AlbumStore(context: Context) {

    private val resolver: ContentResolver = context.contentResolver
    private val packageName = context.packageName
    private val images = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    private class Image(val path: String, val uri: Uri, val bytes: Long)

    /** Albums holding images this app saved, newest first. Counts only those images. */
    fun albums(): List<Album> = group(images(ownOnly = true))

    /** This app's albums first, then every other album. The others need photo permission. */
    fun allAlbums(): List<Album> {
        val own = albums()
        val ownPaths = own.map { it.path.lowercase() }.toSet()
        return own + group(images(ownOnly = false)).filterNot { it.path.lowercase() in ownPaths }
    }

    /** The images this app saved in the album, newest first. */
    fun photos(album: String): List<Uri> = photos(album, ownOnly = true).map { it.uri }

    private fun photos(album: String, ownOnly: Boolean) =
        images(ownOnly).filter { it.path.equals(album, ignoreCase = true) }

    private fun group(images: List<Image>) = images.groupBy { it.path.lowercase() }.values
        .map { Album(path = it.first().path, cover = it.first().uri, count = it.size) }

    /**
     * Images in album folders, newest first. With photo permission Android returns every app's
     * images, so [ownOnly] must stay true for anything that lists, moves or deletes.
     */
    private fun images(ownOnly: Boolean): List<Image> {
        val found = ArrayList<Image>()
        resolver.query(
            images,
            arrayOf(MediaStore.Images.Media.RELATIVE_PATH, MediaStore.Images.Media._ID, MediaStore.Images.Media.SIZE),
            if (ownOnly) "${MediaStore.Images.Media.OWNER_PACKAGE_NAME} = ?" else null,
            if (ownOnly) arrayOf(packageName) else null,
            "${MediaStore.Images.Media.DATE_ADDED} DESC, ${MediaStore.Images.Media._ID} DESC",
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val path = albumPath(cursor.getString(0)) ?: continue
                found += Image(path, ContentUris.withAppendedId(images, cursor.getLong(1)), cursor.getLong(2))
            }
        }
        return found
    }

    /** Null for images outside an album. Android lets apps save images only in these two folders. */
    private fun albumPath(relativePath: String?): String? {
        val path = relativePath?.trimEnd('/') ?: return null
        val root = listOf(Environment.DIRECTORY_PICTURES, Environment.DIRECTORY_DCIM)
            .firstOrNull { path.startsWith("$it/", ignoreCase = true) } ?: return null
        val folder = path.substring(root.length + 1)
        return if (folder.split('/').any { it.startsWith('.') }) null else "$root/$folder"
    }

    /** Moves images to another album without copying them. Returns how many were moved. */
    fun move(photos: List<Uri>, album: String): Int = photos.count { photo ->
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.RELATIVE_PATH, album)
        }
        runCatching { resolver.update(photo, values, null, null) == 1 }
            .onFailure { Log.w("SavetoAlbum", "Move failed", it) }
            .getOrDefault(false)
    }

    /**
     * Renames an album by moving this app's images to the new folder. Returns how many were moved,
     * and how many images stay behind because they belong to other apps.
     */
    fun rename(from: String, to: String): Pair<Int, Int> {
        val moved = move(photos(from), to)
        val left = photos(from, ownOnly = false).size
        // Only works on an empty folder, so nothing can be lost.
        @Suppress("DEPRECATION")
        if (left == 0) runCatching { File(Environment.getExternalStorageDirectory(), from).delete() }
        return moved to left
    }

    /** Returns those of [sources] whose exact bytes are already in the album. */
    fun duplicates(sources: List<Uri>, album: String): Set<Uri> {
        val sizes = photos(album, ownOnly = false).groupBy({ it.bytes }, { it.uri })
        val hashes = HashMap<Uri, String?>()
        return sources.filterTo(HashSet()) { source ->
            // An unreadable image is not a duplicate. Saving it reports the real error.
            val (length, hash) = runCatching { fingerprint(source) }.getOrNull() ?: return@filterTo false
            sizes[length].orEmpty().any { photo ->
                hash == hashes.getOrPut(photo) { runCatching { fingerprint(photo).second }.getOrNull() }
            }
        }
    }

    /** The number of bytes and their SHA-256. */
    fun fingerprint(uri: Uri): Pair<Long, String> {
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        val input = resolver.openInputStream(uri) ?: throw SaveException(R.string.error_not_image)
        input.use {
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_BYTES) throw SaveException(R.string.error_too_large)
                digest.update(buffer, 0, read)
            }
        }
        return total to digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Deletes images permanently. Returns how many were deleted. */
    fun delete(photos: List<Uri>): Int = photos.count { photo ->
        runCatching { resolver.delete(photo, null, null) == 1 }
            .onFailure { Log.w("SavetoAlbum", "Delete failed", it) }
            .getOrDefault(false)
    }

    /** Returns the error to show, or null if the name can be used as a folder. */
    fun nameError(name: String): Int? = when {
        name.isEmpty() -> R.string.error_name_empty
        name.length > 50 -> R.string.error_name_long
        name.startsWith('.') || name.endsWith('.') -> R.string.error_name_dot
        name.any { it in "/\\:*?\"<>|" || it.isISOControl() } -> R.string.error_name_chars
        else -> null
    }

    /** Copies the received bytes unchanged. Leaves nothing behind if it fails. */
    fun save(source: Uri, album: String) {
        val mimeType = imageType(source)
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName(source))
            put(MediaStore.Images.Media.MIME_TYPE, mimeType)
            put(MediaStore.Images.Media.RELATIVE_PATH, album)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val target = resolver.insert(images, values) ?: throw SaveException(R.string.error_save)
        try {
            copy(source, target)
            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            if (resolver.update(target, done, null, null) != 1) {
                throw SaveException(R.string.error_save)
            }
        } catch (e: Exception) {
            runCatching { resolver.delete(target, null, null) }
            throw e
        }
    }

    private fun copy(source: Uri, target: Uri) {
        val input = resolver.openInputStream(source) ?: throw SaveException(R.string.error_not_image)
        input.use {
            val output = resolver.openOutputStream(target) ?: throw SaveException(R.string.error_save)
            output.use {
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_BYTES) throw SaveException(R.string.error_too_large)
                    output.write(buffer, 0, read)
                }
            }
        }
    }

    /** Reads the type from the image itself, because the sending app's claim may be wrong. */
    private fun imageType(source: Uri): String {
        if (source.scheme != ContentResolver.SCHEME_CONTENT) {
            throw SaveException(R.string.error_not_image)
        }
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, options) }
        return options.outMimeType ?: throw SaveException(R.string.error_not_image)
    }

    private fun displayName(source: Uri): String {
        val original = runCatching {
            resolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull()
        val clean = original.orEmpty()
            .filterNot { it in "/\\:*?\"<>|" || it.isISOControl() }
            .trim().trimStart('.')
            .takeLast(100)
        return clean.ifEmpty {
            "IMG_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        }
    }

    private companion object {
        const val MAX_BYTES = 50L * 1024 * 1024
    }
}
