package app.savetoalbum

import android.app.Activity
import android.app.Dialog
import android.net.Uri
import android.text.format.Formatter
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import kotlin.concurrent.thread

/** The card for sending images to chat apps, directly or as a ZIP. */
class SendCard(private val activity: Activity) {

    @Volatile private var cancelled = false
    private val dialog: Dialog = activity.card(R.layout.send_panel) { close() }
    private val title: TextView = dialog.findViewById(R.id.panel_title)
    private val note: TextView = dialog.findViewById(R.id.note)
    private val progress: ProgressBar = dialog.findViewById(R.id.progress)

    init {
        dialog.findViewById<View>(R.id.panel).clipToOutline = true
        dialog.findViewById<View>(R.id.outside).setOnClickListener {
            // A stray tap must not stop a ZIP that is being made.
            if (progress.visibility != View.VISIBLE) close()
        }
        dialog.findViewById<View>(R.id.cancel).setOnClickListener { close() }
    }

    /** Closing while the ZIP is being made also stops it and removes the unfinished file. */
    private fun close() {
        cancelled = true
        dialog.dismiss()
    }

    fun sendImages(photos: List<Uri>) {
        if (photos.isEmpty()) return
        title.setText(R.string.send_to)
        note.text = activity.resources.getQuantityString(R.plurals.image_count, photos.size, photos.size)
        showApps { it.addChatApps(activity, activity.sendImages(photos), ::close) }
        dialog.show()
    }

    fun makeZip(photos: List<Uri>, album: String) {
        if (photos.isEmpty()) return
        title.setText(R.string.zip_title)
        progress.max = photos.size
        progress.visibility = View.VISIBLE
        showProgress(0, photos.size)
        dialog.show()
        thread {
            val zip = try {
                ZipMaker(activity.applicationContext).make(photos, album, { cancelled }) { done ->
                    activity.runOnUiThread { showProgress(done, photos.size) }
                }
            } catch (e: Exception) {
                Log.w("SavetoAlbum", "ZIP failed", e)
                null
            }
            activity.runOnUiThread { if (!cancelled && !activity.isDestroyed) showResult(zip) }
        }
    }

    private fun showProgress(done: Int, total: Int) {
        progress.progress = done
        note.text = activity.getString(R.string.zip_progress, minOf(done + 1, total), total)
    }

    private fun showResult(zip: Zip?) {
        progress.visibility = View.GONE
        if (zip == null) {
            note.setTextColor(activity.getColor(R.color.text_error))
            note.setText(R.string.error_zip)
            return
        }
        title.setText(R.string.zip_done)
        note.text = activity.getString(
            R.string.zip_note, zip.name, Formatter.formatShortFileSize(activity, zip.size),
        )
        dialog.findViewById<View>(R.id.send_label).visibility = View.VISIBLE
        showApps { it.addChatApps(activity, sendIntent(listOf(zip.uri), ZipMaker.TYPE), ::close) }
    }

    private fun showApps(fill: (ViewGroup) -> Unit) {
        fill(dialog.findViewById(R.id.apps))
        dialog.findViewById<View>(R.id.apps_scroll).visibility = View.VISIBLE
    }
}
