package app.savetoalbum

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.widget.CompoundButton
import android.widget.Switch

/** An on/off switch with a wide knob. Android's own switch limits the knob to half its width. */
class PillSwitch(context: Context, attributes: AttributeSet?) : CompoundButton(context, attributes) {

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val colors = ArgbEvaluator()
    private var slide: ValueAnimator? = null

    /** 0 is off and 1 is on, with values between them while the knob slides. */
    private var position = 0f

    init {
        isClickable = true
        isFocusable = true
    }

    override fun setChecked(checked: Boolean) {
        val changed = checked != isChecked
        super.setChecked(checked)
        if (!changed) return
        val target = if (checked) 1f else 0f
        slide?.cancel()
        if (!isLaidOut) {
            position = target
            invalidate()
            return
        }
        slide = ValueAnimator.ofFloat(position, target).apply {
            duration = 180
            addUpdateListener {
                position = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    // The height leaves enough room to tap.
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension((WIDTH * density).toInt(), (48 * density).toInt())

    override fun onDraw(canvas: Canvas) {
        val trackHeight = HEIGHT * density
        val top = (height - trackHeight) / 2
        paint.color = mix(R.color.switch_off, R.color.accent)
        canvas.drawRoundRect(0f, top, width.toFloat(), top + trackHeight, trackHeight / 2, trackHeight / 2, paint)

        paint.color = context.getColor(R.color.button_text)
        paint.alpha = (position * 255).toInt()
        val markHeight = 9 * density
        val markLeft = 11 * density
        canvas.drawRect(markLeft, (height - markHeight) / 2, markLeft + 1.3f * density, (height + markHeight) / 2, paint)

        val edge = 2.5f * density
        val knob = KNOB * density
        val left = edge + position * (width - 2 * edge - knob)
        val round = trackHeight / 2 - edge
        paint.color = mix(R.color.switch_thumb_off, R.color.button_text)
        canvas.drawRoundRect(left, top + edge, left + knob, top + trackHeight - edge, round, round, paint)
    }

    private fun mix(off: Int, on: Int) =
        colors.evaluate(position, context.getColor(off), context.getColor(on)) as Int

    /** Screen readers announce it as a switch. */
    override fun getAccessibilityClassName(): CharSequence = Switch::class.java.name

    private companion object {
        const val WIDTH = 54
        const val HEIGHT = 27
        const val KNOB = 32
    }
}
