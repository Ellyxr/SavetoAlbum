package app.savetoalbum

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.ImageDecoder
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import kotlin.concurrent.thread

/** One photo, with bank apps and other apps to open it with. */
class PhotoActivity : Activity() {

    private lateinit var photo: Uri
    private lateinit var album: String

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        applySavedTheme(base)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        photo = intent.data ?: return finish()
        album = albumName(intent.getStringExtra(AlbumActivity.ALBUM).orEmpty())
        setContentView(R.layout.photo)
        findViewById<TextView>(R.id.album_title).text = album
        findViewById<View>(R.id.back).setOnClickListener { finish() }
        for (bank in BANKS) addBank(bank)
        addOption(getString(R.string.share), getDrawable(R.drawable.ic_share)) { startSafely(chooser(sendImages(listOf(photo)))) }
        addOption(getString(R.string.gallery), getDrawable(R.drawable.ic_gallery)) { openInGallery() }
        loadPhoto()
    }

    private fun loadPhoto() = thread {
        val longest = resources.displayMetrics.run { maxOf(widthPixels, heightPixels) }
        val bitmap = runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, photo)) { decoder, info, _ ->
                decoder.setTargetSampleSize(maxOf(1, maxOf(info.size.width, info.size.height) / longest))
            }
        }.getOrNull()
        runOnUiThread {
            if (isDestroyed) return@runOnUiThread
            if (bitmap == null) toast(getString(R.string.error_not_image))
            findViewById<ImageView>(R.id.photo).setImageBitmap(bitmap)
        }
    }

    /** Adds the bank app if it is installed. */
    private fun addBank(bank: String) {
        val app = runCatching { packageManager.getApplicationInfo(bank, 0) }.getOrNull() ?: return
        val name = packageManager.getApplicationLabel(app).toString()
        addOption(name, packageManager.getApplicationIcon(app)) { openBank(bank, name) }
    }

    /**
     * Sends the photo if the bank app accepts images. In December 2026 none of these did,
     * so this normally opens the app, where the user picks the photo from the album.
     */
    private fun openBank(bank: String, name: String) {
        val send = sendImages(listOf(photo)).setPackage(bank)
        if (send.resolveActivity(packageManager) != null && startSafely(send)) return
        val launch = packageManager.getLaunchIntentForPackage(bank)
        if (launch != null && startSafely(launch)) {
            toast(getString(R.string.find_in_album, name, album))
        } else {
            toast(getString(R.string.error_open_app, name))
        }
    }

    private fun openInGallery() {
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(photo, contentResolver.getType(photo) ?: "image/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (!startSafely(view)) toast(getString(R.string.error_no_viewer))
    }

    private fun addOption(name: String, icon: Drawable?, action: () -> Unit) =
        findViewById<ViewGroup>(R.id.apps).addApp(name, icon, action)

    private fun toast(text: String) = Toast.makeText(applicationContext, text, Toast.LENGTH_LONG).show()

    private companion object {
        /** Also list each one under queries in the manifest, or Android hides it from this app. */
        val BANKS = listOf(
            "com.globe.gcash.android",
            "com.paymaya",
            "ph.seabank.seabank", // MariBank, formerly SeaBank
            "ph.com.gotyme",
            "com.bpi.ng.app",
        )
    }
}
