package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.WorkspacePreferences
import com.example.data.model.InvitationStatus
import com.example.data.model.InviteLinkLookup
import com.example.data.model.MemberRole
import com.example.data.model.Team
import com.example.data.model.TeamInvitation
import com.example.data.model.TeamMember
import com.example.data.repository.TeamRepository
import com.example.util.InviteTokenHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TeamFlowInviteAndWorkspaceTest {

    @Test
    fun `invite token helper generates unique cryptographically sized tokens and deterministic sha256 hashes`() {
        val token1 = InviteTokenHelper.generateRawToken()
        val token2 = InviteTokenHelper.generateRawToken()
        assertEquals(64, token1.length)
        assertEquals(64, token2.length)
        assertNotEquals(token1, token2)
        assertTrue(token1.matches(Regex("^[0-9a-f]{64}$")))

        val hash1a = InviteTokenHelper.hashToken(token1)
        val hash1b = InviteTokenHelper.hashToken("  $token1  ")
        assertEquals(64, hash1a.length)
        assertEquals(hash1a, hash1b)
        assertNotEquals(token1, hash1a)
        assertEquals("", InviteTokenHelper.hashToken("   "))
    }

    @Test
    fun `invite token helper builds and extracts tokens from deep links web links intents and raw tokens`() {
        val token = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        val deepLink = InviteTokenHelper.buildDeepLinkUrl(token)
        val webLink = InviteTokenHelper.buildWebLinkUrl(token)

        assertEquals("teamflow://invite?token=$token", deepLink)
        assertEquals("https://teamflow.app/invite?token=$token", webLink)

        assertEquals(token, InviteTokenHelper.extractTokenFromInput(deepLink))
        assertEquals(token, InviteTokenHelper.extractTokenFromInput(webLink))
        assertEquals(token, InviteTokenHelper.extractTokenFromInput(token))
        assertNull(InviteTokenHelper.extractTokenFromInput("short"))
        assertNull(InviteTokenHelper.extractTokenFromInput("   "))

        val deepIntent = Intent(Intent.ACTION_VIEW, Uri.parse(deepLink))
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(webLink))
        val otherIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://evil.example.com/invite?token=$token"))

        assertEquals(token, InviteTokenHelper.extractTokenFromIntent(deepIntent))
        assertEquals(token, InviteTokenHelper.extractTokenFromIntent(webIntent))
        assertNull(InviteTokenHelper.extractTokenFromIntent(otherIntent))
        assertNull(InviteTokenHelper.extractTokenFromIntent(null))
    }

    @Test
    fun `invite expiry and email masking helpers handle edge cases cleanly`() {
        val now = 1_700_000_000_000L
        val expiry7d = InviteTokenHelper.computeExpiryMillis(days = 7, nowMillis = now)
        assertEquals(now + 7L * 24L * 3600L * 1000L, expiry7d)
        assertFalse(InviteTokenHelper.isExpired(expiry7d, now))
        assertTrue(InviteTokenHelper.isExpired(expiry7d, expiry7d + 1L))
        assertFalse(InviteTokenHelper.isExpired(0L, now))

        assertEquals("a***e@teamflow.app", InviteTokenHelper.maskEmail("Alice@TeamFlow.app"))
        assertEquals("a***b@x.io", InviteTokenHelper.maskEmail("ab@x.io"))
    }

    @Test
    fun `team rbac helpers resolve owner co-admin and member roles accurately`() {
        val legacyTeam = Team(
            id = "t1",
            name = "Legacy Studio",
            adminUid = "owner_1",
            memberUids = listOf("owner_1", "coadmin_1", "mem_1")
        )
        assertEquals("owner_1", legacyTeam.effectiveOwnerUid)
        assertTrue(legacyTeam.isOwner("owner_1"))
        assertTrue(legacyTeam.isPrivileged("owner_1"))
        assertFalse(legacyTeam.isPrivileged("mem_1"))

        val upgradedTeam = legacyTeam.copy(
            ownerUid = "owner_2",
            adminUids = listOf("owner_2", "coadmin_1")
        )
        assertEquals("owner_2", upgradedTeam.effectiveOwnerUid)
        assertEquals(MemberRole.OWNER, upgradedTeam.roleFor("owner_2"))
        assertEquals(MemberRole.ADMIN, upgradedTeam.roleFor("coadmin_1"))
        assertEquals(MemberRole.ADMIN, upgradedTeam.roleFor("owner_1")) // legacy adminUid fallback in effectiveAdminUids
        assertEquals(MemberRole.MEMBER, upgradedTeam.roleFor("mem_1"))

        val coAdminMember = TeamMember(uid = "coadmin_1", role = MemberRole.MEMBER.name)
        assertEquals(MemberRole.ADMIN, coAdminMember.effectiveRole(upgradedTeam))
    }

    @Test
    fun `invitation and lookup models compute effective status with expiration`() {
        val now = 1_700_000_000_000L
        val activeInvite = TeamInvitation(
            id = "i1",
            status = InvitationStatus.PENDING.name,
            expiresAtMillis = now + 60_000L
        )
        val expiredInvite = TeamInvitation(
            id = "i2",
            status = InvitationStatus.PENDING.name,
            expiresAtMillis = now - 1_000L
        )
        val revokedInvite = TeamInvitation(
            id = "i3",
            status = InvitationStatus.REVOKED.name,
            expiresAtMillis = now + 60_000L
        )

        assertEquals(InvitationStatus.PENDING, activeInvite.effectiveStatus(now))
        assertTrue(activeInvite.isActivePending(now))
        assertEquals(InvitationStatus.EXPIRED, expiredInvite.effectiveStatus(now))
        assertFalse(expiredInvite.isActivePending(now))
        assertEquals(InvitationStatus.REVOKED, revokedInvite.effectiveStatus(now))
        assertFalse(revokedInvite.isActivePending(now))

        val lookupExpired = InviteLinkLookup(
            tokenHash = "h1",
            status = InvitationStatus.PENDING.name,
            expiresAtMillis = now - 100L
        )
        assertEquals(InvitationStatus.EXPIRED, lookupExpired.effectiveStatus(now))
    }

    @Test
    fun `workspace preferences persists active team per user across reads`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = WorkspacePreferences(context)

        prefs.saveActiveTeamId("uid_alpha", "team_123")
        prefs.saveActiveTeamId("uid_beta", "team_999")

        assertEquals("team_123", prefs.observeActiveTeamId("uid_alpha").first())
        assertEquals("team_999", prefs.observeActiveTeamId("uid_beta").first())

        prefs.saveActiveTeamId("uid_alpha", null)
        assertNull(prefs.observeActiveTeamId("uid_alpha").first())
        assertEquals("team_999", prefs.observeActiveTeamId("uid_beta").first())
    }

    @Test
    fun `app download url normalization and web intent redirect urls include fallback cleanly`() {
        val token = "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789"
        val customDownload = "https://releases.teamflow.example.com/teamflow-latest.apk"

        assertEquals(
            InviteTokenHelper.DEFAULT_APP_DOWNLOAD_URL,
            InviteTokenHelper.normalizeAppDownloadUrl(null)
        )
        assertEquals(
            InviteTokenHelper.DEFAULT_APP_DOWNLOAD_URL,
            InviteTokenHelper.normalizeAppDownloadUrl("   ")
        )
        assertEquals(
            InviteTokenHelper.DEFAULT_APP_DOWNLOAD_URL,
            InviteTokenHelper.normalizeAppDownloadUrl("ftp://invalid.example.com/app.apk")
        )
        assertEquals(
            customDownload,
            InviteTokenHelper.normalizeAppDownloadUrl("  $customDownload  ")
        )

        val webWithCustomDl = InviteTokenHelper.buildWebLinkUrl(token, customDownload)
        assertTrue(webWithCustomDl.startsWith("https://teamflow.app/invite?token=$token&dl="))
        assertEquals(token, InviteTokenHelper.extractTokenFromInput(webWithCustomDl))
        assertEquals(token, InviteTokenHelper.extractTokenFromIntent(Intent(Intent.ACTION_VIEW, Uri.parse(webWithCustomDl))))

        val intentRedirect = InviteTokenHelper.buildAndroidIntentRedirectUrl(token, customDownload)
        assertTrue(intentRedirect.startsWith("intent://invite?token=$token#Intent;scheme=teamflow;package=${InviteTokenHelper.APP_PACKAGE_NAME};S.browser_fallback_url="))
        assertTrue(intentRedirect.endsWith(";end"))
        assertEquals(token, InviteTokenHelper.extractTokenFromInput(intentRedirect))
    }

    @Test
    fun `gmail invite email body and intent include clickable redirect link deep link download option and token`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val token = "fedcba9876543210fedcba9876543210fedcba9876543210fedcba9876543210"
        val customDownload = "https://releases.teamflow.example.com/teamflow.apk"

        val subject = InviteTokenHelper.buildInviteEmailSubject("Product Studio")
        assertEquals("ISSAC TEAM TASK MANAGEMENT Invitation: Join Product Studio", subject)

        val body = InviteTokenHelper.buildInviteEmailBody(
            workspaceName = "Product Studio",
            invitedName = "Amina",
            invitedEmail = "amina@gmail.com",
            roleLabel = "Member",
            rawToken = token,
            fallbackInviteLink = InviteTokenHelper.buildDeepLinkUrl(token),
            expiresAtLabel = "Dec 01, 2026",
            appDownloadUrl = customDownload
        )
        assertTrue(body.contains("Hi Amina,"))
        assertTrue(body.contains("https://teamflow.app/invite?token=$token"))
        assertTrue(body.contains("teamflow://invite?token=$token"))
        assertTrue(body.contains(customDownload))
        assertTrue(body.contains(token))

        val intent = InviteTokenHelper.createGmailInviteIntent(
            context = context,
            recipientEmail = "amina@gmail.com",
            subject = subject,
            body = body
        )
        @Suppress("DEPRECATION")
        val targetMailIntent = if (intent.action == Intent.ACTION_CHOOSER) {
            intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        } else {
            intent
        }
        assertEquals(Intent.ACTION_SENDTO, targetMailIntent?.action)
        assertTrue(targetMailIntent?.dataString?.startsWith("mailto:amina%40gmail.com") == true)
        assertEquals(subject, targetMailIntent?.getStringExtra(Intent.EXTRA_SUBJECT))
        assertEquals(body, targetMailIntent?.getStringExtra(Intent.EXTRA_TEXT))
    }

    @Test
    fun `default apk download url points to github release v1_0`() {
        assertEquals(
            "https://github.com/ameerkasim/Teamflow/releases/tag/v1.0",
            InviteTokenHelper.DEFAULT_APP_DOWNLOAD_URL
        )
    }

    @Test
    fun `gmail invite email body contains default github release download and join team link`() {
        val token = "fedcba9876543210fedcba9876543210fedcba9876543210fedcba9876543210"
        val body = InviteTokenHelper.buildInviteEmailBody(
            workspaceName = "Engineering",
            invitedName = "Kasim",
            invitedEmail = "kasim@gmail.com",
            roleLabel = "Member",
            rawToken = token,
            fallbackInviteLink = InviteTokenHelper.buildDeepLinkUrl(token),
            expiresAtLabel = "Dec 10, 2026",
            appDownloadUrl = InviteTokenHelper.DEFAULT_APP_DOWNLOAD_URL
        )

        assertTrue(body.contains("1) Download ISSAC TEAM TASK MANAGEMENT APK:"))
        assertTrue(body.contains("https://github.com/ameerkasim/Teamflow/releases/tag/v1.0"))
        assertTrue(body.contains("2) Join Team (Open directly in the ISSAC TEAM TASK MANAGEMENT App if installed):"))
        assertTrue(body.contains("https://teamflow.app/invite?token=$token"))
    }

    @Test
    fun `workspace preferences persists and resets custom app download url per workspace`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = WorkspacePreferences(context)

        assertEquals(
            InviteTokenHelper.DEFAULT_APP_DOWNLOAD_URL,
            prefs.observeAppDownloadUrl("team_dl_1").first()
        )

        val customUrl = "https://cdn.example.com/builds/teamflow-v2.apk"
        prefs.saveAppDownloadUrl("team_dl_1", customUrl)
        assertEquals(customUrl, prefs.observeAppDownloadUrl("team_dl_1").first())

        prefs.saveAppDownloadUrl("team_dl_1", "")
        assertEquals(
            InviteTokenHelper.DEFAULT_APP_DOWNLOAD_URL,
            prefs.observeAppDownloadUrl("team_dl_1").first()
        )
    }

    @Test
    fun `authenticated display name and per-uid personal workspace helpers isolate users cleanly`() {
        assertEquals(
            "Amina Rahman",
            TeamRepository.resolveAuthenticatedDisplayName("  Amina Rahman ", "amina@example.com")
        )
        assertEquals(
            "marcus.chen",
            TeamRepository.resolveAuthenticatedDisplayName("   ", "marcus.chen@example.com")
        )
        assertEquals(
            "Issac TTM Member",
            TeamRepository.resolveAuthenticatedDisplayName(null, null)
        )

        // Placeholder profile names yield to authenticated Google displayName, while custom user edits stay intact
        assertEquals(
            "Amina Rahman",
            TeamRepository.resolveEffectiveDisplayName("Issac TTM User", "Amina Rahman", "amina@example.com")
        )
        assertEquals(
            "Amina Rahman",
            TeamRepository.resolveEffectiveDisplayName("TeamFlow User", "Amina Rahman", "amina@example.com")
        )
        assertEquals(
            "Amina Rahman",
            TeamRepository.resolveEffectiveDisplayName("amina", "Amina Rahman", "amina@example.com")
        )
        assertEquals(
            "Amina R.",
            TeamRepository.resolveEffectiveDisplayName("Amina R.", "Amina Rahman", "amina@example.com")
        )

        // Distinct Firebase UIDs produce separate personal workspace IDs & user-specific names
        val uidOne = "uidAlpha123"
        val uidTwo = "uidBeta456"
        val wsIdOne = TeamRepository.personalWorkspaceIdForUid(uidOne)
        val wsIdTwo = TeamRepository.personalWorkspaceIdForUid(uidTwo)
        assertEquals("personal_uidAlpha123", wsIdOne)
        assertEquals("personal_uidBeta456", wsIdTwo)
        assertNotEquals(wsIdOne, wsIdTwo)

        assertEquals(
            "Amina Rahman's Workspace",
            TeamRepository.buildPersonalWorkspaceName("Amina Rahman", "amina@example.com")
        )
        assertEquals(
            "Lucas' Workspace",
            TeamRepository.buildPersonalWorkspaceName("Lucas", "lucas@example.com")
        )
        assertEquals(
            "Personal Workspace",
            TeamRepository.buildPersonalWorkspaceName(null, null)
        )
    }

    @Test
    fun `qr scanner helper decodes transparent png, tall padded phone screenshot, tiny qr, and rejects invalid formats`() {
        val rawToken = "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789"
        val webInvite = "https://gen-lang-client-0654512471.web.app/invite?token=$rawToken"

        // 1. Transparent PNG background (dark modules on alpha=0 transparent pixels)
        val transparentQr = com.example.util.QrCodeGenerator.generateQrBitmap(
            content = webInvite,
            sizePx = 320,
            darkColor = android.graphics.Color.BLACK,
            lightColor = android.graphics.Color.TRANSPARENT
        )!!
        val transparentResult = com.example.util.QrCodeScannerHelper.decodeTeamFlowInviteFromBitmap(transparentQr)
        assertTrue("Transparent PNG QR should decode cleanly", transparentResult.isSuccess)
        assertEquals(rawToken, transparentResult.getOrNull())

        // 2. Tall 1080x2200 phone screenshot with dark UI chrome and an inner QR card in upper-middle half
        val screenshot = android.graphics.Bitmap.createBitmap(1080, 2200, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(screenshot)
        canvas.drawColor(android.graphics.Color.rgb(244, 242, 240))
        val headerPaint = android.graphics.Paint().apply { color = android.graphics.Color.rgb(23, 23, 23) }
        canvas.drawRect(0f, 0f, 1080f, 160f, headerPaint)
        val embeddedQr = com.example.util.QrCodeGenerator.generateQrBitmap(
            content = InviteTokenHelper.buildDeepLinkUrl(rawToken),
            sizePx = 420
        )!!
        canvas.drawBitmap(embeddedQr, 330f, 480f, null)

        val screenshotResult = com.example.util.QrCodeScannerHelper.decodeTeamFlowInviteFromBitmap(screenshot)
        assertTrue("Tall padded mobile screenshot should decode cleanly", screenshotResult.isSuccess)
        assertEquals(rawToken, screenshotResult.getOrNull())

        // 3. Tiny low-res QR (110x110) upscaled cleanly
        val tinyQr = com.example.util.QrCodeGenerator.generateQrBitmap(webInvite, sizePx = 110)!!
        val tinyResult = com.example.util.QrCodeScannerHelper.decodeTeamFlowInviteFromBitmap(tinyQr)
        assertTrue("Small QR thumbnail should upscale and decode", tinyResult.isSuccess)
        assertEquals(rawToken, tinyResult.getOrNull())

        // 4. Magic-byte format sniffing for JPEG/PNG/WEBP vs unknown
        assertEquals(
            com.example.util.QrCodeScannerHelper.DetectedImageFormat.JPEG,
            com.example.util.QrCodeScannerHelper.sniffImageFormat(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()))
        )
        assertEquals(
            com.example.util.QrCodeScannerHelper.DetectedImageFormat.PNG,
            com.example.util.QrCodeScannerHelper.sniffImageFormat(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        )
        assertEquals(
            com.example.util.QrCodeScannerHelper.DetectedImageFormat.WEBP,
            com.example.util.QrCodeScannerHelper.sniffImageFormat("RIFF0000WEBP".toByteArray())
        )
        assertEquals(
            com.example.util.QrCodeScannerHelper.DetectedImageFormat.UNKNOWN,
            com.example.util.QrCodeScannerHelper.sniffImageFormat("%PDF-1.7".toByteArray())
        )
    }
}
