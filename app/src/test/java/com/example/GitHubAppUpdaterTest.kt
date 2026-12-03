package com.example

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.ui.components.AppUpdateDialog
import com.example.ui.theme.TeamFlowTheme
import com.example.update.AppUpdateUiState
import com.example.update.AvailableUpdateInfo
import com.example.update.GitHubAppUpdater
import com.example.update.GitHubReleaseAsset
import com.example.update.PackageManagerApkVerifier
import com.example.update.ParsedApkArchiveMetadata
import com.example.update.VersionComparator
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GitHubAppUpdaterTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    @After
    fun resetRobolectricFileProviderCache() {
        runCatching {
            val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
    }

    private fun sampleReleaseJson(
        tagName: String,
        apkUrl: String = "https://github.com/ameerkasim/Teamflow/releases/download/$tagName/TeamFlow-$tagName.apk",
        apkName: String = "TeamFlow-$tagName.apk",
        draft: Boolean = false,
        prerelease: Boolean = false
    ): String = """
        {
          "tag_name": "$tagName",
          "name": "TeamFlow $tagName",
          "draft": $draft,
          "prerelease": $prerelease,
          "body": "Performance improvements and bug fixes.",
          "assets": [
            {
              "name": "checksums.txt",
              "content_type": "text/plain",
              "browser_download_url": "https://github.com/ameerkasim/Teamflow/releases/download/$tagName/checksums.txt",
              "size": 256
            },
            {
              "name": "$apkName",
              "content_type": "application/vnd.android.package-archive",
              "browser_download_url": "$apkUrl",
              "size": 12582912
            }
          ]
        }
    """.trimIndent()

    @Test
    fun versionComparator_detectsNewerFutureReleasesAcrossAllFormats() {
        assertTrue(VersionComparator.isNewerVersion("v1.0.1", "1.0"))
        assertTrue(VersionComparator.isNewerVersion("v1.0.1", "v1.0"))
        assertTrue(VersionComparator.isNewerVersion("v1.1.0", "1.0"))
        assertTrue(VersionComparator.isNewerVersion("v1.2.0", "v1.1.0"))
        assertTrue(VersionComparator.isNewerVersion("v1.10.0", "v1.2.0"))

        assertFalse(VersionComparator.isNewerVersion("v1.0", "1.0"))
        assertFalse(VersionComparator.isNewerVersion("v1.0.0", "1.0"))
        assertFalse(VersionComparator.isNewerVersion("v1.0", "1.0.1"))
        assertFalse(VersionComparator.isNewerVersion("v1.0.1", "v1.0.1"))
        assertFalse(VersionComparator.isNewerVersion("v1.1.0-beta.1", "1.1.0"))
        assertFalse(VersionComparator.isNewerVersion("invalid-tag", "1.0"))
    }

    @Test
    fun existingV10User_detectsNewerTestReleaseAndNoPopupOnSameVersion() {
        // Existing v1.0 release returns no update popup
        val sameVersionUpdate = GitHubAppUpdater.evaluateReleaseForUpdate(
            releaseJson = sampleReleaseJson("v1.0"),
            currentVersionName = "1.0",
            currentVersionCode = 1L
        )
        assertNull(sameVersionUpdate)

        // Newer v1.0.1 and v1.1.0 releases are detected dynamically from GitHub API payload
        val v101Update = GitHubAppUpdater.evaluateReleaseForUpdate(
            releaseJson = sampleReleaseJson("v1.0.1"),
            currentVersionName = "1.0",
            currentVersionCode = 1L
        )
        assertNotNull(v101Update)
        assertEquals("v1.0", v101Update!!.currentVersion)
        assertEquals("v1.0.1", v101Update.latestVersion)
        assertEquals(
            "https://github.com/ameerkasim/Teamflow/releases/download/v1.0.1/TeamFlow-v1.0.1.apk",
            v101Update.downloadUrl
        )

        val v120Update = GitHubAppUpdater.evaluateReleaseForUpdate(
            releaseJson = sampleReleaseJson("v1.2.0"),
            currentVersionName = "1.0",
            currentVersionCode = 1L
        )
        assertNotNull(v120Update)
        assertEquals("v1.2.0", v120Update!!.latestVersion)

        // Draft / prerelease / malformed payloads never trigger a crash or popup
        assertNull(
            GitHubAppUpdater.evaluateReleaseForUpdate(
                releaseJson = sampleReleaseJson("v1.3.0", prerelease = true),
                currentVersionName = "1.0",
                currentVersionCode = 1L
            )
        )
        assertNull(
            GitHubAppUpdater.evaluateReleaseForUpdate(
                releaseJson = "{not valid json}",
                currentVersionName = "1.0",
                currentVersionCode = 1L
            )
        )
    }

    @Test
    fun selectApkAsset_ignoresNonHttpsAndPrefersReleaseApk() {
        val selected = GitHubAppUpdater.selectApkAsset(
            listOf(
                GitHubReleaseAsset("app-debug.apk", "application/vnd.android.package-archive", "https://example.com/app-debug.apk", 100L),
                GitHubReleaseAsset("TeamFlow.apk.idsig", "application/octet-stream", "https://example.com/TeamFlow.apk.idsig", 50L),
                GitHubReleaseAsset("TeamFlow-v1.1.0-release.apk", "application/vnd.android.package-archive", "https://example.com/TeamFlow-v1.1.0-release.apk", 9000L),
                GitHubReleaseAsset("insecure.apk", "application/vnd.android.package-archive", "http://example.com/insecure.apk", 9000L)
            )
        )
        assertNotNull(selected)
        assertEquals("TeamFlow-v1.1.0-release.apk", selected!!.name)

        val insecureOnly = GitHubAppUpdater.selectApkAsset(
            listOf(
                GitHubReleaseAsset("insecure.apk", "application/vnd.android.package-archive", "http://example.com/insecure.apk", 9000L)
            )
        )
        assertNull(insecureOnly)
    }

    @Test
    fun apkCompatibilityVerifier_enforcesPackageIdVersionAndSigningKey() {
        val validCert = setOf("abcdef1234567890")

        val valid = PackageManagerApkVerifier.validateCompatibility(
            expectedPackageName = "com.aistudio.teamflow.kxmpzq",
            installedCertSha256 = validCert,
            minRequiredVersionCode = 1L,
            archive = ParsedApkArchiveMetadata(
                packageName = "com.aistudio.teamflow.kxmpzq",
                versionCode = 2L,
                versionName = "1.0.1",
                signingCertSha256 = validCert
            )
        )
        assertTrue(valid.isSuccess)

        val wrongPackage = PackageManagerApkVerifier.validateCompatibility(
            expectedPackageName = "com.aistudio.teamflow.kxmpzq",
            installedCertSha256 = validCert,
            minRequiredVersionCode = 1L,
            archive = ParsedApkArchiveMetadata(
                packageName = "com.other.fakeapp",
                versionCode = 2L,
                versionName = "1.0.1",
                signingCertSha256 = validCert
            )
        )
        assertTrue(wrongPackage.isFailure)

        val downgrade = PackageManagerApkVerifier.validateCompatibility(
            expectedPackageName = "com.aistudio.teamflow.kxmpzq",
            installedCertSha256 = validCert,
            minRequiredVersionCode = 2L,
            archive = ParsedApkArchiveMetadata(
                packageName = "com.aistudio.teamflow.kxmpzq",
                versionCode = 1L,
                versionName = "1.0",
                signingCertSha256 = validCert
            )
        )
        assertTrue(downgrade.isFailure)

        val mismatchedCert = PackageManagerApkVerifier.validateCompatibility(
            expectedPackageName = "com.aistudio.teamflow.kxmpzq",
            installedCertSha256 = validCert,
            minRequiredVersionCode = 1L,
            archive = ParsedApkArchiveMetadata(
                packageName = "com.aistudio.teamflow.kxmpzq",
                versionCode = 2L,
                versionName = "1.0.1",
                signingCertSha256 = setOf("different_key_sha256")
            )
        )
        assertTrue(mismatchedCert.isFailure)
    }

    @Test
    fun verify_rejectsCorruptNonApkFile() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val corruptFile = File(updatesDir, "corrupt.apk").apply {
            writeText("<html>not an apk</html>")
        }

        val result = PackageManagerApkVerifier.verify(context, corruptFile, minRequiredVersionCode = 1L)
        assertTrue(result.isFailure)
        corruptFile.delete()
    }

    @Test
    fun createInstallApkIntent_usesFileProviderContentUriAndReadGrant() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val apkFile = File(updatesDir, "teamflow_update.apk").apply {
            writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
        }

        val intent = GitHubAppUpdater.createInstallApkIntent(context, apkFile)
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("application/vnd.android.package-archive", intent.type)
        assertTrue(intent.data.toString().startsWith("content://${context.packageName}.fileprovider/"))
        assertTrue((intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        assertTrue((intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)

        apkFile.delete()
    }

    @Test
    fun appUpdateDialog_displaysExactCopyVersionsAndHandlesUpdateOrLater() {
        val info = AvailableUpdateInfo(
            currentVersion = "v1.0",
            currentVersionCode = 1L,
            latestVersion = "v1.1.0",
            downloadUrl = "https://github.com/ameerkasim/Teamflow/releases/download/v1.1.0/TeamFlow-v1.1.0.apk",
            assetName = "TeamFlow-v1.1.0.apk",
            assetSizeBytes = 10_485_760L
        )
        var updateNowClicked = false
        var dismissed = false

        composeRule.setContent {
            TeamFlowTheme {
                var state by remember { mutableStateOf<AppUpdateUiState>(AppUpdateUiState.Available(info)) }
                AppUpdateDialog(
                    state = state,
                    onUpdateNow = {
                        updateNowClicked = true
                        state = AppUpdateUiState.Downloading(
                            info = it,
                            bytesDownloaded = 4_718_592L,
                            totalBytes = 10_485_760L,
                            progressFraction = 0.45f
                        )
                    },
                    onRetry = {},
                    onOpenInstallSettings = { _, _ -> },
                    onInstallReadyApk = { _, _ -> },
                    onDismissLater = {
                        dismissed = true
                        state = AppUpdateUiState.Idle
                    }
                )
            }
        }

        composeRule.onNodeWithTag("app_update_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("update_dialog_title")
            .assertIsDisplayed()
            .assertTextContains("New Update Available!")
        composeRule.onNodeWithTag("update_dialog_message")
            .assertIsDisplayed()
            .assertTextContains(
                "A new version of ISSAC TEAM TASK MANAGEMENT is available. Update now to get the latest features, improvements and bug fixes."
            )
        composeRule.onNodeWithTag("update_current_version_text").assertTextContains("v1.0")
        composeRule.onNodeWithTag("update_latest_version_text").assertTextContains("v1.1.0")
        composeRule.onNodeWithText("Update Now").assertIsDisplayed()
        composeRule.onNodeWithText("Later").assertIsDisplayed()

        // Clicking Update Now switches to download progress display
        composeRule.onNodeWithTag("update_now_button").performClick()
        assertTrue(updateNowClicked)
        composeRule.onNodeWithTag("update_progress_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("update_progress_text").assertTextContains("45%", substring = true)

        // Clicking Later dismisses the popup cleanly
        composeRule.onNodeWithTag("update_later_button").performClick()
        assertTrue(dismissed)
        composeRule.onNodeWithTag("app_update_dialog").assertDoesNotExist()
    }

    @Test
    fun appUpdateDialog_errorStateShowsRetryAndHandlesRetryClick() {
        val info = AvailableUpdateInfo(
            currentVersion = "v1.0",
            currentVersionCode = 1L,
            latestVersion = "v1.1.0",
            downloadUrl = "https://github.com/ameerkasim/Teamflow/releases/download/v1.1.0/TeamFlow-v1.1.0.apk",
            assetName = "TeamFlow-v1.1.0.apk",
            assetSizeBytes = 10_485_760L
        )
        var retried = false

        composeRule.setContent {
            TeamFlowTheme {
                AppUpdateDialog(
                    state = AppUpdateUiState.Error(
                        info = info,
                        message = "Download was interrupted before completion. Please retry."
                    ),
                    onUpdateNow = {},
                    onRetry = { retried = true },
                    onOpenInstallSettings = { _, _ -> },
                    onInstallReadyApk = { _, _ -> },
                    onDismissLater = {}
                )
            }
        }

        composeRule.onNodeWithTag("update_error_text")
            .assertIsDisplayed()
            .assertTextContains("Download was interrupted", substring = true)
        composeRule.onNodeWithTag("update_retry_button")
            .assertIsDisplayed()
            .performClick()
        assertTrue(retried)
    }
}
