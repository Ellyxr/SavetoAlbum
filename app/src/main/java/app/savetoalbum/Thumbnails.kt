package app.savetoalbum

import android.content.ContentResolver
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.util.Size
import android.widget.ImageView
import java.util.concurrent.Executors

/** Loads small versions of saved images off the main thread. Call [close] when the screen closes. */
class Thumbnails(private val resolver: ContentResolver, private val size: Int) {

    private val executor = Executors.newFixedThreadPool(3)
    private val main = Handler(Looper.getMainLooper())
    private val cache = object : LruCache<Uri, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: Uri, value: Bitmap) = value.byteCount
    }

    fun show(uri: Uri, view: ImageView) {
        if (view.tag == uri && view.drawable != null) return
        view.tag = uri
        val cached = cache.get(uri)
        view.setImageBitmap(cached)
        if (cached != null) return
        executor.execute {
            // The grid may have reused this view for another image while this one waited.
            if (view.tag != uri) return@execute
            val bitmap = runCatching { resolver.loadThumbnail(uri, Size(size, size), null) }.getOrNull()
                ?: return@execute
            main.post {
                cache.put(uri, bitmap)
                if (view.tag == uri) view.setImageBitmap(bitmap)
            }
        }
    }

    fun close() {
        executor.shutdownNow()
    }
}
