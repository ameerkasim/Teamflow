package com.example.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.coroutineContext

data class InstalledAppVersion(
    val versionName: String,
    val versionCode: Long
)

data class ParsedApkArchiveMetadata(
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val signingCertSha256: Set<String>
)

fun interface ApkCompatibilityVerifier {
    fun verify(context: Context, apkFile: File, minRequiredVersionCode: Long): Result<ParsedApkArchiveMetadata>
}

object PackageManagerApkVerifier : ApkCompatibilityVerifier {

    override fun verify(
        context: Context,
        apkFile: File,
        minRequiredVersionCode: Long
    ): Result<ParsedApkArchiveMetadata> = runCatching {
        if (!apkFile.exists() || apkFile.length() <= 4L) {
            error("Downloaded APK file is empty or missing.")
        }
        val magic = ByteArray(4)
        FileInputStream(apkFile).use { input ->
            if (input.read(magic) < 4) error("Downloaded file is too small to be a valid APK.")
        }
        // Standard ZIP local file header magic bytes used by all valid APKs (PK\x03\x04)
        if (magic[0] != 0x50.toByte() ||
            magic[1] != 0x4B.toByte() ||
            magic[2] != 0x03.toByte() ||
            magic[3] != 0x04.toByte()
        ) {
            error("Downloaded file is not a valid Android APK package.")
        }

        val pm = context.packageManager
        val signingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }

        val archiveInfo = readPackageArchiveInfo(pm, apkFile.absolutePath, signingFlags)
            ?: error("Unable to parse downloaded APK metadata.")
        val archiveMetadata = extractMetadata(archiveInfo)

        val installedInfo = readInstalledPackageInfo(pm, context.packageName, signingFlags)
        val installedCerts = installedInfo?.let { extractSigningSha256(it) }.orEmpty()
        val effectiveMinVersion = installedInfo?.let {
            maxOf(minRequiredVersionCode, PackageInfoCompat.getLongVersionCode(it))
        } ?: minRequiredVersionCode

        validateCompatibility(
            expectedPackageName = context.packageName,
            installedCertSha256 = installedCerts,
            minRequiredVersionCode = effectiveMinVersion,
            archive = archiveMetadata
        ).getOrThrow()
    }

    internal fun validateCompatibility(
        expectedPackageName: String,
        installedCertSha256: Set<String>,
        minRequiredVersionCode: Long,
        archive: ParsedApkArchiveMetadata
    ): Result<ParsedApkArchiveMetadata> = runCatching {
        if (archive.packageName != expectedPackageName) {
            error(
                "Incompatible APK package ID (${archive.packageName}). Expected $expectedPackageName."
            )
        }
        if (archive.versionCode < minRequiredVersionCode) {
            error(
                "Downloaded APK version code (${archive.versionCode}) must be at least $minRequiredVersionCode."
            )
        }
        if (installedCertSha256.isNotEmpty()) {
            if (archive.signingCertSha256.isEmpty()) {
                error("Downloaded APK is unsigned or missing signing certificate information.")
            }
            if (archive.signingCertSha256.none { it in installedCertSha256 }) {
                error("Downloaded APK signature does not match the installed ISSAC TEAM TASK MANAGEMENT app key.")
            }
        }
        archive
    }

    @Suppress("DEPRECATION")
    private fun readPackageArchiveInfo(
        pm: PackageManager,
        archivePath: String,
        flags: Int
    ): PackageInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageArchiveInfo(archivePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
    } else {
        pm.getPackageArchiveInfo(archivePath, flags)
    }

    @Suppress("DEPRECATION")
    private fun readInstalledPackageInfo(
        pm: PackageManager,
        packageName: String,
        flags: Int
    ): PackageInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageInfo(packageName, flags)
        }
    }.getOrNull()

    private fun extractMetadata(info: PackageInfo): ParsedApkArchiveMetadata =
        ParsedApkArchiveMetadata(
            packageName = info.packageName.orEmpty(),
            versionCode = PackageInfoCompat.getLongVersionCode(info),
            versionName = info.versionName.orEmpty(),
            signingCertSha256 = extractSigningSha256(info)
        )

    @Suppress("DEPRECATION")
    private fun extractSigningSha256(info: PackageInfo): Set<String> {
        val rawSignatures: Array<Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo
            when {
                signingInfo == null -> emptyArray()
                signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners ?: emptyArray()
                else -> signingInfo.signingCertificateHistory ?: emptyArray()
            }
        } else {
            info.signatures ?: emptyArray()
        }
        if (rawSignatures.isEmpty()) return emptySet()
        val digest = MessageDigest.getInstance("SHA-256")
        return rawSignatures.map { sig ->
            digest.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }
}

object GitHubAppUpdater {

    const val DEFAULT_LATEST_RELEASE_URL =
        "https://api.github.com/repos/ameerkasim/Teamflow/releases/latest"
    const val DEFAULT_RELEASES_PAGE_URL =
        "https://github.com/ameerkasim/Teamflow/releases"

    private const val UPDATES_SUBDIR = "updates"
    private const val UPDATE_APK_FILE_NAME = "teamflow_update.apk"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val MAX_REDIRECTS = 6

    private sealed interface FetchReleaseResult {
        data class Success(val body: String) : FetchReleaseResult
        data class Failure(
            val message: String,
            val isOffline: Boolean = false,
            val isRateLimited: Boolean = false
        ) : FetchReleaseResult
    }

    fun getInstalledAppVersion(context: Context): InstalledAppVersion {
        val info = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
        }.getOrNull()
        val versionName = info?.versionName?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
        val versionCode = info?.let { PackageInfoCompat.getLongVersionCode(it) }
            ?.takeIf { it > 0L }
            ?: BuildConfig.VERSION_CODE.toLong()
        return InstalledAppVersion(versionName = versionName, versionCode = versionCode)
    }

    fun isNetworkAvailable(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)

    fun parseLatestReleaseJson(jsonText: String): GitHubReleaseInfo? = runCatching {
        val root = JSONObject(jsonText)
        val tagName = root.optString("tag_name", "").trim()
        if (tagName.isEmpty()) return null

        val assetsArray = root.optJSONArray("assets") ?: JSONArray()
        val assets = buildList {
            for (i in 0 until assetsArray.length()) {
                val obj = assetsArray.optJSONObject(i) ?: continue
                val assetName = obj.optString("name", "").trim()
                val downloadUrl = obj.optString("browser_download_url", "").trim()
                if (assetName.isEmpty() || downloadUrl.isEmpty()) continue
                add(
                    GitHubReleaseAsset(
                        name = assetName,
                        contentType = obj.optString("content_type", "").trim(),
                        downloadUrl = downloadUrl,
                        sizeBytes = obj.optLong("size", -1L)
                    )
                )
            }
        }

        val rawHtmlUrl = root.optString("html_url", "").trim()
        val safeHtmlUrl = if (rawHtmlUrl.startsWith("https://", ignoreCase = true)) rawHtmlUrl else ""

        GitHubReleaseInfo(
            tagName = tagName,
            name = root.optString("name", "").trim(),
            body = root.optString("body", "").trim(),
            assets = assets,
            draft = root.optBoolean("draft", false),
            prerelease = root.optBoolean("prerelease", false),
            publishedAt = root.optString("published_at", "").trim(),
            htmlUrl = safeHtmlUrl
        )
    }.getOrNull()

    fun selectApkAsset(
        assets: List<GitHubReleaseAsset>,
        allowLocalhostHttpForTests: Boolean = false
    ): GitHubReleaseAsset? {
        val candidates = assets.filter { asset ->
            val urlOk = isAllowedUpdateUrl(asset.downloadUrl, allowLocalhostHttpForTests)
            val nameLower = asset.name.lowercase()
            val isApk = nameLower.endsWith(".apk") ||
                asset.contentType.equals("application/vnd.android.package-archive", ignoreCase = true)
            urlOk && isApk && !nameLower.endsWith(".idsig")
        }
        if (candidates.isEmpty()) return null
        return candidates.firstOrNull { !it.name.contains("debug", ignoreCase = true) }
            ?: candidates.first()
    }

    fun evaluateReleaseForUpdate(
        releaseJson: String,
        currentVersionName: String,
        currentVersionCode: Long
    ): AvailableUpdateInfo? {
        val detailed = evaluateReleaseDetailed(
            releaseJson = releaseJson,
            currentVersionName = currentVersionName,
            currentVersionCode = currentVersionCode
        )
        return (detailed as? ManualUpdateCheckResult.UpdateAvailable)?.info
    }

    fun evaluateReleaseDetailed(
        releaseJson: String,
        currentVersionName: String,
        currentVersionCode: Long,
        allowLocalhostHttpForTests: Boolean = false
    ): ManualUpdateCheckResult {
        val release = parseLatestReleaseJson(releaseJson)
            ?: return ManualUpdateCheckResult.Error(
                message = "Unable to read release metadata from GitHub."
            )
        if (release.draft || release.prerelease) {
            return ManualUpdateCheckResult.Error(
                message = "The latest GitHub release is marked as a draft or pre-release."
            )
        }
        if (!VersionComparator.isNewerVersion(release.tagName, currentVersionName)) {
            return ManualUpdateCheckResult.UpToDate(
                currentVersion = VersionComparator.formatDisplayVersion(currentVersionName),
                currentVersionCode = currentVersionCode,
                latestRelease = release
            )
        }
        val apkAsset = selectApkAsset(release.assets, allowLocalhostHttpForTests = allowLocalhostHttpForTests)
            ?: return ManualUpdateCheckResult.MissingApkAsset(
                currentVersion = VersionComparator.formatDisplayVersion(currentVersionName),
                currentVersionCode = currentVersionCode,
                latestRelease = release
            )

        val info = AvailableUpdateInfo(
            currentVersion = VersionComparator.formatDisplayVersion(currentVersionName),
            currentVersionCode = currentVersionCode,
            latestVersion = VersionComparator.formatDisplayVersion(release.tagName),
            downloadUrl = apkAsset.downloadUrl,
            assetName = apkAsset.name,
            assetSizeBytes = apkAsset.sizeBytes,
            releaseNotes = release.body,
            publishedAt = release.publishedAt,
            htmlUrl = release.htmlUrl
        )
        return ManualUpdateCheckResult.UpdateAvailable(info = info, release = release)
    }

    suspend fun checkForUpdate(
        context: Context,
        apiUrl: String = DEFAULT_LATEST_RELEASE_URL,
        installedVersionOverride: InstalledAppVersion? = null
    ): AvailableUpdateInfo? = when (
        val result = checkForUpdateDetailed(
            context = context,
            apiUrl = apiUrl,
            installedVersionOverride = installedVersionOverride
        )
    ) {
        is ManualUpdateCheckResult.UpdateAvailable -> result.info
        else -> null
    }

    suspend fun checkForUpdateDetailed(
        context: Context,
        apiUrl: String = DEFAULT_LATEST_RELEASE_URL,
        installedVersionOverride: InstalledAppVersion? = null,
        allowLocalhostHttpForTests: Boolean = false
    ): ManualUpdateCheckResult = withContext(Dispatchers.IO) {
        if (!isNetworkAvailable(context)) {
            return@withContext ManualUpdateCheckResult.Error(
                message = "No internet connection. Connect to Wi-Fi or mobile data and try again.",
                isOffline = true
            )
        }
        val installed = installedVersionOverride ?: getInstalledAppVersion(context)
        when (
            val fetch = fetchReleaseJsonDetailed(
                apiUrl = apiUrl,
                currentVersion = installed.versionName,
                allowLocalhostHttpForTests = allowLocalhostHttpForTests
            )
        ) {
            is FetchReleaseResult.Failure -> ManualUpdateCheckResult.Error(
                message = fetch.message,
                isOffline = fetch.isOffline,
                isRateLimited = fetch.isRateLimited
            )

            is FetchReleaseResult.Success -> evaluateReleaseDetailed(
                releaseJson = fetch.body,
                currentVersionName = installed.versionName,
                currentVersionCode = installed.versionCode,
                allowLocalhostHttpForTests = allowLocalhostHttpForTests
            )
        }
    }

    suspend fun downloadAndVerifyApk(
        context: Context,
        info: AvailableUpdateInfo,
        verifier: ApkCompatibilityVerifier = PackageManagerApkVerifier,
        onVerifying: () -> Unit = {},
        onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit
    ): Result<File> = downloadAndVerifyApkInternal(
        context = context,
        info = info,
        verifier = verifier,
        allowLocalhostHttpForTests = false,
        onVerifying = onVerifying,
        onProgress = onProgress
    )

    internal suspend fun downloadAndVerifyApkInternal(
        context: Context,
        info: AvailableUpdateInfo,
        verifier: ApkCompatibilityVerifier = PackageManagerApkVerifier,
        allowLocalhostHttpForTests: Boolean = false,
        onVerifying: () -> Unit = {},
        onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!isAllowedUpdateUrl(info.downloadUrl, allowLocalhostHttpForTests)) {
            return@withContext Result.failure(
                IllegalArgumentException("Update download URL must use HTTPS.")
            )
        }

        val updatesDir = File(context.cacheDir, UPDATES_SUBDIR).apply { mkdirs() }
        // Clean old APKs or interrupted partial downloads
        updatesDir.listFiles()?.forEach { oldFile ->
            runCatching { oldFile.delete() }
        }

        val partialFile = File(updatesDir, "$UPDATE_APK_FILE_NAME.part")
        val finalFile = File(updatesDir, UPDATE_APK_FILE_NAME)

        var connection: HttpURLConnection? = null
        try {
            connection = openConnectionWithRedirects(
                initialUrl = info.downloadUrl,
                acceptHeader = "application/octet-stream",
                userAgent = "TeamFlow-Android/${VersionComparator.normalizeTag(info.currentVersion)}",
                allowLocalhostHttpForTests = allowLocalhostHttpForTests
            )
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                return@withContext Result.failure(
                    IllegalStateException("Download failed with server status $responseCode. Please retry.")
                )
            }

            val contentLength = connection.contentLengthLong.takeIf { it > 0L }
                ?: info.assetSizeBytes.takeIf { it > 0L }
                ?: -1L

            var totalDownloaded = 0L
            var lastProgressEmit = 0L

            connection.inputStream.use { input ->
                FileOutputStream(partialFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        totalDownloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastProgressEmit >= 80L || (contentLength > 0L && totalDownloaded >= contentLength)) {
                            lastProgressEmit = now
                            onProgress(totalDownloaded, contentLength)
                        }
                    }
                    output.flush()
                }
            }

            if (totalDownloaded <= 0L) {
                partialFile.delete()
                return@withContext Result.failure(
                    IllegalStateException("Downloaded APK file was empty. Please retry.")
                )
            }
            if (contentLength > 0L && totalDownloaded != contentLength) {
                partialFile.delete()
                return@withContext Result.failure(
                    IllegalStateException("Download was interrupted before completion. Please retry.")
                )
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partialFile.renameTo(finalFile)) {
                partialFile.copyTo(finalFile, overwrite = true)
                partialFile.delete()
            }

            onVerifying()
            val minUpgradeVersionCode = if (info.currentVersionCode > 0L) {
                info.currentVersionCode + 1L
            } else {
                1L
            }
            val verifyResult = verifier.verify(context, finalFile, minUpgradeVersionCode)
            if (verifyResult.isFailure) {
                finalFile.delete()
                return@withContext Result.failure(
                    verifyResult.exceptionOrNull()
                        ?: IllegalStateException("Downloaded APK could not be verified.")
                )
            }

            Result.success(finalFile)
        } catch (ce: CancellationException) {
            partialFile.delete()
            finalFile.delete()
            throw ce
        } catch (e: Exception) {
            partialFile.delete()
            finalFile.delete()
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    fun canRequestPackageInstalls(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
        } else {
            true
        }

    fun createManageUnknownAppSourcesIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

    fun createInstallApkIntent(context: Context, apkFile: File): Intent {
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun createOpenBrowserIntent(url: String): Intent? {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return null
        return Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun formatReleaseDate(isoTimestamp: String): String {
        val trimmed = isoTimestamp.trim()
        if (trimmed.isEmpty()) return "Release date unavailable"
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd"
        )
        val outFormat = SimpleDateFormat("dd MMM yyyy", Locale.US)
        for (pattern in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(trimmed)
            }.getOrNull()
            if (parsed != null) {
                return outFormat.format(parsed)
            }
        }
        return trimmed.substringBefore("T").ifBlank { "Release date unavailable" }
    }

    fun formatByteSize(bytes: Long): String {
        if (bytes < 0L) return "Unknown size"
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.1f MB", mb)
    }

    private fun fetchReleaseJsonDetailed(
        apiUrl: String,
        currentVersion: String,
        allowLocalhostHttpForTests: Boolean
    ): FetchReleaseResult {
        var connection: HttpURLConnection? = null
        return try {
            if (!isAllowedUpdateUrl(apiUrl, allowLocalhostHttpForTests)) {
                return FetchReleaseResult.Failure("Update API URL must use HTTPS.")
            }
            connection = openConnectionWithRedirects(
                initialUrl = apiUrl,
                acceptHeader = "application/vnd.github+json",
                userAgent = "TeamFlow-Android/${VersionComparator.normalizeTag(currentVersion)}",
                allowLocalhostHttpForTests = allowLocalhostHttpForTests
            )
            val statusCode = connection.responseCode
            if (statusCode in 200..299) {
                val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                FetchReleaseResult.Success(body)
            } else {
                val errBody = runCatching {
                    connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                }.getOrDefault("")
                val rateRemaining = connection.getHeaderField("X-RateLimit-Remaining")?.trim()
                val isRateLimited = statusCode == 429 ||
                    (statusCode == 403 && (rateRemaining == "0" || errBody.contains("rate limit", ignoreCase = true)))

                when {
                    isRateLimited -> FetchReleaseResult.Failure(
                        message = "GitHub API rate limit reached. Please try again shortly or open All Releases on GitHub.",
                        isRateLimited = true
                    )

                    statusCode == 404 -> FetchReleaseResult.Failure(
                        message = "No published stable release found yet on GitHub."
                    )

                    else -> FetchReleaseResult.Failure(
                        message = "GitHub Releases returned status $statusCode. Please try again later."
                    )
                }
            }
        } catch (_: UnknownHostException) {
            FetchReleaseResult.Failure(
                message = "Unable to reach GitHub. Check your internet connection and retry.",
                isOffline = true
            )
        } catch (_: SocketTimeoutException) {
            FetchReleaseResult.Failure(
                message = "GitHub request timed out. Please try again."
            )
        } catch (e: Exception) {
            FetchReleaseResult.Failure(
                message = e.message ?: "Unable to check GitHub Releases right now. Please retry."
            )
        } finally {
            connection?.disconnect()
        }
    }

    private fun openConnectionWithRedirects(
        initialUrl: String,
        acceptHeader: String,
        userAgent: String,
        allowLocalhostHttpForTests: Boolean
    ): HttpURLConnection {
        var currentUrl = initialUrl
        for (hop in 0..MAX_REDIRECTS) {
            val url = URL(currentUrl)
            require(isAllowedUpdateUrl(currentUrl, allowLocalhostHttpForTests)) {
                "Only HTTPS connections are permitted for app updates."
            }
            val conn = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", acceptHeader)
                setRequestProperty("User-Agent", userAgent)
            }
            val status = conn.responseCode
            if (status in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")?.trim().orEmpty()
                conn.disconnect()
                if (location.isEmpty()) {
                    error("Redirect response missing Location header.")
                }
                val resolved = URL(url, location).toString()
                if (!isAllowedUpdateUrl(resolved, allowLocalhostHttpForTests)) {
                    error("Blocked insecure redirect to $resolved.")
                }
                currentUrl = resolved
            } else {
                return conn
            }
        }
        error("Too many redirects while contacting update server.")
    }

    private fun isAllowedUpdateUrl(urlString: String, allowLocalhostHttpForTests: Boolean): Boolean {
        val url = runCatching { URL(urlString) }.getOrNull() ?: return false
        if (url.protocol.equals("https", ignoreCase = true)) return true
        if (allowLocalhostHttpForTests &&
            url.protocol.equals("http", ignoreCase = true) &&
            (url.host.equals("127.0.0.1", ignoreCase = true) || url.host.equals("localhost", ignoreCase = true))
        ) {
            return true
        }
        return false
    }
}
