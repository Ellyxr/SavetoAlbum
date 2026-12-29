package app.savetoalbum

import android.content.Context
import android.util.AttributeSet
import android.widget.ImageView

/** An image as tall as it is wide, with corners rounded to match its background. */
class SquareImageView(context: Context, attributes: AttributeSet?) : ImageView(context, attributes) {
    init {
        clipToOutline = true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        super.onMeasure(widthMeasureSpec, widthMeasureSpec)
}
