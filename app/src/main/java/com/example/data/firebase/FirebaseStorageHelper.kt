package com.example.data.firebase

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.firebase.Firebase
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.storage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

object FirebaseStorageHelper {
    const val MAX_DESCRIPTION_IMAGES = 6
    const val MAX_IMAGE_UPLOAD_BYTES = 10L * 1024L * 1024L // 10 MB
    private const val TARGET_COMPRESSED_BYTES = 1_500_000
    private const val MAX_DIMENSION_PX = 1440

    fun hasCameraPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun buildTaskDescriptionImageStoragePath(
        teamId: String,
        taskId: String,
        fileName: String
    ): String {
        val cleanTeam = teamId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val cleanTask = taskId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val cleanFile = fileName.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return "teams/$cleanTeam/tasks/$cleanTask/description_images/$cleanFile"
    }

    fun createCameraTempImageUri(context: Context): Result<Uri> {
        return try {
            val cacheDir = File(context.cacheDir, "camera_images").apply { mkdirs() }
            val imageFile = File.createTempFile("task_desc_${System.currentTimeMillis()}_", ".jpg", cacheDir)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                imageFile
            )
            Result.success(uri)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun compressUriToJpegBytes(
        context: Context,
        uri: Uri,
        maxDimension: Int = MAX_DIMENSION_PX
    ): Result<ByteArray> {
        return try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return Result.failure(IllegalStateException("Unable to read captured image."))

            require(bounds.outWidth > 0 && bounds.outHeight > 0) {
                "Captured image file is empty or corrupted."
            }

            var sampleSize = 1
            while (
                (bounds.outWidth / sampleSize) > maxDimension * 2 ||
                (bounds.outHeight / sampleSize) > maxDimension * 2
            ) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return Result.failure(IllegalStateException("Unable to decode captured image."))

            val rotationDegrees = resolver.openInputStream(uri)?.use { stream ->
                runCatching {
                    val exif = ExifInterface(stream)
                    when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                }.getOrDefault(0f)
            } ?: 0f

            val oriented = if (rotationDegrees != 0f) {
                val matrix = Matrix().apply { postRotate(rotationDegrees) }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            val scale = minOf(1f, maxDimension.toFloat() / maxOf(oriented.width, oriented.height).toFloat())
            val finalBitmap = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    oriented,
                    (oriented.width * scale).toInt().coerceAtLeast(1),
                    (oriented.height * scale).toInt().coerceAtLeast(1),
                    true
                ).also {
                    if (it !== oriented) oriented.recycle()
                }
            } else {
                oriented
            }

            val out = ByteArrayOutputStream()
            var quality = 86
            finalBitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            while (out.size() > TARGET_COMPRESSED_BYTES && quality > 42) {
                out.reset()
                quality -= 10
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            }
            val bytes = out.toByteArray()
            finalBitmap.recycle()

            require(bytes.isNotEmpty() && bytes.size.toLong() <= MAX_IMAGE_UPLOAD_BYTES) {
                "Compressed image exceeds the 10 MB upload limit."
            }
            Result.success(bytes)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadTaskDescriptionImage(
        context: Context,
        teamId: String,
        taskId: String,
        localUri: Uri,
        storage: FirebaseStorage = Firebase.storage
    ): Result<String> {
        return try {
            val bytes = withContext(Dispatchers.IO) {
                compressUriToJpegBytes(context, localUri).getOrThrow()
            }
            val fileName = "desc_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg"
            val storagePath = buildTaskDescriptionImageStoragePath(teamId, taskId, fileName)
            val ref = storage.reference.child(storagePath)
            val metadata = StorageMetadata.Builder()
                .setContentType("image/jpeg")
                .build()
            ref.putBytes(bytes, metadata).await()
            val downloadUrl = ref.downloadUrl.await().toString()
            Result.success(downloadUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    "Failed to upload image to Firebase Storage: ${e.localizedMessage ?: "Ensure Firebase Storage is enabled for this project."}",
                    e
                )
            )
        }
    }

    suspend fun deleteImageByUrlBestEffort(
        downloadUrl: String,
        storage: FirebaseStorage = Firebase.storage
    ) {
        if (downloadUrl.isBlank()) return
        try {
            storage.getReferenceFromUrl(downloadUrl).delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Best-effort remote cleanup
        }
    }

    fun buildTaskVoiceMemoStoragePath(
        teamId: String,
        taskId: String,
        fileName: String
    ): String {
        val cleanTeam = teamId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val cleanTask = taskId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val cleanFile = fileName.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return "teams/$cleanTeam/tasks/$cleanTask/voice_memos/$cleanFile"
    }

    suspend fun uploadTaskVoiceMemo(
        context: Context,
        teamId: String,
        taskId: String,
        localAudioUri: Uri,
        fileName: String,
        storage: FirebaseStorage = Firebase.storage
    ): Result<String> {
        return withContext(Dispatchers.IO) {
            try {
                val storagePath = buildTaskVoiceMemoStoragePath(teamId, taskId, fileName)
                val ref = storage.reference.child(storagePath)
                val metadata = StorageMetadata.Builder()
                    .setContentType("audio/3gpp")
                    .build()
                ref.putFile(localAudioUri, metadata).await()
                val downloadUrl = ref.downloadUrl.await().toString()
                Result.success(downloadUrl)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(
                    IllegalStateException(
                        "Failed to upload voice memo to Firebase Storage: ${e.localizedMessage ?: "Ensure Firebase Storage is enabled."}",
                        e
                    )
                )
            }
        }
    }

    data class UploadedStorageFile(
        val storagePath: String,
        val downloadUrl: String
    )

    fun buildTaskFileStoragePath(
        teamId: String,
        taskId: String,
        fileName: String,
        isReferenceDoc: Boolean
    ): String {
        val cleanTeam = teamId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val cleanTask = taskId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val cleanFile = fileName.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "file" }
        val unique = "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val folder = if (isReferenceDoc) "reference_docs" else "attachments"
        return "teams/$cleanTeam/tasks/$cleanTask/$folder/${unique}_$cleanFile"
    }

    fun buildSharedFileStoragePath(
        teamId: String,
        fileName: String
    ): String {
        val cleanTeam = teamId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val cleanFile = fileName.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "shared_file" }
        val unique = "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        return "teams/$cleanTeam/shared_files/${unique}_$cleanFile"
    }

    suspend fun uploadTaskFile(
        teamId: String,
        taskId: String,
        fileName: String,
        mimeType: String,
        localFile: File,
        isReferenceDoc: Boolean,
        storage: FirebaseStorage = Firebase.storage
    ): Result<UploadedStorageFile> = withContext(Dispatchers.IO) {
        try {
            val storagePath = buildTaskFileStoragePath(teamId, taskId, fileName, isReferenceDoc)
            val ref = storage.reference.child(storagePath)
            val metadata = StorageMetadata.Builder()
                .setContentType(mimeType.ifBlank { "application/octet-stream" })
                .build()
            ref.putFile(Uri.fromFile(localFile), metadata).await()
            val url = ref.downloadUrl.await().toString()
            Result.success(UploadedStorageFile(storagePath = storagePath, downloadUrl = url))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    "Failed to upload '$fileName': ${e.localizedMessage ?: "Ensure Firebase Storage is enabled."}",
                    e
                )
            )
        }
    }

    suspend fun uploadWorkspaceSharedFile(
        teamId: String,
        fileName: String,
        mimeType: String,
        localFile: File,
        storage: FirebaseStorage = Firebase.storage
    ): Result<UploadedStorageFile> = withContext(Dispatchers.IO) {
        try {
            val storagePath = buildSharedFileStoragePath(teamId, fileName)
            val ref = storage.reference.child(storagePath)
            val metadata = StorageMetadata.Builder()
                .setContentType(mimeType.ifBlank { "application/octet-stream" })
                .build()
            ref.putFile(Uri.fromFile(localFile), metadata).await()
            val url = ref.downloadUrl.await().toString()
            Result.success(UploadedStorageFile(storagePath = storagePath, downloadUrl = url))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    "Failed to upload shared file '$fileName': ${e.localizedMessage ?: "Ensure Firebase Storage is enabled."}",
                    e
                )
            )
        }
    }

    fun buildDailyUpdateAttachmentStoragePath(
        teamId: String,
        updateId: String,
        fileName: String
    ): String {
        val cleanTeam = teamId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val cleanUpdate = updateId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "update" }
        val cleanFile = fileName.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "attachment" }
        val unique = "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        return "teams/$cleanTeam/daily_updates/${cleanUpdate}_${unique}_$cleanFile"
    }

    suspend fun uploadDailyUpdateAttachment(
        teamId: String,
        updateId: String,
        fileName: String,
        mimeType: String,
        localFile: File,
        storage: FirebaseStorage = Firebase.storage
    ): Result<UploadedStorageFile> = withContext(Dispatchers.IO) {
        try {
            val storagePath = buildDailyUpdateAttachmentStoragePath(teamId, updateId, fileName)
            val ref = storage.reference.child(storagePath)
            val metadata = StorageMetadata.Builder()
                .setContentType(mimeType.ifBlank { "application/octet-stream" })
                .build()
            ref.putFile(Uri.fromFile(localFile), metadata).await()
            val url = ref.downloadUrl.await().toString()
            Result.success(UploadedStorageFile(storagePath = storagePath, downloadUrl = url))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    "Failed to upload daily update attachment '$fileName': ${e.localizedMessage ?: "Ensure Firebase Storage is enabled."}",
                    e
                )
            )
        }
    }

    suspend fun deleteByStoragePathBestEffort(
        storagePath: String?,
        storage: FirebaseStorage = Firebase.storage
    ) {
        val clean = storagePath?.trim()?.takeIf { it.isNotBlank() } ?: return
        try {
            storage.reference.child(clean).delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Best-effort remote cleanup
        }
    }
}
