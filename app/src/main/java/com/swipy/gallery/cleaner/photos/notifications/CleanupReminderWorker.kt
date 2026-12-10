package com.swipy.gallery.cleaner.photos.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.swipy.gallery.cleaner.photos.data.prefs.LanguagePreferences
import com.swipy.gallery.cleaner.photos.data.prefs.NotificationPreferences
import kotlinx.coroutines.flow.first

/**
 * Background [CoroutineWorker] that delivers a localized motivational cleanup notification
 * and immediately re-enqueues the next randomized 8–12 hour reminder.
 */
class CleanupReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val notificationPrefs = NotificationPreferences(applicationContext)
        val isEnabled = notificationPrefs.remindersEnabled.first()
        if (!isEnabled || !CleanupNotificationHelper.hasNotificationPermission(applicationContext)) {
            return Result.success()
        }

        val languagePrefs = LanguagePreferences(applicationContext)
        val storedLanguage = languagePrefs.selectedLanguage.first()

        CleanupNotificationHelper.showMotivationalReminder(
            context = applicationContext,
            storedLanguage = storedLanguage
        )

        // Schedule the next randomized 8-12h reminder automatically
        CleanupReminderScheduler.scheduleNextReminder(
            context = applicationContext,
            replaceExisting = true
        )

        return Result.success()
    }
}
