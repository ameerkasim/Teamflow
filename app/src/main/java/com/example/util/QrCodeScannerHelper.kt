package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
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
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Decodes and validates TeamFlow workspace invitation QR codes from Bitmaps,
 * system Photo Picker / gallery image URIs (JPG/JPEG/PNG/WEBP), and CameraX frames using ZXing.
 *
 * Handles full phone screenshots, transparent PNG/WEBP backgrounds, hardware bitmaps,
 * EXIF rotation metadata, small/low-res thumbnails, and inverted dark-mode QR images.
 */
object QrCodeScannerHelper {
    private const val MAX_DECODE_DIMENSION = 2400
    private const val MIN_DECODE_SIDE_PX = 360
    private const val QUIET_ZONE_PX = 24

    private val SUPPORTED_MIME_TYPES = setOf(
        "image/jpeg",
        "image/jpg",
        "image/png",
        "image/webp"
    )

    private val SUPPORTED_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

    private val decodeHints: Map<DecodeHintType, Any> = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.CHARACTER_SET to "UTF-8"
    )

    internal enum class DetectedImageFormat {
        JPEG, PNG, WEBP, UNKNOWN
    }

    internal fun sniffImageFormat(header: ByteArray): DetectedImageFormat {
        if (header.size >= 3 &&
            (header[0].toInt() and 0xFF) == 0xFF &&
            (header[1].toInt() and 0xFF) == 0xD8 &&
            (header[2].toInt() and 0xFF) == 0xFF
        ) {
            return DetectedImageFormat.JPEG
        }
        if (header.size >= 8 &&
            (header[0].toInt() and 0xFF) == 0x89 &&
            header[1].toInt() == 0x50 &&
            header[2].toInt() == 0x4E &&
            header[3].toInt() == 0x47 &&
            header[4].toInt() == 0x0D &&
            header[5].toInt() == 0x0A &&
            header[6].toInt() == 0x1A &&
            header[7].toInt() == 0x0A
        ) {
            return DetectedImageFormat.PNG
        }
        if (header.size >= 12 &&
            header[0].toInt() == 'R'.code &&
            header[1].toInt() == 'I'.code &&
            header[2].toInt() == 'F'.code &&
            header[3].toInt() == 'F'.code &&
            header[8].toInt() == 'W'.code &&
            header[9].toInt() == 'E'.code &&
            header[10].toInt() == 'B'.code &&
            header[11].toInt() == 'P'.code
        ) {
            return DetectedImageFormat.WEBP
        }
        return DetectedImageFormat.UNKNOWN
    }

    private data class PixelBuffer(
        val pixels: IntArray,
        val width: Int,
        val height: Int
    )

    fun decodeQrTextFromBitmap(bitmap: Bitmap): Result<String> {
        return try {
            if (bitmap.width <= 0 || bitmap.height <= 0) {
                return Result.failure(IllegalArgumentException("Selected image is empty or unreadable."))
            }

            // Flatten onto opaque white ARGB pixel buffer without Canvas so transparent PNG/WEBP
            // QR codes never turn black-on-black and hardware bitmaps never throw on getPixels().
            val prepared = extractOpaqueWhitePixels(bitmap)

            val decodedText = decodeMultiPassPixels(prepared)
                ?: return Result.failure(
                    IllegalArgumentException(
                        "No QR code was detected in the selected image. Try cropping closer to the QR code or using a clearer screenshot."
                    )
                )
            Result.success(decodedText)
        } catch (e: Exception) {
            Result.failure(
                IllegalArgumentException(e.localizedMessage ?: "Failed to read the selected QR code image.")
            )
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
        val exifOrientation = readExifOrientation(appContext, uri)
        val decodedBitmap = decodeSampledBitmap(appContext, uri)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Could not decode the selected image file. Please try another screenshot or crop closer to the QR code.")
            )

        var orientedBitmap: Bitmap? = null
        try {
            orientedBitmap = applyExifOrientation(decodedBitmap, exifOrientation)
            val target = orientedBitmap ?: decodedBitmap
            decodeTeamFlowInviteFromBitmap(target)
        } finally {
            if (orientedBitmap != null && orientedBitmap !== decodedBitmap) {
                orientedBitmap.recycle()
            }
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

    private fun decodeMultiPassPixels(base: PixelBuffer): String? {
        // 1) Full image with crisp white quiet-zone padding (most reliable for edge-cropped QRs)
        decodeSingleWithWhiteBorder(base, QUIET_ZONE_PX)?.let { return it }

        // 2) Raw flattened full image (preserves dark quiet-zone on dark-mode QRs)
        decodeSingleRawPixels(base)?.let { return it }

        val w = base.width
        val h = base.height

        // 3) Center & half-frame crops handle full phone screenshots containing surrounding chrome/text
        val cropSpecs = buildList {
            add(floatArrayOf(0.10f, 0.10f, 0.80f, 0.80f))
            add(floatArrayOf(0.20f, 0.20f, 0.60f, 0.60f))
            if (h > w * 1.15f) {
                add(floatArrayOf(0.05f, 0.08f, 0.90f, 0.54f))
                add(floatArrayOf(0.05f, 0.22f, 0.90f, 0.56f))
                add(floatArrayOf(0.05f, 0.40f, 0.90f, 0.54f))
            } else if (w > h * 1.15f) {
                add(floatArrayOf(0.04f, 0.06f, 0.56f, 0.88f))
                add(floatArrayOf(0.40f, 0.06f, 0.56f, 0.88f))
            }
        }

        for (spec in cropSpecs) {
            val cropX = (w * spec[0]).roundToInt().coerceIn(0, max(0, w - 1))
            val cropY = (h * spec[1]).roundToInt().coerceIn(0, max(0, h - 1))
            val cropW = (w * spec[2]).roundToInt().coerceIn(1, w - cropX)
            val cropH = (h * spec[3]).roundToInt().coerceIn(1, h - cropY)
            if (cropW < 32 || cropH < 32) continue

            val cropped = cropPixels(base, cropX, cropY, cropW, cropH)
            decodeSingleWithWhiteBorder(cropped, QUIET_ZONE_PX)?.let { return it }
            decodeSingleRawPixels(cropped)?.let { return it }
        }

        return null
    }

    private fun decodeSingleWithWhiteBorder(buffer: PixelBuffer, borderPx: Int): String? {
        val upscaled = upscaleIfTinyPixels(buffer)
        val padded = addWhiteBorderPixels(upscaled, borderPx)
        return decodeSingleRawPixels(padded)
    }

    private fun decodeSingleRawPixels(buffer: PixelBuffer): String? {
        if (buffer.width <= 0 || buffer.height <= 0) return null
        return decodeFromLuminanceSource(RGBLuminanceSource(buffer.width, buffer.height, buffer.pixels))
    }

    private fun extractOpaqueWhitePixels(source: Bitmap): PixelBuffer {
        val softwareSource = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            source.config == Bitmap.Config.HARDWARE
        ) {
            source.copy(Bitmap.Config.ARGB_8888, false) ?: source
        } else {
            source
        }

        val srcW = softwareSource.width
        val srcH = softwareSource.height
        val rawPixels = IntArray(srcW * srcH)
        softwareSource.getPixels(rawPixels, 0, srcW, 0, 0, srcW, srcH)
        if (softwareSource !== source) {
            softwareSource.recycle()
        }

        val maxSide = max(srcW, srcH)
        val targetW: Int
        val targetH: Int
        if (maxSide > MAX_DECODE_DIMENSION) {
            val scale = MAX_DECODE_DIMENSION.toFloat() / maxSide.toFloat()
            targetW = (srcW * scale).roundToInt().coerceAtLeast(1)
            targetH = (srcH * scale).roundToInt().coerceAtLeast(1)
        } else {
            targetW = srcW
            targetH = srcH
        }

        val outPixels = IntArray(targetW * targetH)
        for (y in 0 until targetH) {
            val sy = if (targetH == srcH) y else ((y.toLong() * srcH) / targetH).toInt().coerceIn(0, srcH - 1)
            val srcRowOffset = sy * srcW
            val dstRowOffset = y * targetW
            for (x in 0 until targetW) {
                val sx = if (targetW == srcW) x else ((x.toLong() * srcW) / targetW).toInt().coerceIn(0, srcW - 1)
                val argb = rawPixels[srcRowOffset + sx]
                val a = (argb ushr 24) and 0xFF
                outPixels[dstRowOffset + x] = when (a) {
                    255 -> argb
                    0 -> Color.WHITE
                    else -> {
                        val r = ((argb ushr 16) and 0xFF) * a / 255 + 255 * (255 - a) / 255
                        val g = ((argb ushr 8) and 0xFF) * a / 255 + 255 * (255 - a) / 255
                        val b = (argb and 0xFF) * a / 255 + 255 * (255 - a) / 255
                        (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                    }
                }
            }
        }
        return PixelBuffer(pixels = outPixels, width = targetW, height = targetH)
    }

    private fun cropPixels(
        source: PixelBuffer,
        cropX: Int,
        cropY: Int,
        cropW: Int,
        cropH: Int
    ): PixelBuffer {
        val out = IntArray(cropW * cropH)
        for (y in 0 until cropH) {
            val srcPos = (cropY + y) * source.width + cropX
            System.arraycopy(source.pixels, srcPos, out, y * cropW, cropW)
        }
        return PixelBuffer(pixels = out, width = cropW, height = cropH)
    }

    private fun upscaleIfTinyPixels(source: PixelBuffer): PixelBuffer {
        val minSide = min(source.width, source.height)
        if (minSide >= MIN_DECODE_SIDE_PX) return source
        val factor = ((MIN_DECODE_SIDE_PX.toFloat() / minSide.toFloat()).coerceIn(1f, 4f))
        val targetW = (source.width * factor).roundToInt().coerceAtLeast(source.width)
        val targetH = (source.height * factor).roundToInt().coerceAtLeast(source.height)
        val out = IntArray(targetW * targetH)
        for (y in 0 until targetH) {
            val sy = ((y.toLong() * source.height) / targetH).toInt().coerceIn(0, source.height - 1)
            val srcRow = sy * source.width
            val dstRow = y * targetW
            for (x in 0 until targetW) {
                val sx = ((x.toLong() * source.width) / targetW).toInt().coerceIn(0, source.width - 1)
                out[dstRow + x] = source.pixels[srcRow + sx]
            }
        }
        return PixelBuffer(pixels = out, width = targetW, height = targetH)
    }

    private fun addWhiteBorderPixels(source: PixelBuffer, borderPx: Int): PixelBuffer {
        val paddedW = source.width + borderPx * 2
        val paddedH = source.height + borderPx * 2
        val out = IntArray(paddedW * paddedH) { Color.WHITE }
        for (y in 0 until source.height) {
            val srcPos = y * source.width
            val dstPos = (y + borderPx) * paddedW + borderPx
            System.arraycopy(source.pixels, srcPos, out, dstPos, source.width)
        }
        return PixelBuffer(pixels = out, width = paddedW, height = paddedH)
    }

    private fun readHeaderBytes(context: Context, uri: Uri): ByteArray {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val buf = ByteArray(16)
                val read = stream.read(buf)
                if (read > 0) buf.copyOf(read) else ByteArray(0)
            } ?: ByteArray(0)
        }.getOrDefault(ByteArray(0))
    }

    private fun readExifOrientation(context: Context, uri: Uri): Int {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                readExifOrientationFromStream(stream)
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    }

    private fun readExifOrientationFromStream(stream: InputStream): Int {
        return ExifInterface(stream).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap? {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
            else -> return null
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrNull()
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
