import React, { useMemo, useState } from 'react';
import { Download, FileBarChart2, FileText, Trash2 } from 'lucide-react';
import {
  REPORT_TYPE_LABELS,
  type ApprovalHistory,
  type DailyUpdate,
  type ReportType,
  type TaskItem,
  type Team,
  type TeamMember,
  type TeamReport,
} from '../types/models';
import { deleteReport, saveGeneratedReport } from '../services/teamService';
import {
  computeMemberPerformance,
  computeWeeklyBreakdowns,
} from '../utils/analyticsAndPoints';
import { formatTimestamp, weekDatesMondayToSunday } from '../utils/istTime';
import { generateAndDownloadReportPdf } from '../utils/reportExport';
import { MemberPerformanceChart, WeeklyProductivityChart } from '../components/Charts';

interface ReportsPageProps {
  team: Team;
  currentUserName: string;
  isPrivileged: boolean;
  members: TeamMember[];
  tasks: TaskItem[];
  dailyUpdates: DailyUpdate[];
  approvalHistory: ApprovalHistory[];
  reports: TeamReport[];
  onShowToast: (msg: string, tone?: 'info' | 'success' | 'error') => void;
}

const REPORT_TYPES: ReportType[] = [
  'WEEKLY_TEAM',
  'DAILY_TEAM',
  'MONTHLY_TEAM',
  'INDIVIDUAL_MEMBER',
  'TEAM_PERFORMANCE',
];

export const ReportsPage: React.FC<ReportsPageProps> = ({
  team,
  currentUserName,
  isPrivileged,
  members,
  tasks,
  dailyUpdates,
  approvalHistory,
  reports,
  onShowToast,
}) => {
  const [reportType, setReportType] = useState<ReportType>('WEEKLY_TEAM');
  const [customTitle, setCustomTitle] = useState('');
  const [dateRangeLabel, setDateRangeLabel] = useState('Current Week (IST)');
  const [targetMemberUid, setTargetMemberUid] = useState('');
  const [generating, setGenerating] = useState(false);

  const weekDates = useMemo(() => weekDatesMondayToSunday(0), []);
  const breakdowns = useMemo(
    () => computeWeeklyBreakdowns(weekDates, tasks, dailyUpdates),
    [weekDates, tasks, dailyUpdates]
  );
  const memberPerf = useMemo(
    () => computeMemberPerformance(members, tasks, dailyUpdates, approvalHistory),
    [members, tasks, dailyUpdates, approvalHistory]
  );

  const handleGeneratePdf = async (e: React.FormEvent) => {
    e.preventDefault();
    setGenerating(true);
    try {
      const targetMem =
        reportType === 'INDIVIDUAL_MEMBER'
          ? members.find((m) => m.uid === targetMemberUid) || null
          : null;
      const finalTitle =
        customTitle.trim() ||
        (targetMem
          ? `${targetMem.displayName} — Performance Report`
          : `${team.name} — ${REPORT_TYPE_LABELS[reportType]}`);

      const res = generateAndDownloadReportPdf({
        team,
        reportType,
        title: finalTitle,
        dateRangeLabel: dateRangeLabel.trim() || 'IST Workspace Period',
        tasks,
        dailyUpdates,
        members,
        targetMember: targetMem,
        generatedByName: currentUserName,
      });

      if (isPrivileged) {
        await saveGeneratedReport({
          team,
          reportType,
          title: finalTitle,
          dateRangeLabel: dateRangeLabel.trim() || 'IST Workspace Period',
          targetMemberUid: targetMem?.uid ?? null,
          targetMemberName: targetMem?.displayName ?? null,
          taskCount: res.taskCount,
          approvedCount: res.approvedCount,
          dailyUpdatesCount: res.dailyUpdatesCount,
          totalHours: res.totalHours,
          fileName: res.fileName,
          generatedByName: currentUserName,
        });
      }
      onShowToast(`Report exported: ${res.fileName}`, 'success');
      setCustomTitle('');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Report generation failed.', 'error');
    } finally {
      setGenerating(false);
    }
  };

  return (
    <div className="space-y-6">
      {/* Charts Grid */}
      <div className="grid grid-cols-1 xl:grid-cols-12 gap-5">
        <div className="xl:col-span-6">
          <WeeklyProductivityChart breakdowns={breakdowns} />
        </div>
        <div className="xl:col-span-6">
          <MemberPerformanceChart members={memberPerf} />
        </div>
      </div>

      {/* PDF Generator & Saved Reports */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5">
        <form
          onSubmit={handleGeneratePdf}
          className="lg:col-span-5 rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-4 shadow-xs"
        >
          <div className="flex items-center gap-2.5">
            <div className="h-9 w-9 rounded-2xl bg-[#E8F1FD] text-[#3478E8] flex items-center justify-center">
              <FileBarChart2 className="h-4 w-4" />
            </div>
            <div>
              <h3 className="text-sm font-bold text-[#171717]">Export A4 PDF Report</h3>
              <p className="text-xs text-[#777777]">
                {isPrivileged
                  ? 'Generates PDF & saves metadata to shared Firestore'
                  : 'Generates & downloads your workspace PDF locally'}
              </p>
            </div>
          </div>

          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">Report Type</label>
            <select
              value={reportType}
              onChange={(e) => setReportType(e.target.value as ReportType)}
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3.5 py-2.5 text-sm"
            >
              {REPORT_TYPES.map((rt) => (
                <option key={rt} value={rt}>
                  {REPORT_TYPE_LABELS[rt]}
                </option>
              ))}
            </select>
          </div>

          {reportType === 'INDIVIDUAL_MEMBER' && (
            <div>
              <label className="block text-xs font-semibold text-[#525252] mb-1">
                Select Member
              </label>
              <select
                value={targetMemberUid}
                onChange={(e) => setTargetMemberUid(e.target.value)}
                required
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3.5 py-2.5 text-sm"
              >
                <option value="">Choose a member...</option>
                {members.map((m) => (
                  <option key={m.uid} value={m.uid}>
                    {m.displayName} ({m.email})
                  </option>
                ))}
              </select>
            </div>
          )}

          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">
              Report Title (optional)
            </label>
            <input
              type="text"
              value={customTitle}
              onChange={(e) => setCustomTitle(e.target.value)}
              placeholder={`${team.name} Weekly Delivery Summary`}
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3.5 py-2.5 text-sm"
            />
          </div>

          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">
              Date Range Label
            </label>
            <input
              type="text"
              value={dateRangeLabel}
              onChange={(e) => setDateRangeLabel(e.target.value)}
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3.5 py-2.5 text-sm"
            />
          </div>

          <button
            type="submit"
            disabled={generating}
            className="w-full inline-flex items-center justify-center gap-2 rounded-2xl bg-[#171717] hover:bg-black text-white py-3 text-sm font-semibold disabled:opacity-50"
          >
            <Download className="h-4 w-4 text-[#C8DE75]" />
            {generating ? 'Generating PDF...' : 'Generate & Download PDF'}
          </button>
        </form>

        {/* Saved Reports History */}
        <div className="lg:col-span-7 rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-4 shadow-xs">
          <h3 className="text-sm font-bold text-[#171717] flex items-center gap-2">
            <FileText className="h-4 w-4 text-[#A66BE8]" />
            Saved Workspace Reports ({reports.length})
          </h3>
          {!isPrivileged ? (
            <p className="rounded-2xl bg-[#F7F4F3] p-5 text-xs text-[#777777]">
              Workspace report history is restricted to Owners &amp; Admins. Use the generator on
              the left to download your local PDF report anytime.
            </p>
          ) : reports.length === 0 ? (
            <p className="rounded-2xl bg-[#F7F4F3] p-6 text-center text-xs text-[#777777]">
              No reports exported yet. Generate your first PDF report to record it here.
            </p>
          ) : (
            <div className="space-y-2.5 max-h-[420px] overflow-y-auto pr-1">
              {reports.map((rep) => (
                <div
                  key={rep.id}
                  className="rounded-2xl bg-[#F7F4F3] p-4 flex flex-wrap items-center justify-between gap-3"
                >
                  <div className="space-y-0.5">
                    <p className="text-sm font-bold text-[#171717]">{rep.title}</p>
                    <p className="text-xs text-[#525252]">
                      {rep.dateRangeLabel} • {rep.taskCount} tasks • {rep.approvedCount} approved •{' '}
                      {rep.totalHours.toFixed(1)}h
                    </p>
                    <p className="text-[11px] text-[#777777]">
                      {rep.fileName} • By {rep.generatedByName} • {formatTimestamp(rep.createdAt)}
                    </p>
                  </div>
                  <button
                    type="button"
                    onClick={async () => {
                      try {
                        await deleteReport(team, rep, currentUserName);
                        onShowToast('Report record deleted.', 'info');
                      } catch (err: unknown) {
                        onShowToast(
                          err instanceof Error ? err.message : 'Failed to delete report.',
                          'error'
                        );
                      }
                    }}
                    className="h-8 w-8 rounded-xl bg-white hover:bg-[#FEE2E2] text-[#DC2626] flex items-center justify-center"
                    title="Delete saved report"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
