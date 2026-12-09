import { jsPDF } from 'jspdf';
import {
  AlignmentType,
  BorderStyle,
  Document,
  HeadingLevel,
  Packer,
  Paragraph,
  ShadingType,
  Table,
  TableCell,
  TableRow,
  TextRun,
  WidthType,
} from 'docx';
import ExcelJS from 'exceljs';
import {
  REPORT_TYPE_LABELS,
  TASK_STATUS_LABELS,
  parseReportType,
  parseTaskStatus,
  parseWorkspaceType,
  timestampToMillis,
  WORKSPACE_TYPE_LABELS,
  type DailyUpdate,
  type ReportFormat,
  type ReportType,
  type TaskAssignment,
  type TaskAttachment,
  type TaskItem,
  type TaskSubmission,
  type Team,
  type TeamMember,
} from '../types/models';
import {
  buildEffectiveAssignmentsForTask,
  computeMemberPerformance,
  computeTeamAnalytics,
  effectiveDeadlineAtMillis,
  effectiveMaxPoints,
  effectiveObtainedMarks,
  formatObtainedOverTotal,
  formatPoints,
} from './analyticsAndPoints';
import { triggerBlobDownload } from './attachments';
import { formatDurationMillis, formatMillisIst, nowReadableIst } from './istTime';

export interface GenerateReportPdfInput {
  team: Team;
  reportType: ReportType;
  title: string;
  dateRangeLabel: string;
  tasks: TaskItem[];
  dailyUpdates: DailyUpdate[];
  members: TeamMember[];
  assignments?: TaskAssignment[];
  submissions?: TaskSubmission[];
  attachments?: TaskAttachment[];
  targetMember?: TeamMember | null;
  targetTask?: TaskItem | null;
  generatedByName: string;
}

export interface GeneratedReportResult {
  fileName: string;
  format: ReportFormat;
  taskCount: number;
  approvedCount: number;
  dailyUpdatesCount: number;
  totalHours: number;
}

export type GeneratedPdfResult = GeneratedReportResult;

function buildScopedReportDataset(input: GenerateReportPdfInput) {
  const activeTasks = input.tasks.filter((t) => !t.archived);
  const filteredTasks = input.targetTask
    ? [input.targetTask]
    : input.targetMember
      ? activeTasks.filter((t) => t.assigneeUids.includes(input.targetMember!.uid))
      : activeTasks;

  const filteredUpdates = input.targetMember
    ? input.dailyUpdates.filter((u) => u.memberUid === input.targetMember!.uid)
    : input.dailyUpdates;

  const approvedCount = filteredTasks.filter((t) => parseTaskStatus(t.status) === 'APPROVED').length;
  const totalTaskHours = filteredTasks.reduce((acc, t) => acc + (t.loggedHours || 0), 0);
  const totalUpdateHours = filteredUpdates.reduce((acc, u) => acc + (u.hoursWorked || 0), 0);
  const totalHours = Math.round(Math.max(totalTaskHours, totalUpdateHours) * 100) / 100;

  const analytics = computeTeamAnalytics(input.members, filteredTasks);
  const perfRows = computeMemberPerformance(
    input.targetMember ? [input.targetMember] : input.members,
    filteredTasks,
    filteredUpdates,
    []
  );
  const taskAssignments = input.targetTask
    ? buildEffectiveAssignmentsForTask(
        input.targetTask,
        input.assignments || [],
        input.members,
        input.submissions || [],
        input.attachments || []
      )
    : [];

  return {
    filteredTasks,
    filteredUpdates,
    approvedCount,
    totalHours,
    analytics,
    perfRows,
    taskAssignments,
  };
}

function buildReportFilename(input: GenerateReportPdfInput, ext: 'pdf' | 'docx' | 'xlsx'): string {
  const safeSlug = (input.title || input.reportType)
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '_')
    .replace(/^_|_$/g, '')
    .slice(0, 48);
  return `issac_ttm_${safeSlug || 'report'}_${Date.now()}.${ext}`;
}

export function generateAndDownloadReportPdf(input: GenerateReportPdfInput): GeneratedReportResult {
  const doc = new jsPDF({
    orientation: 'portrait',
    unit: 'pt',
    format: 'a4',
  });

  const pageWidth = doc.internal.pageSize.getWidth();
  const pageHeight = doc.internal.pageSize.getHeight();
  const margin = 40;
  const contentWidth = pageWidth - margin * 2;
  let y = 44;

  const ensureSpace = (needed: number) => {
    if (y + needed > pageHeight - 44) {
      doc.addPage();
      y = 44;
    }
  };

  const drawTextWrapped = (
    text: string,
    x: number,
    maxW: number,
    fontSize = 9.5,
    color: [number, number, number] = [30, 30, 30],
    bold = false
  ) => {
    doc.setFont('helvetica', bold ? 'bold' : 'normal');
    doc.setFontSize(fontSize);
    doc.setTextColor(color[0], color[1], color[2]);
    const lines = doc.splitTextToSize(text, maxW) as string[];
    const lineHeight = fontSize * 1.35;
    lines.forEach((line) => {
      ensureSpace(lineHeight + 4);
      doc.text(line, x, y);
      y += lineHeight;
    });
  };

  const workspaceLabel = WORKSPACE_TYPE_LABELS[parseWorkspaceType(input.team.workspaceType)];
  doc.setFillColor(23, 23, 23);
  doc.roundedRect(margin, y, contentWidth, 68, 10, 10, 'F');
  doc.setFont('helvetica', 'bold');
  doc.setFontSize(17);
  doc.setTextColor(255, 255, 255);
  doc.text(input.title || REPORT_TYPE_LABELS[parseReportType(input.reportType)], margin + 16, y + 26);
  doc.setFont('helvetica', 'normal');
  doc.setFontSize(9.5);
  doc.setTextColor(220, 220, 220);
  doc.text(
    `${input.team.name} (${workspaceLabel})  •  ${input.dateRangeLabel}  •  Generated ${nowReadableIst()}`,
    margin + 16,
    y + 44
  );
  doc.setFontSize(8.5);
  doc.setTextColor(185, 195, 210);
  doc.text(
    `Prepared by ${input.generatedByName || 'ISSAC TEAM TASK MANAGEMENT Admin'}`,
    margin + 16,
    y + 58
  );
  y += 86;

  const {
    filteredTasks,
    filteredUpdates,
    approvedCount,
    totalHours,
    analytics,
    perfRows,
    taskAssignments,
  } = buildScopedReportDataset(input);

  ensureSpace(64);
  const cardW = (contentWidth - 24) / 4;
  const kpis = [
    { label: 'Tasks', value: String(filteredTasks.length), fill: [243, 217, 210] as [number, number, number] },
    { label: 'Approved', value: String(approvedCount), fill: [236, 245, 200] as [number, number, number] },
    { label: 'Daily Updates', value: String(filteredUpdates.length), fill: [241, 220, 232] as [number, number, number] },
    { label: 'Hours Logged', value: `${totalHours.toFixed(1)}h`, fill: [230, 217, 245] as [number, number, number] },
  ];
  kpis.forEach((kpi, idx) => {
    const cx = margin + idx * (cardW + 8);
    doc.setFillColor(kpi.fill[0], kpi.fill[1], kpi.fill[2]);
    doc.roundedRect(cx, y, cardW, 52, 8, 8, 'F');
    doc.setFont('helvetica', 'bold');
    doc.setFontSize(15);
    doc.setTextColor(23, 23, 23);
    doc.text(kpi.value, cx + 10, y + 25);
    doc.setFont('helvetica', 'normal');
    doc.setFontSize(8.5);
    doc.setTextColor(80, 80, 80);
    doc.text(kpi.label, cx + 10, y + 40);
  });
  y += 70;

  if (input.targetTask) {
    const task = input.targetTask;
    drawTextWrapped('TASK TRACKING SPECIFICATION', margin, contentWidth, 10.5, [52, 120, 232], true);
    y += 4;
    drawTextWrapped(
      `Title: ${task.title} | Category: ${task.category} | Status: ${TASK_STATUS_LABELS[parseTaskStatus(task.status)]}`,
      margin,
      contentWidth,
      9.5,
      [30, 30, 30]
    );
    drawTextWrapped(
      `Due: ${task.dueDate} ${task.dueTime} IST  •  Max Points: ${formatPoints(effectiveMaxPoints(task))}  •  Deadline: ${formatMillisIst(effectiveDeadlineAtMillis(task))}`,
      margin,
      contentWidth,
      9,
      [90, 90, 90]
    );
    if (task.description) {
      drawTextWrapped(`Description: ${task.description}`, margin, contentWidth, 9, [60, 60, 60]);
    }
    y += 8;

    drawTextWrapped(`ASSIGNEE BREAKDOWN (${taskAssignments.length})`, margin, contentWidth, 10.5, [52, 120, 232], true);
    y += 4;

    taskAssignments.forEach((a) => {
      ensureSpace(64);
      doc.setFillColor(247, 244, 243);
      doc.roundedRect(margin, y, contentWidth, 56, 6, 6, 'F');
      doc.setFont('helvetica', 'bold');
      doc.setFontSize(10);
      doc.setTextColor(23, 23, 23);
      doc.text(`${a.memberName} (${a.memberEmail || a.memberUid})`, margin + 10, y + 16);
      doc.setFont('helvetica', 'normal');
      doc.setFontSize(8.5);
      doc.setTextColor(70, 70, 70);
      doc.text(
        `Status: ${a.approvalStatus}  •  Submissions: ${a.submissionCount}  •  Proofs: ${a.proofCount}  •  Marks: ${formatObtainedOverTotal(effectiveObtainedMarks(a), effectiveMaxPoints(task))}  •  Final: ${formatPoints(a.finalPoints)}`,
        margin + 10,
        y + 32
      );
      const timing =
        a.firstSubmittedAtMillis > 0
          ? `First Submitted: ${formatMillisIst(a.firstSubmittedAtMillis)}  •  Duration: ${formatDurationMillis(a.timeTakenMillis)}`
          : 'Not yet submitted';
      doc.text(timing, margin + 10, y + 46);
      y += 64;
    });
  } else {
    drawTextWrapped(
      `WORKSPACE SUMMARY • Completion Rate: ${analytics.completionRatePercent}% • Pending Approval: ${analytics.pendingApprovalCount} • Overdue: ${analytics.overdueCount}`,
      margin,
      contentWidth,
      10,
      [52, 120, 232],
      true
    );
    y += 8;

    if (perfRows.length > 0) {
      drawTextWrapped('MEMBER PERFORMANCE BREAKDOWN', margin, contentWidth, 10.5, [23, 23, 23], true);
      y += 4;
      perfRows.forEach((m) => {
        ensureSpace(44);
        doc.setFillColor(247, 244, 243);
        doc.roundedRect(margin, y, contentWidth, 38, 6, 6, 'F');
        doc.setFont('helvetica', 'bold');
        doc.setFontSize(9.5);
        doc.setTextColor(23, 23, 23);
        doc.text(`${m.displayName} (${m.role})`, margin + 10, y + 15);
        doc.setFont('helvetica', 'normal');
        doc.setFontSize(8.5);
        doc.setTextColor(80, 80, 80);
        doc.text(
          `Assigned: ${m.assignedCount}  •  Approved: ${m.approvedCount} (${m.completionRatePercent}%)  •  Daily Updates: ${m.dailyUpdatesCount}  •  Hours: ${m.totalHoursLogged.toFixed(1)}h`,
          margin + 10,
          y + 29
        );
        y += 44;
      });
      y += 6;
    }

    drawTextWrapped(`TASKS (${filteredTasks.length})`, margin, contentWidth, 10.5, [23, 23, 23], true);
    y += 4;
    filteredTasks.slice(0, 60).forEach((task) => {
      ensureSpace(42);
      doc.setDrawColor(232, 228, 226);
      doc.roundedRect(margin, y, contentWidth, 36, 5, 5, 'S');
      doc.setFont('helvetica', 'bold');
      doc.setFontSize(9.5);
      doc.setTextColor(23, 23, 23);
      doc.text(task.title.slice(0, 72), margin + 10, y + 14);
      doc.setFont('helvetica', 'normal');
      doc.setFontSize(8.2);
      doc.setTextColor(95, 95, 95);
      doc.text(
        `${TASK_STATUS_LABELS[parseTaskStatus(task.status)]}  •  ${task.category}  •  Due ${task.dueDate} ${task.dueTime}  •  ${task.loggedHours.toFixed(1)}h  •  ${task.assigneeNames.join(', ').slice(0, 40)}`,
        margin + 10,
        y + 28
      );
      y += 42;
    });

    if (filteredUpdates.length > 0) {
      y += 8;
      drawTextWrapped(`RECENT DAILY UPDATES (${filteredUpdates.length})`, margin, contentWidth, 10.5, [23, 23, 23], true);
      y += 4;
      filteredUpdates.slice(0, 20).forEach((u) => {
        ensureSpace(46);
        doc.setFillColor(250, 248, 247);
        doc.roundedRect(margin, y, contentWidth, 40, 5, 5, 'F');
        doc.setFont('helvetica', 'bold');
        doc.setFontSize(9);
        doc.setTextColor(23, 23, 23);
        doc.text(`${u.memberName}  •  ${u.date}  •  ${u.hoursWorked.toFixed(1)}h (Rev #${u.revisionCount})`, margin + 10, y + 14);
        doc.setFont('helvetica', 'normal');
        doc.setFontSize(8.3);
        doc.setTextColor(80, 80, 80);
        doc.text(u.completedToday.replace(/\s+/g, ' ').slice(0, 105), margin + 10, y + 29);
        y += 46;
      });
    }
  }

  const pageCount = doc.getNumberOfPages();
  for (let i = 1; i <= pageCount; i += 1) {
    doc.setPage(i);
    doc.setFont('helvetica', 'normal');
    doc.setFontSize(8);
    doc.setTextColor(140, 140, 140);
    doc.text(
      `ISSAC TEAM TASK MANAGEMENT Workspace Report • ${input.team.name} • Page ${i} of ${pageCount}`,
      margin,
      pageHeight - 20
    );
  }

  const fileName = buildReportFilename(input, 'pdf');
  doc.save(fileName);
  void timestampToMillis;

  return {
    fileName,
    format: 'PDF',
    taskCount: filteredTasks.length,
    approvedCount,
    dailyUpdatesCount: filteredUpdates.length,
    totalHours,
  };
}

function makeTableCell(text: string, header = false): TableCell {
  return new TableCell({
    shading: header
      ? { type: ShadingType.SOLID, color: '171717', fill: '171717' }
      : { type: ShadingType.SOLID, color: 'F7F4F3', fill: 'F7F4F3' },
    children: [
      new Paragraph({
        children: [
          new TextRun({
            text: text || '-',
            bold: header,
            size: header ? 20 : 18,
            color: header ? 'FFFFFF' : '171717',
          }),
        ],
      }),
    ],
  });
}

function buildDocxTable(headers: string[], rows: string[][]): Table {
  const safeRows = rows.length > 0 ? rows : [headers.map(() => '-')];
  return new Table({
    width: { size: 100, type: WidthType.PERCENTAGE },
    borders: {
      top: { style: BorderStyle.SINGLE, size: 1, color: 'D6CFCB' },
      bottom: { style: BorderStyle.SINGLE, size: 1, color: 'D6CFCB' },
      left: { style: BorderStyle.SINGLE, size: 1, color: 'D6CFCB' },
      right: { style: BorderStyle.SINGLE, size: 1, color: 'D6CFCB' },
      insideHorizontal: { style: BorderStyle.SINGLE, size: 1, color: 'E5DFDC' },
      insideVertical: { style: BorderStyle.SINGLE, size: 1, color: 'E5DFDC' },
    },
    rows: [
      new TableRow({
        tableHeader: true,
        children: headers.map((h) => makeTableCell(h, true)),
      }),
      ...safeRows.map(
        (r) =>
          new TableRow({
            children: r.map((cell) => makeTableCell(cell, false)),
          })
      ),
    ],
  });
}

function createDocxDocument(input: GenerateReportPdfInput): Document {
  const {
    filteredTasks,
    filteredUpdates,
    approvedCount,
    totalHours,
    analytics,
    perfRows,
    taskAssignments,
  } = buildScopedReportDataset(input);
  const workspaceLabel = WORKSPACE_TYPE_LABELS[parseWorkspaceType(input.team.workspaceType)];
  const reportTitle = input.title || REPORT_TYPE_LABELS[parseReportType(input.reportType)];

  const children: (Paragraph | Table)[] = [
    new Paragraph({
      heading: HeadingLevel.HEADING_1,
      children: [new TextRun({ text: reportTitle, bold: true, size: 32, color: '171717' })],
    }),
    new Paragraph({
      children: [
        new TextRun({
          text: `${input.team.name} (${workspaceLabel}) • ${input.dateRangeLabel} • Generated ${nowReadableIst()}`,
          size: 20,
          color: '525252',
        }),
      ],
    }),
    new Paragraph({
      children: [
        new TextRun({
          text: `Prepared by ${input.generatedByName || 'ISSAC TEAM TASK MANAGEMENT'}`,
          size: 18,
          color: '777777',
        }),
      ],
    }),
    new Paragraph({ text: '' }),
    new Paragraph({
      heading: HeadingLevel.HEADING_2,
      children: [new TextRun({ text: 'Executive Summary', bold: true, size: 24 })],
    }),
    buildDocxTable(
      ['Metric', 'Value'],
      [
        ['Workspace', `${input.team.name} (${workspaceLabel})`],
        ['Report Type', REPORT_TYPE_LABELS[parseReportType(input.reportType)]],
        ['Period', input.dateRangeLabel],
        ['Total Tasks', String(filteredTasks.length)],
        ['Approved Tasks', String(approvedCount)],
        ['Overall Completion Rate', `${analytics.completionRatePercent}%`],
        ['Daily Updates', String(filteredUpdates.length)],
        ['Hours Logged', `${totalHours.toFixed(1)}h`],
      ]
    ),
    new Paragraph({ text: '' }),
  ];

  if (input.targetTask) {
    children.push(
      new Paragraph({
        heading: HeadingLevel.HEADING_2,
        children: [new TextRun({ text: 'Task Assignee Breakdown', bold: true, size: 24 })],
      }),
      buildDocxTable(
        ['Member', 'Email', 'Approval Status', 'Submissions', 'Proofs', 'Marks (Obtained/Total)', 'Final Points'],
        taskAssignments.map((a) => [
          a.memberName,
          a.memberEmail || a.memberUid,
          a.approvalStatus,
          String(a.submissionCount),
          String(a.proofCount),
          formatObtainedOverTotal(effectiveObtainedMarks(a), effectiveMaxPoints(input.targetTask!)),
          formatPoints(a.finalPoints),
        ])
      ),
      new Paragraph({ text: '' })
    );
  } else {
    if (perfRows.length > 0) {
      children.push(
        new Paragraph({
          heading: HeadingLevel.HEADING_2,
          children: [new TextRun({ text: 'Member Performance Breakdown', bold: true, size: 24 })],
        }),
        buildDocxTable(
          ['Member', 'Role', 'Assigned', 'Approved', 'Completion %', 'Updates', 'Hours'],
          perfRows.map((m) => [
            m.displayName,
            m.role,
            String(m.assignedCount),
            String(m.approvedCount),
            `${m.completionRatePercent}%`,
            String(m.dailyUpdatesCount),
            `${m.totalHoursLogged.toFixed(1)}h`,
          ])
        ),
        new Paragraph({ text: '' })
      );
    }

    children.push(
      new Paragraph({
        heading: HeadingLevel.HEADING_2,
        children: [new TextRun({ text: `Tasks (${filteredTasks.length})`, bold: true, size: 24 })],
      }),
      buildDocxTable(
        ['Title', 'Category', 'Status', 'Due Date (IST)', 'Hours', 'Assignees'],
        filteredTasks.map((t) => [
          t.title,
          t.category,
          TASK_STATUS_LABELS[parseTaskStatus(t.status)],
          `${t.dueDate} ${t.dueTime}`,
          `${(t.loggedHours || 0).toFixed(1)}h`,
          t.assigneeNames.join(', ') || 'Unassigned',
        ])
      ),
      new Paragraph({ text: '' })
    );
  }

  if (filteredUpdates.length > 0) {
    children.push(
      new Paragraph({
        heading: HeadingLevel.HEADING_2,
        children: [new TextRun({ text: `Daily Updates (${filteredUpdates.length})`, bold: true, size: 24 })],
      }),
      buildDocxTable(
        ['Member', 'Date', 'Hours', 'Revision', 'Completed Summary'],
        filteredUpdates.slice(0, 50).map((u) => [
          u.memberName,
          u.date,
          `${u.hoursWorked.toFixed(1)}h`,
          `#${u.revisionCount}`,
          u.completedToday.replace(/\s+/g, ' ').slice(0, 180),
        ])
      )
    );
  }

  children.push(
    new Paragraph({ text: '' }),
    new Paragraph({
      alignment: AlignmentType.RIGHT,
      children: [
        new TextRun({
          text: `ISSAC TEAM TASK MANAGEMENT • ${input.team.name}`,
          size: 16,
          color: '888888',
        }),
      ],
    })
  );

  return new Document({
    sections: [{ children }],
  });
}

export async function buildReportDocxBytes(input: GenerateReportPdfInput): Promise<Uint8Array> {
  const doc = createDocxDocument(input);
  const arrayBuffer = await Packer.toArrayBuffer(doc);
  return new Uint8Array(arrayBuffer);
}

export async function buildReportDocxBlob(input: GenerateReportPdfInput): Promise<Blob> {
  const bytes = await buildReportDocxBytes(input);
  return new Blob([bytes.buffer as ArrayBuffer], {
    type: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
  });
}

export async function generateAndDownloadReportDocx(
  input: GenerateReportPdfInput
): Promise<GeneratedReportResult> {
  const { filteredTasks, filteredUpdates, approvedCount, totalHours } = buildScopedReportDataset(input);
  const blob = await buildReportDocxBlob(input);
  const fileName = buildReportFilename(input, 'docx');
  triggerBlobDownload(fileName, blob);

  return {
    fileName,
    format: 'DOCX',
    taskCount: filteredTasks.length,
    approvedCount,
    dailyUpdatesCount: filteredUpdates.length,
    totalHours,
  };
}

export async function buildReportXlsxArrayBuffer(input: GenerateReportPdfInput): Promise<ArrayBuffer> {
  const {
    filteredTasks,
    filteredUpdates,
    approvedCount,
    totalHours,
    analytics,
    perfRows,
    taskAssignments,
  } = buildScopedReportDataset(input);
  const workspaceLabel = WORKSPACE_TYPE_LABELS[parseWorkspaceType(input.team.workspaceType)];

  const workbook = new ExcelJS.Workbook();
  workbook.creator = 'ISSAC TEAM TASK MANAGEMENT';
  workbook.created = new Date();

  const summarySheet = workbook.addWorksheet('Summary');
  summarySheet.addRow(['ISSAC TEAM TASK MANAGEMENT — Report Summary']);
  summarySheet.addRow(['Report Title', input.title || REPORT_TYPE_LABELS[parseReportType(input.reportType)]]);
  summarySheet.addRow(['Workspace', `${input.team.name} (${workspaceLabel})`]);
  summarySheet.addRow(['Report Type', REPORT_TYPE_LABELS[parseReportType(input.reportType)]]);
  summarySheet.addRow(['Date Range', input.dateRangeLabel]);
  summarySheet.addRow(['Prepared By', input.generatedByName || 'ISSAC TTM']);
  summarySheet.addRow(['Generated At (IST)', nowReadableIst()]);
  summarySheet.addRow(['Total Tasks', filteredTasks.length]);
  summarySheet.addRow(['Approved Tasks', approvedCount]);
  summarySheet.addRow(['Completion Rate %', analytics.completionRatePercent]);
  summarySheet.addRow(['Daily Updates Count', filteredUpdates.length]);
  summarySheet.addRow(['Total Logged Hours', totalHours]);

  const tasksSheet = workbook.addWorksheet('Tasks');
  tasksSheet.addRow(['Title', 'Category', 'Status', 'Start Date', 'Due Date', 'Progress Percent', 'Logged Hours', 'Max Points', 'Assignees']);
  const taskRows = filteredTasks.map((t) => [
    t.title,
    t.category,
    TASK_STATUS_LABELS[parseTaskStatus(t.status)],
    t.startDate,
    `${t.dueDate} ${t.dueTime} IST`,
    t.progressPercent,
    t.loggedHours,
    effectiveMaxPoints(t),
    t.assigneeNames.join(', '),
  ]);
  if (taskRows.length > 0) {
    tasksSheet.addRows(taskRows);
  } else {
    tasksSheet.addRow(['No tasks in selected scope']);
  }

  if (input.targetTask) {
    const assignSheet = workbook.addWorksheet('Assignees');
    assignSheet.addRow(['Member', 'Email', 'Approval Status', 'Submissions', 'Proofs', 'Marks (Obtained/Total)', 'Auto Points', 'Final Points', 'First Submitted IST', 'Duration']);
    const assignRows = taskAssignments.map((a) => [
      a.memberName,
      a.memberEmail || a.memberUid,
      a.approvalStatus,
      a.submissionCount,
      a.proofCount,
      formatObtainedOverTotal(effectiveObtainedMarks(a), effectiveMaxPoints(input.targetTask!)),
      a.autoPoints,
      a.finalPoints,
      a.firstSubmittedAtMillis > 0 ? formatMillisIst(a.firstSubmittedAtMillis) : 'Not submitted',
      a.firstSubmittedAtMillis > 0 ? formatDurationMillis(a.timeTakenMillis) : '-',
    ]);
    if (assignRows.length > 0) {
      assignSheet.addRows(assignRows);
    } else {
      assignSheet.addRow(['No assignees']);
    }
  } else {
    const perfSheet = workbook.addWorksheet('Member Performance');
    perfSheet.addRow(['Member', 'Email', 'Role', 'Assigned', 'Submitted', 'Approved', 'Completion Percent', 'On-Time Percent', 'Daily Updates', 'Hours Logged']);
    const perfData = perfRows.map((m) => [
      m.displayName,
      m.email,
      m.role,
      m.assignedCount,
      m.submittedCount,
      m.approvedCount,
      m.completionRatePercent,
      m.onTimeRatePercent,
      m.dailyUpdatesCount,
      Number(m.totalHoursLogged.toFixed(2)),
    ]);
    if (perfData.length > 0) {
      perfSheet.addRows(perfData);
    } else {
      perfSheet.addRow(['No members in scope']);
    }
  }

  const updatesSheet = workbook.addWorksheet('Daily Updates');
  updatesSheet.addRow(['Date', 'Member', 'Hours Worked', 'Revision', 'Completed Today', 'Work In Progress', 'Blockers']);
  const updateRows = filteredUpdates.map((u) => [
    u.date,
    u.memberName,
    u.hoursWorked,
    u.revisionCount,
    u.completedToday,
    u.workInProgress || '',
    u.blockers || '',
  ]);
  if (updateRows.length > 0) {
    updatesSheet.addRows(updateRows);
  } else {
    updatesSheet.addRow(['No daily updates in scope']);
  }

  const arrayBuffer = await workbook.xlsx.writeBuffer();
  return arrayBuffer instanceof ArrayBuffer ? arrayBuffer : new Uint8Array(arrayBuffer as ArrayBuffer).buffer;
}

export async function generateAndDownloadReportXlsx(
  input: GenerateReportPdfInput
): Promise<GeneratedReportResult> {
  const { filteredTasks, filteredUpdates, approvedCount, totalHours } = buildScopedReportDataset(input);
  const buffer = await buildReportXlsxArrayBuffer(input);
  const blob = new Blob([buffer], {
    type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  });
  const fileName = buildReportFilename(input, 'xlsx');
  triggerBlobDownload(fileName, blob);

  return {
    fileName,
    format: 'XLSX',
    taskCount: filteredTasks.length,
    approvedCount,
    dailyUpdatesCount: filteredUpdates.length,
    totalHours,
  };
}

export async function generateAndDownloadReport(
  input: GenerateReportPdfInput,
  format: ReportFormat
): Promise<GeneratedReportResult> {
  if (format === 'DOCX') {
    return generateAndDownloadReportDocx(input);
  }
  if (format === 'XLSX') {
    return generateAndDownloadReportXlsx(input);
  }
  return generateAndDownloadReportPdf(input);
}
