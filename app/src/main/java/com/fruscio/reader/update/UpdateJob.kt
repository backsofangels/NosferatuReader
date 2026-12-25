package com.fruscio.reader.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.fruscio.reader.R
import kotlin.concurrent.thread

/** Every six hours, with a network, looks for a new release and says so once in a notification. */
class UpdateJob : JobService() {

    override fun onStartJob(params: JobParameters): Boolean {
        // The launcher may have been installed or removed since the job was scheduled.
        if (Releases.hasLauncher(this)) {
            manager(this).cancel(NOTICE)
            return false
        }
        thread {
            val failed = try {
                Releases.newVersion(this)?.let { notify(this, it) }
                false
            } catch (e: Exception) {
                Log.w(TAG, "update check failed", e)
                true
            }
            jobFinished(params, failed) // failed: again soon, with backoff
        }
        return true
    }

    override fun onStopJob(params: JobParameters) = true

    companion object {
        private const val TAG = "UpdateJob"
        private const val JOB = 1
        private const val NOTICE = 1
        private const val CHANNEL = "updates"
        private const val EVERY_MS = 6 * 60 * 60 * 1000L

        /**
         * Runs once per period and only with a network: offline (airplane mode), it runs when the network is back.
         * Persisted across reboots. Scheduled once, because scheduling again restarts the period.
         */
        fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            if (scheduler.getPendingJob(JOB) != null) return
            scheduler.schedule(
                JobInfo.Builder(JOB, ComponentName(context, UpdateJob::class.java))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(EVERY_MS)
                    .setPersisted(true)
                    .build()
            )
        }

        private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

        private fun notify(context: Context, version: String) {
            val manager = manager(context)
            val prefs = context.getSharedPreferences("release_check", Context.MODE_PRIVATE)
            // Once per release: a dismissed notice must not come back every six hours.
            if (!manager.areNotificationsEnabled() || prefs.getString("notified", null) == version) return
            // A service context ignores the in-app language below Android 13.
            val strings = ContextCompat.getContextForLanguage(context)
            val builder = if (Build.VERSION.SDK_INT >= 26) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL, strings.getString(R.string.update_channel), NotificationManager.IMPORTANCE_DEFAULT)
                )
                Notification.Builder(context, CHANNEL)
            } else {
                @Suppress("DEPRECATION") Notification.Builder(context)
            }
            manager.notify(
                NOTICE,
                builder.setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle(strings.getString(R.string.update_available, version))
                    .setContentText(strings.getString(R.string.update_notice_body))
                    .setContentIntent(PendingIntent.getActivity(context, 0, Releases.pageIntent(), PendingIntent.FLAG_IMMUTABLE))
                    .setAutoCancel(true)
                    .build()
            )
            prefs.edit().putString("notified", version).apply()
        }
    }
}
