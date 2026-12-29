package app.savetoalbum

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** One step of a [flow]: an icon on a coloured tile with a short label. */
class Step(val icon: Int, val color: Int, val label: Int)

private fun Context.dp(value: Int) = (value * resources.displayMetrics.density).toInt()

/** Shows steps from left to right with arrows between them. They appear one after another. */
fun Context.flow(vararg steps: Step): View = LinearLayout(this).apply {
    var delay = 150L
    fun reveal(view: View) {
        view.alpha = 0f
        view.translationX = -dp(8).toFloat()
        view.animate().alpha(1f).translationX(0f).setStartDelay(delay).setDuration(260)
        delay += 170
    }
    steps.forEachIndexed { index, step ->
        if (index > 0) {
            val arrow = ImageView(context).apply {
                setImageResource(R.drawable.ic_arrow)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            addView(arrow, LinearLayout.LayoutParams(dp(22), dp(52)))
            reveal(arrow)
        }
        val cell = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val tile = ImageView(context).apply {
            setImageResource(step.icon)
            setBackgroundResource(R.drawable.step_tile)
            backgroundTintList = ColorStateList.valueOf(context.getColor(step.color))
            setPadding(dp(12), dp(12), dp(12), dp(12))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        cell.addView(tile, LinearLayout.LayoutParams(dp(52), dp(52)))
        val label = TextView(context).apply {
            setText(step.label)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(context.getColor(R.color.text_main))
            setPadding(0, dp(8), 0, 0)
        }
        cell.addView(label)
        addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        reveal(cell)
    }
}

/** Short lines, each with a coloured dot. */
fun Context.points(vararg lines: Pair<Int, Int>): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    for ((color, text) in lines) {
        val row = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(5), dp(8), dp(5))
        }
        val dot = View(context).apply {
            setBackgroundResource(R.drawable.dot)
            backgroundTintList = ColorStateList.valueOf(context.getColor(color))
        }
        row.addView(dot, LinearLayout.LayoutParams(dp(10), dp(10)).apply { marginEnd = dp(12) })
        val line = TextView(context).apply {
            setText(text)
            textSize = 15f
            setTextColor(context.getColor(R.color.text_main))
        }
        row.addView(line, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(row)
    }
}
