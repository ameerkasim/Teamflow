package com.example.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.model.JoinRequestStatus
import com.example.data.model.WorkspaceJoinRequest
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object JoinRequestsCsvExporter {

    val CSV_HEADERS = listOf(
        "Request ID",
        "Workspace",
        "Applicant Name",
        "Applicant Email",
        "Status",
        "Submitted At (IST)",
        "Reviewed By Admin",
        "Reviewed At (IST)",
        "Review Note"
    )

    fun escapeCsvCell(raw: String): String {
        val sanitized = raw.replace("\r\n", "\n").replace("\r", "\n")
        val needsQuotes = sanitized.contains(',') ||
            sanitized.contains('"') ||
            sanitized.contains('\n')
        return if (needsQuotes) {
            "\"${sanitized.replace("\"", "\"\"")}\""
        } else {
            sanitized
        }
    }

    fun buildDefaultFileName(
        workspaceName: String,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val slug = workspaceName
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(28)
            .ifBlank { "workspace" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).apply {
            timeZone = IstTime.timeZone
        }.format(Date(nowMillis))
        return "issac_ttm_join_requests_${slug}_$stamp.csv"
    }

    fun buildCsvContent(
        requests: List<WorkspaceJoinRequest>,
        defaultWorkspaceName: String = ""
    ): String {
        val sb = StringBuilder()
        sb.append(CSV_HEADERS.joinToString(",") { escapeCsvCell(it) })
        sb.append("\n")

        for (req in requests) {
            val status = req.parsedStatus
            val submittedAt = when {
                req.requestedAtMillis > 0L -> IstTime.formatMillisIst(req.requestedAtMillis)
                req.requestDate.isNotBlank() -> req.requestDate
                req.createdAt != null -> IstTime.formatTimestamp(req.createdAt)
                else -> ""
            }
            val reviewedAt = when {
                status == JoinRequestStatus.PENDING -> ""
                req.reviewedAtMillis > 0L -> IstTime.formatMillisIst(req.reviewedAtMillis)
                req.updatedAt != null -> IstTime.formatTimestamp(req.updatedAt)
                else -> ""
            }
            val reviewedBy = if (status == JoinRequestStatus.PENDING) {
                ""
            } else {
                req.reviewedByName.orEmpty().ifBlank { "Workspace Admin" }
            }
            val row = listOf(
                req.id,
                req.teamName.ifBlank { defaultWorkspaceName },
                req.applicantName.ifBlank { "Applicant" },
                req.applicantEmail,
                status.label,
                submittedAt,
                reviewedBy,
                reviewedAt,
                req.reviewNote.orEmpty()
            )
            sb.append(row.joinToString(",") { escapeCsvCell(it) })
            sb.append("\n")
        }
        return sb.toString()
    }

    fun writeCsvToUri(
        context: Context,
        uri: Uri,
        csvContent: String
    ): Result<Unit> = runCatching {
        val output = context.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("Unable to open destination file for CSV export.")
        output.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write(csvContent)
        }
    }

    fun writeCsvToCacheFile(
        context: Context,
        workspaceName: String,
        requests: List<WorkspaceJoinRequest>
    ): Result<File> = runCatching {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val fileName = buildDefaultFileName(workspaceName)
        val csvFile = File(reportsDir, fileName)
        val csvContent = buildCsvContent(requests, defaultWorkspaceName = workspaceName)
        FileOutputStream(csvFile).bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write(csvContent)
        }
        csvFile
    }

    fun createAndShareCsv(
        context: Context,
        workspaceName: String,
        requests: List<WorkspaceJoinRequest>
    ): Result<Uri> = runCatching {
        val csvFile = writeCsvToCacheFile(context, workspaceName, requests).getOrThrow()
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            csvFile
        )
        val safeTeam = workspaceName.ifBlank { "Workspace" }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "$safeTeam Join Requests Report (CSV)")
            putExtra(
                Intent.EXTRA_TEXT,
                "Attached CSV report of ${requests.size} join request(s) for $safeTeam."
            )
            clipData = ClipData.newRawUri("Join Requests CSV", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Export Join Requests CSV"))
        uri
    }
}
