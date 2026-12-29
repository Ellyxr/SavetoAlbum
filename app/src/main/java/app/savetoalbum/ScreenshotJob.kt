package app.savetoalbum

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Asks for an album after each screenshot, without staying in the background.
 * Android watches for new images and starts this job for a moment when one is added.
 *
 * Such a job runs once, so each run first sets up the next one under another number. If the app is
 * then swiped away during a check, the next one is already waiting. Android would otherwise hold
 * the interrupted job back for 30 seconds.
 */
class ScreenshotJob : JobService() {

    override fun onStartJob(params: JobParameters): Boolean {
        if (!askAfterScreenshot) return false
        running += params.jobId
        scheduleNext(this)
        thread {
            try {
                check()
            } catch (e: Exception) {
                Log.w("SavetoAlbum", "Screenshot check failed", e)
            }
            running -= params.jobId
            jobFinished(params, false)
        }
        return true
    }

    // Android stopped the job early. The next one is already set up.
    override fun onStopJob(params: JobParameters): Boolean = false

    private fun check() {
        // One saved picture causes several wake-ups. Only one of them needs to wait for it.
        if (!checking.compareAndSet(false, true)) return
        try {
            val justAsked = SystemClock.elapsedRealtime() - lastAsked < JUST_ASKED_MS
            val found = if (justAsked) newScreenshots(this) else waitForScreenshots(this)
            if (found.isNotEmpty()) Log.i("SavetoAlbum", "Screenshots found: ${found.size}, locked: ${found.count { it.locked }}")
            found.forEach { ScreenshotNotice(this).ask(it) }
            if (found.isNotEmpty()) lastAsked = SystemClock.elapsedRealtime()
        } finally {
            checking.set(false)
        }
    }

    companion object {
        private val JOBS = 1..3
        private const val LAST_IMAGE = "last_image"
        private const val MOST_AT_ONCE = 3
        // Every new photo or download wakes the app, so do not check longer than needed.
        private val WAIT_MS = if (Screenshots.seesLocked) 2000L else 8000L
        private const val CHECK_EVERY_MS = 150L
        private const val JUST_ASKED_MS = 2000L

        // These start empty when Android starts the app again, which is correct: nothing runs then.
        private val running: MutableSet<Int> = ConcurrentHashMap.newKeySet()
        private val checking = AtomicBoolean()
        @Volatile private var lastAsked = -JUST_ASKED_MS

        /** Starts watching from now on, ignoring screenshots already taken. */
        fun start(context: Context) {
            context.settings().edit().putLong(LAST_IMAGE, Screenshots.newestImage(context)).apply()
            schedule(context)
        }

        fun stop(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            JOBS.forEach(scheduler::cancel)
        }

        /** Makes sure the watch is on. */
        fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (JOBS.none { it !in running && scheduler.getPendingJob(it) != null }) scheduleNext(context)
        }

        /** Leaves exactly one job waiting. Jobs that are running are left alone. */
        private fun scheduleNext(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            val free = JOBS.filter { it !in running }
            val next = free.firstOrNull() ?: return
            free.drop(1).forEach(scheduler::cancel)
            val job = JobInfo.Builder(next, ComponentName(context, ScreenshotJob::class.java))
                .addTriggerContentUri(
                    JobInfo.TriggerContentUri(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS,
                    ),
                )
                .setTriggerContentUpdateDelay(500)
                .setTriggerContentMaxDelay(1000)
                .build()
            scheduler.schedule(job)
        }

        /**
         * The phone can announce a screenshot before it is listed. Checking for a few seconds
         * finds it as soon as it is released, instead of sleeping until Android's next wake-up.
         */
        private fun waitForScreenshots(context: Context): List<Screenshot> {
            val end = SystemClock.elapsedRealtime() + WAIT_MS
            while (true) {
                val found = newScreenshots(context)
                if (found.isNotEmpty() || SystemClock.elapsedRealtime() >= end) return found
                Thread.sleep(CHECK_EVERY_MS)
            }
        }

        /** Screenshots added since the last check, newest first. */
        private fun newScreenshots(context: Context): List<Screenshot> {
            val last = context.settings().getLong(LAST_IMAGE, 0)
            var newest = last
            val found = Screenshots.after(context, last) { newest = it }
            // Passing over other images keeps the next check short. A hidden locked screenshot could
            // have a lower number than one of them, so this needs locked ones to be listed.
            val seen = if (Screenshots.seesLocked) newest else found.firstOrNull()?.id ?: last
            if (seen != last) context.settings().edit().putLong(LAST_IMAGE, seen).apply()
            return found.take(MOST_AT_ONCE)
        }
    }
}
