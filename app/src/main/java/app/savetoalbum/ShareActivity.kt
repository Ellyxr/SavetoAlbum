package app.savetoalbum

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.ImageView
import android.widget.Toast
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread

/** Card opened from the share list. Saves the shared images, then closes. */
class ShareActivity : Activity() {

    private lateinit var store: AlbumStore
    private lateinit var picker: AlbumPicker
    private var uris: List<Uri> = emptyList()
    private var saving = false
    /** A screenshot the phone has not released yet. An album can already be picked. */
    private var locked = false
    private var pickedEarly: String? = null
    @Volatile private var hasQr = false

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        applySavedTheme(base)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        uris = sharedImages(intent)
        if (uris.isEmpty()) {
            toast(getString(R.string.error_no_image))
            finish()
            return
        }

        store = AlbumStore(this)
        setContentView(R.layout.share_panel)
        picker = AlbumPicker(findViewById(R.id.outside), store, countText(), ::cancel, ::save, intent.getStringExtra(EXCLUDE))
        // Only this app's own screenshot check may ask to wait.
        locked = intent.getBooleanExtra(LOCKED, false) && canReadPhotos()
        if (locked) waitForScreenshot() else showImages()
    }

    private fun showImages() {
        loadPreview()
        lookForQr()
    }

    private fun waitForScreenshot() {
        picker.showStatus(getString(R.string.screenshot_locked))
        thread {
            val ready = runCatching {
                Screenshots.waitUntilReady(this, uris.first(), LONGEST_WAIT_MS) { isDestroyed || isFinishing }
            }.getOrDefault(false)
            onScreen {
                if (isFinishing) return@onScreen
                locked = false
                if (!ready) {
                    // Deleted from the phone's preview, or edited into a new picture.
                    if (pickedEarly != null) toast(getString(R.string.screenshot_gone))
                    finish()
                    return@onScreen
                }
                picker.showStatus(countText())
                showImages()
                pickedEarly?.let(::save)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        opened?.countDown()
    }

    // Still called on new Android versions because the manifest turns off enableOnBackInvokedCallback.
    @SuppressLint("GestureBackNavigation")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = cancel()

    private fun cancel() {
        if (!saving) finish()
    }

    @Suppress("DEPRECATION") // The typed replacements need Android 13.
    private fun sharedImages(intent: Intent): List<Uri> = runCatching {
        when (intent.action) {
            Intent.ACTION_SEND ->
                listOfNotNull(intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
            Intent.ACTION_SEND_MULTIPLE ->
                intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty().filterNotNull()
            else -> emptyList()
        }
    }.getOrDefault(emptyList())

    private fun loadPreview() = thread {
        val size = resources.getDimensionPixelSize(R.dimen.cover_size)
        val bitmap = runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uris.first())) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val shortest = minOf(info.size.width, info.size.height)
                decoder.setTargetSampleSize(maxOf(1, shortest / size))
            }
        }.getOrNull()
        onScreen { showPreview(bitmap) }
    }

    private fun showPreview(bitmap: Bitmap?) {
        if (bitmap != null) {
            findViewById<ImageView>(R.id.preview).setImageBitmap(bitmap)
        } else if (uris.size == 1 && !saving) {
            picker.showError(getString(R.string.error_not_image))
        }
    }

    /** Only the first image is checked, which keeps sharing many images quick. */
    private fun lookForQr() = thread {
        hasQr = QrDetector.hasQr(contentResolver, uris.first())
        if (hasQr) onScreen { picker.suggestQrAlbum() }
    }

    /** Checks for duplicates first, then saves or asks. */
    private fun save(album: String) {
        if (saving) return
        if (locked) {
            pickedEarly = album
            picker.showStatus(getString(R.string.screenshot_picked, albumName(album)))
            return
        }
        saving = true
        picker.showStatus(getString(R.string.checking))
        thread {
            val duplicates = runCatching { store.duplicates(uris, album) }.getOrDefault(emptySet())
            onScreen {
                if (duplicates.isEmpty()) saveNow(uris, album) else askAboutDuplicates(duplicates, album)
            }
        }
    }

    private fun askAboutDuplicates(duplicates: Set<Uri>, album: String) {
        val fresh = uris.filterNot { it in duplicates }
        val note = when {
            uris.size == 1 -> getString(R.string.duplicate_one, albumName(album))
            fresh.isEmpty() -> getString(R.string.duplicate_all, albumName(album), uris.size)
            else -> getString(R.string.duplicate_some, albumName(album), duplicates.size, uris.size)
        }
        val back = { dialog: Dialog ->
            dialog.dismiss()
            saving = false
            picker.showStatus(countText())
        }
        lateinit var card: ConfirmCard
        fun choose(chosen: List<Uri>) {
            card.dialog.dismiss()
            saveNow(chosen, album)
        }
        card = if (fresh.isEmpty()) {
            ConfirmCard(this, getString(R.string.duplicate_title), note, R.string.save_anyway, onCancel = back) {
                choose(uris)
            }
        } else {
            ConfirmCard(this, getString(R.string.duplicate_title), note, R.string.save_only_new, onCancel = back) {
                choose(fresh)
            }.also { it.addSecond(R.string.save_all) { choose(uris) } }
        }
        card.dialog.show()
    }

    private fun saveNow(chosen: List<Uri>, album: String) {
        picker.showStatus(getString(R.string.saving))
        thread {
            var saved = 0
            var error = R.string.error_save
            for (uri in chosen) {
                try {
                    store.save(uri, album)
                    saved++
                } catch (e: Exception) {
                    Log.w("SavetoAlbum", "Save failed", e)
                    error = (e as? SaveException)?.messageId ?: R.string.error_save
                }
            }
            if (saved > 0 && hasQr) saveLastQrAlbum(album)
            runOnUiThread { finishSaving(album, saved, chosen.size, error) }
        }
    }

    private fun countText() = resources.getQuantityString(R.plurals.image_count, uris.size, uris.size)

    private fun finishSaving(album: String, saved: Int, total: Int, error: Int) {
        saving = false
        when (saved) {
            0 -> {
                picker.showError(getString(error))
                return
            }
            total -> toast(getString(R.string.saved, albumName(album)))
            else -> toast(getString(R.string.saved_some, saved, total, albumName(album)))
        }
        finish()
    }

    private fun onScreen(action: () -> Unit) = runOnUiThread { if (!isDestroyed) action() }

    private fun toast(text: String) = Toast.makeText(applicationContext, text, Toast.LENGTH_SHORT).show()

    companion object {
        /** Path of an album not to offer, such as the screenshots folder for a screenshot. */
        const val EXCLUDE = "exclude"

        /** True if the image is a screenshot that cannot be read yet. */
        const val LOCKED = "locked"
        private const val LONGEST_WAIT_MS = 30_000L

        /** Told when the panel is on screen, so a blocked panel can be replaced by a notification. */
        @Volatile var opened: CountDownLatch? = null
    }
}
