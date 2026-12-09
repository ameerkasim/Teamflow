package com.example.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.MainActivity
import com.example.R
import com.example.data.model.TaskAttachment
import com.example.notifications.FcmPayloadParser
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

object NetworkMonitor {
    fun observeIsOnline(context: Context): Flow<Boolean> = callbackFlow {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

        fun checkCurrent(): Boolean {
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }

        trySend(checkCurrent())

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(true)
            }

            override fun onLost(network: Network) {
                trySend(checkCurrent())
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                trySend(networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
            }
        }

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        cm.registerNetworkCallback(request, callback)
        awaitClose {
            try {
                cm.unregisterNetworkCallback(callback)
            } catch (_: Exception) {
            }
        }
    }
}

object LocalNotificationHelper {
    private const val CHANNEL_ID = FcmPayloadParser.CHANNEL_ID_ALERTS
    private const val PREFS_NAME = "issac_ttm_shown_notifs"
    private const val PREFS_KEY_IDS = "recent_doc_ids"
    private const val MAX_RECENT_DOC_IDS = 150
    private val recentDocIds = LinkedHashSet<String>()

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val channels = listOf(
                NotificationChannel(
                    FcmPayloadParser.CHANNEL_ID_ASSIGNMENTS,
                    "Task Assignments",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Real-time alerts when you are assigned a new task"
                    enableVibration(true)
                },
                NotificationChannel(
                    FcmPayloadParser.CHANNEL_ID_APPROVALS,
                    "Task Approvals",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Real-time alerts when a submitted task is approved"
                    enableVibration(true)
                },
                NotificationChannel(
                    CHANNEL_ID,
                    "ISSAC TEAM TASK MANAGEMENT Workspace Alerts",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Task updates, deadlines, and team announcements"
                }
            )
            manager.createNotificationChannels(channels)
        }
    }

    fun ensureChannel(context: Context) {
        ensureChannels(context)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    internal fun buildNotificationTag(notificationDocId: String?): String? {
        val clean = notificationDocId?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return "teamflow_$clean"
    }

    private fun isTagAlreadyActive(context: Context, tag: String): Boolean {
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return false
        return runCatching {
            mgr.activeNotifications.any { it.tag == tag }
        }.getOrDefault(false)
    }

    internal fun markDocDisplayedIfFresh(context: Context, notificationDocId: String?): Boolean {
        val clean = notificationDocId?.trim()?.takeIf { it.isNotBlank() } ?: return true
        val tag = "teamflow_$clean"
        if (isTagAlreadyActive(context, tag)) return false
        synchronized(recentDocIds) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (recentDocIds.isEmpty()) {
                val persisted = prefs.getString(PREFS_KEY_IDS, "")
                    .orEmpty()
                    .split('\n')
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                recentDocIds.addAll(persisted)
            }
            if (clean in recentDocIds) return false
            while (recentDocIds.size >= MAX_RECENT_DOC_IDS) {
                val oldest = recentDocIds.firstOrNull() ?: break
                recentDocIds.remove(oldest)
            }
            recentDocIds.add(clean)
            prefs.edit().putString(PREFS_KEY_IDS, recentDocIds.joinToString("\n")).apply()
            return true
        }
    }

    internal fun formatDisplayMessage(message: String, senderName: String?): String {
        val cleanMsg = message.trim().ifBlank { "Open ISSAC TEAM TASK MANAGEMENT to view details." }
        val cleanSender = senderName?.trim()?.takeIf {
            it.isNotBlank() &&
                !it.equals("ISSAC TEAM TASK MANAGEMENT", ignoreCase = true) &&
                !it.equals("ISSAC TTM", ignoreCase = true) &&
                !cleanMsg.startsWith("From $it:", ignoreCase = true)
        }
        return if (cleanSender != null) "From $cleanSender: $cleanMsg" else cleanMsg
    }

    fun showSystemAlert(
        context: Context,
        notificationId: Int,
        title: String,
        message: String,
        channelId: String = CHANNEL_ID,
        notificationDocId: String? = null,
        teamId: String? = null,
        taskId: String? = null,
        type: String? = null,
        targetType: String? = null,
        senderName: String? = null
    ) {
        if (!hasNotificationPermission(context)) return
        if (!markDocDisplayedIfFresh(context, notificationDocId)) return
        ensureChannels(context)

        val resolvedChannel = channelId.ifBlank { FcmPayloadParser.channelIdForType(type) }
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            action = "com.example.NOTIF_OPEN_$notificationId"
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            teamId?.takeIf { it.isNotBlank() }?.let { putExtra(FcmPayloadParser.EXTRA_TEAM_ID, it) }
            taskId?.takeIf { it.isNotBlank() }?.let { putExtra(FcmPayloadParser.EXTRA_TASK_ID, it) }
            type?.takeIf { it.isNotBlank() }?.let { putExtra(FcmPayloadParser.EXTRA_TYPE, it) }
            targetType?.takeIf { it.isNotBlank() }?.let { putExtra(FcmPayloadParser.EXTRA_TARGET_TYPE, it) }
            notificationDocId?.takeIf { it.isNotBlank() }?.let { putExtra(FcmPayloadParser.EXTRA_NOTIFICATION_ID, it) }
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val compatPriority = if (
            resolvedChannel == FcmPayloadParser.CHANNEL_ID_ASSIGNMENTS ||
            resolvedChannel == FcmPayloadParser.CHANNEL_ID_APPROVALS
        ) {
            NotificationCompat.PRIORITY_HIGH
        } else {
            NotificationCompat.PRIORITY_DEFAULT
        }

        val cleanSender = senderName?.trim()?.takeIf { it.isNotBlank() }
        val expandedBody = formatDisplayMessage(message, cleanSender)

        val builder = NotificationCompat.Builder(context, resolvedChannel)
            .setSmallIcon(R.drawable.ic_notification_ttm)
            .setContentTitle(title)
            .setContentText(expandedBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expandedBody))
            .setPriority(compatPriority)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
        if (cleanSender != null) {
            builder.setSubText(cleanSender)
        }
        val notification = builder.build()
        val tag = buildNotificationTag(notificationDocId)
        try {
            val manager = NotificationManagerCompat.from(context)
            if (tag != null) {
                manager.notify(tag, notificationId, notification)
            } else {
                manager.notify(notificationId, notification)
            }
        } catch (_: SecurityException) {
        }
    }
}

data class PreparedAttachment(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val previewBase64: String?,
    val localFile: File? = null
)

object AttachmentHelper {
    const val MAX_UPLOAD_BYTES = 10L * 1024L * 1024L // 10 MB
    private const val MAX_INLINE_RAW_BYTES = 320_000L

    val SUPPORTED_FORMAT_LABEL =
        "PNG, JPG, WEBP, GIF, PDF, DOC, DOCX, PPT, PPTX, XLS, XLSX, TXT, CSV, ZIP, RTF (max 10 MB)"

    val SUPPORTED_OPEN_DOCUMENT_MIME_TYPES = arrayOf(
        "image/png",
        "image/jpeg",
        "image/webp",
        "image/gif",
        "application/pdf",
        "application/msword",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/vnd.ms-powerpoint",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "application/vnd.ms-excel",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "text/plain",
        "text/csv",
        "application/csv",
        "application/zip",
        "application/x-zip-compressed",
        "application/rtf",
        "text/rtf",
        "video/mp4",
        "application/octet-stream"
    )

    private val allowedExtensions = setOf(
        "png", "jpg", "jpeg", "webp", "gif",
        "pdf", "doc", "docx", "ppt", "pptx", "xls", "xlsx",
        "txt", "csv", "zip", "rtf", "mp4", "3gp"
    )

    private val extensionToMime = mapOf(
        "png" to "image/png",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "webp" to "image/webp",
        "gif" to "image/gif",
        "pdf" to "application/pdf",
        "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "txt" to "text/plain",
        "csv" to "text/csv",
        "zip" to "application/zip",
        "rtf" to "application/rtf",
        "mp4" to "video/mp4",
        "3gp" to "audio/3gpp"
    )

    private val allowedExactMimes = setOf(
        "application/pdf",
        "application/msword",
        "application/vnd.ms-powerpoint",
        "application/vnd.ms-excel",
        "application/zip",
        "application/x-zip-compressed",
        "application/rtf",
        "application/csv"
    )

    private val allowedMimePrefixes = listOf(
        "image/",
        "video/",
        "audio/",
        "text/",
        "application/vnd.openxmlformats-officedocument"
    )

    fun isMimeAllowed(mimeType: String?): Boolean {
        val raw = mimeType?.trim()?.lowercase() ?: return false
        if (raw in allowedExactMimes) return true
        return allowedMimePrefixes.any { raw.startsWith(it, ignoreCase = true) }
    }

    fun isFileAllowed(mimeType: String?, fileName: String?): Boolean {
        val cleanMime = mimeType?.trim()?.lowercase().orEmpty()
        if (cleanMime.isNotBlank() && cleanMime != "application/octet-stream" && isMimeAllowed(cleanMime)) {
            return true
        }
        val ext = fileName?.substringAfterLast('.', "")?.trim()?.lowercase().orEmpty()
        return ext.isNotBlank() && ext in allowedExtensions
    }

    fun resolveMimeType(mimeType: String?, fileName: String?): String {
        val cleanMime = mimeType?.trim()?.lowercase().orEmpty()
        if (cleanMime.isNotBlank() && cleanMime != "application/octet-stream" && isMimeAllowed(cleanMime)) {
            return mimeType!!.trim()
        }
        val ext = fileName?.substringAfterLast('.', "")?.trim()?.lowercase().orEmpty()
        return extensionToMime[ext] ?: (mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream")
    }

    fun prepareFromUri(context: Context, uri: Uri): Result<PreparedAttachment> {
        return try {
            val resolver = context.contentResolver
            val rawMime = resolver.getType(uri) ?: "application/octet-stream"

            var displayName = "attachment_${System.currentTimeMillis()}"
            var sizeBytes = 0L
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst()) {
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
                }
            }

            require(isFileAllowed(rawMime, displayName)) {
                "Unsupported file type ($rawMime). Allowed: $SUPPORTED_FORMAT_LABEL"
            }

            val resolvedMime = resolveMimeType(rawMime, displayName)

            require(sizeBytes <= MAX_UPLOAD_BYTES) {
                "File exceeds 10 MB limit (${formatSize(sizeBytes)})."
            }

            val sanitizedName = displayName
                .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
                .trim()
                .ifBlank { "file_${System.currentTimeMillis()}" }
                .take(200)

            val rawBytes = resolver.openInputStream(uri)?.use { input ->
                readStreamBounded(input, MAX_UPLOAD_BYTES)
            } ?: return Result.failure(IllegalStateException("Could not read selected file."))
            val actualSize = if (sizeBytes > 0L) sizeBytes else rawBytes.size.toLong()
            require(actualSize <= MAX_UPLOAD_BYTES) {
                "File exceeds 10 MB limit (${formatSize(actualSize)})."
            }

            // Persist local copy so larger PDFs/Office docs/media can be uploaded to Storage & opened offline
            val savedLocalFile = runCatching {
                val localDir = File(context.filesDir, "attachments").apply { mkdirs() }
                File(localDir, "${actualSize}_$sanitizedName").apply {
                    writeBytes(rawBytes)
                }
            }.getOrNull()

            val previewBase64 = when {
                resolvedMime.startsWith("image/", ignoreCase = true) -> compressImageToBase64(rawBytes)
                rawBytes.size <= MAX_INLINE_RAW_BYTES -> Base64.encodeToString(rawBytes, Base64.NO_WRAP)
                else -> null
            }

            Result.success(
                PreparedAttachment(
                    fileName = sanitizedName,
                    mimeType = resolvedMime,
                    sizeBytes = actualSize,
                    previewBase64 = previewBase64,
                    localFile = savedLocalFile
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun readStreamBounded(input: java.io.InputStream, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            require(total <= maxBytes) {
                "File exceeds 10 MB limit (${formatSize(total)})."
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun compressImageToBase64(bytes: ByteArray): String? {
        val maxDim = 900
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sampleSize = 1
        while (
            bounds.outWidth > 0 && bounds.outHeight > 0 &&
            ((bounds.outWidth / sampleSize) > maxDim * 2 || (bounds.outHeight / sampleSize) > maxDim * 2)
        ) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null
        val scale = minOf(1f, maxDim.toFloat() / maxOf(decoded.width, decoded.height).toFloat())
        val target = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1),
                true
            ).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }
        return try {
            val out = ByteArrayOutputStream()
            var quality = 78
            target.compress(Bitmap.CompressFormat.JPEG, quality, out)
            while (out.size() > 260_000 && quality > 30) {
                out.reset()
                quality -= 12
                target.compress(Bitmap.CompressFormat.JPEG, quality, out)
            }
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } finally {
            target.recycle()
        }
    }

    fun decodeBase64Bitmap(base64: String?): Bitmap? {
        if (base64.isNullOrBlank()) return null
        if (base64.startsWith("http://", ignoreCase = true) || base64.startsWith("https://", ignoreCase = true)) {
            return null
        }
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    fun formatSize(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
            else -> "${"%.1f".format(bytes / (1024.0 * 1024.0))} MB"
        }
    }

    fun resolveAttachmentFile(context: Context, attachment: TaskAttachment): File? {
        return resolveLocalOrInlineFile(
            context = context,
            fileName = attachment.fileName,
            previewBase64 = attachment.previewBase64,
            sizeBytes = attachment.sizeBytes
        )
    }

    fun resolveLocalOrInlineFile(
        context: Context,
        fileName: String,
        previewBase64: String?,
        sizeBytes: Long
    ): File? {
        val localDir = File(context.filesDir, "attachments").apply { mkdirs() }
        val localCandidate = File(localDir, "${sizeBytes}_$fileName")
        if (localCandidate.exists() && localCandidate.length() > 0L) {
            return localCandidate
        }
        val b64 = previewBase64?.takeIf {
            !it.startsWith("http://", ignoreCase = true) && !it.startsWith("https://", ignoreCase = true)
        } ?: return null
        return try {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            val cacheDir = File(context.cacheDir, "attachments").apply { mkdirs() }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_").ifBlank { "proof_file" }
            val outFile = File(cacheDir, "${sizeBytes}_$safeName")
            FileOutputStream(outFile).use { it.write(bytes) }
            outFile
        } catch (_: Exception) {
            null
        }
    }

    suspend fun resolveOrDownloadAttachmentFile(
        context: Context,
        fileName: String,
        mimeType: String,
        downloadUrl: String?,
        previewBase64: String?,
        sizeBytes: Long
    ): Result<File> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val cached = resolveLocalOrInlineFile(context, fileName, previewBase64, sizeBytes)
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val isImage = mimeType.startsWith("image/", ignoreCase = true) || ext in setOf("png", "jpg", "jpeg", "webp", "gif")
        val remoteUrl = downloadUrl?.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
            ?: previewBase64?.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }

        // If we have a remote URL and the only local copy is a compressed preview or missing, prefer full download unless cached raw matches sizeBytes
        if (cached != null && (remoteUrl == null || sizeBytes <= 0L || cached.length() >= (sizeBytes * 0.9).toLong() || isImage && sizeBytes <= MAX_INLINE_RAW_BYTES)) {
            return@withContext Result.success(cached)
        }
        if (!remoteUrl.isNullOrBlank()) {
            try {
                val safeName = fileName.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_").ifBlank { "downloaded_file" }
                val cacheDir = File(context.cacheDir, "attachments").apply { mkdirs() }
                val destFile = File(cacheDir, "${remoteUrl.hashCode()}_$safeName")
                if (destFile.exists() && destFile.length() > 0L) {
                    return@withContext Result.success(destFile)
                }
                val conn = (java.net.URL(remoteUrl).openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 12_000
                    readTimeout = 20_000
                }
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        if (cached != null) return@withContext Result.success(cached)
                        return@withContext Result.failure(IllegalStateException("Download failed (HTTP $code)."))
                    }
                    conn.inputStream.use { input ->
                        FileOutputStream(destFile).use { output ->
                            val buf = ByteArray(16 * 1024)
                            var total = 0L
                            while (true) {
                                val read = input.read(buf)
                                if (read == -1) break
                                total += read
                                require(total <= MAX_UPLOAD_BYTES * 2L) { "Downloaded file too large." }
                                output.write(buf, 0, read)
                            }
                        }
                    }
                } finally {
                    conn.disconnect()
                }
                return@withContext Result.success(destFile)
            } catch (e: Exception) {
                if (cached != null) return@withContext Result.success(cached)
                return@withContext Result.failure(e)
            }
        }
        if (cached != null) {
            return@withContext Result.success(cached)
        }
        Result.failure(IllegalStateException("File '$fileName' is not cached locally and has no download link."))
    }

    fun readTextPreview(file: File, maxChars: Int = 24_000): String {
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
        if (file.extension.equals("rtf", ignoreCase = true) || raw.startsWith("{\\rtf")) {
            return raw
                .replace(Regex("\\\\par\\b"), "\n")
                .replace(Regex("\\\\line\\b"), "\n")
                .replace(Regex("\\\\tab\\b"), "\t")
                .replace(Regex("\\{\\\\\\*\\\\[^}]+\\}"), "")
                .replace(Regex("\\\\'[0-9a-fA-F]{2}"), "")
                .replace(Regex("\\\\[a-zA-Z]+-?\\d* ?"), "")
                .replace("{", "")
                .replace("}", "")
                .trim()
                .take(maxChars)
        }
        return raw.take(maxChars)
    }

    fun openOrShareFile(
        context: Context,
        file: File,
        fileName: String,
        mimeType: String,
        shareOnly: Boolean = false
    ): Result<Unit> {
        val resolvedMime = resolveMimeType(mimeType, fileName)
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            if (shareOnly) {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = resolvedMime
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, fileName)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(share, "Save or Share $fileName"))
            } else {
                val view = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, resolvedMime)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(view)
            }
            Result.success(Unit)
        } catch (_: Exception) {
            try {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = resolvedMime
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, fileName)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(share, "Open or Save $fileName"))
                Result.success(Unit)
            } catch (fallbackErr: Exception) {
                Result.failure(fallbackErr)
            }
        }
    }

    fun openOrShareAttachment(context: Context, attachment: TaskAttachment, shareOnly: Boolean = false): Result<Unit> {
        val file = resolveAttachmentFile(context, attachment)
        val remoteUrl = attachment.downloadUrl?.takeIf {
            it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
        } ?: attachment.previewBase64?.takeIf {
            it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
        }
        if (file == null) {
            if (remoteUrl != null) {
                return try {
                    if (shareOnly) {
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, attachment.fileName)
                            putExtra(Intent.EXTRA_TEXT, "${attachment.fileName}\n$remoteUrl")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(Intent.createChooser(share, "Share ${attachment.fileName}").apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    } else {
                        val view = Intent(Intent.ACTION_VIEW, Uri.parse(remoteUrl)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(view)
                    }
                    Result.success(Unit)
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
            return Result.failure(
                IllegalStateException("File '${attachment.fileName}' is not cached locally yet.")
            )
        }
        return openOrShareFile(context, file, attachment.fileName, attachment.mimeType, shareOnly)
    }
}

