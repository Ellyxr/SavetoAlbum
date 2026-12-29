package app.savetoalbum

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.GridView
import android.widget.ImageView
import android.widget.TextView
import kotlin.concurrent.thread

/** The photos in one album. Tap to open, or hold and swipe to select some to send, zip, move or delete. */
class AlbumActivity : Activity() {

    private lateinit var album: String
    private lateinit var store: AlbumStore
    private lateinit var actions: PhotoActions
    private lateinit var thumbnails: Thumbnails
    private lateinit var grid: GridView
    private lateinit var swipe: SwipeSelect
    private var photos: List<Uri> = emptyList()
    private val selected = LinkedHashSet<Uri>()
    private var selecting = false

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        applySavedTheme(base)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        album = intent.getStringExtra(ALBUM).orEmpty()
        store = AlbumStore(this)
        actions = PhotoActions(this, store)
        thumbnails = Thumbnails(contentResolver, resources.getDimensionPixelSize(R.dimen.photo_size))
        setContentView(R.layout.album)
        grid = findViewById(R.id.photos)
        findViewById<View>(R.id.back).setOnClickListener { finish() }
        findViewById<View>(R.id.select).setOnClickListener { setSelecting(!selecting) }
        findViewById<View>(R.id.rename_album).setOnClickListener {
            RenameCard(this, store, album) { renamed ->
                album = renamed
                intent.putExtra(ALBUM, renamed)
                showBars()
            }.show()
        }
        findViewById<View>(R.id.send).apply {
            visibility = View.VISIBLE
            setOnClickListener { SendCard(this@AlbumActivity).sendImages(selected.toList()) }
        }
        findViewById<View>(R.id.zip).apply {
            visibility = View.VISIBLE
            setOnClickListener { SendCard(this@AlbumActivity).makeZip(selected.toList(), albumName(album)) }
        }
        findViewById<View>(R.id.move).setOnClickListener { moveSelected() }
        findViewById<View>(R.id.delete).setOnClickListener { deleteSelected() }
        grid.setOnItemClickListener { _, _, position, _ ->
            if (selecting) toggle(position) else open(photos[position])
        }
        grid.setOnItemLongClickListener { _, _, position, _ ->
            if (!selecting) setSelecting(true)
            toggle(position)
            swipe.held(position)
            true
        }
        swipe = SwipeSelect(grid, enabled = { selecting }, onPhoto = ::toggle)
        grid.setOnTouchListener(swipe)
        showBars()
    }

    override fun onStart() {
        super.onStart()
        load()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(request, result, data)
        actions.onResult(request, result)
    }

    override fun onDestroy() {
        thumbnails.close()
        super.onDestroy()
    }

    // Still called on new Android versions because the manifest turns off enableOnBackInvokedCallback.
    @SuppressLint("GestureBackNavigation")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = if (selecting) setSelecting(false) else finish()

    private fun load() = thread {
        val found = runCatching { store.photos(album) }.getOrDefault(emptyList())
        runOnUiThread { if (!isDestroyed) showPhotos(found) }
    }

    private fun showPhotos(found: List<Uri>) {
        // An album exists only while it has photos.
        if (found.isEmpty()) {
            finish()
            return
        }
        if (found == photos) return
        photos = found
        selected.retainAll(found.toSet())
        grid.adapter = object : ArrayAdapter<Uri>(this, R.layout.photo_cell, R.id.check, found) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val cell = super.getView(position, convertView, parent)
                val image = cell.findViewById<ImageView>(R.id.photo)
                image.contentDescription = getString(R.string.photo, position + 1)
                showSelected(cell, image, found[position] in selected)
                thumbnails.show(found[position], image)
                return cell
            }
        }
        showBars()
    }

    private fun setSelecting(on: Boolean) {
        selecting = on
        if (!on) selected.clear()
        refresh()
    }

    /** Selects the photo, or deselects it if it was selected. */
    private fun toggle(position: Int) {
        val photo = photos.getOrNull(position) ?: return
        if (!selected.remove(photo)) selected.add(photo)
        // Updating one photo keeps a fast swipe smooth.
        grid.getChildAt(position - grid.firstVisiblePosition)
            ?.let { showSelected(it, it.findViewById(R.id.photo), photo in selected) }
        showBars()
    }

    private fun refresh() {
        (grid.adapter as? ArrayAdapter<*>)?.notifyDataSetChanged()
        showBars()
    }

    private fun showBars() {
        findViewById<TextView>(R.id.album_title).text =
            when {
                !selecting -> albumName(album)
                selected.isEmpty() -> getString(R.string.select_hint)
                else -> getString(R.string.selected, selected.size)
            }
        findViewById<View>(R.id.rename_album).visibility = if (selecting) View.GONE else View.VISIBLE
        findViewById<Button>(R.id.select).setText(if (selecting) R.string.cancel else R.string.select)
        findViewById<View>(R.id.selection_actions).visibility =
            if (selected.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun open(photo: Uri) {
        startActivity(Intent(this, PhotoActivity::class.java).setData(photo).putExtra(ALBUM, album))
    }

    private fun moveSelected() {
        val chosen = selected.toList()
        actions.move(chosen.size, chosen.first(), thumbnails, exclude = album, { chosen }, ::finishAction)
    }

    private fun deleteSelected() {
        val chosen = selected.toList()
        actions.delete(chosen.size, { chosen }, ::finishAction)
    }

    private fun finishAction() {
        setSelecting(false)
        load()
    }

    companion object {
        /** The album's path. */
        const val ALBUM = "album"
    }
}
