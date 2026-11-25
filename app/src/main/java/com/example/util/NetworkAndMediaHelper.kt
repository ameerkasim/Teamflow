package com.example.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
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
import com.example.R
import com.example.data.model.TaskAttachment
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
    private const val CHANNEL_ID = "teamflow_alerts"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "TeamFlow Workspace Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Task assignments, approval updates, deadlines, and team announcements"
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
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

    fun showSystemAlert(context: Context, notificationId: Int, title: String, message: String) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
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

            val sanitizedName = displayName
                .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
                .trim()
                .ifBlank { "file_${System.currentTimeMillis()}" }
                .take(200)

            val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return Result.failure(IllegalStateException("Could not read selected file."))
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

    private fun compressImageToBase64(bytes: ByteArray): String? {
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val maxDim = 900f
        val scale = minOf(1f, maxDim / maxOf(decoded.width, decoded.height).toFloat())
        val target = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            decoded
        }
        val out = ByteArrayOutputStream()
        var quality = 78
        target.compress(Bitmap.CompressFormat.JPEG, quality, out)
        while (out.size() > 260_000 && quality > 30) {
            out.reset()
            quality -= 12
            target.compress(Bitmap.CompressFormat.JPEG, quality, out)
        }
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    fun decodeBase64Bitmap(base64: String?): Bitmap? {
        if (base64.isNullOrBlank()) return null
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
        val b64 = attachment.previewBase64 ?: return null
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
            ?: return Result.failure(
                IllegalStateException("Full binary for '${attachment.fileName}' exceeds inline storage cache and was uploaded from another device.")
            )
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

