package com.swipy.gallery.cleaner.photos.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.swipy.gallery.cleaner.photos.MainActivity
import com.swipy.gallery.cleaner.photos.R
import com.swipy.gallery.cleaner.photos.data.prefs.AppLanguage
import java.util.Locale
import kotlin.random.Random

object CleanupNotificationHelper {

    const val CHANNEL_ID = "swipy_cleanup_reminders"
    const val NOTIFICATION_ID = 4107
    const val EXTRA_OPEN_SMART_FILTERS = "extra_open_smart_filters"

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureNotificationChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notification_channel_description)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun resolveActiveLanguageTag(context: Context, storedLanguage: AppLanguage): String {
        return when (storedLanguage) {
            AppLanguage.ARABIC -> "ar"
            AppLanguage.ENGLISH -> "en"
            AppLanguage.SYSTEM -> {
                val appLocales = AppCompatDelegate.getApplicationLocales()
                val appLang = if (!appLocales.isEmpty) appLocales[0]?.language else null
                val systemLang = Resources.getSystem().configuration.locales.let { list ->
                    if (!list.isEmpty) list[0]?.language else null
                } ?: context.resources.configuration.locales.let { list ->
                    if (!list.isEmpty) list[0]?.language else null
                } ?: Locale.getDefault().language

                val effective = (appLang ?: systemLang).lowercase(Locale.ROOT)
                if (effective.startsWith("ar")) "ar" else "en"
            }
        }
    }

    fun createLocalizedContext(context: Context, languageTag: String): Context {
        val locale = Locale.forLanguageTag(languageTag)
        val config = Configuration(context.resources.configuration).apply {
            setLocale(locale)
        }
        return context.createConfigurationContext(config)
    }

    fun showMotivationalReminder(
        context: Context,
        storedLanguage: AppLanguage,
        random: Random = Random.Default
    ) {
        if (!hasNotificationPermission(context)) return
        val managerCompat = NotificationManagerCompat.from(context)
        if (!managerCompat.areNotificationsEnabled()) return

        ensureNotificationChannel(context)

        val languageTag = resolveActiveLanguageTag(context, storedLanguage)
        val localizedContext = createLocalizedContext(context, languageTag)

        val titles = localizedContext.resources.getStringArray(R.array.notification_reminder_titles)
        val bodies = localizedContext.resources.getStringArray(R.array.notification_reminder_bodies)
        val pairCount = minOf(titles.size, bodies.size)
        if (pairCount <= 0) return

        val index = random.nextInt(pairCount)
        val title = titles[index]
        val body = bodies[index]

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_SMART_FILTERS, true)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(localizedContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_swipy)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            managerCompat.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently
        }
    }
}
