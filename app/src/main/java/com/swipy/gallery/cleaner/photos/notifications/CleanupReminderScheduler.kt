package com.swipy.gallery.cleaner.photos.notifications

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Schedules randomized motivational gallery cleanup notifications using WorkManager
 * at dynamic intervals between 8 and 12 hours so reminders feel natural and non-spammy.
 */
object CleanupReminderScheduler {

    const val WORK_NAME = "swipy_cleanup_reminder_work"
    const val MIN_DELAY_MINUTES = 8L * 60L   // 480 minutes (8 hours)
    const val MAX_DELAY_MINUTES = 12L * 60L  // 720 minutes (12 hours)

    fun pickRandomizedDelayMinutes(random: Random = Random.Default): Long {
        return random.nextLong(MIN_DELAY_MINUTES, MAX_DELAY_MINUTES + 1L)
    }

    fun scheduleNextReminder(
        context: Context,
        replaceExisting: Boolean = true,
        random: Random = Random.Default
    ) {
        if (!CleanupNotificationHelper.hasNotificationPermission(context)) return
        CleanupNotificationHelper.ensureNotificationChannel(context)

        val delayMinutes = pickRandomizedDelayMinutes(random)
        val request = OneTimeWorkRequestBuilder<CleanupReminderWorker>()
            .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
            .addTag(WORK_NAME)
            .build()

        val policy = if (replaceExisting) {
            ExistingWorkPolicy.REPLACE
        } else {
            ExistingWorkPolicy.KEEP
        }

        WorkManager.getInstance(context)
            .enqueueUniqueWork(WORK_NAME, policy, request)
    }

    fun cancelReminders(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}
