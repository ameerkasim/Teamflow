package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

object InviteTokenHelper {
    const val DEEP_LINK_SCHEME = "teamflow"
    const val DEEP_LINK_HOST = "invite"
    const val WEB_LINK_HOST = "teamflow.app"
    val ACCEPTED_WEB_LINK_HOSTS = setOf(
        WEB_LINK_HOST,
        "gen-lang-client-0654512471.web.app",
        "gen-lang-client-0654512471.firebaseapp.com"
    )
    const val APP_PACKAGE_NAME = "com.aistudio.teamflow.kxmpzq"
    const val GMAIL_PACKAGE_NAME = "com.google.android.gm"
    const val DEFAULT_APP_DOWNLOAD_URL =
        "https://github.com/ameerkasim/Teamflow/releases/tag/v1.0"
    const val DEFAULT_EXPIRY_DAYS = 7L

    private val secureRandom = SecureRandom()

    fun generateRawToken(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(Locale.US, it) }
    }

    fun hashToken(rawToken: String): String {
        val clean = rawToken.trim()
        if (clean.isEmpty()) return ""
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(clean.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(Locale.US, it) }
    }

    fun normalizeAppDownloadUrl(rawUrl: String?): String {
        val clean = rawUrl?.trim().orEmpty()
        return if (clean.startsWith("https://", ignoreCase = true) ||
            clean.startsWith("http://", ignoreCase = true)
        ) {
            clean
        } else {
            DEFAULT_APP_DOWNLOAD_URL
        }
    }

    fun buildDeepLinkUrl(rawToken: String): String {
        val clean = rawToken.trim()
        return "$DEEP_LINK_SCHEME://$DEEP_LINK_HOST?token=$clean"
    }

    fun buildWebLinkUrl(rawToken: String, appDownloadUrl: String? = null): String {
        val clean = rawToken.trim()
        val normalizedDl = appDownloadUrl?.trim()?.takeIf {
            (it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)) &&
                it != DEFAULT_APP_DOWNLOAD_URL
        }
        return if (normalizedDl != null) {
            "https://$WEB_LINK_HOST/$DEEP_LINK_HOST?token=$clean&dl=${Uri.encode(normalizedDl)}"
        } else {
            "https://$WEB_LINK_HOST/$DEEP_LINK_HOST?token=$clean"
        }
    }

    fun buildAndroidIntentRedirectUrl(
        rawToken: String,
        appDownloadUrl: String = DEFAULT_APP_DOWNLOAD_URL
    ): String {
        val clean = rawToken.trim()
        val fallback = Uri.encode(normalizeAppDownloadUrl(appDownloadUrl))
        return "intent://$DEEP_LINK_HOST?token=$clean#Intent;scheme=$DEEP_LINK_SCHEME;package=$APP_PACKAGE_NAME;S.browser_fallback_url=$fallback;end"
    }

    fun buildInviteEmailSubject(workspaceName: String): String =
        "ISSAC TEAM TASK MANAGEMENT Invitation: Join ${workspaceName.ifBlank { "Workspace" }}"

    fun buildInviteEmailBody(
        workspaceName: String,
        invitedName: String,
        invitedEmail: String,
        roleLabel: String,
        rawToken: String?,
        fallbackInviteLink: String,
        expiresAtLabel: String?,
        appDownloadUrl: String
    ): String {
        val effectiveDownloadUrl = normalizeAppDownloadUrl(appDownloadUrl)
        val cleanToken = rawToken?.trim()?.takeIf { it.isNotBlank() }
            ?: extractTokenFromInput(fallbackInviteLink)
        val clickableWebLink = if (!cleanToken.isNullOrBlank()) {
            buildWebLinkUrl(cleanToken, effectiveDownloadUrl)
        } else {
            fallbackInviteLink
        }
        val directAppLink = if (!cleanToken.isNullOrBlank()) {
            buildDeepLinkUrl(cleanToken)
        } else {
            fallbackInviteLink
        }
        return buildString {
            appendLine("Hi ${invitedName.ifBlank { "there" }},")
            appendLine()
            appendLine("You have been invited to join \"${workspaceName.ifBlank { "ISSAC TEAM TASK MANAGEMENT Workspace" }}\" on ISSAC TEAM TASK MANAGEMENT as $roleLabel.")
            appendLine("Invited Google Account: $invitedEmail")
            if (!expiresAtLabel.isNullOrBlank()) {
                appendLine("Invitation Expires: $expiresAtLabel")
            }
            appendLine()
            appendLine("1) Download ISSAC TEAM TASK MANAGEMENT APK:")
            appendLine(effectiveDownloadUrl)
            appendLine()
            appendLine("2) Join Team (Open directly in the ISSAC TEAM TASK MANAGEMENT App if installed):")
            appendLine(clickableWebLink)
            if (directAppLink != clickableWebLink) {
                appendLine("Direct App URI: $directAppLink")
            }
            appendLine()
            if (!cleanToken.isNullOrBlank()) {
                appendLine("After installing and signing in with Google ($invitedEmail), tap the Join Team link above or open ISSAC TEAM TASK MANAGEMENT -> Join Workspace and paste this link or token:")
                append(cleanToken)
            } else {
                append("After installing and signing in with Google ($invitedEmail), tap the Join Team link above to join.")
            }
        }
    }

    fun createGmailInviteIntent(
        context: Context,
        recipientEmail: String,
        subject: String,
        body: String
    ): Intent {
        val mailtoUri = Uri.parse(
            "mailto:${Uri.encode(recipientEmail.trim())}" +
                "?subject=${Uri.encode(subject)}" +
                "&body=${Uri.encode(body)}"
        )
        val mailIntent = Intent(Intent.ACTION_SENDTO, mailtoUri).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(recipientEmail.trim()))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        val gmailTargeted = Intent(mailIntent).apply {
            setPackage(GMAIL_PACKAGE_NAME)
        }
        return if (gmailTargeted.resolveActivity(context.packageManager) != null) {
            gmailTargeted
        } else {
            Intent.createChooser(mailIntent, "Send Invitation via Email")
        }
    }

    fun openGmailInviteComposer(
        context: Context,
        recipientEmail: String,
        subject: String,
        body: String
    ): Boolean = runCatching {
        context.startActivity(createGmailInviteIntent(context, recipientEmail, subject, body))
        true
    }.getOrElse {
        runCatching {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_EMAIL, arrayOf(recipientEmail.trim()))
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
            }
            context.startActivity(Intent.createChooser(fallback, "Send Invitation via Email"))
            true
        }.getOrDefault(false)
    }

    fun isTeamFlowInviteUrl(rawInput: String?): Boolean {
        val trimmed = rawInput?.trim()?.takeIf { it.isNotBlank() } ?: return false
        if (trimmed.startsWith("intent://$DEEP_LINK_HOST", ignoreCase = true) &&
            trimmed.contains("scheme=$DEEP_LINK_SCHEME", ignoreCase = true)
        ) {
            return true
        }
        return runCatching {
            val uri = Uri.parse(trimmed)
            val isCustomScheme = uri.scheme.equals(DEEP_LINK_SCHEME, ignoreCase = true) &&
                uri.host.equals(DEEP_LINK_HOST, ignoreCase = true)
            val isHttpsLink = (uri.scheme.equals("https", ignoreCase = true) ||
                uri.scheme.equals("http", ignoreCase = true)) &&
                ACCEPTED_WEB_LINK_HOSTS.any { uri.host.equals(it, ignoreCase = true) } &&
                (uri.path?.startsWith("/$DEEP_LINK_HOST", ignoreCase = true) == true)
            isCustomScheme || isHttpsLink
        }.getOrDefault(false)
    }

    fun extractTokenFromQrCode(rawQrText: String?): String? {
        val trimmed = rawQrText?.trim()?.takeIf { it.isNotBlank() } ?: return null
        if (!isTeamFlowInviteUrl(trimmed)) return null
        return extractTokenFromInput(trimmed)
    }

    fun extractTokenFromInput(rawInput: String?): String? {
        val trimmed = rawInput?.trim()?.takeIf { it.isNotBlank() } ?: return null
        if (trimmed.contains("://") || trimmed.contains("token=")) {
            if (!isTeamFlowInviteUrl(trimmed)) return null

            val uriToken = runCatching {
                extractTokenFromUri(Uri.parse(trimmed))
            }.getOrNull()?.trim()?.takeIf { it.length in 16..128 }
            if (!uriToken.isNullOrBlank()) return uriToken

            val match = Regex("[?&]token=([^&#\\s]+)").find(trimmed)
            val rawQueryToken = match?.groupValues?.getOrNull(1)?.trim()
            if (!rawQueryToken.isNullOrBlank()) {
                val decoded = runCatching { Uri.decode(rawQueryToken) }.getOrDefault(rawQueryToken).trim()
                if (decoded.length in 16..128 && decoded.matches(Regex("^[A-Za-z0-9_\\-=]+$"))) {
                    return decoded
                }
            }
            return null
        }
        return if (trimmed.length in 16..128 && trimmed.matches(Regex("^[A-Za-z0-9_\\-=]+$"))) {
            trimmed
        } else {
            null
        }
    }

    fun extractTokenFromIntent(intent: Intent?): String? {
        val data = intent?.data ?: return null
        return extractTokenFromUri(data)
    }

    fun extractTokenFromUri(uri: Uri?): String? {
        if (uri == null) return null
        val isCustomScheme = uri.scheme.equals(DEEP_LINK_SCHEME, ignoreCase = true) &&
            uri.host.equals(DEEP_LINK_HOST, ignoreCase = true)
        val isHttpsLink = (uri.scheme.equals("https", ignoreCase = true) || uri.scheme.equals("http", ignoreCase = true)) &&
            ACCEPTED_WEB_LINK_HOSTS.any { uri.host.equals(it, ignoreCase = true) } &&
            (uri.path?.startsWith("/$DEEP_LINK_HOST", ignoreCase = true) == true)

        if (!isCustomScheme && !isHttpsLink) return null

        val queryToken = uri.getQueryParameter("token")?.trim()
        if (!queryToken.isNullOrBlank()) return queryToken

        val lastSegment = uri.lastPathSegment?.trim()
        return if (!lastSegment.isNullOrBlank() && !lastSegment.equals(DEEP_LINK_HOST, ignoreCase = true)) {
            lastSegment
        } else {
            null
        }
    }

    fun computeExpiryMillis(days: Long, nowMillis: Long = System.currentTimeMillis()): Long {
        val boundedDays = days.coerceIn(1L, 90L)
        return nowMillis + boundedDays * 24L * 60L * 60L * 1000L
    }

    fun isExpired(expiresAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): Boolean {
        return expiresAtMillis > 0L && nowMillis > expiresAtMillis
    }

    fun maskEmail(email: String): String {
        val clean = email.trim().lowercase()
        val atIdx = clean.indexOf('@')
        if (atIdx <= 1) return clean
        val local = clean.substring(0, atIdx)
        val domain = clean.substring(atIdx)
        return "${local.first()}***${local.last()}$domain"
    }
}
