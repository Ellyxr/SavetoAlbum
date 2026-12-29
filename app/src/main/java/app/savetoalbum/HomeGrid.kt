package app.savetoalbum

import android.content.Context
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/** How large albums are on the home screen, as albums per row on an upright phone. */
enum class AlbumSize(val perRow: Int, val padding: Int, val badge: Int, val margin: Int, val nameSize: Float) {
    LARGE(2, 6, 26, 6, 15f),
    MEDIUM(4, 4, 20, 4, 12f),
    SMALL(8, 2, 14, 2, 0f), // Too narrow for names.
    TINY(12, 1, 12, 1, 0f);

    fun bigger() = entries.getOrNull(ordinal - 1) ?: this
    fun smaller() = entries.getOrNull(ordinal + 1) ?: this

    /** A phone held sideways fits proportionally more. */
    fun columns(context: Context): Int =
        perRow * max(1, (context.resources.configuration.screenWidthDp / 400f).roundToInt())

    /** Fits a home_album cell to this size. Cells are reused, so everything is set each time. */
    fun fit(cell: View) {
        val density = cell.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        cell.setPadding(dp(padding), dp(padding), dp(padding), dp(padding))
        cell.findViewById<TextView>(R.id.name).apply {
            visibility = if (nameSize > 0) View.VISIBLE else View.GONE
            if (nameSize > 0) setTextSize(TypedValue.COMPLEX_UNIT_SP, nameSize)
        }
        cell.findViewById<View>(R.id.count).visibility = if (this == LARGE) View.VISIBLE else View.GONE
        cell.findViewById<View>(R.id.cover)
            .setBackgroundResource(if (nameSize > 0) R.drawable.field else R.drawable.field_small)
        for (id in intArrayOf(R.id.pinned, R.id.check)) {
            val mark = cell.findViewById<View>(id)
            val size = dp(badge)
            val params = mark.layoutParams as ViewGroup.MarginLayoutParams
            if (params.width == size) continue
            params.width = size
            params.height = size
            params.setMargins(dp(margin), dp(margin), dp(margin), dp(margin))
            mark.layoutParams = params
        }
        cell.findViewById<View>(R.id.pinned).run { dp(badge / 5).let { setPadding(it, it, it, it) } }
        cell.findViewById<TextView>(R.id.check).setTextSize(TypedValue.COMPLEX_UNIT_DIP, badge * 0.55f)
    }
}

/** Turns a two-finger pinch into steps. [onStep] gets true when the fingers move together. */
class PinchSteps(context: Context, private val onStep: (inward: Boolean) -> Unit) {
    private val shortest = 24 * context.resources.displayMetrics.density
    private var pinching = false
    private var start = 0f

    /** True if the event belongs to a pinch. [cancelTouch] stops the tap or scroll already begun. */
    fun handle(event: MotionEvent, cancelTouch: () -> Unit): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> pinching = false
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (!pinching) cancelTouch()
                pinching = true
                start = 0f
            }
            MotionEvent.ACTION_POINTER_UP -> start = 0f
            MotionEvent.ACTION_MOVE -> if (pinching && event.pointerCount > 1) measure(event)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> return pinching.also { pinching = false }
        }
        return pinching
    }

    private fun measure(event: MotionEvent) {
        val span = hypot(event.getX(0) - event.getX(1), event.getY(0) - event.getY(1))
        if (start == 0f) start = span
        if (abs(span - start) < shortest) return
        // One long pinch can take several steps.
        if (span < start * 0.7f || span > start * 1.4f) {
            onStep(span < start)
            start = span
        }
    }
}
