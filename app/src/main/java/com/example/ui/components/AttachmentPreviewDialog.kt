package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.ui.theme.PrimaryBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftBackground
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SoftLavenderText
import com.example.util.AttachmentHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class PreviewableFile(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val downloadUrl: String? = null,
    val previewBase64: String? = null
)

@Composable
fun AttachmentPreviewDialog(
    file: PreviewableFile,
    onDismiss: () -> Unit,
    onShowMessage: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    val resolvedMime = remember(file) { AttachmentHelper.resolveMimeType(file.mimeType, file.fileName) }
    val ext = remember(file.fileName) { file.fileName.substringAfterLast('.', "").lowercase() }

    val isImage = resolvedMime.startsWith("image/", ignoreCase = true) ||
        ext in setOf("png", "jpg", "jpeg", "webp", "gif")
    val isPdf = resolvedMime == "application/pdf" || ext == "pdf"
    val isText = ext in setOf("txt", "csv", "rtf") ||
        resolvedMime.startsWith("text/", ignoreCase = true) ||
        resolvedMime in setOf("application/rtf", "application/csv")

    var isLoadingFile by remember(file) { mutableStateOf(!isImage) }
    var resolvedFile by remember(file) { mutableStateOf<File?>(null) }
    var loadError by remember(file) { mutableStateOf<String?>(null) }
    var textContent by remember(file) { mutableStateOf<String?>(null) }

    LaunchedEffect(file) {
        if (!isImage) {
            isLoadingFile = true
            loadError = null
            val res = AttachmentHelper.resolveOrDownloadAttachmentFile(
                context = context,
                fileName = file.fileName,
                mimeType = resolvedMime,
                downloadUrl = file.downloadUrl,
                previewBase64 = file.previewBase64,
                sizeBytes = file.sizeBytes
            )
            res.onSuccess { local ->
                resolvedFile = local
                if (isText) {
                    textContent = withContext(Dispatchers.IO) { AttachmentHelper.readTextPreview(local) }
                }
            }.onFailure { err ->
                loadError = err.localizedMessage ?: "Could not load file for preview."
            }
            isLoadingFile = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = PureWhite,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, SoftBorder),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(min = 320.dp, max = 660.dp)
                .testTag("attachment_preview_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = file.fileName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${ext.uppercase().ifBlank { "FILE" }} • ${AttachmentHelper.formatSize(file.sizeBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_attachment_preview_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close preview",
                            tint = PrimaryBlack
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 240.dp, max = 470.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(SoftBackground),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isImage -> ZoomableImagePreview(file = file)
                        isLoadingFile -> Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            CircularProgressIndicator(color = PrimaryBlack)
                            Text("Preparing preview…", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
                        }
                        loadError != null && resolvedFile == null -> Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                tint = SecondaryText,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = loadError ?: "Preview unavailable",
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText
                            )
                        }
                        isPdf && resolvedFile != null -> PdfPagePreview(pdfFile = resolvedFile!!)
                        isText && textContent != null -> SelectionContainer {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .horizontalScroll(rememberScrollState())
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = textContent!!.ifBlank { "(Empty text file)" },
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = PrimaryBlack
                                )
                            }
                        }
                        else -> Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Surface(
                                color = SoftLavender,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.size(56.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Description,
                                        contentDescription = null,
                                        tint = SoftLavenderText,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${ext.uppercase().ifBlank { "Document" }} Ready",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlack
                            )
                            Text(
                                text = "Use Open With or Save / Share below to inspect this file in its native viewer.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryText
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val local = resolvedFile ?: AttachmentHelper.resolveLocalOrInlineFile(
                                context, file.fileName, file.previewBase64, file.sizeBytes
                            )
                            val res = if (local != null) {
                                AttachmentHelper.openOrShareFile(context, local, file.fileName, resolvedMime, shareOnly = true)
                            } else if (!file.downloadUrl.isNullOrBlank()) {
                                val taskAttachmentFallback = com.example.data.model.TaskAttachment(
                                    fileName = file.fileName,
                                    mimeType = resolvedMime,
                                    sizeBytes = file.sizeBytes,
                                    downloadUrl = file.downloadUrl,
                                    previewBase64 = file.previewBase64
                                )
                                AttachmentHelper.openOrShareAttachment(context, taskAttachmentFallback, shareOnly = true)
                            } else {
                                Result.failure(IllegalStateException("File not downloaded yet."))
                            }
                            if (res.isFailure) {
                                onShowMessage(res.exceptionOrNull()?.localizedMessage ?: "Unable to share file", true)
                            }
                        },
                        shape = TeamFlowButtonShape,
                        border = BorderStroke(1.dp, SoftBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("preview_share_file_button")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share / Save")
                    }

                    Button(
                        onClick = {
                            val local = resolvedFile ?: AttachmentHelper.resolveLocalOrInlineFile(
                                context, file.fileName, file.previewBase64, file.sizeBytes
                            )
                            val res = if (local != null) {
                                AttachmentHelper.openOrShareFile(context, local, file.fileName, resolvedMime, shareOnly = false)
                            } else if (!file.downloadUrl.isNullOrBlank()) {
                                val taskAttachmentFallback = com.example.data.model.TaskAttachment(
                                    fileName = file.fileName,
                                    mimeType = resolvedMime,
                                    sizeBytes = file.sizeBytes,
                                    downloadUrl = file.downloadUrl,
                                    previewBase64 = file.previewBase64
                                )
                                AttachmentHelper.openOrShareAttachment(context, taskAttachmentFallback, shareOnly = false)
                            } else {
                                Result.failure(IllegalStateException("File not downloaded yet."))
                            }
                            if (res.isFailure) {
                                onShowMessage(res.exceptionOrNull()?.localizedMessage ?: "Unable to open file", true)
                            }
                        },
                        shape = TeamFlowButtonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryBlack,
                            contentColor = PureWhite
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("preview_open_file_button")
                    ) {
                        Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open With")
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomableImagePreview(file: PreviewableFile) {
    var scale by remember(file) { mutableFloatStateOf(1f) }
    val decodedBitmap = remember(file.previewBase64) { AttachmentHelper.decodeBase64Bitmap(file.previewBase64) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { scale = (scale - 0.5f).coerceAtLeast(1f) }) {
                Icon(Icons.Outlined.ZoomOut, contentDescription = "Zoom out", tint = PrimaryBlack)
            }
            Text(
                text = "${(scale * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = PrimaryBlack
            )
            IconButton(onClick = { scale = (scale + 0.5f).coerceAtMost(4f) }) {
                Icon(Icons.Outlined.ZoomIn, contentDescription = "Zoom in", tint = PrimaryBlack)
            }
            if (scale > 1f) {
                TextButton(onClick = { scale = 1f }) {
                    Text("Reset", color = SoftLavenderText)
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 4f)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val imgModifier = Modifier
                .fillMaxSize()
                .graphicsLayer(scaleX = scale, scaleY = scale)
            when {
                !file.downloadUrl.isNullOrBlank() -> AsyncImage(
                    model = file.downloadUrl,
                    contentDescription = file.fileName,
                    contentScale = ContentScale.Fit,
                    modifier = imgModifier
                )
                decodedBitmap != null -> Image(
                    bitmap = decodedBitmap.asImageBitmap(),
                    contentDescription = file.fileName,
                    contentScale = ContentScale.Fit,
                    modifier = imgModifier
                )
                else -> Text(
                    text = "Image preview unavailable.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText
                )
            }
        }
    }
}

@Composable
private fun PdfPagePreview(pdfFile: File) {
    var pageIndex by remember(pdfFile) { mutableIntStateOf(0) }
    var pageCount by remember(pdfFile) { mutableIntStateOf(0) }
    var renderedBitmap by remember(pdfFile) { mutableStateOf<Bitmap?>(null) }
    var renderError by remember(pdfFile) { mutableStateOf<String?>(null) }

    val holder = remember(pdfFile) {
        runCatching {
            val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)
            pageCount = renderer.pageCount
            pfd to renderer
        }.onFailure {
            renderError = it.localizedMessage ?: "Unable to open PDF."
        }.getOrNull()
    }

    DisposableEffect(holder) {
        onDispose {
            runCatching { holder?.second?.close() }
            runCatching { holder?.first?.close() }
        }
    }

    LaunchedEffect(holder, pageIndex) {
        val renderer = holder?.second ?: return@LaunchedEffect
        if (renderer.pageCount <= 0) return@LaunchedEffect
        val safeIdx = pageIndex.coerceIn(0, renderer.pageCount - 1)
        renderedBitmap = withContext(Dispatchers.IO) {
            renderer.openPage(safeIdx).use { page ->
                val bmp = Bitmap.createBitmap(
                    (page.width * 2).coerceIn(480, 1400),
                    (page.height * 2).coerceIn(640, 1980),
                    Bitmap.Config.ARGB_8888
                )
                bmp.eraseColor(android.graphics.Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bmp
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (pageCount > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { pageIndex = (pageIndex - 1).coerceAtLeast(0) },
                    enabled = pageIndex > 0
                ) {
                    Icon(Icons.AutoMirrored.Outlined.NavigateBefore, contentDescription = "Previous page")
                }
                Text(
                    text = "Page ${pageIndex + 1} of $pageCount",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlack
                )
                IconButton(
                    onClick = { pageIndex = (pageIndex + 1).coerceAtMost(pageCount - 1) },
                    enabled = pageIndex < pageCount - 1
                ) {
                    Icon(Icons.AutoMirrored.Outlined.NavigateNext, contentDescription = "Next page")
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            when {
                renderError != null -> Text(
                    text = renderError!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText
                )
                renderedBitmap != null -> Image(
                    bitmap = renderedBitmap!!.asImageBitmap(),
                    contentDescription = "PDF page ${pageIndex + 1}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp)
                )
                else -> CircularProgressIndicator(color = PrimaryBlack)
            }
        }
    }
}
