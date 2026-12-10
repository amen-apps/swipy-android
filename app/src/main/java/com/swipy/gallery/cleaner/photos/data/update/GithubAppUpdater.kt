package com.swipy.gallery.cleaner.photos.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.swipy.gallery.cleaner.photos.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class GithubReleaseInfo(
    val versionName: String,
    val versionCode: Int?,
    val releaseNotes: String,
    val apkDownloadUrl: String?,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val releasePageUrl: String
)

sealed class GithubUpdateUiState {
    data object Hidden : GithubUpdateUiState()
    data class Available(val release: GithubReleaseInfo) : GithubUpdateUiState()
    data class Downloading(
        val release: GithubReleaseInfo,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val progressPercent: Int
    ) : GithubUpdateUiState()
    data class ReadyToInstall(
        val release: GithubReleaseInfo,
        val apkFile: File
    ) : GithubUpdateUiState()
    data class Error(
        val release: GithubReleaseInfo,
        val message: String
    ) : GithubUpdateUiState()
}

/**
 * Checks GitHub Releases (`https://github.com/amen-apps/swipy-android/releases/tag/UPDATE`)
 * for newer Swipy versions, downloads the release APK with streaming progress into app cache,
 * and triggers Android's package installer via [FileProvider].
 */
class GithubAppUpdater(private val context: Context) {

    suspend fun checkForUpdate(): GithubReleaseInfo? = withContext(Dispatchers.IO) {
        try {
            val release = fetchReleaseFromApi(GITHUB_TAG_API_URL)
                ?: fetchReleaseFromApi(GITHUB_LATEST_API_URL)
                ?: fetchReleaseFromHtmlFallback(GITHUB_TAG_PAGE_URL)
                ?: return@withContext null

            val isNewer = isRemoteVersionNewer(
                currentVersionName = BuildConfig.VERSION_NAME,
                currentVersionCode = BuildConfig.VERSION_CODE,
                remoteVersionName = release.versionName,
                remoteVersionCode = release.versionCode
            )

            Log.d(
                TAG,
                "GitHub update check: current=${BuildConfig.VERSION_NAME}(${BuildConfig.VERSION_CODE}), " +
                    "remote=${release.versionName}(${release.versionCode}), isNewer=$isNewer, apk=${release.apkDownloadUrl}"
            )

            if (isNewer) release else null
        } catch (e: Exception) {
            Log.d(TAG, "GitHub update check skipped/failed offline: ${e.message}")
            null
        }
    }

    suspend fun downloadApk(
        release: GithubReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long, percent: Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val downloadUrl = release.apkDownloadUrl
            ?: return@withContext Result.failure(IllegalStateException("Missing APK asset URL"))

        val updatesDir = File(context.cacheDir, UPDATES_CACHE_SUBDIR).apply { mkdirs() }
        // Clean previous cached APKs before downloading
        updatesDir.listFiles()?.forEach { oldFile ->
            runCatching { oldFile.delete() }
        }

        val safeName = sanitizeApkFileName(release.apkFileName)
        val tempFile = File(updatesDir, "$safeName.tmp")
        val finalFile = File(updatesDir, safeName)

        var connection: HttpURLConnection? = null
        try {
            connection = openConnectionWithRedirects(downloadUrl)
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                return@withContext Result.failure(
                    IllegalStateException("HTTP $responseCode while downloading update")
                )
            }

            val totalBytes = connection.contentLengthLong.takeIf { it > 0L }
                ?: release.apkSizeBytes.takeIf { it > 0L }
                ?: -1L

            var downloaded = 0L
            var lastReportedPercent = -1

            BufferedInputStream(connection.inputStream, 16 * 1024).use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read

                        val percent = if (totalBytes > 0L) {
                            ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                        } else {
                            0
                        }
                        if (percent != lastReportedPercent || read == 0) {
                            lastReportedPercent = percent
                            onProgress(downloaded, totalBytes, percent)
                        }
                    }
                    output.flush()
                }
            }

            if (finalFile.exists()) {
                finalFile.delete()
            }
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            onProgress(downloaded, totalBytes, 100)
            Result.success(finalFile)
        } catch (e: Exception) {
            runCatching { tempFile.delete() }
            Log.w(TAG, "APK download failed: ${e.message}")
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    fun getApkContentUri(apkFile: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
    }

    fun buildInstallIntent(apkFile: File): Intent {
        val apkUri = getApkContentUri(apkFile)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun fetchReleaseFromApi(apiUrl: String): GithubReleaseInfo? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Swipy-Android/${BuildConfig.VERSION_NAME}")
            }
            if (conn.responseCode !in 200..299) {
                return null
            }
            val bodyText = conn.inputStream.bufferedReader().use { it.readText() }
            parseGithubReleaseJson(bodyText)
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchReleaseFromHtmlFallback(pageUrl: String): GithubReleaseInfo? {
        var conn: HttpURLConnection? = null
        return try {
            conn = openConnectionWithRedirects(pageUrl)
            if (conn.responseCode !in 200..299) {
                return null
            }
            val html = conn.inputStream.bufferedReader().use { it.readText() }
            parseGithubReleaseHtml(html, pageUrl)
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun openConnectionWithRedirects(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        var redirects = 0
        while (redirects < MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", "Swipy-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Empty redirect location from $currentUrl")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
                redirects++
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while fetching $startUrl")
    }

    companion object {
        private const val TAG = "GithubAppUpdater"
        const val GITHUB_TAG_PAGE_URL =
            "https://github.com/amen-apps/swipy-android/releases/tag/UPDATE"
        private const val GITHUB_TAG_API_URL =
            "https://api.github.com/repos/amen-apps/swipy-android/releases/tags/UPDATE"
        private const val GITHUB_LATEST_API_URL =
            "https://api.github.com/repos/amen-apps/swipy-android/releases/latest"
        private const val UPDATES_CACHE_SUBDIR = "updates"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 15_000
        private const val MAX_REDIRECTS = 6

        private val SEMVER_REGEX = Regex("""v?(\d+\.\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
        private val VERSION_CODE_REGEX = Regex("""versionCode\s*[:=]\s*(\d+)""", RegexOption.IGNORE_CASE)
        private val HTML_APK_REGEX = Regex(
            """href="(/amen-apps/swipy-android/releases/download/[^"]+\.apk)"""",
            RegexOption.IGNORE_CASE
        )
        private val HTML_TITLE_REGEX = Regex("""<title>([^<]+)</title>""", RegexOption.IGNORE_CASE)

        internal fun parseGithubReleaseJson(jsonText: String): GithubReleaseInfo? {
            return try {
                val root = JSONObject(jsonText)
                val tagName = root.optString("tag_name", "")
                val releaseName = root.optString("name", "")
                val body = root.optString("body", "").trim()
                val htmlUrl = root.optString("html_url", GITHUB_TAG_PAGE_URL)
                    .ifBlank { GITHUB_TAG_PAGE_URL }

                var apkUrl: String? = null
                var apkName = "swipy-update.apk"
                var apkSize = 0L

                val assets = root.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url", "").ifBlank { null }
                            apkName = name
                            apkSize = asset.optLong("size", 0L)
                            break
                        }
                    }
                }

                val versionName = extractSemanticVersion(releaseName, apkName, body, tagName)
                    ?: return null
                val versionCode = extractVersionCode(body, releaseName)

                GithubReleaseInfo(
                    versionName = versionName,
                    versionCode = versionCode,
                    releaseNotes = body,
                    apkDownloadUrl = apkUrl,
                    apkFileName = apkName,
                    apkSizeBytes = apkSize,
                    releasePageUrl = htmlUrl
                )
            } catch (_: Exception) {
                null
            }
        }

        internal fun parseGithubReleaseHtml(html: String, pageUrl: String): GithubReleaseInfo? {
            val apkMatch = HTML_APK_REGEX.find(html)
            val relativeApkPath = apkMatch?.groupValues?.getOrNull(1)
            val apkUrl = relativeApkPath?.let { "https://github.com$it" }
            val apkFileName = relativeApkPath?.substringAfterLast('/') ?: "swipy-update.apk"
            val titleText = HTML_TITLE_REGEX.find(html)?.groupValues?.getOrNull(1)

            val versionName = extractSemanticVersion(apkFileName, titleText) ?: return null
            val versionCode = extractVersionCode(html)

            return GithubReleaseInfo(
                versionName = versionName,
                versionCode = versionCode,
                releaseNotes = "",
                apkDownloadUrl = apkUrl,
                apkFileName = apkFileName,
                apkSizeBytes = 0L,
                releasePageUrl = pageUrl
            )
        }

        fun extractSemanticVersion(vararg candidates: String?): String? {
            for (candidate in candidates) {
                if (candidate.isNullOrBlank()) continue
                val match = SEMVER_REGEX.find(candidate)
                if (match != null) {
                    return match.groupValues[1]
                }
            }
            return null
        }

        fun extractVersionCode(vararg candidates: String?): Int? {
            for (candidate in candidates) {
                if (candidate.isNullOrBlank()) continue
                val match = VERSION_CODE_REGEX.find(candidate)
                val parsed = match?.groupValues?.getOrNull(1)?.toIntOrNull()
                if (parsed != null) return parsed
            }
            return null
        }

        fun isRemoteVersionNewer(
            currentVersionName: String,
            currentVersionCode: Int,
            remoteVersionName: String?,
            remoteVersionCode: Int?
        ): Boolean {
            if (remoteVersionCode != null && remoteVersionCode > currentVersionCode) {
                return true
            }
            if (remoteVersionName.isNullOrBlank()) return false
            return compareSemanticVersions(remoteVersionName, currentVersionName) > 0
        }

        fun compareSemanticVersions(remote: String, current: String): Int {
            val remoteParts = remote.trim().removePrefix("v").removePrefix("V")
                .substringBefore('-')
                .split('.')
                .map { it.toIntOrNull() ?: 0 }
            val currentParts = current.trim().removePrefix("v").removePrefix("V")
                .substringBefore('-')
                .split('.')
                .map { it.toIntOrNull() ?: 0 }

            val maxLen = maxOf(remoteParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (r != c) return r.compareTo(c)
            }
            return 0
        }

        private fun sanitizeApkFileName(name: String): String {
            val cleaned = name.replace(Regex("""[^A-Za-z0-9._-]"""), "_")
            return if (cleaned.endsWith(".apk", ignoreCase = true)) cleaned else "$cleaned.apk"
        }
    }
}
