package com.swipy.gallery.cleaner.photos.data.prefs

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.languageDataStore: DataStore<Preferences> by preferencesDataStore(name = "swipy_preferences")

/**
 * Supported application language preferences.
 * [SYSTEM] follows the device's default system locale.
 */
enum class AppLanguage(val storageValue: String, val languageTag: String?) {
    SYSTEM("system", null),
    ENGLISH("en", "en"),
    ARABIC("ar", "ar");

    companion object {
        fun fromStorage(value: String?): AppLanguage =
            entries.firstOrNull { it.storageValue == value } ?: SYSTEM
    }
}

/**
 * Persists and applies the user's preferred app locale via DataStore and [AppCompatDelegate].
 */
class LanguagePreferences(private val context: Context) {

    private object Keys {
        val APP_LANGUAGE = stringPreferencesKey("app_language")
    }

    val selectedLanguage: Flow<AppLanguage> = context.languageDataStore.data.map { prefs ->
        AppLanguage.fromStorage(prefs[Keys.APP_LANGUAGE])
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.languageDataStore.edit { prefs ->
            prefs[Keys.APP_LANGUAGE] = language.storageValue
        }
        applyLocale(language)
    }

    suspend fun syncInitialLocale() {
        val currentAppCompatTags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        val stored = selectedLanguage.first()
        if (stored == AppLanguage.SYSTEM && currentAppCompatTags.isNotEmpty()) {
            // Keep system default behavior unless user explicitly selected a language
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
        } else if (stored != AppLanguage.SYSTEM && currentAppCompatTags != stored.languageTag) {
            applyLocale(stored)
        }
    }

    companion object {
        fun applyLocale(language: AppLanguage) {
            val locales = if (language.languageTag == null) {
                LocaleListCompat.getEmptyLocaleList()
            } else {
                LocaleListCompat.forLanguageTags(language.languageTag)
            }
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }
}
