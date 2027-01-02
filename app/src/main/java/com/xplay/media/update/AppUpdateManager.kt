package com.xplay.media.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.xplay.media.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.Locale

private const val UPDATE_LOG_TAG = "XPlayUpdate"
private const val LATEST_RELEASE_URL =
    "https://api.github.com/repos/kumarritik2250m-creator/XPlay/releases/latest"
private const val UPDATES_SUBDIR = "updates"
private const val APK_FILE_NAME = "XPlay-latest.apk"
private const val APK_PART_FILE_NAME = "XPlay-latest.apk.part"
private const val MAX_REDIRECTS = 5

data class AppUpdateInfo(
    val versionTag: String,
    val versionName: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkUrl: String?,
    val apkSizeBytes: Long,
    val apkName: String?,
)

sealed interface AppUpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : AppUpdateCheckResult
    data class UpToDate(val currentVersion: String) : AppUpdateCheckResult
    data class Error(val message: String) : AppUpdateCheckResult
}

/**
 * Lightweight GitHub Releases update checker, APK downloader, and installer launcher
 * for kumarritik2250m-creator/XPlay using only standard Android SDK APIs.
 */
object AppUpdateManager {

    suspend fun checkForUpdate(
        currentVersion: String = BuildConfig.VERSION_NAME,
    ): AppUpdateCheckResult = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                useCaches = false
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "XPlay-Android/$currentVersion")
            }

            val status = connection.responseCode
            when (status) {
                HttpURLConnection.HTTP_OK -> {
                    val bodyText = connection.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(bodyText)
                    val tagName = json.optString("tag_name").trim()
                    val isDraft = json.optBoolean("draft", false)
                    val isPrerelease = json.optBoolean("prerelease", false)
                    if (tagName.isEmpty()) {
                        Log.w(UPDATE_LOG_TAG, "installedVersion=$currentVersion remoteLatestTag=<empty> shouldShowUpdate=false")
                        return@withContext AppUpdateCheckResult.Error("Invalid release information.")
                    }
                    if (isDraft || isPrerelease) {
                        Log.i(
                            UPDATE_LOG_TAG,
                            "installedVersion=$currentVersion remoteLatestTag=$tagName shouldShowUpdate=false (draft=$isDraft prerelease=$isPrerelease)",
                        )
                        return@withContext AppUpdateCheckResult.UpToDate(currentVersion)
                    }

                    val normalizedLatest = stripVersionPrefix(tagName)
                    val normalizedCurrent = stripVersionPrefix(currentVersion)
                    val shouldShowUpdate = compareVersions(normalizedLatest, normalizedCurrent) > 0
                    Log.i(
                        UPDATE_LOG_TAG,
                        "installedVersion=$currentVersion remoteLatestTag=$tagName shouldShowUpdate=$shouldShowUpdate",
                    )

                    val releaseNotes = json.optString("body").trim()
                    val htmlUrl = json.optString("html_url").trim()
                        .ifEmpty { "https://github.com/kumarritik2250m-creator/XPlay/releases" }

                    var apkUrl: String? = null
                    var apkSizeBytes = 0L
                    var apkName: String? = null
                    val assets = json.optJSONArray("assets")
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.optJSONObject(i) ?: continue
                            val name = asset.optString("name")
                            if (name.endsWith(".apk", ignoreCase = true)) {
                                apkUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                                apkSizeBytes = asset.optLong("size", 0L).coerceAtLeast(0L)
                                apkName = name
                                break
                            }
                        }
                    }

                    if (shouldShowUpdate) {
                        AppUpdateCheckResult.UpdateAvailable(
                            AppUpdateInfo(
                                versionTag = tagName,
                                versionName = normalizedLatest,
                                releaseNotes = releaseNotes,
                                htmlUrl = htmlUrl,
                                apkUrl = apkUrl,
                                apkSizeBytes = apkSizeBytes,
                                apkName = apkName,
                            ),
                        )
                    } else {
                        AppUpdateCheckResult.UpToDate(currentVersion)
                    }
                }
                HttpURLConnection.HTTP_NOT_FOUND -> {
                    Log.w(UPDATE_LOG_TAG, "installedVersion=$currentVersion HTTP 404 shouldShowUpdate=false")
                    AppUpdateCheckResult.Error("No releases published yet.")
                }
                HttpURLConnection.HTTP_FORBIDDEN, 429 -> {
                    Log.w(UPDATE_LOG_TAG, "installedVersion=$currentVersion HTTP $status rate limited shouldShowUpdate=false")
                    AppUpdateCheckResult.Error("GitHub rate limit reached. Try again later.")
                }
                else -> {
                    Log.w(UPDATE_LOG_TAG, "installedVersion=$currentVersion HTTP $status shouldShowUpdate=false")
                    AppUpdateCheckResult.Error("Update check failed (HTTP $status).")
                }
            }
        } catch (_: UnknownHostException) {
            Log.w(UPDATE_LOG_TAG, "installedVersion=$currentVersion no internet shouldShowUpdate=false")
            AppUpdateCheckResult.Error("No internet connection.")
        } catch (_: SocketTimeoutException) {
            Log.w(UPDATE_LOG_TAG, "installedVersion=$currentVersion timeout shouldShowUpdate=false")
            AppUpdateCheckResult.Error("Connection timed out. Try again.")
        } catch (e: IOException) {
            Log.w(UPDATE_LOG_TAG, "installedVersion=$currentVersion IO error: ${e.message}")
            AppUpdateCheckResult.Error("Could not reach GitHub. Try again.")
        } catch (e: Exception) {
            Log.w(UPDATE_LOG_TAG, "installedVersion=$currentVersion error: ${e.message}")
            AppUpdateCheckResult.Error("Could not check for updates.")
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun downloadApk(
        context: Context,
        apkUrl: String,
        expectedSizeBytes: Long,
        onProgress: (Int) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, UPDATES_SUBDIR).apply { mkdirs() }
        val partFile = File(updatesDir, APK_PART_FILE_NAME)
        val targetFile = File(updatesDir, APK_FILE_NAME)
        partFile.delete()

        var connection: HttpURLConnection? = null
        try {
            connection = openFollowingRedirects(apkUrl)
            val status = connection.responseCode
            if (status !in 200..299) {
                return@withContext Result.failure(IOException("Download failed (HTTP $status)."))
            }

            val contentLength = connection.contentLengthLong
            val totalBytes = if (contentLength > 0L) contentLength else expectedSizeBytes.coerceAtLeast(0L)
            var downloadedBytes = 0L
            var lastReportedPct = -1

            connection.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        if (totalBytes > 0L) {
                            val pct = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastReportedPct) {
                                lastReportedPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                    output.flush()
                }
            }

            if (!partFile.exists() || partFile.length() <= 0L) {
                partFile.delete()
                return@withContext Result.failure(IOException("Downloaded APK file is empty."))
            }

            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }
            onProgress(100)
            Result.success(targetFile)
        } catch (e: kotlinx.coroutines.CancellationException) {
            partFile.delete()
            throw e
        } catch (_: UnknownHostException) {
            partFile.delete()
            Result.failure(IOException("No internet connection."))
        } catch (_: SocketTimeoutException) {
            partFile.delete()
            Result.failure(IOException("Download timed out. Try again."))
        } catch (e: Exception) {
            partFile.delete()
            Result.failure(IOException(e.localizedMessage ?: "Download failed."))
        } finally {
            connection?.disconnect()
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}"),
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }.isSuccess
        } else {
            true
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Result<Unit> {
        return runCatching {
            val authority = "${context.packageName}.fileprovider"
            val apkUri = FileProvider.getUriForFile(context, authority, apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun openInBrowser(context: Context, url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun formatSizeMb(bytes: Long): String {
        if (bytes <= 0L) return ""
        return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }

    fun cleanReleaseNotes(raw: String): String {
        if (raw.isBlank()) return "A new version of XPlay is ready to install."
        val cleanedLines = raw.lineSequence()
            .map { line ->
                line.trim()
                    .replace(Regex("^#{1,6}\\s+"), "")
                    .replace("`", "")
                    .replace("**", "")
                    .replace("__", "")
                    .replace(Regex("^[-*]\\s+"), "• ")
                    .trimEnd()
            }
            .toList()
        val collapsed = buildString {
            var lastWasBlank = true
            for (line in cleanedLines) {
                if (line.isBlank()) {
                    if (!lastWasBlank) {
                        append('\n')
                        lastWasBlank = true
                    }
                } else {
                    if (isNotEmpty()) append('\n')
                    append(line)
                    lastWasBlank = false
                }
            }
        }.trim()
        return collapsed.ifBlank { "A new version of XPlay is ready to install." }
    }

    fun compareVersions(latest: String, current: String): Int {
        val latestParts = parseNumericParts(latest)
        val currentParts = parseNumericParts(current)
        val maxLen = maxOf(latestParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val a = latestParts.getOrElse(i) { 0 }
            val b = currentParts.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }
        return 0
    }

    private fun stripVersionPrefix(version: String): String {
        return version.trim().removePrefix("v").removePrefix("V")
    }

    private fun parseNumericParts(version: String): List<Int> {
        val core = stripVersionPrefix(version).substringBefore('-').substringBefore('+')
        if (core.isBlank()) return listOf(0)
        return core.split('.').map { segment ->
            segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    private fun openFollowingRedirects(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "XPlay-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in setOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Invalid redirect while downloading update.")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IOException("Too many redirects while downloading update.")
    }
}
