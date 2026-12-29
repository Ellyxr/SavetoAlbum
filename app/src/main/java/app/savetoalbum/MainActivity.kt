package app.savetoalbum

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.GridView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.PopupMenu
import android.widget.TextView
import kotlin.concurrent.thread

/** Opened from the app icon. Lists the albums made with this app. Hold an album to select some. */
class MainActivity : Activity() {

    private lateinit var thumbnails: Thumbnails
    private lateinit var store: AlbumStore
    private lateinit var actions: PhotoActions
    private lateinit var grid: GridView
    private lateinit var toggles: HomeToggles
    private lateinit var cleanup: Cleanup
    private var albums: List<Album> = emptyList()
    private var albumSize = AlbumSize.LARGE
    private lateinit var pinch: PinchSteps
    private val selected = LinkedHashSet<String>()

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        applySavedTheme(base)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.home)
        store = AlbumStore(this)
        actions = PhotoActions(this, store)
        toggles = HomeToggles(this)
        cleanup = Cleanup(this)
        findViewById<ViewGroup>(R.id.empty).addView(
            flow(
                Step(R.drawable.step_photo, R.color.step_blue, R.string.step_open_photo),
                Step(R.drawable.step_share, R.color.step_purple, R.string.share),
                Step(R.drawable.step_saved, R.color.step_green, R.string.app_name),
            ),
        )
        grid = findViewById(R.id.home_albums)
        albumSize = savedAlbumSize
        grid.numColumns = albumSize.columns(this)
        // Fingers moving together make albums bigger, and moving apart makes them smaller.
        pinch = PinchSteps(this) { inward -> resize(if (inward) albumSize.bigger() else albumSize.smaller()) }
        grid.setOnItemClickListener { _, _, position, _ ->
            val album = albums[position].path
            if (selected.isEmpty()) open(album) else toggle(album)
        }
        grid.setOnItemLongClickListener { _, _, position, _ ->
            toggle(albums[position].path)
            true
        }
        findViewById<View>(R.id.cancel_selection).setOnClickListener { clearSelection() }
        findViewById<View>(R.id.pin).apply {
            visibility = View.VISIBLE
            setOnClickListener { pinSelected() }
        }
        findViewById<View>(R.id.rename).setOnClickListener {
            selected.singleOrNull()?.let { RenameCard(this, store, it) { finishAction() }.show() }
        }
        findViewById<View>(R.id.move).setOnClickListener { moveSelected() }
        findViewById<View>(R.id.delete).setOnClickListener { deleteSelected() }
        thumbnails = Thumbnails(contentResolver, resources.getDimensionPixelSize(R.dimen.photo_size))
        findViewById<ImageButton>(R.id.theme).apply {
            setImageResource(themeMode().icon)
            setOnClickListener { chooseTheme(it) }
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val pinching = pinch.handle(event) {
            val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
        }
        return pinching || super.dispatchTouchEvent(event)
    }

    private fun resize(size: AlbumSize) {
        if (size == albumSize || albums.isEmpty()) return
        val from = if (size < albumSize) 0.9f else 1.1f
        val first = grid.firstVisiblePosition
        albumSize = size
        savedAlbumSize = size
        grid.numColumns = size.columns(this)
        refresh()
        grid.setSelection(first)
        grid.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        grid.scaleX = from
        grid.scaleY = from
        grid.alpha = 0.4f
        grid.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(180)
    }

    private fun chooseTheme(button: View) {
        val current = themeMode()
        PopupMenu(this, button).apply {
            for (mode in ThemeMode.entries) {
                menu.add(0, mode.ordinal, mode.ordinal, mode.label).isChecked = mode == current
            }
            menu.setGroupCheckable(0, true, true)
            setOnMenuItemClickListener { item ->
                val chosen = ThemeMode.entries[item.itemId]
                if (chosen != current) {
                    saveThemeMode(chosen)
                    recreate()
                }
                true
            }
        }.show()
    }

    // Runs each time the screen comes back, so new and moved photos show up.
    override fun onStart() {
        super.onStart()
        toggles.refresh()
        cleanup.refresh()
        load()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        toggles.onPermissionResult(code)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(request, result, data)
        cleanup.onResult(request, result)
        actions.onResult(request, result)
    }

    override fun onDestroy() {
        thumbnails.close()
        super.onDestroy()
    }

    // Still called on new Android versions because the manifest turns off enableOnBackInvokedCallback.
    @SuppressLint("GestureBackNavigation")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = if (selected.isEmpty()) finish() else clearSelection()

    private fun load() = thread {
        val found = runCatching { store.albums() }.getOrDefault(emptyList()).pinnedFirst(this)
        runOnUiThread { if (!isDestroyed) showAlbums(found) }
    }

    private fun showAlbums(found: List<Album>) {
        if (found == albums && grid.adapter != null) return
        albums = found
        selected.retainAll(found.map { it.path }.toSet())
        findViewById<View>(R.id.empty).visibility = if (found.isEmpty()) View.VISIBLE else View.GONE
        val position = grid.firstVisiblePosition
        grid.adapter = object : ArrayAdapter<Album>(this, R.layout.home_album, R.id.name, found) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val cell = super.getView(position, convertView, parent)
                val album = found[position]
                cell.findViewById<TextView>(R.id.name).text = album.name
                cell.findViewById<TextView>(R.id.count).text =
                    resources.getQuantityString(R.plurals.image_count, album.count, album.count)
                // Small albums show no name, but screen readers still say it.
                cell.contentDescription = album.name
                albumSize.fit(cell)
                val cover = cell.findViewById<ImageView>(R.id.cover)
                showSelected(cell, cover, album.path in selected)
                cell.findViewById<View>(R.id.pinned).visibility = if (isPinned(album.path)) View.VISIBLE else View.GONE
                thumbnails.show(album.cover, cover)
                return cell
            }
        }
        grid.setSelection(position)
        showBars()
    }

    private fun open(album: String) {
        startActivity(Intent(this, AlbumActivity::class.java).putExtra(AlbumActivity.ALBUM, album))
    }

    private fun toggle(album: String) {
        if (!selected.remove(album)) selected.add(album)
        refresh()
    }

    private fun clearSelection() {
        selected.clear()
        refresh()
    }

    private fun refresh() {
        (grid.adapter as? ArrayAdapter<*>)?.notifyDataSetChanged()
        showBars()
    }

    private fun showBars() {
        val selecting = selected.isNotEmpty()
        findViewById<TextView>(R.id.home_title).text =
            if (selecting) getString(R.string.selected, selected.size) else getString(R.string.app_name)
        findViewById<TextView>(R.id.pin).setText(if (selected.all(::isPinned)) R.string.unpin else R.string.pin)
        findViewById<View>(R.id.rename).visibility = if (selected.size == 1) View.VISIBLE else View.GONE
        findViewById<View>(R.id.toggles).visibility = if (selecting) View.GONE else View.VISIBLE
        findViewById<View>(R.id.theme).visibility = if (selecting) View.GONE else View.VISIBLE
        findViewById<View>(R.id.cancel_selection).visibility = if (selecting) View.VISIBLE else View.GONE
        findViewById<View>(R.id.selection_actions).visibility = if (selecting) View.VISIBLE else View.GONE
    }

    /** Pins the selected albums, or unpins them if all are already pinned. */
    private fun pinSelected() {
        setPinned(selected, pinned = !selected.all(::isPinned))
        finishAction()
    }

    /** Moves every photo of the selected albums into one album. */
    private fun moveSelected() {
        val chosen = albums.filter { it.path in selected }
        actions.move(
            count = chosen.sumOf { it.count },
            preview = chosen.first().cover,
            thumbnails = thumbnails,
            exclude = chosen.singleOrNull()?.path,
            photosFor = { target ->
                // Several albums can be merged into one of themselves, whose photos stay put.
                chosen.filterNot { it.path.equals(target, ignoreCase = true) }.flatMap { store.photos(it.path) }
            },
            onDone = ::finishAction,
        )
    }

    private fun deleteSelected() {
        val chosen = albums.filter { it.path in selected }
        actions.delete(chosen.sumOf { it.count }, { chosen.flatMap { store.photos(it.path) } }, ::finishAction)
    }

    private fun finishAction() {
        clearSelection()
        cleanup.refresh()
        load()
    }
}
