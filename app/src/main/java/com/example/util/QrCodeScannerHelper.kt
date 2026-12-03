package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

/**
 * Decodes and validates TeamFlow workspace invitation QR codes from Bitmaps,
 * system Photo Picker image URIs (JPG/JPEG/PNG/WEBP), and CameraX frames using ZXing.
 */
object QrCodeScannerHelper {
    private const val MAX_DECODE_DIMENSION = 1600
    private val SUPPORTED_MIME_TYPES = setOf(
        "image/jpeg",
        "image/jpg",
        "image/png",
        "image/webp"
    )

    private val decodeHints: Map<DecodeHintType, Any> = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.CHARACTER_SET to "UTF-8"
    )

    fun decodeQrTextFromBitmap(bitmap: Bitmap): Result<String> {
        var scaled: Bitmap? = null
        return try {
            val target = downscaleIfNeeded(bitmap)
            if (target !== bitmap) {
                scaled = target
            }
            val width = target.width
            val height = target.height
            if (width <= 0 || height <= 0) {
                return Result.failure(IllegalArgumentException("Selected image is empty or unreadable."))
            }
            val pixels = IntArray(width * height)
            target.getPixels(pixels, 0, width, 0, 0, width, height)
            val source: LuminanceSource = RGBLuminanceSource(width, height, pixels)
            val decodedText = decodeFromLuminanceSource(source)
                ?: return Result.failure(
                    IllegalArgumentException("No QR code found in the selected image. Choose a clear QR code image.")
                )
            Result.success(decodedText)
        } catch (e: Exception) {
            Result.failure(
                IllegalArgumentException(e.localizedMessage ?: "Failed to read the selected QR code image.")
            )
        } finally {
            scaled?.recycle()
        }
    }

    fun decodeTeamFlowInviteFromBitmap(bitmap: Bitmap): Result<String> {
        val rawResult = decodeQrTextFromBitmap(bitmap)
        val rawText = rawResult.getOrElse { return Result.failure(it) }
        val token = InviteTokenHelper.extractTokenFromQrCode(rawText)
            ?: return Result.failure(
                IllegalArgumentException(
                    "This QR code does not contain a valid ISSAC TEAM TASK MANAGEMENT workspace invitation link."
                )
            )
        return Result.success(token)
    }

    suspend fun decodeTeamFlowInviteFromUri(
        context: Context,
        uri: Uri
    ): Result<String> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val mimeType = appContext.contentResolver.getType(uri)?.lowercase()
        if (mimeType != null && mimeType !in SUPPORTED_MIME_TYPES && !mimeType.startsWith("image/")) {
            return@withContext Result.failure(
                IllegalArgumentException("Unsupported file format. Please select a PNG or JPEG QR code image.")
            )
        }

        val decodedBitmap = decodeSampledBitmap(appContext, uri)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Could not open the selected image file.")
            )

        try {
            decodeTeamFlowInviteFromBitmap(decodedBitmap)
        } finally {
            decodedBitmap.recycle()
        }
    }

    internal fun decodeFromLuminanceSource(source: LuminanceSource): String? {
        val reader = MultiFormatReader().apply { setHints(decodeHints) }
        val candidates = listOf(
            BinaryBitmap(HybridBinarizer(source)),
            BinaryBitmap(GlobalHistogramBinarizer(source)),
            BinaryBitmap(HybridBinarizer(source.invert())),
            BinaryBitmap(GlobalHistogramBinarizer(source.invert()))
        )
        for (candidate in candidates) {
            try {
                val result = reader.decodeWithState(candidate)
                val text = result?.text?.trim()
                if (!text.isNullOrBlank()) {
                    return text
                }
            } catch (_: NotFoundException) {
                // Try next binarizer candidate
            } catch (_: Exception) {
                // Try next binarizer candidate
            } finally {
                reader.reset()
            }
        }
        return null
    }

    private fun downscaleIfNeeded(bitmap: Bitmap): Bitmap {
        val maxSide = max(bitmap.width, bitmap.height)
        if (maxSide <= MAX_DECODE_DIMENSION) return bitmap
        val ratio = MAX_DECODE_DIMENSION.toFloat() / maxSide.toFloat()
        val newW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val newH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private fun decodeSampledBitmap(context: Context, uri: Uri): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        } ?: return null

        val srcWidth = boundsOpts.outWidth
        val srcHeight = boundsOpts.outHeight
        if (srcWidth <= 0 || srcHeight <= 0) return null

        var inSampleSize = 1
        while (max(srcWidth / inSampleSize, srcHeight / inSampleSize) > MAX_DECODE_DIMENSION * 2) {
            inSampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            this.inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
    }
}

class TeamFlowQrFrameAnalyzer(
    private val onValidInviteToken: (String) -> Unit,
    private val onInvalidQrScanned: (String) -> Unit
) : ImageAnalysis.Analyzer {

    private var lastAnalyzedAtMs = 0L
    private var lastInvalidFeedbackMs = 0L
    private val detected = AtomicBoolean(false)

    override fun analyze(imageProxy: ImageProxy) {
        try {
            if (detected.get()) return
            val nowMs = SystemClock.elapsedRealtime()
            if (nowMs - lastAnalyzedAtMs < FRAME_THROTTLE_MS) return
            lastAnalyzedAtMs = nowMs

            val plane = imageProxy.planes.firstOrNull() ?: return
            val width = imageProxy.width
            val height = imageProxy.height
            if (width <= 0 || height <= 0) return

            val yBuffer = plane.buffer.duplicate()
            yBuffer.rewind()
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride

            val yBytes = if (pixelStride == 1 && rowStride == width) {
                ByteArray(width * height).also { yBuffer.get(it) }
            } else {
                ByteArray(width * height).also { out ->
                    val rowBuffer = ByteArray(rowStride)
                    for (row in 0 until height) {
                        val remaining = yBuffer.remaining()
                        val toRead = minOf(rowStride, remaining)
                        if (toRead <= 0) break
                        yBuffer.get(rowBuffer, 0, toRead)
                        val destOffset = row * width
                        if (pixelStride == 1) {
                            System.arraycopy(rowBuffer, 0, out, destOffset, minOf(width, toRead))
                        } else {
                            for (col in 0 until width) {
                                val srcIdx = col * pixelStride
                                if (srcIdx < toRead) {
                                    out[destOffset + col] = rowBuffer[srcIdx]
                                }
                            }
                        }
                    }
                }
            }

            val source = PlanarYUVLuminanceSource(
                yBytes,
                width,
                height,
                0,
                0,
                width,
                height,
                false
            )
            val decodedText = QrCodeScannerHelper.decodeFromLuminanceSource(source) ?: return
            val validToken = InviteTokenHelper.extractTokenFromQrCode(decodedText)
            if (!validToken.isNullOrBlank()) {
                if (detected.compareAndSet(false, true)) {
                    onValidInviteToken(validToken)
                }
            } else if (nowMs - lastInvalidFeedbackMs >= INVALID_FEEDBACK_THROTTLE_MS) {
                lastInvalidFeedbackMs = nowMs
                onInvalidQrScanned("This QR code is not a valid ISSAC TEAM TASK MANAGEMENT workspace invitation link.")
            }
        } catch (_: Exception) {
            // Skip malformed camera frames gracefully
        } finally {
            imageProxy.close()
        }
    }

    companion object {
        private const val FRAME_THROTTLE_MS = 180L
        private const val INVALID_FEEDBACK_THROTTLE_MS = 1500L
    }
}
