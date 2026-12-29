package app.savetoalbum

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

private const val PINNED = "pinned"
private const val QR_ALBUM = "qr_album"
private const val ASK_SCREENSHOT = "ask_screenshot"
private const val ASKED_ABOUT = "asked_about"
private const val ALBUM_SIZE = "album_size"
private const val CLEARING = "clearing"
private const val CLEARED = "cleared"
private const val CLEARED_AT = "cleared_at"
private const val OTHER_ALBUMS = "other_albums"

fun Context.settings() = getSharedPreferences("settings", Context.MODE_PRIVATE)

/** Earlier versions stored only names, so albums in Pictures keep using their name as the key. */
private fun key(path: String) = path.removePrefix(newAlbumPath("")).lowercase()

private fun Context.pinned(): Set<String> = settings().getStringSet(PINNED, null).orEmpty()

fun Context.isPinned(album: String): Boolean = key(album) in pinned()

fun Context.setPinned(albums: Collection<String>, pinned: Boolean) {
    val keys = albums.map(::key).toSet()
    settings().edit().putStringSet(PINNED, if (pinned) pinned() + keys else pinned() - keys).apply()
}

/** Pinned albums first. Within each group the order stays the same. */
fun List<Album>.pinnedFirst(context: Context): List<Album> {
    val pinned = context.pinned()
    return sortedByDescending { key(it.path) in pinned }
}

/** Whether this is the album last used for a QR code. */
fun Context.isLastQrAlbum(album: String): Boolean =
    settings().getString(QR_ALBUM, null)?.lowercase() == key(album)

fun Context.saveLastQrAlbum(album: String) = settings().edit().putString(QR_ALBUM, key(album)).apply()

/** Ask for an album after each screenshot. */
var Context.askAfterScreenshot: Boolean
    get() = settings().getBoolean(ASK_SCREENSHOT, false) && canReadPhotos()
    set(on) = settings().edit().putBoolean(ASK_SCREENSHOT, on).apply()

/** Questions already shown since the screenshot switch was turned on. */
var Context.askedAbout: Set<String>
    get() = settings().getStringSet(ASKED_ABOUT, null).orEmpty()
    set(asked) = settings().edit().putStringSet(ASKED_ABOUT, asked).apply()

/** How large albums are on the home screen. */
var Context.savedAlbumSize: AlbumSize
    get() = AlbumSize.entries.firstOrNull { it.name == settings().getString(ALBUM_SIZE, null) } ?: AlbumSize.LARGE
    set(size) = settings().edit().putString(ALBUM_SIZE, size.name).apply()

/** Keeps an album's pin and QR suggestion when it gets a new name. */
fun Context.renameInSettings(from: String, to: String) {
    if (isPinned(from)) {
        setPinned(listOf(from), false)
        setPinned(listOf(to), true)
    }
    if (isLastQrAlbum(from)) saveLastQrAlbum(to)
}

/** Screenshots waiting for the user's answer in Android's question. */
var Context.clearing: Set<String>
    get() = settings().getStringSet(CLEARING, null).orEmpty()
    set(uris) = settings().edit().putStringSet(CLEARING, uris).apply()

/** The screenshots cleared last, and when. */
var Context.cleared: Set<String>
    get() = settings().getStringSet(CLEARED, null).orEmpty()
    set(uris) = settings().edit().putStringSet(CLEARED, uris).apply()

var Context.clearedAt: Long
    get() = settings().getLong(CLEARED_AT, 0)
    set(time) = settings().edit().putLong(CLEARED_AT, time).apply()

/** Offer albums made by other apps as places to save. */
var Context.includeOtherAlbums: Boolean
    get() = settings().getBoolean(OTHER_ALBUMS, false) && canReadPhotos()
    set(on) = settings().edit().putBoolean(OTHER_ALBUMS, on).apply()

@SuppressLint("InlinedApi")
val PHOTO_PERMISSION: String =
    if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES
    else Manifest.permission.READ_EXTERNAL_STORAGE

fun Context.canReadPhotos(): Boolean =
    checkSelfPermission(PHOTO_PERMISSION) == PackageManager.PERMISSION_GRANTED

/** The albums to offer when saving or moving. */
fun AlbumStore.choices(context: Context): List<Album> =
    (if (context.includeOtherAlbums) allAlbums() else albums()).pinnedFirst(context)
