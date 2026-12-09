package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.model.TaskAttachment
import com.example.data.model.TaskSubmission
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.PrimaryBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftBackground
import com.example.ui.theme.SoftBlueContainer
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.SoftGreenContainer
import com.example.ui.theme.SoftGreenText
import com.example.ui.theme.SoftLavenderContainer
import com.example.ui.theme.SoftLavenderText
import com.example.ui.theme.SoftOrangeContainer
import com.example.ui.theme.SoftOrangeText
import com.example.ui.theme.SoftRedContainer
import com.example.ui.theme.SoftRedText
import com.example.util.AttachmentHelper
import com.example.util.IstTime
import com.example.util.ProofGridFilter

private const val PROOF_PAGE_SIZE = 24

private data class ProofBadgeMeta(
    val label: String,
    val containerColor: Color,
    val contentColor: Color,
    val icon: ImageVector,
    val isImage: Boolean
)

private fun resolveProofBadge(att: TaskAttachment): ProofBadgeMeta {
    val ext = att.fileName.substringAfterLast('.', "").lowercase()
    val mime = AttachmentHelper.resolveMimeType(att.mimeType, att.fileName).lowercase()
    return when {
        mime.startsWith("image/") || ext in setOf("png", "jpg", "jpeg", "webp", "gif") ->
            ProofBadgeMeta(
                label = ext.uppercase().ifBlank { "IMG" },
                containerColor = SoftBlueContainer,
                contentColor = SoftBlueText,
                icon = Icons.Outlined.Image,
                isImage = true
            )
        mime == "application/pdf" || ext == "pdf" ->
            ProofBadgeMeta("PDF", SoftRedContainer, SoftRedText, Icons.Outlined.PictureAsPdf, false)
        ext in setOf("xls", "xlsx", "csv") || mime.contains("spreadsheet") || mime.contains("excel") ->
            ProofBadgeMeta(ext.uppercase().ifBlank { "SHEET" }, SoftGreenContainer, SoftGreenText, Icons.Outlined.TableChart, false)
        mime.startsWith("audio/") || att.fileName.startsWith("voice_memo_") || ext in setOf("3gp", "mp3", "wav", "m4a") ->
            ProofBadgeMeta("AUDIO", SoftLavenderContainer, SoftLavenderText, Icons.Outlined.AudioFile, false)
        mime.startsWith("video/") || ext in setOf("mp4", "mov", "webm") ->
            ProofBadgeMeta(ext.uppercase().ifBlank { "VIDEO" }, SoftOrangeContainer, SoftOrangeText, Icons.Outlined.VideoFile, false)
        ext in setOf("zip", "rar", "7z") || mime.contains("zip") ->
            ProofBadgeMeta(ext.uppercase().ifBlank { "ZIP" }, SoftLavenderContainer, SoftLavenderText, Icons.Outlined.FolderZip, false)
        else ->
            ProofBadgeMeta(ext.uppercase().ifBlank { "FILE" }.take(6), SoftBlueContainer, SoftBlueText, Icons.Outlined.Description, false)
    }
}

@Composable
fun ViewAllProofsDialog(
    taskTitle: String,
    attachments: List<TaskAttachment>,
    submissions: List<TaskSubmission>,
    currentUserId: String,
    isAdmin: Boolean,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onDismiss: () -> Unit,
    onPreview: (PreviewableFile) -> Unit,
    onDeleteAttachment: ((String) -> Unit)? = null,
    onShowMessage: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var visibleLimit by rememberSaveable { mutableIntStateOf(PROOF_PAGE_SIZE) }

    LaunchedEffect(searchQuery) {
        visibleLimit = PROOF_PAGE_SIZE
    }

    val submissionMap = remember(submissions) {
        submissions.associateBy { it.id }
    }

    val totalUniqueProofs = remember(attachments) {
        ProofGridFilter.filterAndPaginate(attachments, "", Int.MAX_VALUE)
    }
    val allMatchingProofs = remember(attachments, searchQuery) {
        ProofGridFilter.filterAndPaginate(attachments, searchQuery, Int.MAX_VALUE)
    }
    val visibleProofs = remember(attachments, searchQuery, visibleLimit) {
        ProofGridFilter.filterAndPaginate(attachments, searchQuery, visibleLimit)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler(onBack = onDismiss)

        Surface(
            color = SoftBackground,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, SoftBorder),
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.92f)
                .imePadding()
                .navigationBarsPadding()
                .testTag("view_all_proofs_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PureWhite)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "All Uploaded Proofs (${allMatchingProofs.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$taskTitle • Showing ${visibleProofs.size} of ${allMatchingProofs.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_view_all_proofs_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close proofs grid",
                            tint = PrimaryBlack
                        )
                    }
                }
                HorizontalDivider(color = SoftBorder)

                // Search bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PureWhite)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search by member name...") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = SecondaryText
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Clear search",
                                        tint = SecondaryText
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentBlue,
                            unfocusedBorderColor = SoftBorder,
                            focusedContainerColor = SoftBackground,
                            unfocusedContainerColor = SoftBackground
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("view_all_proofs_search_input")
                    )
                }
                HorizontalDivider(color = SoftBorder)

                // Grid Content
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    val columns = when {
                        maxWidth >= 840.dp -> 4
                        maxWidth >= 480.dp -> 2
                        else -> 1
                    }

                    when {
                        isLoading -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(color = PrimaryBlack)
                                    Text(
                                        "Loading proofs…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SecondaryText
                                    )
                                }
                            }
                        }
                        !errorMessage.isNullOrBlank() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                ErrorStateCard(message = errorMessage)
                            }
                        }
                        totalUniqueProofs.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(20.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                TeamFlowEmptyState(
                                    title = "No Proof Attachments Yet",
                                    subtitle = "Proof screenshots, PDFs, documents, and voice memos uploaded by assignees appear here."
                                )
                            }
                        }
                        visibleProofs.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(20.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                TeamFlowEmptyState(
                                    title = "No Matching Proofs",
                                    subtitle = "No proofs uploaded by \"${searchQuery.trim()}\".",
                                    actionLabel = "Clear Search",
                                    onAction = { searchQuery = "" }
                                )
                            }
                        }
                        else -> {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(columns),
                                contentPadding = PaddingValues(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("view_all_proofs_grid")
                            ) {
                                items(
                                    items = visibleProofs,
                                    key = { it.id.ifBlank { "${it.fileName}_${it.uploaderUid}" } }
                                ) { att ->
                                    val badge = remember(att.fileName, att.mimeType) {
                                        resolveProofBadge(att)
                                    }
                                    val decodedBitmap = remember(att.previewBase64, badge.isImage) {
                                        if (badge.isImage) AttachmentHelper.decodeBase64Bitmap(att.previewBase64)
                                        else null
                                    }
                                    val linkedSubmission = att.submissionId?.let { submissionMap[it] }
                                    val timestampText = remember(linkedSubmission, att.createdAt) {
                                        when {
                                            linkedSubmission != null && linkedSubmission.submittedAtMillis > 0L ->
                                                IstTime.formatMillisIst(linkedSubmission.submittedAtMillis)
                                            linkedSubmission?.createdAt != null ->
                                                IstTime.formatTimestamp(linkedSubmission.createdAt)
                                            att.createdAt != null ->
                                                IstTime.formatTimestamp(att.createdAt)
                                            else -> "Uploaded proof"
                                        }
                                    }
                                    val previewable = PreviewableFile(
                                        fileName = att.fileName,
                                        mimeType = att.mimeType,
                                        sizeBytes = att.sizeBytes,
                                        downloadUrl = att.downloadUrl,
                                        previewBase64 = att.previewBase64
                                    )

                                    Card(
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                                        border = BorderStroke(1.dp, SoftBorder),
                                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("proof_grid_card_${att.id}")
                                    ) {
                                        Column {
                                            // Thumbnail / Badge
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(124.dp)
                                                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                                                    .background(SoftBackground)
                                                    .clickable { onPreview(previewable) },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                when {
                                                    badge.isImage && decodedBitmap != null -> Image(
                                                        bitmap = decodedBitmap.asImageBitmap(),
                                                        contentDescription = att.fileName,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                    badge.isImage && !att.downloadUrl.isNullOrBlank() -> AsyncImage(
                                                        model = att.downloadUrl,
                                                        contentDescription = att.fileName,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                    else -> Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Surface(
                                                            color = badge.containerColor,
                                                            shape = RoundedCornerShape(14.dp),
                                                            modifier = Modifier.size(48.dp)
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(
                                                                    imageVector = badge.icon,
                                                                    contentDescription = badge.label,
                                                                    tint = badge.contentColor,
                                                                    modifier = Modifier.size(24.dp)
                                                                )
                                                            }
                                                        }
                                                        Surface(
                                                            color = badge.containerColor,
                                                            shape = RoundedCornerShape(50.dp)
                                                        ) {
                                                            Text(
                                                                text = badge.label,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.Bold,
                                                                color = badge.contentColor,
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            Column(
                                                modifier = Modifier.padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = att.fileName.ifBlank { "Attachment" },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = PrimaryBlack,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = att.uploaderName.ifBlank { "Team Member" },
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = AccentBlue,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = if (att.sizeBytes > 0L) {
                                                        "$timestampText • ${AttachmentHelper.formatSize(att.sizeBytes)}"
                                                    } else {
                                                        timestampText
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SecondaryText,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )

                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(top = 4.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    OutlinedButton(
                                                        onClick = { onPreview(previewable) },
                                                        shape = TeamFlowButtonShape,
                                                        border = BorderStroke(1.dp, SoftBorder),
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .heightIn(min = 48.dp)
                                                            .testTag("proof_grid_preview_${att.id}")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Outlined.Visibility,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(15.dp)
                                                        )
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Preview", maxLines = 1)
                                                    }
                                                    Button(
                                                        onClick = {
                                                            AttachmentHelper.openOrShareAttachment(
                                                                context = context,
                                                                attachment = att,
                                                                shareOnly = false
                                                            ).onFailure { err ->
                                                                onShowMessage(
                                                                    err.localizedMessage ?: "Unable to open file",
                                                                    true
                                                                )
                                                            }
                                                        },
                                                        shape = TeamFlowButtonShape,
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = PrimaryBlack,
                                                            contentColor = PureWhite
                                                        ),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .heightIn(min = 48.dp)
                                                            .testTag("proof_grid_open_${att.id}")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Outlined.Download,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(15.dp)
                                                        )
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Open", maxLines = 1)
                                                    }
                                                    if (onDeleteAttachment != null &&
                                                        (isAdmin || att.uploaderUid == currentUserId)
                                                    ) {
                                                        IconButton(
                                                            onClick = { onDeleteAttachment(att.id) },
                                                            modifier = Modifier.size(48.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Outlined.Delete,
                                                                contentDescription = "Delete proof ${att.fileName}",
                                                                tint = SoftRedText
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                if (allMatchingProofs.size > visibleProofs.size) {
                                    item(span = { GridItemSpan(columns) }) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Button(
                                                onClick = { visibleLimit += PROOF_PAGE_SIZE },
                                                shape = TeamFlowButtonShape,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = PrimaryBlack,
                                                    contentColor = PureWhite
                                                ),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("view_all_proofs_load_more")
                                            ) {
                                                Text(
                                                    "Show More (${allMatchingProofs.size - visibleProofs.size} remaining)"
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
