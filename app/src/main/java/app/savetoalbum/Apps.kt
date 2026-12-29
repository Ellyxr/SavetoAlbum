package app.savetoalbum

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView

/** Also list each one under queries in the manifest, or Android hides it from this app. */
private val CHAT_APPS = listOf(
    "com.facebook.orca", // Messenger
    "com.microsoft.teams",
    "org.telegram.messenger",
    "com.discord",
    "com.whatsapp",
    "com.viber.voip",
    "com.instagram.android",
    "com.google.android.gm",
    "com.microsoft.office.outlook",
)

fun Context.sendImages(photos: List<Uri>): Intent {
    val type = photos.singleOrNull()?.let { contentResolver.getType(it) } ?: "image/*"
    return sendIntent(photos, type)
}

fun sendIntent(files: List<Uri>, type: String): Intent = Intent().apply {
    this.type = type
    if (files.size == 1) {
        action = Intent.ACTION_SEND
        putExtra(Intent.EXTRA_STREAM, files.first())
    } else {
        action = Intent.ACTION_SEND_MULTIPLE
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(files))
    }
    // The clip passes on read access to every file.
    clipData = ClipData.newRawUri(null, files.first()).apply {
        files.drop(1).forEach { addItem(ClipData.Item(it)) }
    }
    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

/** Android's own share list, without this app in it. */
fun Context.chooser(send: Intent): Intent = Intent.createChooser(send, null).putExtra(
    Intent.EXTRA_EXCLUDE_COMPONENTS,
    arrayOf(ComponentName(this, ShareActivity::class.java)),
)

fun Activity.startSafely(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

/** Adds an icon with a name below it. */
fun ViewGroup.addApp(name: String, icon: Drawable?, action: () -> Unit) {
    val cell = LayoutInflater.from(context).inflate(R.layout.app_cell, this, false)
    cell.findViewById<TextView>(R.id.name).text = name
    cell.findViewById<ImageView>(R.id.icon).apply {
        clipToOutline = true
        setImageDrawable(icon)
    }
    cell.setOnClickListener { action() }
    addView(cell)
}

/** Adds the installed chat apps that accept [send], then the full share list. */
fun ViewGroup.addChatApps(activity: Activity, send: Intent, onSent: () -> Unit) {
    val packages = activity.packageManager
    for (app in CHAT_APPS) {
        val direct = Intent(send).setPackage(app)
        if (direct.resolveActivity(packages) == null) continue
        val info = runCatching { packages.getApplicationInfo(app, 0) }.getOrNull() ?: continue
        addApp(packages.getApplicationLabel(info).toString(), packages.getApplicationIcon(info)) {
            if (activity.startSafely(direct)) onSent()
        }
    }
    addApp(context.getString(R.string.more_apps), context.getDrawable(R.drawable.ic_share)) {
        if (activity.startSafely(activity.chooser(send))) onSent()
    }
}
