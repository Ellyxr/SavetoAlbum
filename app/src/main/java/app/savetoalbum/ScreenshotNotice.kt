package app.savetoalbum

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.util.Size
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Asks where to save a screenshot: with the save panel if allowed, otherwise with a notification. */
class ScreenshotNotice(private val context: Context) {

    private val manager = context.getSystemService(NotificationManager::class.java)

    /** Call from a background thread. */
    fun ask(screenshot: Screenshot) {
        if (openPanel(screenshot)) return
        // The notification saves with one tap, so the picture must be ready first.
        if (Screenshots.waitUntilReady(context, screenshot.uri, READY_WAIT_MS)) show(screenshot)
    }

    /** False if the panel did not open. The phone can block it without reporting an error. */
    private fun openPanel(screenshot: Screenshot): Boolean {
        if (!Settings.canDrawOverlays(context)) return false
        if (context.getSystemService(KeyguardManager::class.java).isKeyguardLocked) return false
        val opened = CountDownLatch(1)
        ShareActivity.opened = opened
        return try {
            context.startActivity(panel(screenshot))
            opened.await(PANEL_WAIT_MS, TimeUnit.MILLISECONDS)
        } catch (e: RuntimeException) {
            Log.w("SavetoAlbum", "Panel did not open", e)
            false
        } finally {
            ShareActivity.opened = null
        }
    }

    private fun show(screenshot: Screenshot) {
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL, context.getString(R.string.screenshot_channel), NotificationManager.IMPORTANCE_HIGH,
            ).apply { setSound(null, null) },
        )
        val id = screenshot.id.toInt()
        val notice = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_gallery)
            .setContentTitle(context.getString(R.string.screenshot_title))
            .setContentText(context.getString(R.string.screenshot_text))
            .setContentIntent(choose(screenshot, id))
            .setAutoCancel(true)
        runCatching { context.contentResolver.loadThumbnail(screenshot.uri, Size(512, 512), null) }
            .getOrNull()?.let { notice.setLargeIcon(it) }
        AlbumStore(context).choices(context)
            .filterNot { it.path.equals(screenshot.folder, ignoreCase = true) }
            .take(QUICK_ALBUMS)
            .forEachIndexed { index, album -> notice.addAction(quickSave(screenshot, album, id, index)) }
        manager.notify(id, notice.build())
    }

    private fun choose(screenshot: Screenshot, id: Int): PendingIntent =
        PendingIntent.getActivity(context, id, panel(screenshot), FLAGS)

    // Stays inside this app, so there is no access to pass on. Android refuses that for locked images.
    private fun panel(screenshot: Screenshot): Intent =
        sendIntent(listOf(screenshot.uri), "image/*")
            .apply { removeFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            .setClass(context, ShareActivity::class.java)
            .putExtra(ShareActivity.EXCLUDE, screenshot.folder)
            .putExtra(ShareActivity.LOCKED, screenshot.locked)
            // A task of its own, so closing the panel returns to the app that was open.
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)

    private fun quickSave(screenshot: Screenshot, album: Album, id: Int, index: Int): Notification.Action {
        val intent = Intent(context, QuickSaveReceiver::class.java)
            .setAction("save$index") // Makes the buttons count as different requests.
            .setData(screenshot.uri)
            .putExtra(ALBUM, album.path)
            .putExtra(NOTICE, id)
        val pending = PendingIntent.getBroadcast(context, id, intent, FLAGS)
        return Notification.Action.Builder(null as Icon?, album.name, pending).build()
    }

    /** Replaces the question with the result, which disappears by itself. */
    fun showResult(id: Int, text: String) {
        manager.notify(
            id,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_gallery)
                .setContentTitle(text)
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setTimeoutAfter(4000)
                .build(),
        )
    }

    companion object {
        const val ALBUM = "album"
        const val NOTICE = "notice"
        private const val CHANNEL = "screenshots"
        private const val QUICK_ALBUMS = 3
        private const val PANEL_WAIT_MS = 2000L
        private const val READY_WAIT_MS = 30_000L
        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    }
}

/** Saves a screenshot when an album button on the notification is tapped. */
class QuickSaveReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val screenshot: Uri = intent.data ?: return
        val album = intent.getStringExtra(ScreenshotNotice.ALBUM) ?: return
        val id = intent.getIntExtra(ScreenshotNotice.NOTICE, 0)
        val result = goAsync()
        thread {
            val text = try {
                val store = AlbumStore(context)
                // Saving the same screenshot twice would only leave a copy.
                if (store.duplicates(listOf(screenshot), album).isEmpty()) store.save(screenshot, album)
                context.getString(R.string.saved, albumName(album))
            } catch (e: Exception) {
                Log.w("SavetoAlbum", "Save failed", e)
                context.getString((e as? SaveException)?.messageId ?: R.string.error_save)
            }
            ScreenshotNotice(context).showResult(id, text)
            result.finish()
        }
    }
}

/** Android forgets the watch when the phone restarts or the app is updated. */
class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val expected = intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        if (expected && context.askAfterScreenshot) ScreenshotJob.schedule(context)
    }
}
