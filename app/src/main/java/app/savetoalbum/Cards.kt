package app.savetoalbum

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView

/** A dialog that shows [layout] as a card at the bottom. Back calls [onCancel]. */
fun Activity.card(layout: Int, onCancel: (Dialog) -> Unit): Dialog {
    val dialog = object : Dialog(this, R.style.SharePanel) {
        @SuppressLint("GestureBackNavigation")
        @Deprecated("Deprecated in Java")
        override fun onBackPressed() = onCancel(this)
    }
    dialog.setContentView(layout)
    dialog.window?.apply {
        setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        @Suppress("DEPRECATION")
        setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }
    return dialog
}

/** A question with a main button, an optional second one, and Cancel. */
class ConfirmCard(
    activity: Activity,
    title: String,
    note: String,
    confirm: Int,
    destructive: Boolean = false,
    cancel: Int = R.string.cancel,
    visual: View? = null,
    onCancel: (Dialog) -> Unit,
    onConfirm: () -> Unit,
) {
    val dialog: Dialog = activity.card(R.layout.confirm_panel, onCancel)
    val note: TextView = dialog.findViewById(R.id.note)

    init {
        this.note.text = note
        if (note.isEmpty()) this.note.visibility = View.GONE
        if (visual != null) {
            dialog.findViewById<ViewGroup>(R.id.visual).apply {
                addView(visual)
                // The note normally provides the space above the buttons.
                if (note.isEmpty()) setPadding(0, 0, 0, (14 * resources.displayMetrics.density).toInt())
                visibility = View.VISIBLE
            }
        }
        dialog.findViewById<TextView>(R.id.panel_title).text = title
        dialog.findViewById<View>(R.id.outside).setOnClickListener { onCancel(dialog) }
        dialog.findViewById<Button>(R.id.cancel).apply {
            setText(cancel)
            setOnClickListener { onCancel(dialog) }
        }
        dialog.findViewById<Button>(R.id.confirm).apply {
            setText(confirm)
            setBackgroundResource(if (destructive) R.drawable.button_delete else R.drawable.button)
            setTextColor(context.getColor(if (destructive) R.color.delete_text else R.color.button_text))
            setOnClickListener { onConfirm() }
        }
    }

    fun addSecond(text: Int, action: () -> Unit) {
        dialog.findViewById<Button>(R.id.second).apply {
            setText(text)
            setOnClickListener { action() }
            visibility = View.VISIBLE
        }
    }
}
