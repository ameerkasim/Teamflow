import { jsPDF } from 'jspdf';
import {
  REPORT_TYPE_LABELS,
  TASK_PRIORITY_LABELS,
  TASK_STATUS_LABELS,
  parseReportType,
  parseTaskPriority,
  parseTaskStatus,
  timestampToMillis,
  type DailyUpdate,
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
  formatPoints,
} from './analyticsAndPoints';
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

export interface GeneratedPdfResult {
  fileName: string;
  taskCount: number;
  approvedCount: number;
  dailyUpdatesCount: number;
  totalHours: number;
}

export function generateAndDownloadReportPdf(input: GenerateReportPdfInput): GeneratedPdfResult {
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

  // Header Banner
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
    `${input.team.name}  •  ${input.dateRangeLabel}  •  Generated ${nowReadableIst()}`,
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

  // Task-specific Category Report vs Standard Workspace Report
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
  const totalHours = Math.max(totalTaskHours, totalUpdateHours);

  // KPI Grid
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
      `Title: ${task.title} | Category: ${task.category} | Priority: ${TASK_PRIORITY_LABELS[parseTaskPriority(task.priority)]} | Status: ${TASK_STATUS_LABELS[parseTaskStatus(task.status)]}`,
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

    const effAssignments = buildEffectiveAssignmentsForTask(
      task,
      input.assignments || [],
      input.members,
      input.submissions || [],
      input.attachments || []
    );
    drawTextWrapped(`ASSIGNEE BREAKDOWN (${effAssignments.length})`, margin, contentWidth, 10.5, [52, 120, 232], true);
    y += 4;

    effAssignments.forEach((a) => {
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
        `Status: ${a.approvalStatus}  •  Submissions: ${a.submissionCount}  •  Proofs: ${a.proofCount}  •  Final Points: ${formatPoints(a.finalPoints)} (Auto: ${formatPoints(a.autoPoints)})`,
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
    // Member Performance Section
    const analytics = computeTeamAnalytics(input.members, filteredTasks);
    drawTextWrapped(
      `WORKSPACE SUMMARY • Completion Rate: ${analytics.completionRatePercent}% • Pending Approval: ${analytics.pendingApprovalCount} • Overdue: ${analytics.overdueCount}`,
      margin,
      contentWidth,
      10,
      [52, 120, 232],
      true
    );
    y += 8;

    const perfRows = computeMemberPerformance(
      input.targetMember ? [input.targetMember] : input.members,
      filteredTasks,
      filteredUpdates,
      []
    );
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

    // Tasks List
    drawTextWrapped(`TASKS (${filteredTasks.length})`, margin, contentWidth, 10.5, [23, 23, 23], true);
    y += 4;
    filteredTasks.slice(0, 40).forEach((task) => {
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
        `${TASK_STATUS_LABELS[parseTaskStatus(task.status)]}  •  ${TASK_PRIORITY_LABELS[parseTaskPriority(task.priority)]}  •  Due ${task.dueDate} ${task.dueTime}  •  ${task.loggedHours.toFixed(1)}h  •  ${task.assigneeNames.join(', ').slice(0, 40)}`,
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

  // Footer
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

  const safeSlug = (input.title || input.reportType)
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '_')
    .replace(/^_|_$/g, '')
    .slice(0, 48);
  const fileName = `issac_ttm_${safeSlug || 'report'}_${Date.now()}.pdf`;
  doc.save(fileName);

  // Also include reference to timestampToMillis so helper isn't orphaned
  void timestampToMillis;

  return {
    fileName,
    taskCount: filteredTasks.length,
    approvedCount,
    dailyUpdatesCount: filteredUpdates.length,
    totalHours: Math.round(totalHours * 100) / 100,
  };
}
