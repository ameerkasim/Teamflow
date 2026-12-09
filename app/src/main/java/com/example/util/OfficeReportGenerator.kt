package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.model.DailyUpdate
import com.example.data.model.ReportFormat
import com.example.data.model.ReportType
import com.example.data.model.TaskAttachment
import com.example.data.model.TaskItem
import com.example.data.model.TaskStatus
import com.example.data.model.TaskSubmission
import com.example.data.model.Team
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates genuine OOXML Word (.docx) and Excel (.xlsx) report packages
 * compatible with Android FileProvider, Microsoft Office, LibreOffice, and Google Docs/Sheets.
 */
object OfficeReportGenerator {

    fun generateWorkspaceDocxUri(
        context: Context,
        team: Team,
        reportType: ReportType,
        dateRangeLabel: String,
        tasks: List<TaskItem>,
        dailyUpdates: List<DailyUpdate>,
        memberPerformance: List<MemberPerformanceSnapshot>,
        generatedByName: String
    ): Result<Uri> = runCatching {
        val outFile = File(reportsDir(context), buildFileName(reportType.name.lowercase(), "docx"))
        writeWorkspaceDocxToFile(
            outFile = outFile,
            team = team,
            reportType = reportType,
            dateRangeLabel = dateRangeLabel,
            tasks = tasks,
            dailyUpdates = dailyUpdates,
            memberPerformance = memberPerformance,
            generatedByName = generatedByName
        )
        fileUri(context, outFile)
    }

    fun generateWorkspaceXlsxUri(
        context: Context,
        team: Team,
        reportType: ReportType,
        dateRangeLabel: String,
        tasks: List<TaskItem>,
        dailyUpdates: List<DailyUpdate>,
        memberPerformance: List<MemberPerformanceSnapshot>,
        generatedByName: String
    ): Result<Uri> = runCatching {
        val outFile = File(reportsDir(context), buildFileName(reportType.name.lowercase(), "xlsx"))
        writeWorkspaceXlsxToFile(
            outFile = outFile,
            team = team,
            reportType = reportType,
            dateRangeLabel = dateRangeLabel,
            tasks = tasks,
            dailyUpdates = dailyUpdates,
            memberPerformance = memberPerformance,
            generatedByName = generatedByName
        )
        fileUri(context, outFile)
    }

    fun generateTaskDocxUri(
        context: Context,
        team: Team,
        summary: TaskCategorySummary,
        submissions: List<TaskSubmission>,
        attachments: List<TaskAttachment>,
        generatedByName: String
    ): Result<Uri> = runCatching {
        val payload = PdfReportGenerator.buildTaskReportPayload(summary, submissions, attachments)
        val slug = safeSlug(payload.taskTitle)
        val outFile = File(reportsDir(context), "task_report_${slug}_${System.currentTimeMillis()}.docx")
        writeTaskDocxToFile(outFile, team, payload, generatedByName)
        fileUri(context, outFile)
    }

    fun generateTaskXlsxUri(
        context: Context,
        team: Team,
        summary: TaskCategorySummary,
        submissions: List<TaskSubmission>,
        attachments: List<TaskAttachment>,
        generatedByName: String
    ): Result<Uri> = runCatching {
        val payload = PdfReportGenerator.buildTaskReportPayload(summary, submissions, attachments)
        val slug = safeSlug(payload.taskTitle)
        val outFile = File(reportsDir(context), "task_report_${slug}_${System.currentTimeMillis()}.xlsx")
        writeTaskXlsxToFile(outFile, team, payload, generatedByName)
        fileUri(context, outFile)
    }

    fun detectFormatFromFileName(fileName: String?): ReportFormat {
        val lower = fileName.orEmpty().lowercase()
        return when {
            lower.endsWith(".docx") -> ReportFormat.DOCX
            lower.endsWith(".xlsx") -> ReportFormat.XLSX
            else -> ReportFormat.PDF
        }
    }

    fun openReport(context: Context, uri: Uri, format: ReportFormat): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, format.mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            shareReport(context, uri, format, "ISSAC TEAM TASK MANAGEMENT Report")
            false
        }
    }

    fun shareReport(context: Context, uri: Uri, format: ReportFormat, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share ${format.label} Report"))
    }

    internal fun writeWorkspaceDocxToFile(
        outFile: File,
        team: Team,
        reportType: ReportType,
        dateRangeLabel: String,
        tasks: List<TaskItem>,
        dailyUpdates: List<DailyUpdate>,
        memberPerformance: List<MemberPerformanceSnapshot>,
        generatedByName: String
    ) {
        val approved = tasks.count { it.parsedStatus == TaskStatus.APPROVED }
        val pending = tasks.count { it.parsedStatus == TaskStatus.SUBMITTED }
        val overdue = tasks.count { IstTime.isTaskOverdue(it) }
        val totalHours = maxOf(tasks.sumOf { it.loggedHours }, dailyUpdates.sumOf { it.hoursWorked })
        val completionPct = if (tasks.isNotEmpty()) (approved * 100) / tasks.size else 0

        val blocks = buildList {
            add(DocxParagraph("ISSAC TEAM TASK MANAGEMENT — ${reportType.label.uppercase()}", heading = 1))
            add(DocxParagraph("Workspace: ${team.name} (${team.parsedWorkspaceType.label})  |  Range: $dateRangeLabel"))
            add(DocxParagraph("Generated: ${IstTime.nowReadableIst()}  |  By: $generatedByName"))
            add(DocxParagraph(""))
            add(DocxParagraph("Executive Summary", heading = 2))
            add(
                DocxTable(
                    headers = listOf("Total Tasks", "Approved", "Completion %", "Pending Review", "Overdue", "Daily Updates", "Logged Hours"),
                    rows = listOf(
                        listOf(
                            tasks.size.toString(),
                            approved.toString(),
                            "$completionPct%",
                            pending.toString(),
                            overdue.toString(),
                            dailyUpdates.size.toString(),
                            "${"%.1f".format(totalHours)} hrs"
                        )
                    )
                )
            )
            add(DocxParagraph(""))
            add(DocxParagraph("Member Productivity Summary (${memberPerformance.size})", heading = 2))
            if (memberPerformance.isEmpty()) {
                add(DocxParagraph("No member performance records available."))
            } else {
                add(
                    DocxTable(
                        headers = listOf("Member", "Role", "Assigned", "Approved", "On-Time %", "Daily Updates", "Hours"),
                        rows = memberPerformance.map { m ->
                            listOf(
                                m.displayName,
                                m.roleLabel,
                                m.assignedCount.toString(),
                                m.approvedCount.toString(),
                                "${m.onTimeRatePercent}%",
                                m.dailyUpdatesCount.toString(),
                                "${"%.1f".format(m.totalHoursLogged)}h"
                            )
                        }
                    )
                )
            }
            add(DocxParagraph(""))
            add(DocxParagraph("Task Lifecycle Breakdown (${tasks.size})", heading = 2))
            if (tasks.isEmpty()) {
                add(DocxParagraph("No tasks matched the selected filters."))
            } else {
                add(
                    DocxTable(
                        headers = listOf("Title", "Category", "Status", "Due Date", "Progress", "Hours", "Assignees"),
                        rows = tasks.map { task ->
                            listOf(
                                task.title,
                                task.category,
                                task.parsedStatus.label,
                                "${task.dueDate} ${task.dueTime}".trim(),
                                "${task.progressPercent}%",
                                "${"%.1f".format(task.loggedHours)}h",
                                task.assigneeNames.joinToString(", ")
                            )
                        }
                    )
                )
            }
            if (dailyUpdates.isNotEmpty()) {
                add(DocxParagraph(""))
                add(DocxParagraph("Daily Work Updates (${dailyUpdates.size})", heading = 2))
                add(
                    DocxTable(
                        headers = listOf("Date", "Member", "Hours", "Completed Today"),
                        rows = dailyUpdates.take(60).map { u ->
                            listOf(u.date, u.memberName, "${"%.1f".format(u.hoursWorked)}h", u.completedToday)
                        }
                    )
                )
            }
        }
        writeDocxPackage(outFile, blocks)
    }

    internal fun writeTaskDocxToFile(
        outFile: File,
        team: Team,
        payload: PdfReportGenerator.TaskReportSummaryPayload,
        generatedByName: String
    ) {
        val blocks = buildList {
            add(DocxParagraph("ISSAC TEAM TASK MANAGEMENT — TASK CATEGORY REPORT", heading = 1))
            add(DocxParagraph("Task: ${payload.taskTitle}  |  Category: ${payload.category}"))
            add(DocxParagraph("Workspace: ${team.name} (${team.parsedWorkspaceType.label})  |  Generated: ${IstTime.nowReadableIst()}  |  By: $generatedByName"))
            add(DocxParagraph("Description: ${payload.description}"))
            add(DocxParagraph("Assigned: ${payload.assignedAtLabel}  |  Deadline: ${payload.deadlineAtLabel}"))
            add(DocxParagraph("Max Points: ${payload.maxPointsLabel}  |  Finalized Earned: ${payload.totalFinalizedEarned}"))
            add(DocxParagraph(""))
            add(DocxParagraph("Per-Member Assignment & Submission Breakdown (${payload.rows.size})", heading = 2))
            if (payload.rows.isEmpty()) {
                add(DocxParagraph("No member assignments recorded for this task."))
            } else {
                add(
                    DocxTable(
                        headers = listOf("Member", "Work Status", "Submission", "Submitted At", "Time Taken", "Marks", "Auto Pts", "Final Pts", "Approval", "Feedback", "Proofs"),
                        rows = payload.rows.map { r ->
                            listOf(
                                r.memberName,
                                r.workStatus,
                                r.submissionStatus,
                                r.submissionTimeLabel,
                                r.timeTakenLabel,
                                r.obtainedMarksLabel,
                                r.autoPointsLabel,
                                r.finalPointsLabel,
                                r.approvalStatus,
                                r.feedback,
                                r.proofSummary
                            )
                        }
                    )
                )
            }
        }
        writeDocxPackage(outFile, blocks)
    }

    internal fun writeWorkspaceXlsxToFile(
        outFile: File,
        team: Team,
        reportType: ReportType,
        dateRangeLabel: String,
        tasks: List<TaskItem>,
        dailyUpdates: List<DailyUpdate>,
        memberPerformance: List<MemberPerformanceSnapshot>,
        generatedByName: String
    ) {
        val approved = tasks.count { it.parsedStatus == TaskStatus.APPROVED }
        val pending = tasks.count { it.parsedStatus == TaskStatus.SUBMITTED }
        val overdue = tasks.count { IstTime.isTaskOverdue(it) }
        val totalHours = maxOf(tasks.sumOf { it.loggedHours }, dailyUpdates.sumOf { it.hoursWorked })
        val completionPct = if (tasks.isNotEmpty()) (approved * 100) / tasks.size else 0

        val summaryRows = listOf(
            listOf("Report", reportType.label),
            listOf("Workspace", "${team.name} (${team.parsedWorkspaceType.label})"),
            listOf("Date Range", dateRangeLabel),
            listOf("Generated By", generatedByName),
            listOf("Generated At (IST)", IstTime.nowReadableIst()),
            listOf("Total Tasks", tasks.size.toString()),
            listOf("Approved Tasks", approved.toString()),
            listOf("Completion Rate", "$completionPct%"),
            listOf("Pending Review", pending.toString()),
            listOf("Overdue Tasks", overdue.toString()),
            listOf("Daily Updates", dailyUpdates.size.toString()),
            listOf("Total Logged Hours", "%.1f".format(totalHours))
        )

        val taskRows = listOf(
            listOf("Task Title", "Category", "Status", "Start Date", "Due Date", "Due Time", "Progress %", "Est. Hours", "Logged Hours", "Assignees")
        ) + tasks.map { task ->
            listOf(
                task.title,
                task.category,
                task.parsedStatus.label,
                task.startDate,
                task.dueDate,
                task.dueTime,
                "${task.progressPercent}%",
                "%.1f".format(task.estimatedHours),
                "%.1f".format(task.loggedHours),
                task.assigneeNames.joinToString(", ")
            )
        }

        val memberRows = listOf(
            listOf("Member", "Role", "Assigned", "Approved", "In Progress", "Submitted", "Overdue", "On-Time %", "Daily Updates", "Logged Hours")
        ) + memberPerformance.map { m ->
            listOf(
                m.displayName,
                m.roleLabel,
                m.assignedCount.toString(),
                m.approvedCount.toString(),
                m.inProgressCount.toString(),
                m.submittedCount.toString(),
                m.overdueCount.toString(),
                "${m.onTimeRatePercent}%",
                m.dailyUpdatesCount.toString(),
                "%.1f".format(m.totalHoursLogged)
            )
        }

        val updateRows = listOf(
            listOf("Date", "Member", "Hours Worked", "Completed Today", "Work In Progress", "Blockers")
        ) + dailyUpdates.map { u ->
            listOf(
                u.date,
                u.memberName,
                "%.1f".format(u.hoursWorked),
                u.completedToday,
                u.workInProgress.orEmpty(),
                u.blockers.orEmpty()
            )
        }

        writeXlsxPackage(
            outFile = outFile,
            sheets = listOf(
                XlsxSheet("Summary", summaryRows),
                XlsxSheet("Tasks", taskRows),
                XlsxSheet("Members", memberRows),
                XlsxSheet("Daily Updates", updateRows)
            )
        )
    }

    internal fun writeTaskXlsxToFile(
        outFile: File,
        team: Team,
        payload: PdfReportGenerator.TaskReportSummaryPayload,
        generatedByName: String
    ) {
        val overviewRows = listOf(
            listOf("Task Title", payload.taskTitle),
            listOf("Category", payload.category),
            listOf("Workspace", "${team.name} (${team.parsedWorkspaceType.label})"),
            listOf("Description", payload.description),
            listOf("Assigned At (IST)", payload.assignedAtLabel),
            listOf("Deadline (IST)", payload.deadlineAtLabel),
            listOf("Max Points", payload.maxPointsLabel),
            listOf("Finalized Earned", payload.totalFinalizedEarned),
            listOf("Assigned Members", payload.totalAssignedMembers.toString()),
            listOf("Submitted", payload.submittedCount.toString()),
            listOf("Pending Review", payload.pendingCount.toString()),
            listOf("Approved", payload.approvedCount.toString()),
            listOf("Generated By", generatedByName),
            listOf("Generated At (IST)", IstTime.nowReadableIst())
        )
        val detailRows = listOf(
            listOf("Member", "Assignment Status", "Work Status", "Submission", "Submitted At", "Time Taken", "Marks (Obtained/Total)", "Auto Points", "Manual Points", "Final Points", "Approval", "Response", "Feedback", "Proofs")
        ) + payload.rows.map { r ->
            listOf(
                r.memberName,
                r.assignmentStatus,
                r.workStatus,
                r.submissionStatus,
                r.submissionTimeLabel,
                r.timeTakenLabel,
                r.obtainedMarksLabel,
                r.autoPointsLabel,
                r.manualPointsLabel,
                r.finalPointsLabel,
                r.approvalStatus,
                r.responseMessage,
                r.feedback,
                r.proofSummary
            )
        }
        writeXlsxPackage(
            outFile = outFile,
            sheets = listOf(
                XlsxSheet("Overview", overviewRows),
                XlsxSheet("Assignments", detailRows)
            )
        )
    }

    private sealed interface DocxBlock
    private data class DocxParagraph(val text: String, val heading: Int = 0) : DocxBlock
    private data class DocxTable(val headers: List<String>, val rows: List<List<String>>) : DocxBlock
    private data class XlsxSheet(val name: String, val rows: List<List<String>>)

    private fun writeDocxPackage(outFile: File, blocks: List<DocxBlock>) {
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""

        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        val docBody = buildString {
            for (block in blocks) {
                when (block) {
                    is DocxParagraph -> {
                        val sizeHalfPts = when (block.heading) {
                            1 -> 32
                            2 -> 24
                            else -> 20
                        }
                        val boldXml = if (block.heading > 0) "<w:b/>" else ""
                        val colorXml = if (block.heading > 0) "<w:color w:val=\"123D2B\"/>" else ""
                        append("<w:p><w:r><w:rPr>$boldXml$colorXml<w:sz w:val=\"$sizeHalfPts\"/></w:rPr><w:t xml:space=\"preserve\">${xmlEscape(block.text)}</w:t></w:r></w:p>")
                    }
                    is DocxTable -> {
                        append("<w:tbl><w:tblPr><w:tblBorders>")
                        append("<w:top w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"CBD5E1\"/>")
                        append("<w:left w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"CBD5E1\"/>")
                        append("<w:bottom w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"CBD5E1\"/>")
                        append("<w:right w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"CBD5E1\"/>")
                        append("<w:insideH w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"E2E8F0\"/>")
                        append("<w:insideV w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"E2E8F0\"/>")
                        append("</w:tblBorders></w:tblPr>")
                        append("<w:tr>")
                        block.headers.forEach { header ->
                            append("<w:tc><w:tcPr><w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"F1F5F9\"/></w:tcPr><w:p><w:r><w:rPr><w:b/><w:sz w:val=\"18\"/></w:rPr><w:t xml:space=\"preserve\">${xmlEscape(header)}</w:t></w:r></w:p></w:tc>")
                        }
                        append("</w:tr>")
                        block.rows.forEach { row ->
                            append("<w:tr>")
                            row.forEach { cell ->
                                append("<w:tc><w:p><w:r><w:rPr><w:sz w:val=\"18\"/></w:rPr><w:t xml:space=\"preserve\">${xmlEscape(cell)}</w:t></w:r></w:p></w:tc>")
                            }
                            append("</w:tr>")
                        }
                        append("</w:tbl>")
                    }
                }
            }
        }

        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>
    $docBody
    <w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1080" w:right="1080" w:bottom="1080" w:left="1080"/></w:sectPr>
  </w:body>
</w:document>"""

        ZipOutputStream(FileOutputStream(outFile)).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", contentTypes)
            writeZipEntry(zip, "_rels/.rels", rels)
            writeZipEntry(zip, "word/document.xml", documentXml)
        }
    }

    private fun writeXlsxPackage(outFile: File, sheets: List<XlsxSheet>) {
        val sheetOverrides = sheets.indices.joinToString("\n  ") { idx ->
            "<Override PartName=\"/xl/worksheets/sheet${idx + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
        }
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.workbook+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
  $sheetOverrides
</Types>"""

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        val wbSheetXml = sheets.mapIndexed { idx, sheet ->
            val safeSheetName = sheet.name.replace(Regex("[:\\\\/?*\\[\\]]"), " ").trim().ifBlank { "Sheet${idx + 1}" }.take(31)
            "<sheet name=\"${xmlEscape(safeSheetName)}\" sheetId=\"${idx + 1}\" r:id=\"rId${idx + 1}\"/>"
        }.joinToString("\n    ")

        val workbookXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    $wbSheetXml
  </sheets>
</workbook>"""

        val wbRelsEntries = sheets.indices.joinToString("\n  ") { idx ->
            "<Relationship Id=\"rId${idx + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet${idx + 1}.xml\"/>"
        }
        val wbRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  $wbRelsEntries
  <Relationship Id="rId${sheets.size + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

        val stylesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFE8F1EC"/></patternFill></fill>
  </fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
  </cellXfs>
</styleSheet>"""

        ZipOutputStream(FileOutputStream(outFile)).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", contentTypes)
            writeZipEntry(zip, "_rels/.rels", rootRels)
            writeZipEntry(zip, "xl/workbook.xml", workbookXml)
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", wbRelsXml)
            writeZipEntry(zip, "xl/styles.xml", stylesXml)
            sheets.forEachIndexed { idx, sheet ->
                val rowsXml = sheet.rows.mapIndexed { rIdx, row ->
                    val styleAttr = if (rIdx == 0) " s=\"1\"" else ""
                    val cellsXml = row.mapIndexed { cIdx, value ->
                        val ref = "${colLetter(cIdx)}${rIdx + 1}"
                        "<c r=\"$ref\" t=\"inlineStr\"$styleAttr><is><t xml:space=\"preserve\">${xmlEscape(value)}</t></is></c>"
                    }.joinToString("")
                    "<row r=\"${rIdx + 1}\">$cellsXml</row>"
                }.joinToString("\n    ")
                val sheetXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>
    $rowsXml
  </sheetData>
</worksheet>"""
                writeZipEntry(zip, "xl/worksheets/sheet${idx + 1}.xml", sheetXml)
            }
        }
    }

    private fun writeZipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun colLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.insert(0, ('A' + (n % 26)))
            n = (n / 26) - 1
        }
        return sb.toString()
    }

    private fun xmlEscape(value: String): String = buildString(value.length) {
        value.forEach { ch ->
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                '\u0000' -> Unit
                else -> if (ch.code >= 0x20 || ch == '\t' || ch == '\n' || ch == '\r') append(ch)
            }
        }
    }

    private fun reportsDir(context: Context): File =
        File(context.cacheDir, "reports").apply { mkdirs() }

    private fun buildFileName(prefix: String, ext: String): String =
        "${prefix}_${System.currentTimeMillis()}.$ext"

    private fun safeSlug(raw: String): String = raw
        .lowercase()
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
        .ifBlank { "task" }
        .take(28)

    private fun fileUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}
