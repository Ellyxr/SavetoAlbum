package app.savetoalbum

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.AdapterView
import android.widget.GridView
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max

/**
 * Lets the user swipe across photos to select them. Each photo is passed to [onPhoto] once per swipe.
 * Swiping sideways selects, swiping up or down still scrolls. After holding a photo, any direction selects.
 */
class SwipeSelect(
    private val grid: GridView,
    private val enabled: () -> Boolean,
    private val onPhoto: (Int) -> Unit,
) : View.OnTouchListener {

    private val density = grid.resources.displayMetrics.density
    private val slop = ViewConfiguration.get(grid.context).scaledTouchSlop
    private val touched = HashSet<Int>()
    private var x = 0f
    private var y = 0f
    private var swiping = false
    private var scrolling = false
    private var gridHasTouch = false
    private var autoScrolling = false

    /** Call when a photo was held, which already selected it. The same touch can continue as a swipe. */
    fun held(position: Int) {
        touched += position
        swiping = true
    }

    @SuppressLint("ClickableViewAccessibility") // Taps still go to the grid, which handles them.
    override fun onTouch(view: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touched.clear()
                swiping = false
                scrolling = false
                gridHasTouch = true
                x = event.x
                y = event.y
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!swiping && !startsSwipe(event)) return false
                takeTouch(event)
                for (i in 0 until event.historySize) moveTo(event.getHistoricalX(i), event.getHistoricalY(i))
                moveTo(event.x, event.y)
                scrollAtEdge()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!swiping) return false
                takeTouch(event)
                swiping = false
                return true
            }
            else -> return swiping
        }
    }

    private fun startsSwipe(event: MotionEvent): Boolean {
        if (scrolling || !enabled()) return false
        val across = abs(event.x - x)
        val down = abs(event.y - y)
        if (down > slop && down >= across) scrolling = true
        swiping = !scrolling && across > slop
        return swiping
    }

    /** Ends the tap or scroll the grid was expecting. */
    private fun takeTouch(event: MotionEvent) {
        if (!gridHasTouch) return
        gridHasTouch = false
        val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
        grid.onTouchEvent(cancel)
        cancel.recycle()
    }

    /** Checks points along the way, because a fast swipe skips over photos between two events. */
    private fun moveTo(newX: Float, newY: Float) {
        val steps = max(1, ceil(hypot(newX - x, newY - y) / (12 * density)).toInt())
        for (step in 1..steps) touch(x + (newX - x) * step / steps, y + (newY - y) * step / steps)
        x = newX
        y = newY
    }

    private fun touch(atX: Float, atY: Float) {
        val position = grid.pointToPosition(atX.toInt(), atY.toInt())
        if (position != AdapterView.INVALID_POSITION && touched.add(position)) onPhoto(position)
    }

    /** Pixels to scroll per frame while the finger is near the top or bottom, or 0. */
    private fun edgeSpeed(): Int {
        val edge = 56 * density
        val depth = when {
            y < edge -> y - edge
            y > grid.height - edge -> y - (grid.height - edge)
            else -> return 0
        }
        return (depth / edge * 10 * density).toInt().coerceIn((-10 * density).toInt(), (10 * density).toInt())
    }

    private fun scrollAtEdge() {
        if (autoScrolling || edgeSpeed() == 0) return
        autoScrolling = true
        grid.postOnAnimation(object : Runnable {
            override fun run() {
                val speed = edgeSpeed()
                autoScrolling = swiping && speed != 0 && grid.canScrollList(speed)
                if (!autoScrolling) return
                grid.scrollListBy(speed)
                touch(x, y)
                grid.postOnAnimation(this)
            }
        })
    }
}
