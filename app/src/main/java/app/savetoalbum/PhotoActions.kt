package app.savetoalbum

import android.annotation.TargetApi
import android.app.Activity
import android.app.Dialog
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import kotlin.concurrent.thread

/** Shows or hides the check mark on a selectable photo or album. */
fun showSelected(cell: View, image: ImageView, selected: Boolean) {
    cell.findViewById<TextView>(R.id.check).apply {
        text = "✓" // The photo grid's adapter writes the photo's address here first.
        visibility = if (selected) View.VISIBLE else View.GONE
    }
    image.alpha = if (selected) 0.55f else 1f
    cell.isActivated = selected
}

/** The cards for moving and deleting, used for both selected photos and selected albums. */
class PhotoActions(
    private val activity: Activity,
    private val store: AlbumStore,
    private val finder: Originals = Originals(activity),
) {
    private var busy = false
    private var afterTrash: (() -> Unit)? = null

    /** [photosFor] gets the chosen album and runs off the main thread. */
    fun move(
        count: Int,
        preview: Uri,
        thumbnails: Thumbnails,
        exclude: String?,
        photosFor: (String) -> List<Uri>,
        onDone: () -> Unit,
    ) {
        val dialog = activity.card(R.layout.share_panel, ::cancel)
        dialog.findViewById<TextView>(R.id.panel_title).setText(R.string.move_title)
        dialog.findViewById<Button>(R.id.save).setText(R.string.move_new)
        thumbnails.show(preview, dialog.findViewById(R.id.preview))
        lateinit var picker: AlbumPicker
        picker = AlbumPicker(
            root = dialog.findViewById(R.id.outside),
            store = store,
            message = activity.resources.getQuantityString(R.plurals.image_count, count, count),
            onCancel = { cancel(dialog) },
            onPick = { target ->
                picker.showStatus(activity.getString(R.string.moving))
                run(dialog, { photosFor(target) }, { store.move(it, target) }, onDone) { done, total ->
                    when (done) {
                        0 -> null.also { picker.showError(activity.getString(R.string.error_move)) }
                        total -> activity.getString(R.string.moved, albumName(target))
                        else -> activity.getString(R.string.moved_some, done, total, albumName(target))
                    }
                }
            },
            exclude = exclude,
        )
        dialog.show()
    }

    /**
     * Asks first, and offers to delete the originals too if they are still in the gallery.
     * [photos] runs off the main thread.
     */
    fun delete(count: Int, photos: () -> List<Uri>, onDone: () -> Unit) {
        var chosen = emptyList<Uri>()
        var originals = emptyList<Uri>()
        lateinit var card: ConfirmCard
        card = ConfirmCard(
            activity,
            title = activity.resources.getQuantityString(R.plurals.delete_photos, count, count),
            note = activity.getString(R.string.checking),
            confirm = R.string.delete,
            destructive = true,
            onCancel = ::cancel,
        ) {
            if (originals.isEmpty()) deleteCopies(card, chosen, onDone)
            else trashOriginals(originals) { deleteCopies(card, chosen, onDone) }
        }
        val confirm = card.dialog.findViewById<Button>(R.id.confirm)
        confirm.isEnabled = false
        confirm.alpha = 0.4f
        card.dialog.show()
        thread {
            val copies = runCatching(photos).getOrDefault(emptyList())
            // Null means it could not be checked.
            val found = if (Build.VERSION.SDK_INT < 30 || !activity.canReadPhotos()) null
            else runCatching { finder.of(copies) }.onFailure { Log.w("SavetoAlbum", "Search failed", it) }.getOrNull()
            activity.runOnUiThread {
                if (activity.isDestroyed || !card.dialog.isShowing) return@runOnUiThread
                chosen = copies
                originals = found.orEmpty().map { it.uri }.take(MOST_AT_ONCE)
                explainDelete(card, found?.size)
                if (originals.isNotEmpty()) {
                    confirm.setText(R.string.delete_both)
                    card.addSecond(R.string.delete_copy) { deleteCopies(card, chosen, onDone) }
                }
                confirm.isEnabled = true
                confirm.alpha = 1f
            }
        }
    }

    /** [originals] is how many were found, or null if that could not be checked. */
    private fun explainDelete(card: ConfirmCard, originals: Int?) {
        val points = when (originals) {
            null -> activity.points(
                R.color.step_orange to R.string.delete_unchecked,
                R.color.delete to R.string.delete_forever,
            )
            0 -> activity.points(
                R.color.step_orange to R.string.delete_no_original,
                R.color.delete to R.string.delete_forever,
            )
            else -> activity.points(
                R.color.step_orange to R.string.delete_original_trash,
                R.color.delete to R.string.delete_copy_forever,
            )
        }
        card.dialog.findViewById<ViewGroup>(R.id.visual).apply {
            addView(points)
            visibility = View.VISIBLE
        }
        card.note.text =
            if (originals == null || originals == 0) ""
            else activity.resources.getQuantityString(R.plurals.originals_found, originals, originals)
    }

    private fun deleteCopies(card: ConfirmCard, photos: List<Uri>, onDone: () -> Unit) {
        card.note.setText(R.string.deleting)
        run(card.dialog, { photos }, store::delete, onDone) { done, _ ->
            if (done == 0) {
                card.note.setText(R.string.error_delete)
                null
            } else {
                activity.resources.getQuantityString(R.plurals.deleted, done, done)
            }
        }
    }

    /** Opens Android's own question, because the originals belong to other apps. [then] runs if allowed. */
    @TargetApi(30)
    private fun trashOriginals(originals: List<Uri>, then: () -> Unit) {
        if (busy) return
        // Kept in settings, because Android may close this app while its question is open.
        activity.clearing = originals.map(Uri::toString).toSet()
        try {
            val question = MediaStore.createTrashRequest(activity.contentResolver, originals, true)
            afterTrash = then
            activity.startIntentSenderForResult(question.intentSender, TRASH_ORIGINALS, null, 0, 0, 0)
        } catch (e: Exception) {
            afterTrash = null
            Log.w("SavetoAlbum", "Trash request failed", e)
            Toast.makeText(activity, R.string.error_cleanup, Toast.LENGTH_LONG).show()
        }
    }

    /** Call from onActivityResult. If the user refused, nothing is deleted and the card stays open. */
    fun onResult(request: Int, result: Int) {
        if (request != TRASH_ORIGINALS) return
        val next = afterTrash
        afterTrash = null
        if (result != Activity.RESULT_OK) return
        // The home screen offers to restore these.
        activity.cleared = activity.clearing
        activity.clearedAt = System.currentTimeMillis()
        next?.invoke()
    }

    /** Does the work once. [message] returns the text to show, or null to keep the card open. */
    private fun run(
        dialog: Dialog,
        photos: () -> List<Uri>,
        work: (List<Uri>) -> Int,
        onDone: () -> Unit,
        message: (done: Int, total: Int) -> String?,
    ) {
        if (busy) return
        busy = true
        thread {
            val chosen = runCatching(photos).getOrDefault(emptyList())
            val done = work(chosen)
            activity.runOnUiThread {
                busy = false
                if (activity.isDestroyed) return@runOnUiThread
                val text = message(done, chosen.size) ?: return@runOnUiThread
                Toast.makeText(activity.applicationContext, text, Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                onDone()
            }
        }
    }

    private fun cancel(dialog: Dialog) {
        if (!busy) dialog.dismiss()
    }

    private companion object {
        const val TRASH_ORIGINALS = 13
        const val MOST_AT_ONCE = 2000 // Android's limit for one question.
    }
}
