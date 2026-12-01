package com.example

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.UserProfile
import com.example.ui.components.AppUpdatesSectionCard
import com.example.ui.screens.ProfileAndSettingsScreen
import com.example.ui.theme.TeamFlowTheme
import com.example.update.AvailableUpdateInfo
import com.example.update.GitHubAppUpdater
import com.example.update.GitHubReleaseInfo
import com.example.update.InstalledAppVersion
import com.example.update.ManualUpdateCheckResult
import com.example.update.PackageManagerApkVerifier
import com.example.update.ParsedApkArchiveMetadata
import com.example.update.SettingsAppUpdateState
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.File
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SettingsAppUpdatesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var server: HttpServer? = null

    @Before
    @After
    fun cleanup() {
        server?.stop(0)
        server = null
        runCatching {
            val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
    }

    private fun configureNetworkState(context: Context, online: Boolean) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        if (online) {
            val network = cm.activeNetwork
            if (network != null) {
                val caps = ShadowNetworkCapabilities.newInstance()
                shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                shadowOf(cm).setNetworkCapabilities(network, caps)
            }
            shadowOf(cm).setDefaultNetworkActive(true)
        } else {
            shadowOf(cm).setDefaultNetworkActive(false)
            @Suppress("DEPRECATION")
            shadowOf(cm).setActiveNetworkInfo(null)
        }
    }

    private fun startMockServer(handler: (com.sun.net.httpserver.HttpExchange) -> Unit): String {
        val httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        httpServer.createContext("/") { exchange ->
            handler(exchange)
        }
        httpServer.start()
        server = httpServer
        return "http://127.0.0.1:${httpServer.address.port}"
    }

    private fun sampleReleaseJson(
        tagName: String,
        publishedAt: String = "2026-12-01T10:30:00Z",
        htmlUrl: String = "https://github.com/ameerkasim/Teamflow/releases/tag/$tagName",
        includeApk: Boolean = true,
        apkUrl: String = "https://github.com/ameerkasim/Teamflow/releases/download/$tagName/TeamFlow-$tagName.apk",
        body: String = "- Faster task dashboard\n- Improved notifications"
    ): String {
        val assetsJson = if (includeApk) {
            """
            [
              {
                "name": "TeamFlow-$tagName.apk",
                "content_type": "application/vnd.android.package-archive",
                "browser_download_url": "$apkUrl",
                "size": 15728640
              }
            ]
            """.trimIndent()
        } else {
            """
            [
              {
                "name": "source-notes.txt",
                "content_type": "text/plain",
                "browser_download_url": "https://github.com/ameerkasim/Teamflow/releases/download/$tagName/source-notes.txt",
                "size": 512
              }
            ]
            """.trimIndent()
        }
        return """
            {
              "tag_name": "$tagName",
              "name": "TeamFlow $tagName",
              "html_url": "$htmlUrl",
              "published_at": "$publishedAt",
              "draft": false,
              "prerelease": false,
              "body": ${org.json.JSONObject.quote(body)},
              "assets": $assetsJson
            }
        """.trimIndent()
    }

    @Test
    fun checkForUpdateDetailed_parsesPublishedAtHtmlUrlAndUpToDateState() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        configureNetworkState(context, online = true)
        val baseUrl = startMockServer { exchange ->
            val payload = sampleReleaseJson(tagName = "v1.0.1").toByteArray()
            exchange.sendResponseHeaders(200, payload.size.toLong())
            exchange.responseBody.use { it.write(payload) }
        }

        val result = GitHubAppUpdater.checkForUpdateDetailed(
            context = context,
            apiUrl = "$baseUrl/releases/latest",
            installedVersionOverride = InstalledAppVersion(versionName = "1.0.1", versionCode = 2L),
            allowLocalhostHttpForTests = true
        )

        assertTrue(result is ManualUpdateCheckResult.UpToDate)
        val upToDate = result as ManualUpdateCheckResult.UpToDate
        assertEquals("v1.0.1", upToDate.latestRelease.tagName)
        assertEquals("01 Dec 2026", GitHubAppUpdater.formatReleaseDate(upToDate.latestRelease.publishedAt))
        assertEquals("https://github.com/ameerkasim/Teamflow/releases/tag/v1.0.1", upToDate.latestRelease.htmlUrl)
    }

    @Test
    fun checkForUpdateDetailed_detectsMissingApkAssetRateLimitAndOffline() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        configureNetworkState(context, online = true)

        // Missing APK asset
        val missingApkUrl = startMockServer { exchange ->
            val payload = sampleReleaseJson(tagName = "v1.2.0", includeApk = false).toByteArray()
            exchange.sendResponseHeaders(200, payload.size.toLong())
            exchange.responseBody.use { it.write(payload) }
        }
        val missingResult = GitHubAppUpdater.checkForUpdateDetailed(
            context = context,
            apiUrl = "$missingApkUrl/releases/latest",
            installedVersionOverride = InstalledAppVersion("1.0.1", 2L),
            allowLocalhostHttpForTests = true
        )
        assertTrue(missingResult is ManualUpdateCheckResult.MissingApkAsset)

        server?.stop(0)

        // GitHub API Rate limit (HTTP 403 + X-RateLimit-Remaining: 0)
        val rateLimitedUrl = startMockServer { exchange ->
            val err = """{"message":"API rate limit exceeded"}""".toByteArray()
            exchange.responseHeaders.add("X-RateLimit-Remaining", "0")
            exchange.sendResponseHeaders(403, err.size.toLong())
            exchange.responseBody.use { it.write(err) }
        }
        val rateLimitResult = GitHubAppUpdater.checkForUpdateDetailed(
            context = context,
            apiUrl = "$rateLimitedUrl/releases/latest",
            installedVersionOverride = InstalledAppVersion("1.0.1", 2L),
            allowLocalhostHttpForTests = true
        )
        assertTrue(rateLimitResult is ManualUpdateCheckResult.Error)
        assertTrue((rateLimitResult as ManualUpdateCheckResult.Error).isRateLimited)

        // Offline detection
        configureNetworkState(context, online = false)
        val offlineResult = GitHubAppUpdater.checkForUpdateDetailed(
            context = context,
            apiUrl = "$rateLimitedUrl/releases/latest",
            installedVersionOverride = InstalledAppVersion("1.0.1", 2L),
            allowLocalhostHttpForTests = true
        )
        assertTrue(offlineResult is ManualUpdateCheckResult.Error)
        assertTrue((offlineResult as ManualUpdateCheckResult.Error).isOffline)
    }

    @Test
    fun downloadAndVerifyApk_streamsAndEnforcesHigherVersionCodeAndHandlesInterruption() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val validApkHeaderBytes = byteArrayOf(0x50, 0x4B, 0x03, 0x04) + ByteArray(256) { 0x1A }

        // 1. Valid streaming + strictly higher versionCode passes
        val okUrl = startMockServer { exchange ->
            exchange.sendResponseHeaders(200, validApkHeaderBytes.size.toLong())
            exchange.responseBody.use { it.write(validApkHeaderBytes) }
        }
        val updateInfo = AvailableUpdateInfo(
            currentVersion = "v1.0.1",
            currentVersionCode = 2L,
            latestVersion = "v1.1.0",
            downloadUrl = "$okUrl/TeamFlow-v1.1.0.apk",
            assetName = "TeamFlow-v1.1.0.apk",
            assetSizeBytes = validApkHeaderBytes.size.toLong()
        )
        var verifyingReached = false
        var verifiedFilePath: String? = null
        val successResult = GitHubAppUpdater.downloadAndVerifyApkInternal(
            context = context,
            info = updateInfo,
            allowLocalhostHttpForTests = true,
            onVerifying = { verifyingReached = true },
            verifier = { _, file, minRequiredVersionCode ->
                assertEquals(3L, minRequiredVersionCode)
                PackageManagerApkVerifier.validateCompatibility(
                    expectedPackageName = context.packageName,
                    installedCertSha256 = setOf("cert_sha256"),
                    minRequiredVersionCode = minRequiredVersionCode,
                    archive = ParsedApkArchiveMetadata(
                        packageName = context.packageName,
                        versionCode = 3L,
                        versionName = "1.1.0",
                        signingCertSha256 = setOf("cert_sha256")
                    )
                ).also {
                    verifiedFilePath = file.absolutePath
                }
            },
            onProgress = { _, _ -> }
        )
        assertTrue(verifyingReached)
        assertTrue(successResult.isSuccess)
        assertTrue(File(verifiedFilePath!!).exists())

        // 2. Reject same or lower versionCode during upgrade verification
        val downgradeBlocked = GitHubAppUpdater.downloadAndVerifyApkInternal(
            context = context,
            info = updateInfo,
            allowLocalhostHttpForTests = true,
            verifier = { _, _, minRequiredVersionCode ->
                PackageManagerApkVerifier.validateCompatibility(
                    expectedPackageName = context.packageName,
                    installedCertSha256 = setOf("cert_sha256"),
                    minRequiredVersionCode = minRequiredVersionCode,
                    archive = ParsedApkArchiveMetadata(
                        packageName = context.packageName,
                        versionCode = 2L,
                        versionName = "1.0.1",
                        signingCertSha256 = setOf("cert_sha256")
                    )
                )
            },
            onProgress = { _, _ -> }
        )
        assertTrue(downgradeBlocked.isFailure)

        server?.stop(0)

        // 3. Interrupted transfer (Content-Length mismatch) cleans up file and fails cleanly
        val interruptedUrl = startMockServer { exchange ->
            exchange.sendResponseHeaders(200, 10_000L)
            exchange.responseBody.use { it.write(byteArrayOf(0x50, 0x4B, 0x03, 0x04)) }
        }
        val interruptedResult = GitHubAppUpdater.downloadAndVerifyApkInternal(
            context = context,
            info = updateInfo.copy(downloadUrl = "$interruptedUrl/TeamFlow-v1.1.0.apk"),
            allowLocalhostHttpForTests = true,
            onProgress = { _, _ -> }
        )
        assertTrue(interruptedResult.isFailure)
        assertFalse(File(context.cacheDir, "updates/teamflow_update.apk").exists())
    }

    @Test
    fun settingsAppUpdates_checkUpdateFlow_supportsUpToDateThenCheckAgainToUpdateAvailableAndChangelog() {
        val upToDateRelease = GitHubReleaseInfo(
            tagName = "v1.0.1",
            name = "TeamFlow v1.0.1",
            body = "- Current release notes",
            assets = emptyList(),
            publishedAt = "2026-11-28T09:00:00Z",
            htmlUrl = "https://github.com/ameerkasim/Teamflow/releases/tag/v1.0.1"
        )
        val newerRelease = GitHubReleaseInfo(
            tagName = "v1.2.0",
            name = "TeamFlow v1.2.0",
            body = "- Added Settings APK update checker\n- Faster workspace sync",
            assets = emptyList(),
            publishedAt = "2026-12-01T10:30:00Z",
            htmlUrl = "https://github.com/ameerkasim/Teamflow/releases/tag/v1.2.0"
        )
        val newerInfo = AvailableUpdateInfo(
            currentVersion = "v1.0.1",
            currentVersionCode = 2L,
            latestVersion = "v1.2.0",
            downloadUrl = "https://github.com/ameerkasim/Teamflow/releases/download/v1.2.0/TeamFlow-v1.2.0.apk",
            assetName = "TeamFlow-v1.2.0.apk",
            assetSizeBytes = 14_680_064L,
            releaseNotes = newerRelease.body,
            publishedAt = newerRelease.publishedAt,
            htmlUrl = newerRelease.htmlUrl
        )

        var checkAttempt = 0
        var openedUrl: String? = null

        composeRule.setContent {
            TeamFlowTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    AppUpdatesSectionCard(
                        initialState = SettingsAppUpdateState.Idle(
                            currentVersion = "v1.0.1",
                            currentVersionCode = 2L
                        ),
                        checkForUpdates = {
                            checkAttempt += 1
                            if (checkAttempt == 1) {
                                ManualUpdateCheckResult.UpToDate(
                                    currentVersion = "v1.0.1",
                                    currentVersionCode = 2L,
                                    latestRelease = upToDateRelease
                                )
                            } else {
                                ManualUpdateCheckResult.UpdateAvailable(
                                    info = newerInfo,
                                    release = newerRelease
                                )
                            }
                        },
                        onOpenUrl = { _, url ->
                            openedUrl = url
                            Result.success(Unit)
                        }
                    )
                }
            }
        }

        // First click: Check for Updates -> Up to Date
        composeRule.onNodeWithTag("settings_check_updates_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("Check for Updates")
            .performClick()

        composeRule.onNodeWithTag("settings_update_uptodate_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_check_updates_button")
            .performScrollTo()
            .assertTextContains("Check Again")

        // Second click: Check Again -> Newer Update Available
        composeRule.onNodeWithTag("settings_check_updates_button").performScrollTo().performClick()

        composeRule.onNodeWithTag("settings_update_available_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_download_apk_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_view_changelog_button").performScrollTo().performClick()

        // Changelog modal renders full details
        composeRule.onNodeWithTag("release_changelog_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("changelog_release_title").assertTextContains("TeamFlow v1.2.0")
        composeRule.onNodeWithTag("changelog_release_body")
            .assertTextContains("Added Settings APK update checker", substring = true)
        composeRule.onNodeWithTag("changelog_close_button").performClick()
        composeRule.onNodeWithTag("release_changelog_dialog").assertDoesNotExist()

        // All Releases on GitHub opens exact repo releases URL
        composeRule.onNodeWithTag("settings_all_releases_button").performScrollTo().performClick()
        assertEquals(GitHubAppUpdater.DEFAULT_RELEASES_PAGE_URL, openedUrl)
    }

    @Test
    fun settingsAppUpdates_downloadPermissionAndInstallFlow_triggersSystemInstallerAndRespectsUnknownAppsGate() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val verifiedApk = File(updatesDir, "teamflow_update.apk").apply {
            writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x01, 0x02))
        }

        val release = GitHubReleaseInfo(
            tagName = "v1.2.0",
            name = "TeamFlow v1.2.0",
            body = "Release notes",
            assets = emptyList(),
            publishedAt = "2026-12-01T10:30:00Z"
        )
        val info = AvailableUpdateInfo(
            currentVersion = "v1.0.1",
            currentVersionCode = 2L,
            latestVersion = "v1.2.0",
            downloadUrl = "https://github.com/ameerkasim/Teamflow/releases/download/v1.2.0/TeamFlow-v1.2.0.apk",
            assetName = "TeamFlow-v1.2.0.apk",
            assetSizeBytes = 10_000_000L
        )

        var canInstall = false
        var openedInstallSettings = false
        var launchedInstaller = false

        composeRule.setContent {
            TeamFlowTheme {
                AppUpdatesSectionCard(
                    initialState = SettingsAppUpdateState.CheckedUpdateAvailable(info, release),
                    downloadAndVerifyApk = { _, _, _, onProgress ->
                        onProgress(5_000_000L, 10_000_000L)
                        Result.success(verifiedApk)
                    },
                    canInstallPackages = { canInstall },
                    onOpenInstallPermissionSettings = {
                        openedInstallSettings = true
                        Result.success(Unit)
                    },
                    onLaunchInstallIntent = { _, _ ->
                        launchedInstaller = true
                        Result.success(Unit)
                    }
                )
            }
        }

        // Start download when permission is not yet granted -> enters PermissionRequired
        composeRule.onNodeWithTag("settings_download_apk_button").performClick()
        composeRule.onNodeWithTag("settings_update_permission_card").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_update_permission_button").performClick()
        assertTrue(openedInstallSettings)
        assertFalse(launchedInstaller)

        // Now test ReadyToInstall triggers system installer directly
        verifiedApk.delete()
    }

    @Test
    fun settingsAppUpdates_readyToInstallLaunchesInstaller() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val verifiedApk = File(updatesDir, "teamflow_update_ready.apk").apply {
            writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x01, 0x02))
        }
        val release = GitHubReleaseInfo(
            tagName = "v1.2.0",
            name = "TeamFlow v1.2.0",
            body = "Release notes",
            assets = emptyList(),
            publishedAt = "2026-12-01T10:30:00Z"
        )
        val info = AvailableUpdateInfo(
            currentVersion = "v1.0.1",
            currentVersionCode = 2L,
            latestVersion = "v1.2.0",
            downloadUrl = "https://github.com/ameerkasim/Teamflow/releases/download/v1.2.0/TeamFlow-v1.2.0.apk",
            assetName = "TeamFlow-v1.2.0.apk",
            assetSizeBytes = 10_000_000L
        )
        var launchedFile: File? = null

        composeRule.setContent {
            TeamFlowTheme {
                AppUpdatesSectionCard(
                    initialState = SettingsAppUpdateState.ReadyToInstall(info, release, verifiedApk),
                    canInstallPackages = { true },
                    onLaunchInstallIntent = { _, file ->
                        launchedFile = file
                        Result.success(Unit)
                    }
                )
            }
        }

        composeRule.onNodeWithTag("settings_update_ready_card").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_update_install_button").performClick()
        assertEquals(verifiedApk, launchedFile)
        verifiedApk.delete()
    }

    @Test
    fun profileAndSettingsScreen_displaysAppUpdatesSection() {
        val profile = UserProfile(
            userId = "u1",
            email = "admin@teamflow.app",
            displayName = "Alex Admin"
        )

        composeRule.setContent {
            TeamFlowTheme {
                ProfileAndSettingsScreen(
                    profile = profile,
                    fallbackName = "Alex Admin",
                    fallbackEmail = "admin@teamflow.app",
                    fallbackPhotoUrl = null,
                    bundle = null,
                    onSaveProfile = { _, _, _, _, _, _ -> },
                    onSignOut = {}
                )
            }
        }

        composeRule.onNodeWithTag("profile_settings_screen")
            .performScrollToNode(hasTestTag("app_updates_section_card"))
        composeRule.onNodeWithTag("app_updates_section_card").assertIsDisplayed()
        composeRule.onNodeWithText("App Updates").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_check_updates_button").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_all_releases_button").assertIsDisplayed()
    }
}
