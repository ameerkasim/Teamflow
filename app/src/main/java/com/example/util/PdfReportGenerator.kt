package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.model.DailyUpdate
import com.example.data.model.ReportType
import com.example.data.model.SubmissionReviewStatus
import com.example.data.model.TaskAssignment
import com.example.data.model.TaskAttachment
import com.example.data.model.TaskItem
import com.example.data.model.TaskStatus
import com.example.data.model.TaskSubmission
import com.example.data.model.Team
import java.io.File
import java.io.FileOutputStream

object PdfReportGenerator {

    private const val PAGE_WIDTH = 595 // A4 width in PostScript points
    private const val PAGE_HEIGHT = 842 // A4 height in PostScript points
    private const val MARGIN = 36f

    fun generateAndGetUri(
        context: Context,
        team: Team,
        reportType: ReportType,
        dateRangeLabel: String,
        tasks: List<TaskItem>,
        dailyUpdates: List<DailyUpdate>,
        memberPerformance: List<MemberPerformanceSnapshot>,
        generatedByName: String
    ): Result<Uri> {
        val document = PdfDocument()
        return try {
            var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            var page = document.startPage(pageInfo)
            var canvas = page.canvas

            val headerBgPaint = Paint().apply { color = Color.parseColor("#123D2B") }
            val goldAccentPaint = Paint().apply { color = Color.parseColor("#D4A64A") }
            val ivoryBoxPaint = Paint().apply { color = Color.parseColor("#F7F8F4") }
            val borderPaint = Paint().apply {
                color = Color.parseColor("#E2E8F0")
                strokeWidth = 1f
                style = Paint.Style.STROKE
            }
            val titlePaint = Paint().apply {
                color = Color.WHITE
                textSize = 14f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subHeaderPaint = Paint().apply {
                color = Color.parseColor("#DCECE4")
                textSize = 10f
            }
            val sectionPaint = Paint().apply {
                color = Color.parseColor("#0F172A")
                textSize = 13f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = Paint().apply {
                color = Color.parseColor("#0F172A")
                textSize = 10f
            }
            val mutedPaint = Paint().apply {
                color = Color.parseColor("#64748B")
                textSize = 9f
            }

            fun drawHeaderFooter(c: Canvas, pNum: Int) {
                // Branded Top Banner
                c.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 76f, headerBgPaint)
                c.drawRect(0f, 76f, PAGE_WIDTH.toFloat(), 79f, goldAccentPaint)
                c.drawText("ISSAC TEAM TASK MANAGEMENT  •  ${reportType.label.uppercase()}", MARGIN, 30f, titlePaint)
                c.drawText(
                    "Workspace: ${team.name}  |  Range: $dateRangeLabel",
                    MARGIN,
                    48f,
                    subHeaderPaint
                )
                c.drawText(
                    "Generated: ${IstTime.nowReadableIst()}  •  By: $generatedByName",
                    MARGIN,
                    64f,
                    subHeaderPaint
                )

                // Footer
                c.drawLine(MARGIN, PAGE_HEIGHT - 36f, PAGE_WIDTH - MARGIN, PAGE_HEIGHT - 36f, borderPaint)
                c.drawText("ISSAC TEAM TASK MANAGEMENT Workspace Report (${team.timezone})", MARGIN, PAGE_HEIGHT - 20f, mutedPaint)
                c.drawText("Page $pNum", PAGE_WIDTH - MARGIN - 40f, PAGE_HEIGHT - 20f, mutedPaint)
            }

            fun ensureSpace(currentY: Float, needed: Float): Float {
                if (currentY + needed <= PAGE_HEIGHT - 54f) return currentY
                document.finishPage(page)
                pageNumber += 1
                pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                page = document.startPage(pageInfo)
                canvas = page.canvas
                drawHeaderFooter(canvas, pageNumber)
                return 102f
            }

            drawHeaderFooter(canvas, pageNumber)
            var y = 104f

            // Summary KPI Box
            val approved = tasks.count { it.parsedStatus == TaskStatus.APPROVED }
            val pending = tasks.count { it.parsedStatus == TaskStatus.SUBMITTED }
            val overdue = tasks.count { IstTime.isTaskOverdue(it) }
            val totalHours = maxOf(
                tasks.sumOf { it.loggedHours },
                dailyUpdates.sumOf { it.hoursWorked }
            )
            val completionPct = if (tasks.isNotEmpty()) (approved * 100) / tasks.size else 0

            canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 66f, ivoryBoxPaint)
            canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 66f, borderPaint)
            canvas.drawText("Executive Summary", MARGIN + 12f, y + 20f, sectionPaint)
            canvas.drawText(
                "Total Tasks: ${tasks.size}   |   Approved: $approved ($completionPct%)   |   Pending Review: $pending   |   Overdue: $overdue",
                MARGIN + 12f,
                y + 38f,
                bodyPaint
            )
            canvas.drawText(
                "Daily Updates Logged: ${dailyUpdates.size}   |   Total Logged Effort: ${"%.1f".format(totalHours)} hrs",
                MARGIN + 12f,
                y + 54f,
                mutedPaint
            )
            y += 86f

            // Member Performance Table
            if (memberPerformance.isNotEmpty()) {
                y = ensureSpace(y, 50f)
                canvas.drawText("Member Productivity Summary", MARGIN, y, sectionPaint)
                y += 16f
                canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, borderPaint)
                y += 14f
                canvas.drawText("Member", MARGIN, y, mutedPaint)
                canvas.drawText("Assigned", MARGIN + 165f, y, mutedPaint)
                canvas.drawText("Approved", MARGIN + 230f, y, mutedPaint)
                canvas.drawText("On-Time", MARGIN + 295f, y, mutedPaint)
                canvas.drawText("Updates", MARGIN + 360f, y, mutedPaint)
                canvas.drawText("Hours", MARGIN + 430f, y, mutedPaint)
                y += 10f

                for (m in memberPerformance) {
                    y = ensureSpace(y, 20f)
                    canvas.drawText(m.displayName.take(24), MARGIN, y + 10f, bodyPaint)
                    canvas.drawText("${m.assignedCount}", MARGIN + 165f, y + 10f, bodyPaint)
                    canvas.drawText("${m.approvedCount}", MARGIN + 230f, y + 10f, bodyPaint)
                    canvas.drawText("${m.onTimeRatePercent}%", MARGIN + 295f, y + 10f, bodyPaint)
                    canvas.drawText("${m.dailyUpdatesCount}", MARGIN + 360f, y + 10f, bodyPaint)
                    canvas.drawText("${"%.1f".format(m.totalHoursLogged)}h", MARGIN + 430f, y + 10f, bodyPaint)
                    y += 18f
                }
                y += 14f
            }

            // Task Breakdown Table
            y = ensureSpace(y, 50f)
            canvas.drawText("Task Lifecycle Breakdown (${tasks.size})", MARGIN, y, sectionPaint)
            y += 16f
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, borderPaint)
            y += 14f
            if (tasks.isEmpty()) {
                canvas.drawText("No tasks matched the selected filters.", MARGIN, y + 6f, mutedPaint)
                y += 22f
            } else {
                for (task in tasks) {
                    y = ensureSpace(y, 34f)
                    val overdueTag = if (IstTime.isTaskOverdue(task)) " [OVERDUE]" else ""
                    canvas.drawText(
                        "• ${task.title.take(46)}$overdueTag",
                        MARGIN,
                        y + 10f,
                        bodyPaint
                    )
                    canvas.drawText(
                        "Status: ${task.parsedStatus.label}  |  Category: ${task.category}  |  Due: ${task.dueDate}  |  Assignees: ${task.assigneeNames.joinToString().take(28)}",
                        MARGIN + 10f,
                        y + 23f,
                        mutedPaint
                    )
                    y += 32f
                }
            }

            // Daily Updates Section
            if (dailyUpdates.isNotEmpty()) {
                y = ensureSpace(y, 50f)
                y += 8f
                canvas.drawText("Daily Work Updates (${dailyUpdates.size})", MARGIN, y, sectionPaint)
                y += 18f
                for (update in dailyUpdates.take(30)) {
                    y = ensureSpace(y, 36f)
                    canvas.drawText(
                        "${update.date} — ${update.memberName} (${update.hoursWorked}h)",
                        MARGIN,
                        y + 10f,
                        bodyPaint
                    )
                    canvas.drawText(
                        "Completed: ${update.completedToday.replace("\n", " ").take(88)}",
                        MARGIN + 10f,
                        y + 23f,
                        mutedPaint
                    )
                    y += 32f
                }
            }

            document.finishPage(page)

            val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val safeName = reportType.name.lowercase() + "_" + System.currentTimeMillis() + ".pdf"
            val pdfFile = File(reportsDir, safeName)
            FileOutputStream(pdfFile).use { out ->
                document.writeTo(out)
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                pdfFile
            )
            Result.success(uri)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            try {
                document.close()
            } catch (_: Exception) {
            }
        }
    }

    fun sharePdf(context: Context, uri: Uri, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share ISSAC TEAM TASK MANAGEMENT PDF Report"))
    }

    fun openPdf(context: Context, uri: Uri): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            sharePdf(context, uri, "ISSAC TEAM TASK MANAGEMENT Report")
            false
        }
    }

    data class TaskReportRow(
        val memberName: String,
        val assignmentStatus: String,
        val workStatus: String,
        val submissionStatus: String,
        val submissionTimeLabel: String,
        val timeTakenLabel: String,
        val autoPointsLabel: String,
        val obtainedMarksLabel: String,
        val manualPointsLabel: String,
        val finalPointsLabel: String,
        val approvalStatus: String,
        val feedback: String,
        val responseMessage: String,
        val proofSummary: String
    )

    data class TaskReportSummaryPayload(
        val taskId: String,
        val taskTitle: String,
        val description: String,
        val category: String,
        val assignedAtLabel: String,
        val deadlineAtLabel: String,
        val maxPointsLabel: String,
        val totalAssignedMembers: Int,
        val submittedCount: Int,
        val pendingCount: Int,
        val approvedCount: Int,
        val totalFinalizedEarned: String,
        val rows: List<TaskReportRow>
    )

    fun buildTaskReportPayload(
        summary: TaskCategorySummary,
        submissions: List<TaskSubmission>,
        attachments: List<TaskAttachment>
    ): TaskReportSummaryPayload {
        val task = summary.task
        val rows = summary.assignments.map { a ->
            val memberSubs = submissions
                .filter { it.taskId == task.id && it.memberUid == a.memberUid }
                .sortedByDescending { it.revisionNumber }
            val latestSub = memberSubs.firstOrNull()
            val memberProofs = attachments.filter { it.taskId == task.id && it.uploaderUid == a.memberUid }
            val subTime = if (a.lastSubmittedAtMillis > 0L) {
                IstTime.formatMillisIst(a.lastSubmittedAtMillis)
            } else if (a.firstSubmittedAtMillis > 0L) {
                IstTime.formatMillisIst(a.firstSubmittedAtMillis)
            } else {
                "Not Submitted"
            }
            val timeTaken = if (a.timeTakenMillis > 0L) {
                IstTime.formatDurationMillis(a.timeTakenMillis)
            } else {
                "Not Submitted"
            }
            TaskReportRow(
                memberName = a.memberName,
                assignmentStatus = a.parsedAssignmentStatus.label,
                workStatus = "${a.parsedWorkStatus.label} (${a.progressPercent}%)",
                submissionStatus = a.parsedSubmissionStatus.label,
                submissionTimeLabel = subTime,
                timeTakenLabel = timeTaken,
                autoPointsLabel = PointsCalculator.formatPoints(a.autoPoints),
                obtainedMarksLabel = PointsCalculator.formatObtainedOverTotal(
                    PointsCalculator.effectiveObtainedMarks(a),
                    summary.maxAvailablePoints
                ),
                manualPointsLabel = a.manualAdjustedPoints?.let { PointsCalculator.formatPoints(it) } ?: "None",
                finalPointsLabel = PointsCalculator.formatPoints(a.finalPoints),
                approvalStatus = a.approvalStatus,
                feedback = a.latestFeedback?.ifBlank { "No feedback" } ?: "No feedback",
                responseMessage = latestSub?.workCompleted?.ifBlank { "No response submitted" }
                    ?: a.latestSubmissionSummary?.ifBlank { "No response submitted" }
                    ?: "No response submitted",
                proofSummary = if (memberProofs.isNotEmpty()) {
                    "${memberProofs.size} file(s): ${memberProofs.joinToString { it.fileName }.take(80)}"
                } else {
                    "No proof uploaded"
                }
            )
        }
        return TaskReportSummaryPayload(
            taskId = task.id,
            taskTitle = task.title,
            description = task.description?.ifBlank { "No description provided" } ?: "No description provided",
            category = task.category,
            assignedAtLabel = IstTime.formatMillisIst(summary.assignedAtMillis),
            deadlineAtLabel = IstTime.formatMillisIst(summary.deadlineAtMillis),
            maxPointsLabel = PointsCalculator.formatPoints(summary.maxAvailablePoints),
            totalAssignedMembers = summary.totalAssignedMembers,
            submittedCount = summary.submittedCount,
            pendingCount = summary.pendingReviewCount,
            approvedCount = summary.approvedCount,
            totalFinalizedEarned = PointsCalculator.formatPoints(summary.totalFinalizedPointsEarned),
            rows = rows
        )
    }

    fun generateTaskSpecificReportUri(
        context: Context,
        team: Team,
        summary: TaskCategorySummary,
        submissions: List<TaskSubmission>,
        attachments: List<TaskAttachment>,
        generatedByName: String
    ): Result<Uri> {
        val payload = buildTaskReportPayload(summary, submissions, attachments)
        val document = PdfDocument()
        return try {
            var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            var page = document.startPage(pageInfo)
            var canvas = page.canvas

            val headerBgPaint = Paint().apply { color = Color.parseColor("#123D2B") }
            val goldAccentPaint = Paint().apply { color = Color.parseColor("#D4A64A") }
            val ivoryBoxPaint = Paint().apply { color = Color.parseColor("#F7F8F4") }
            val borderPaint = Paint().apply {
                color = Color.parseColor("#E2E8F0")
                strokeWidth = 1f
                style = Paint.Style.STROKE
            }
            val titlePaint = Paint().apply {
                color = Color.WHITE
                textSize = 13.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subHeaderPaint = Paint().apply {
                color = Color.parseColor("#DCECE4")
                textSize = 10f
            }
            val sectionPaint = Paint().apply {
                color = Color.parseColor("#0F172A")
                textSize = 12.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = Paint().apply {
                color = Color.parseColor("#0F172A")
                textSize = 9.5f
            }
            val mutedPaint = Paint().apply {
                color = Color.parseColor("#64748B")
                textSize = 8.8f
            }

            fun drawHeaderFooter(c: Canvas, pNum: Int) {
                c.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 76f, headerBgPaint)
                c.drawRect(0f, 76f, PAGE_WIDTH.toFloat(), 79f, goldAccentPaint)
                c.drawText("ISSAC TEAM TASK MANAGEMENT  •  TASK CATEGORY REPORT", MARGIN, 29f, titlePaint)
                c.drawText(
                    "Task: ${payload.taskTitle.take(52)}  |  Category: ${payload.category}",
                    MARGIN,
                    47f,
                    subHeaderPaint
                )
                c.drawText(
                    "Workspace: ${team.name}  •  Generated: ${IstTime.nowReadableIst()}  •  By: $generatedByName",
                    MARGIN,
                    63f,
                    subHeaderPaint
                )
                c.drawLine(MARGIN, PAGE_HEIGHT - 36f, PAGE_WIDTH - MARGIN, PAGE_HEIGHT - 36f, borderPaint)
                c.drawText("ISSAC TEAM TASK MANAGEMENT Task Report (${team.timezone})", MARGIN, PAGE_HEIGHT - 20f, mutedPaint)
                c.drawText("Page $pNum", PAGE_WIDTH - MARGIN - 40f, PAGE_HEIGHT - 20f, mutedPaint)
            }

            fun ensureSpace(currentY: Float, needed: Float): Float {
                if (currentY + needed <= PAGE_HEIGHT - 54f) return currentY
                document.finishPage(page)
                pageNumber += 1
                pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                page = document.startPage(pageInfo)
                canvas = page.canvas
                drawHeaderFooter(canvas, pageNumber)
                return 102f
            }

            drawHeaderFooter(canvas, pageNumber)
            var y = 102f

            // Task Metadata Box
            canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 104f, ivoryBoxPaint)
            canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 104f, borderPaint)
            canvas.drawText(payload.taskTitle.take(64), MARGIN + 12f, y + 19f, sectionPaint)
            canvas.drawText("Description: ${payload.description.replace("\n", " ").take(84)}", MARGIN + 12f, y + 35f, bodyPaint)
            canvas.drawText(
                "Assigned: ${payload.assignedAtLabel}   |   Deadline: ${payload.deadlineAtLabel}",
                MARGIN + 12f,
                y + 52f,
                mutedPaint
            )
            canvas.drawText(
                "Max Points: ${payload.maxPointsLabel}   |   Finalized Earned: ${payload.totalFinalizedEarned}",
                MARGIN + 12f,
                y + 68f,
                bodyPaint
            )
            canvas.drawText(
                "Assigned: ${payload.totalAssignedMembers}   |   Submitted: ${payload.submittedCount}   |   Pending Review: ${payload.pendingCount}   |   Approved: ${payload.approvedCount}",
                MARGIN + 12f,
                y + 84f,
                bodyPaint
            )
            y += 120f

            // Per-member assignment breakdown
            canvas.drawText("Per-Member Assignment & Submission Breakdown (${payload.rows.size})", MARGIN, y, sectionPaint)
            y += 16f

            if (payload.rows.isEmpty()) {
                canvas.drawText("No member assignments recorded for this task.", MARGIN, y + 8f, mutedPaint)
            } else {
                for (row in payload.rows) {
                    y = ensureSpace(y, 128f)
                    canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 116f, ivoryBoxPaint)
                    canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 116f, borderPaint)
                    canvas.drawText(
                        "${row.memberName}  —  Work: ${row.workStatus}  |  Approval: ${row.approvalStatus}",
                        MARGIN + 10f,
                        y + 18f,
                        sectionPaint
                    )
                    canvas.drawText(
                        "Submission: ${row.submissionStatus}  |  Time: ${row.submissionTimeLabel}  |  Elapsed: ${row.timeTakenLabel}",
                        MARGIN + 10f,
                        y + 35f,
                        bodyPaint
                    )
                    canvas.drawText(
                        "Marks: ${row.obtainedMarksLabel}  |  Auto: ${row.autoPointsLabel}  |  Final: ${row.finalPointsLabel}",
                        MARGIN + 10f,
                        y + 52f,
                        bodyPaint
                    )
                    canvas.drawText(
                        "Response: ${row.responseMessage.replace("\n", " ").take(82)}",
                        MARGIN + 10f,
                        y + 70f,
                        mutedPaint
                    )
                    canvas.drawText(
                        "Feedback: ${row.feedback.replace("\n", " ").take(82)}",
                        MARGIN + 10f,
                        y + 86f,
                        mutedPaint
                    )
                    canvas.drawText(
                        "Proofs: ${row.proofSummary.take(84)}",
                        MARGIN + 10f,
                        y + 102f,
                        mutedPaint
                    )
                    y += 126f
                }
            }

            document.finishPage(page)

            val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val safeTaskSlug = payload.taskTitle
                .lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .ifBlank { "task" }
                .take(28)
            val safeName = "task_report_${safeTaskSlug}_${System.currentTimeMillis()}.pdf"
            val pdfFile = File(reportsDir, safeName)
            FileOutputStream(pdfFile).use { out ->
                document.writeTo(out)
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                pdfFile
            )
            Result.success(uri)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            try {
                document.close()
            } catch (_: Exception) {
            }
        }
    }
}

