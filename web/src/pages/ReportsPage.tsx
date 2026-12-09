import React, { useMemo, useState } from 'react';
import { Download, FileBarChart2, FileText, Trash2 } from 'lucide-react';
import {
  REPORT_TYPE_LABELS,
  type ApprovalHistory,
  type DailyUpdate,
  type ReportFormat,
  type ReportType,
  type TaskItem,
  type Team,
  type TeamMember,
  type TeamReport,
} from '../types/models';
import { deleteReport, saveGeneratedReport } from '../services/teamService';
import { computeMemberPerformance } from '../utils/analyticsAndPoints';
import { formatTimestamp } from '../utils/istTime';
import { generateAndDownloadReport } from '../utils/reportExport';
import { MemberDeliveryProgressList, TaskProgressOverview } from '../components/Charts';

interface ReportsPageProps {
  team: Team;
  uid: string;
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

const REPORT_FORMATS: ReportFormat[] = ['PDF', 'DOCX', 'XLSX'];

export const ReportsPage: React.FC<ReportsPageProps> = ({
  team,
  uid,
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
  const [reportFormat, setReportFormat] = useState<ReportFormat>('PDF');
  const [customTitle, setCustomTitle] = useState('');
  const [dateRangeLabel, setDateRangeLabel] = useState('Current Week (IST)');
  const [targetMemberUid, setTargetMemberUid] = useState('');
  const [generating, setGenerating] = useState(false);

  const memberPerf = useMemo(
    () => computeMemberPerformance(members, tasks, dailyUpdates, approvalHistory),
    [members, tasks, dailyUpdates, approvalHistory]
  );

  const handleGenerateReport = async (e: React.FormEvent) => {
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

      const res = await generateAndDownloadReport(
        {
          team,
          reportType,
          title: finalTitle,
          dateRangeLabel: dateRangeLabel.trim() || 'IST Workspace Period',
          tasks,
          dailyUpdates,
          members,
          targetMember: targetMem,
          generatedByName: currentUserName,
        },
        reportFormat
      );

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
      onShowToast(`${res.format} report exported: ${res.fileName}`, 'success');
      setCustomTitle('');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Report generation failed.', 'error');
    } finally {
      setGenerating(false);
    }
  };

  return (
    <div className="space-y-6">
      {/* Horizontal Progress Overview Bars */}
      <div className="grid grid-cols-1 xl:grid-cols-12 gap-5">
        <div className="xl:col-span-7">
          <TaskProgressOverview tasks={tasks} memberUid={isPrivileged ? null : uid} />
        </div>
        <div className="xl:col-span-5">
          <MemberDeliveryProgressList members={memberPerf} />
        </div>
      </div>

      {/* Multi-Format Report Generator & Saved Reports */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5">
        <form
          onSubmit={handleGenerateReport}
          className="lg:col-span-5 rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-4 shadow-xs"
        >
          <div className="flex items-center gap-2.5">
            <div className="h-9 w-9 rounded-2xl bg-[#E8F1FD] text-[#3478E8] flex items-center justify-center">
              <FileBarChart2 className="h-4 w-4" />
            </div>
            <div>
              <h3 className="text-sm font-bold text-[#171717]">Export Report ({reportFormat})</h3>
              <p className="text-xs text-[#777777]">
                {isPrivileged
                  ? 'Generates PDF, Word (.docx), or Excel (.xlsx) & logs report metadata'
                  : 'Generates & downloads your workspace report locally'}
              </p>
            </div>
          </div>

          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1.5">Download Format</label>
            <div className="grid grid-cols-3 gap-2">
              {REPORT_FORMATS.map((fmt) => (
                <button
                  key={fmt}
                  type="button"
                  onClick={() => setReportFormat(fmt)}
                  className={`rounded-2xl py-2 text-xs font-bold border transition ${
                    reportFormat === fmt
                      ? 'bg-[#171717] text-[#C8DE75] border-[#171717]'
                      : 'bg-[#F7F4F3] text-[#525252] border-[#EBE7E5] hover:bg-[#EBE7E5]'
                  }`}
                >
                  {fmt}
                </button>
              ))}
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
            {generating ? `Generating ${reportFormat}...` : `Generate & Download ${reportFormat}`}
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
              the left to download PDF, DOCX, or XLSX reports anytime.
            </p>
          ) : reports.length === 0 ? (
            <p className="rounded-2xl bg-[#F7F4F3] p-6 text-center text-xs text-[#777777]">
              No reports exported yet. Generate your first report to record it here.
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
