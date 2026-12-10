package com.swipy.gallery.cleaner.photos.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.notificationDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "swipy_notification_preferences"
)

/**
 * Persists user preference for randomized motivational cleanup reminders.
 */
class NotificationPreferences(private val context: Context) {

    private object Keys {
        val REMINDERS_ENABLED = booleanPreferencesKey("cleanup_reminders_enabled")
        val PERMISSION_PROMPTED = booleanPreferencesKey("notification_permission_prompted")
    }

    val remindersEnabled: Flow<Boolean> = context.notificationDataStore.data.map { prefs ->
        prefs[Keys.REMINDERS_ENABLED] ?: true
    }

    val hasPromptedNotificationPermission: Flow<Boolean> =
        context.notificationDataStore.data.map { prefs ->
            prefs[Keys.PERMISSION_PROMPTED] ?: false
        }

    suspend fun setRemindersEnabled(enabled: Boolean) {
        context.notificationDataStore.edit { prefs ->
            prefs[Keys.REMINDERS_ENABLED] = enabled
        }
    }

    suspend fun markNotificationPermissionPrompted() {
        context.notificationDataStore.edit { prefs ->
            prefs[Keys.PERMISSION_PROMPTED] = true
        }
    }
}
