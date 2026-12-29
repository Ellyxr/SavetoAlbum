package app.savetoalbum

import android.app.Activity
import android.text.InputFilter
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.Toast
import kotlin.concurrent.thread

/** Asks for a new album name. [onDone] gets the album's new path. */
class RenameCard(
    private val activity: Activity,
    private val store: AlbumStore,
    private val album: String,
    private val onDone: (String) -> Unit,
) {
    private var busy = false

    private val name = EditText(activity).apply {
        val side = (14 * resources.displayMetrics.density).toInt()
        setText(albumName(album))
        selectAll()
        hint = activity.getString(R.string.new_album_hint)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        filters = arrayOf(InputFilter.LengthFilter(60))
        imeOptions = EditorInfo.IME_ACTION_DONE
        setBackgroundResource(R.drawable.field)
        setPadding(side, side, side, side)
        setTextColor(activity.getColor(R.color.text_main))
        setHintTextColor(activity.getColor(R.color.text_soft))
        textSize = 16f
        setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) rename()
            action == EditorInfo.IME_ACTION_DONE
        }
    }

    private val card: ConfirmCard = ConfirmCard(
        activity,
        title = activity.getString(R.string.rename_title),
        note = "",
        confirm = R.string.rename,
        visual = name,
        onCancel = { if (!busy) it.dismiss() },
        onConfirm = ::rename,
    )

    fun show() {
        card.dialog.window?.setSoftInputMode(
            @Suppress("DEPRECATION")
            (WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE),
        )
        card.dialog.show()
        name.requestFocus()
    }

    private fun rename() {
        if (busy) return
        val typed = name.text.toString().trim()
        val target = album.substringBeforeLast('/') + "/" + typed
        val error = store.nameError(typed) ?: R.string.error_same_name.takeIf { target.equals(album, ignoreCase = true) }
        if (error != null) return showError(error)
        busy = true
        card.note.setTextColor(activity.getColor(R.color.text_soft))
        card.note.setText(R.string.renaming)
        card.note.visibility = View.VISIBLE
        thread {
            val taken = runCatching { store.allAlbums() }.getOrDefault(emptyList())
                .any { it.path.equals(target, ignoreCase = true) }
            val (renamed, left) = if (taken) 0 to 0 else store.rename(album, target)
            if (renamed > 0) activity.renameInSettings(album, target)
            activity.runOnUiThread {
                busy = false
                if (activity.isDestroyed) return@runOnUiThread
                when {
                    taken -> return@runOnUiThread showError(R.string.error_name_taken)
                    renamed == 0 -> return@runOnUiThread showError(R.string.error_rename)
                }
                val text = if (left == 0) activity.getString(R.string.renamed, typed)
                else activity.getString(R.string.renamed_some, left, albumName(album))
                Toast.makeText(activity.applicationContext, text, Toast.LENGTH_LONG).show()
                card.dialog.dismiss()
                onDone(target)
            }
        }
    }

    private fun showError(message: Int) {
        card.note.setTextColor(activity.getColor(R.color.text_error))
        card.note.setText(message)
        card.note.visibility = View.VISIBLE
    }
}
