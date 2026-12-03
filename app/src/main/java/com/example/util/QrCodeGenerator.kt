package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File
import java.io.FileOutputStream

object QrCodeGenerator {

    data class QrMatrix(
        val width: Int,
        val height: Int,
        val modules: BooleanArray
    ) {
        fun get(x: Int, y: Int): Boolean = modules[y * width + x]
    }

    fun encodeBitMatrix(content: String, sizePx: Int = 512): BitMatrix? {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return null
        val boundedSize = sizePx.coerceIn(0, 2048)
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2
        )
        return runCatching {
            QRCodeWriter().encode(trimmed, BarcodeFormat.QR_CODE, boundedSize, boundedSize, hints)
        }.getOrNull()
    }

    fun encodeMatrixModules(content: String, sizePx: Int = 0): QrMatrix? {
        val bitMatrix = encodeBitMatrix(content, sizePx) ?: return null
        val w = bitMatrix.width
        val h = bitMatrix.height
        val modules = BooleanArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                modules[y * w + x] = bitMatrix.get(x, y)
            }
        }
        return QrMatrix(width = w, height = h, modules = modules)
    }

    fun generateQrBitmap(
        content: String,
        sizePx: Int = 640,
        darkColor: Int = Color.parseColor("#171717"),
        lightColor: Int = Color.WHITE
    ): Bitmap? {
        val matrix = encodeBitMatrix(content, sizePx.coerceIn(128, 1024)) ?: return null
        val width = matrix.width
        val height = matrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (matrix.get(x, y)) darkColor else lightColor
            }
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }

    fun buildDefaultQrFileName(workspaceName: String): String {
        val safeTitle = workspaceName.ifBlank { "workspace" }
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
            .take(28)
            .ifBlank { "workspace" }
        return "issac_ttm_qr_${safeTitle}.png"
    }

    fun writeQrBitmapToUri(context: Context, uri: Uri, bitmap: Bitmap): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                "Failed to encode QR PNG image"
            }
            stream.flush()
        } ?: error("Unable to open destination file for writing QR code")
    }

    fun shareQrCodeImage(
        context: Context,
        workspaceName: String,
        inviteUrl: String,
        bitmap: Bitmap
    ): Boolean {
        val safeTitle = workspaceName.ifBlank { "Workspace" }
        val shareText = "Scan this QR code or open the link to join $safeTitle on ISSAC TEAM TASK MANAGEMENT:\n$inviteUrl"
        return runCatching {
            val attachmentsDir = File(context.cacheDir, "attachments").apply { mkdirs() }
            val safeFileSlug = safeTitle.replace(Regex("[^A-Za-z0-9_-]"), "_").take(24).ifBlank { "workspace" }
            val qrFile = File(attachmentsDir, "issac_ttm_qr_${safeFileSlug}.png")
            FileOutputStream(qrFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                qrFile
            )
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Join $safeTitle on ISSAC TEAM TASK MANAGEMENT")
                putExtra(Intent.EXTRA_TEXT, shareText)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(sendIntent, "Share Workspace QR Code"))
            true
        }.getOrElse {
            runCatching {
                val textIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Join $safeTitle on ISSAC TEAM TASK MANAGEMENT")
                    putExtra(Intent.EXTRA_TEXT, shareText)
                }
                context.startActivity(Intent.createChooser(textIntent, "Share Workspace Invitation Link"))
                true
            }.getOrDefault(false)
        }
    }
}
