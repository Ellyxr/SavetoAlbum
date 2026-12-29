package app.savetoalbum

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.CompoundButton
import android.widget.Toast

/** The two switches on the home screen. Asks for permission only when one is turned on. */
class HomeToggles(private val activity: Activity) {

    private val screenshots: CompoundButton = activity.findViewById(R.id.ask_screenshot)
    private val others: CompoundButton = activity.findViewById(R.id.other_albums)
    private var question: ConfirmCard? = null

    init {
        screenshots.setOnClickListener { change(SCREENSHOTS, screenshots.isChecked) }
        others.setOnClickListener { change(OTHERS, others.isChecked) }
        // The whole row works, not only the switch.
        activity.findViewById<View>(R.id.ask_screenshot_row).setOnClickListener { screenshots.performClick() }
        activity.findViewById<View>(R.id.other_albums_row).setOnClickListener { others.performClick() }
    }

    /** Shows the real state, which changes if the user takes a permission away in Settings. */
    fun refresh() {
        screenshots.isChecked = activity.askAfterScreenshot && canNotify()
        others.isChecked = activity.includeOtherAlbums
        if (screenshots.isChecked) {
            ScreenshotJob.schedule(activity)
            offerNext()
        }
    }

    private fun change(which: Int, on: Boolean) {
        val missing = if (on) missingPermissions(which) else emptyList()
        if (missing.isEmpty()) apply(which, on) else activity.requestPermissions(missing.toTypedArray(), which)
    }

    fun onPermissionResult(which: Int) {
        if (which != SCREENSHOTS && which != OTHERS) return
        val missing = missingPermissions(which)
        if (missing.isEmpty()) {
            apply(which, true)
            return
        }
        refresh()
        val message = if (PHOTO_PERMISSION in missing) R.string.allow_photos else R.string.allow_notifications
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
        // After repeated refusals Android stops asking, so only Settings can change it.
        if (missing.none(activity::shouldShowRequestPermissionRationale)) openAppSettings()
    }

    private fun apply(which: Int, on: Boolean) {
        if (which == OTHERS) {
            activity.includeOtherAlbums = on
        } else if (on && !canNotify()) {
            // Notifications can be off for the app without a permission to ask for.
            Toast.makeText(activity, R.string.allow_notifications, Toast.LENGTH_LONG).show()
            openAppSettings()
        } else {
            activity.askAfterScreenshot = on
            if (on) ScreenshotJob.start(activity) else ScreenshotJob.stop(activity)
            activity.askedAbout = emptySet()
        }
        refresh()
    }

    /** Asks for what makes the screenshot question quick and visible, one at a time, once each. */
    private fun offerNext() {
        if (question?.dialog?.isShowing == true) return
        when {
            !ignoresBatteryLimits() && BATTERY !in activity.askedAbout -> offerBattery()
            !Settings.canDrawOverlays(activity) && PANEL !in activity.askedAbout -> offerPanel()
        }
    }

    private fun ignoresBatteryLimits() =
        activity.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(activity.packageName)

    /**
     * For apps not used lately, Android groups background work and runs it late.
     * Apps free from battery limits are woken at once. Declining keeps the switch on.
     */
    @SuppressLint("BatteryLife") // Personal app, not on the Play Store. The switch needs it.
    private fun offerBattery() = offer(
        BATTERY, R.string.battery_title, R.string.allow_steps, R.string.not_now,
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        activity.points(
            R.color.step_green to R.string.battery_on,
            R.color.step_orange to R.string.battery_off,
        ),
    )

    /** Android lets an app open its own screen from the background only with this permission. */
    private fun offerPanel() = offer(
        PANEL, R.string.panel_question, R.string.panel_steps, R.string.use_notification,
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        activity.flow(
            Step(R.drawable.step_screenshot, R.color.step_blue, R.string.step_screenshot),
            Step(R.drawable.step_panel, R.color.step_purple, R.string.step_pick),
            Step(R.drawable.step_saved, R.color.step_green, R.string.step_saved),
        ),
    )

    private fun offer(name: String, title: Int, note: Int, cancel: Int, settingsScreen: String, visual: View) {
        activity.askedAbout += name
        val card = ConfirmCard(
            activity,
            title = activity.getString(title),
            note = activity.getString(note),
            confirm = R.string.go_on,
            cancel = cancel,
            visual = visual,
            onCancel = {
                it.dismiss()
                offerNext()
            },
        ) {
            question?.dialog?.dismiss()
            // The next question comes when the user returns to the home screen.
            activity.startSafely(Intent(settingsScreen, Uri.fromParts("package", activity.packageName, null)))
        }
        question = card
        card.dialog.show()
    }

    @SuppressLint("InlinedApi")
    private fun missingPermissions(which: Int) = buildList {
        add(PHOTO_PERMISSION)
        if (which == SCREENSHOTS && Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }.filter { activity.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

    private fun canNotify() =
        activity.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    private fun openAppSettings() {
        val settings = Uri.fromParts("package", activity.packageName, null)
        activity.startSafely(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, settings))
    }

    private companion object {
        const val SCREENSHOTS = 1
        const val OTHERS = 2
        const val BATTERY = "battery"
        const val PANEL = "panel"
    }
}
