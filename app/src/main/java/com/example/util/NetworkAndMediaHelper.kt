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
    private const val MAX_RECENT_DOC_IDS = 150
    private val recentDocIds = object : LinkedHashSet<String>() {}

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

    private fun markDocDisplayedIfFresh(notificationDocId: String?): Boolean {
        val clean = notificationDocId?.trim()?.takeIf { it.isNotBlank() } ?: return true
        synchronized(recentDocIds) {
            if (clean in recentDocIds) return false
            if (recentDocIds.size >= MAX_RECENT_DOC_IDS) {
                val oldest = recentDocIds.firstOrNull()
                if (oldest != null) recentDocIds.remove(oldest)
            }
            recentDocIds.add(clean)
            return true
        }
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
        targetType: String? = null
    ) {
        if (!hasNotificationPermission(context)) return
        if (!markDocDisplayedIfFresh(notificationDocId)) return
        ensureChannels(context)

        val resolvedChannel = channelId.ifBlank { FcmPayloadParser.channelIdForType(type) }
        val launchIntent = Intent(context, MainActivity::class.java).apply {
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

        val notification = NotificationCompat.Builder(context, resolvedChannel)
            .setSmallIcon(R.drawable.ic_notification_ttm)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(compatPriority)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
        }
    }
}

data class PreparedAttachment(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val previewBase64: String?
)

object AttachmentHelper {
    const val MAX_UPLOAD_BYTES = 10L * 1024L * 1024L // 10 MB
    private const val MAX_INLINE_RAW_BYTES = 320_000L

    private val allowedMimePrefixes = listOf(
        "image/",
        "video/",
        "application/pdf",
        "text/",
        "application/msword",
        "application/vnd.openxmlformats-officedocument"
    )

    fun isMimeAllowed(mimeType: String?): Boolean {
        val raw = mimeType ?: return false
        return allowedMimePrefixes.any { raw.startsWith(it, ignoreCase = true) }
    }

    fun prepareFromUri(context: Context, uri: Uri): Result<PreparedAttachment> {
        return try {
            val resolver = context.contentResolver
            val rawMime = resolver.getType(uri) ?: "application/octet-stream"
            require(isMimeAllowed(rawMime)) {
                "Unsupported file type ($rawMime). Allowed: Images, PDF, Docs, MP4 Video."
            }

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

            // Persist local copy so larger PDFs/DOCX/MP4 files can be opened reliably on device
            runCatching {
                val localDir = File(context.filesDir, "attachments").apply { mkdirs() }
                File(localDir, "${actualSize}_$sanitizedName").writeBytes(rawBytes)
            }

            val previewBase64 = when {
                rawMime.startsWith("image/", ignoreCase = true) -> compressImageToBase64(rawBytes)
                rawBytes.size <= MAX_INLINE_RAW_BYTES -> Base64.encodeToString(rawBytes, Base64.NO_WRAP)
                else -> null
            }

            Result.success(
                PreparedAttachment(
                    fileName = sanitizedName,
                    mimeType = rawMime,
                    sizeBytes = actualSize,
                    previewBase64 = previewBase64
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
        val localDir = File(context.filesDir, "attachments").apply { mkdirs() }
        val localCandidate = File(localDir, "${attachment.sizeBytes}_${attachment.fileName}")
        if (localCandidate.exists() && localCandidate.length() > 0L) {
            return localCandidate
        }
        val b64 = attachment.previewBase64?.takeIf {
            !it.startsWith("http://", ignoreCase = true) && !it.startsWith("https://", ignoreCase = true)
        } ?: return null
        return try {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            val cacheDir = File(context.cacheDir, "attachments").apply { mkdirs() }
            val safeName = attachment.fileName.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_").ifBlank { "proof_file" }
            val outFile = File(cacheDir, safeName)
            FileOutputStream(outFile).use { it.write(bytes) }
            outFile
        } catch (_: Exception) {
            null
        }
    }

    fun openOrShareAttachment(context: Context, attachment: TaskAttachment, shareOnly: Boolean = false): Result<Unit> {
        val file = resolveAttachmentFile(context, attachment)
        if (file == null) {
            val remoteUrl = attachment.previewBase64?.takeIf {
                it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
            }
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
                IllegalStateException("Full binary for '${attachment.fileName}' exceeds inline storage cache and was uploaded from another device.")
            )
        }
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            if (shareOnly) {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = attachment.mimeType.ifBlank { "*/*" }
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, attachment.fileName)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(share, "Save or Share Proof"))
            } else {
                val view = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, attachment.mimeType.ifBlank { "*/*" })
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(view)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            // Fallback to chooser if no viewer app exists on emulator
            try {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = attachment.mimeType.ifBlank { "*/*" }
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(share, "Open or Save ${attachment.fileName}"))
                Result.success(Unit)
            } catch (fallbackErr: Exception) {
                Result.failure(fallbackErr)
            }
        }
    }
}

