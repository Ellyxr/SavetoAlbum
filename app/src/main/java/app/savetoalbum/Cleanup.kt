package app.savetoalbum

import android.annotation.TargetApi
import android.app.Activity
import android.app.PendingIntent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.text.format.Formatter
import android.util.Log
import android.view.View
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * The home screen row that moves already saved screenshots to the phone's trash, and brings them back.
 * It stays hidden when there is nothing to do. Android also asks before anything is moved.
 */
@TargetApi(30)
class Cleanup(private val activity: Activity, private val finder: Originals = Originals(activity)) {

    private val row: View = activity.findViewById(R.id.cleanup_row)
    private val title: TextView = activity.findViewById(R.id.cleanup_title)
    private val note: TextView = activity.findViewById(R.id.cleanup_note)

    fun refresh() {
        if (Build.VERSION.SDK_INT < 30 || !activity.canReadPhotos()) {
            row.visibility = View.GONE
            return
        }
        inBackground { originals, cleared -> show(originals, cleared) }
    }

    private fun show(originals: List<Original>, cleared: List<Uri>) {
        val recent = System.currentTimeMillis() - activity.clearedAt < TimeUnit.DAYS.toMillis(1)
        row.visibility = if (originals.isNotEmpty() || cleared.isNotEmpty() && recent) View.VISIBLE else View.GONE
        if (originals.isNotEmpty()) {
            title.setText(R.string.cleanup)
            note.text = activity.getString(R.string.cleanup_note, count(originals.size), size(originals))
            row.setOnClickListener { ask() }
        } else {
            title.setText(R.string.cleared)
            note.setText(R.string.cleared_note)
            row.setOnClickListener { request(cleared, trash = false) }
        }
    }

    /** Looks again first, because an album may have changed since the row was drawn. */
    private fun ask() = inBackground { originals, cleared ->
        show(originals, cleared)
        if (originals.isEmpty()) return@inBackground
        lateinit var card: ConfirmCard
        card = ConfirmCard(
            activity,
            title = activity.getString(R.string.cleanup_question, count(originals.size)),
            note = activity.getString(R.string.cleanup_frees, size(originals)),
            confirm = R.string.go_on,
            visual = activity.points(
                R.color.step_green to R.string.cleanup_kept,
                R.color.step_orange to R.string.cleanup_trash,
            ),
            onCancel = { it.dismiss() },
        ) {
            card.dialog.dismiss()
            request(originals.map { it.uri }, trash = true)
        }
        if (cleared.isNotEmpty()) card.addSecond(R.string.restore_last) {
            card.dialog.dismiss()
            request(cleared, trash = false)
        }
        card.dialog.show()
    }

    /** Opens Android's own question. The answer comes to [onResult]. */
    private fun request(pictures: List<Uri>, trash: Boolean) {
        val chosen = pictures.take(MOST_AT_ONCE)
        // Kept in settings, because Android may close this app while its question is open.
        if (trash) activity.clearing = chosen.map(Uri::toString).toSet()
        try {
            val question: PendingIntent = MediaStore.createTrashRequest(activity.contentResolver, chosen, trash)
            activity.startIntentSenderForResult(question.intentSender, if (trash) CLEAR else RESTORE, null, 0, 0, 0)
        } catch (e: Exception) {
            Log.w("SavetoAlbum", "Trash request failed", e)
            Toast.makeText(activity, R.string.error_cleanup, Toast.LENGTH_LONG).show()
        }
    }

    fun onResult(request: Int, result: Int) {
        if (result != Activity.RESULT_OK || request != CLEAR && request != RESTORE) return
        if (request == CLEAR) {
            activity.cleared = activity.clearing
            activity.clearedAt = System.currentTimeMillis()
        } else {
            activity.cleared = emptySet()
        }
        val message = if (request == CLEAR) R.string.cleared else R.string.restored
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()
        refresh()
    }

    private fun inBackground(then: (originals: List<Original>, cleared: List<Uri>) -> Unit) {
        thread {
            val originals = runCatching { finder.saved() }.getOrDefault(emptyList())
            val cleared = runCatching { finder.inTrash(activity.cleared.map(Uri::parse)) }.getOrDefault(emptyList())
            activity.runOnUiThread { if (!activity.isDestroyed) then(originals, cleared) }
        }
    }

    private fun count(pictures: Int) =
        activity.resources.getQuantityString(R.plurals.screenshot_count, pictures, pictures)

    private fun size(pictures: List<Original>) = Formatter.formatShortFileSize(activity, pictures.sumOf { it.bytes })

    private companion object {
        const val CLEAR = 11
        const val RESTORE = 12
        const val MOST_AT_ONCE = 500
    }
}
