package com.swipy.gallery.cleaner.photos

import com.swipy.gallery.cleaner.photos.data.update.GithubAppUpdater
import com.swipy.gallery.cleaner.photos.domain.filters.BestShotPickerScanner
import com.swipy.gallery.cleaner.photos.domain.filters.TemporaryScreenshotScanner
import com.swipy.gallery.cleaner.photos.model.SmartFilterTag
import com.swipy.gallery.cleaner.photos.notifications.CleanupReminderScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class OfflineAiAndSchedulerTest {

    @Test
    fun classifyTemporaryScreenshotText_detectsOtpCodeEnglishAndArabic() {
        val enText = "Your Swipy verification code is 482910. Do not share this OTP with anyone."
        assertEquals(
            SmartFilterTag.TEMP_SCREENSHOT_OTP,
            TemporaryScreenshotScanner.classifyTemporaryScreenshotText(enText)
        )

        val arText = "رمز التحقق الخاص بك هو ٤٨٢٩١٠ لا تشارك الكود"
        assertEquals(
            SmartFilterTag.TEMP_SCREENSHOT_OTP,
            TemporaryScreenshotScanner.classifyTemporaryScreenshotText(arText)
        )
    }

    @Test
    fun classifyTemporaryScreenshotText_detectsPaymentReceiptEnglishAndArabic() {
        val enText = "Payment Receipt\nOrder #88421\nTotal Paid: $24.50\nVisa ending 4242"
        assertEquals(
            SmartFilterTag.TEMP_SCREENSHOT_RECEIPT,
            TemporaryScreenshotScanner.classifyTemporaryScreenshotText(enText)
        )

        val arText = "إيصال تحويل بنكي رقم 1122 بمبلغ 25.00 USD"
        assertEquals(
            SmartFilterTag.TEMP_SCREENSHOT_RECEIPT,
            TemporaryScreenshotScanner.classifyTemporaryScreenshotText(arText)
        )
    }

    @Test
    fun classifyTemporaryScreenshotText_detectsMapTrackingEnglishAndArabic() {
        val text = "Google Maps Directions\nETA 14 min (6.2 km)\nTurn right onto King St"
        assertEquals(
            SmartFilterTag.TEMP_SCREENSHOT_MAP_TRACKING,
            TemporaryScreenshotScanner.classifyTemporaryScreenshotText(text)
        )

        val arTracking = "حالة الشحنة رقم 1Z99999999 - قيد التوصيل"
        assertEquals(
            SmartFilterTag.TEMP_SCREENSHOT_MAP_TRACKING,
            TemporaryScreenshotScanner.classifyTemporaryScreenshotText(arTracking)
        )
    }

    @Test
    fun classifyTemporaryScreenshotText_detectsShoppingListOrChat() {
        val text = "Shopping List:\n- Milk\n- Eggs\n- Coffee\nReminder for today"
        assertEquals(
            SmartFilterTag.TEMP_SCREENSHOT_CHAT_NOTE,
            TemporaryScreenshotScanner.classifyTemporaryScreenshotText(text)
        )
    }

    @Test
    fun classifyTemporaryScreenshotText_returnsNullForUnmatchedWithoutFilenameHint() {
        val text = "Chapter 1: Architecture Principles in Modern Software Engineering and Design Patterns."
        assertNull(TemporaryScreenshotScanner.classifyTemporaryScreenshotText(text))
    }

    @Test
    fun bestShotCompositeScore_prefersSharpOpenEyeCandidate() {
        val sharpOpenEyes = BestShotPickerScanner.computeCompositeScore(
            sharpnessScore = 0.90f,
            exposureScore = 0.85f,
            faceQualityScore = 0.95f,
            hasFaces = true
        )
        val blurryBlinking = BestShotPickerScanner.computeCompositeScore(
            sharpnessScore = 0.45f,
            exposureScore = 0.80f,
            faceQualityScore = 0.25f,
            hasFaces = true
        )
        assertTrue(sharpOpenEyes > blurryBlinking)
    }

    @Test
    fun randomizedReminderDelay_staysWithinEightToTwelveHours() {
        val seeded = Random(42)
        repeat(100) {
            val minutes = CleanupReminderScheduler.pickRandomizedDelayMinutes(seeded)
            assertTrue(
                "Expected minutes in 480..720 but got $minutes",
                minutes in CleanupReminderScheduler.MIN_DELAY_MINUTES..CleanupReminderScheduler.MAX_DELAY_MINUTES
            )
        }
    }

    @Test
    fun githubUpdater_versionComparison_detectsNewerVersions() {
        assertTrue(
            GithubAppUpdater.isRemoteVersionNewer(
                currentVersionName = "1.0.0",
                currentVersionCode = 1,
                remoteVersionName = "1.0.1",
                remoteVersionCode = null
            )
        )
        assertTrue(
            GithubAppUpdater.isRemoteVersionNewer(
                currentVersionName = "1.0.0",
                currentVersionCode = 1,
                remoteVersionName = "1.0.0",
                remoteVersionCode = 2
            )
        )
        assertFalse(
            GithubAppUpdater.isRemoteVersionNewer(
                currentVersionName = "1.0.1",
                currentVersionCode = 2,
                remoteVersionName = "1.0.0",
                remoteVersionCode = 1
            )
        )
        assertEquals(
            "1.2.0",
            GithubAppUpdater.extractSemanticVersion("Swipy v1.2.0", "swipy-1.2.0.apk")
        )
    }
}
