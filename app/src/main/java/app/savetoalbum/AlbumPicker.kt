package app.savetoalbum

import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.GridView
import android.widget.ImageView
import android.widget.TextView
import kotlin.concurrent.thread

/**
 * Runs the share_panel layout: tap an existing album, or type a new one.
 * Used for both saving and moving. Albums are passed as paths. [exclude] cannot be chosen.
 */
class AlbumPicker(
    private val root: View,
    private val store: AlbumStore,
    message: String,
    onCancel: () -> Unit,
    private val onPick: (String) -> Unit,
    private val exclude: String? = null,
) {
    private val context = root.context
    private val status: TextView = root.findViewById(R.id.status)
    private val grid: GridView = root.findViewById(R.id.albums)
    private val newAlbum: EditText = root.findViewById(R.id.new_album)
    private val thumbnails =
        Thumbnails(context.contentResolver, context.resources.getDimensionPixelSize(R.dimen.cover_size))
    private var albums: List<Album>? = null
    private var hasQr = false

    init {
        showStatus(message)
        root.findViewById<View>(R.id.panel).clipToOutline = true
        root.findViewById<View>(R.id.preview).clipToOutline = true
        root.setOnClickListener { onCancel() }
        root.findViewById<View>(R.id.cancel).setOnClickListener { onCancel() }
        root.findViewById<View>(R.id.save).setOnClickListener { pickTyped() }
        newAlbum.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) pickTyped()
            action == EditorInfo.IME_ACTION_DONE
        }
        grid.setOnItemClickListener { _, _, position, _ -> albums?.let { onPick(it[position].path) } }
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) = Unit
            override fun onViewDetachedFromWindow(view: View) = thumbnails.close()
        })
        thread {
            val found = runCatching { store.choices(context) }.getOrDefault(emptyList())
                .filterNot { it.path.equals(exclude, ignoreCase = true) }
            root.post { showAlbums(found) }
        }
    }

    fun showStatus(text: String) = show(text, R.color.text_soft)

    fun showError(text: String) = show(text, R.color.text_error)

    private fun show(text: String, color: Int) {
        status.setTextColor(context.getColor(color))
        status.text = text
    }

    /** Offers the QR album above the others. Nothing is saved until the user taps it. */
    fun suggestQrAlbum() {
        hasQr = true
        showSuggestion()
    }

    // The albums and the QR check finish in either order, so both call this.
    private fun showSuggestion() {
        val albums = albums ?: return
        if (!hasQr) return
        val new = context.getString(R.string.qr_album)
        val existing = albums.firstOrNull { context.isLastQrAlbum(it.path) }
            ?: albums.firstOrNull { it.name.equals(new, ignoreCase = true) }
            ?: albums.firstOrNull { album ->
                album.name.split(' ', '-', '_').any { it.equals("qr", ignoreCase = true) }
            }
        root.findViewById<TextView>(R.id.suggestion).apply {
            text = if (existing != null) context.getString(R.string.qr_save_to, existing.name)
            else context.getString(R.string.qr_create, new)
            setOnClickListener { onPick(existing?.path ?: newAlbumPath(new)) }
            visibility = View.VISIBLE
        }
    }

    private fun showAlbums(found: List<Album>) {
        albums = found
        showSuggestion()
        if (found.isEmpty()) return
        grid.adapter = object : ArrayAdapter<Album>(context, R.layout.album_cell, R.id.name, found) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val cell = super.getView(position, convertView, parent)
                cell.findViewById<TextView>(R.id.name).text = found[position].name
                val cover = cell.findViewById<ImageView>(R.id.cover)
                cover.clipToOutline = true
                thumbnails.show(found[position].cover, cover)
                return cell
            }
        }
        // Show at most two and a half rows, so a longer list visibly scrolls.
        val rows = minOf((found.size + 3) / 4, 3).let { if (it == 3) 2.5f else it.toFloat() }
        grid.layoutParams = grid.layoutParams.apply {
            height = (rows * context.resources.getDimension(R.dimen.album_cell_height)).toInt()
        }
        grid.visibility = View.VISIBLE
        root.findViewById<View>(R.id.albums_label).visibility = View.VISIBLE
    }

    private fun pickTyped() {
        val name = newAlbum.text.toString().trim()
        val path = newAlbumPath(name)
        val error = store.nameError(name)
            ?: if (path.equals(exclude, ignoreCase = true)) R.string.error_same_album else null
        if (error != null) {
            showError(context.getString(error))
            newAlbum.requestFocus()
            return
        }
        // Folders ignore upper and lower case, so reuse the existing spelling.
        onPick(albums?.firstOrNull { it.path.equals(path, ignoreCase = true) }?.path ?: path)
    }
}
