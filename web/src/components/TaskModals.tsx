import React, { useEffect, useMemo, useState } from 'react';
import { X, Upload, Image as ImageIcon, Trash2, Eye, Download, Clock, Calendar, Zap, Check, Paperclip } from 'lucide-react';
import {
  parseAccountStatus,
  parseMemberRole,
  parseTaskPriority,
  type SubmissionReviewStatus,
  type TaskAssignment,
  type TaskAttachment,
  type TaskItem,
  type TaskPriority,
  type TaskSubmission,
  type Team,
  type TeamMember,
  type DailyUpdate,
  type DailyUpdateRevision,
  type ScheduleTargetMode,
  SCHEDULE_TARGET_MODE_LABELS,
  TASK_PRIORITY_LABELS,
  timestampToMillis,
} from '../types/models';
import {
  calculateAutoEarnedPoints,
  effectiveAssignedAtMillis,
  effectiveDeadlineAtMillis,
  effectiveMaxPoints,
  extractYearFromSkills,
  formatMarkNumber,
  formatObtainedOverTotal,
  formatPoints,
  round2,
  type LeaderboardEntry,
} from '../utils/analyticsAndPoints';
import { formatMillisIst, todayDate, daysAgoDate, istTimeString, parseIstDateTimeToMillis } from '../utils/istTime';
import {
  ACCEPT_ALL_SUPPORTED_FILES,
  formatBytes,
  MAX_DESCRIPTION_IMAGES,
  validateTaskOrWorkspaceFile,
} from '../utils/attachments';
import { MemberAvatarBadge } from './Badges';
import { FilePreviewModal } from './FilePreviewModal';
import { fetchAttachmentsForTask, parseEstimatedHours } from '../services/taskService';

const CATEGORIES = ['General', 'Engineering', 'Design', 'Operations', 'Marketing', 'Research', 'QA'];
const DEPARTMENTS = ['CSE', 'ECE', 'MECH', 'CIVIL', 'AI&DS', 'IT', 'EEE'];
const ACADEMIC_YEARS = ['1st Year', '2nd Year', '3rd Year', '4th Year'];
const SECTIONS = ['Sec A', 'Sec B', 'Sec C'];

export const TaskEditorModal: React.FC<{
  open: boolean;
  team: Team;
  members: TeamMember[];
  editingTask?: TaskItem | null;
  onClose: () => void;
  onSave: (payload: {
    title: string;
    description: string;
    instructions: string;
    category: string;
    tags: string[];
    priority: TaskPriority;
    assignees: TeamMember[];
    startDate: string;
    startTime?: string;
    dueDate: string;
    dueTime: string;
    estimatedHours: number;
    maxPointsOverride?: number | null;
    existingDescriptionImageUrls: string[];
    pendingImageFiles: File[];
    pendingReferenceFiles: File[];
    isScheduled?: boolean;
    scheduledPublishDate?: string;
    scheduledPublishTime?: string;
    scheduledPublishAtMillis?: number;
    targetMode?: ScheduleTargetMode;
    targetDepartments?: string[];
    targetAcademicYears?: string[];
    targetSections?: string[];
    dueDurationHours?: number;
  }) => Promise<void>;
}> = ({ open, members, editingTask, onClose, onSave }) => {
  const eligibleMembers = useMemo(
    () =>
      members.filter(
        (m) => parseMemberRole(m.role) === 'MEMBER' && parseAccountStatus(m.accountStatus) === 'ACTIVE'
      ),
    [members]
  );

  const [isScheduled, setIsScheduled] = useState(false);
  const [publishDate, setPublishDate] = useState(todayDate());
  const [publishTime, setPublishTime] = useState('09:00');
  const [targetMode, setTargetMode] = useState<ScheduleTargetMode>('ALL');
  const [selectedDepartments, setSelectedDepartments] = useState<string[]>(['CSE']);
  const [selectedAcademicYears, setSelectedAcademicYears] = useState<string[]>(['3rd Year']);
  const [selectedSections, setSelectedSections] = useState<string[]>(['Sec A']);
  const [dueDurationHours, setDueDurationHours] = useState('24');

  const [title, setTitle] = useState(editingTask?.title || '');
  const [description, setDescription] = useState(editingTask?.description || '');
  const [instructions, setInstructions] = useState(editingTask?.instructions || '');
  const [category, setCategory] = useState(editingTask?.category || 'General');
  const [priority, setPriority] = useState<TaskPriority>(
    editingTask ? parseTaskPriority(editingTask.priority) : 'MEDIUM'
  );
  const [tagsInput, setTagsInput] = useState((editingTask?.tags || []).join(', '));
  const [maxPointsInput, setMaxPointsInput] = useState(
    editingTask && editingTask.maxPoints > 0 ? formatMarkNumber(editingTask.maxPoints) : ''
  );
  const [selectedUids, setSelectedUids] = useState<string[]>(editingTask?.assigneeUids || []);
  const [startDate, setStartDate] = useState(editingTask?.startDate || todayDate());
  const [startTime, setStartTime] = useState(editingTask?.startTime || istTimeString());
  const [dueDate, setDueDate] = useState(editingTask?.dueDate || daysAgoDate(-1));
  const [dueTime, setDueTime] = useState(editingTask?.dueTime || '18:00');
  const [estimatedHours, setEstimatedHours] = useState(String(editingTask?.estimatedHours ?? 2));
  const [existingImages, setExistingImages] = useState<string[]>(
    editingTask?.descriptionImageUrls || []
  );
  const [pendingFiles, setPendingFiles] = useState<File[]>([]);
  const [pendingReferenceFiles, setPendingReferenceFiles] = useState<File[]>([]);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!open) return;
    setIsScheduled(false);
    setPublishDate(todayDate());
    setPublishTime('09:00');
    setTargetMode('ALL');
    setSelectedDepartments(['CSE']);
    setSelectedAcademicYears(['3rd Year']);
    setSelectedSections(['Sec A']);
    setDueDurationHours('24');
    setTitle(editingTask?.title || '');
    setDescription(editingTask?.description || '');
    setInstructions(editingTask?.instructions || '');
    setCategory(editingTask?.category || 'General');
    setPriority(editingTask ? parseTaskPriority(editingTask.priority) : 'MEDIUM');
    setTagsInput((editingTask?.tags || []).join(', '));
    setMaxPointsInput(
      editingTask && editingTask.maxPoints > 0 ? formatMarkNumber(editingTask.maxPoints) : ''
    );
    setSelectedUids(editingTask?.assigneeUids || []);
    setStartDate(editingTask?.startDate || todayDate());
    setStartTime(editingTask?.startTime || istTimeString());
    setDueDate(editingTask?.dueDate || daysAgoDate(-1));
    setDueTime(editingTask?.dueTime || '18:00');
    setEstimatedHours(String(editingTask?.estimatedHours ?? 2));
    setExistingImages(editingTask?.descriptionImageUrls || []);
    setPendingFiles([]);
    setPendingReferenceFiles([]);
    setSubmitting(false);
    setError(null);
  }, [open, editingTask]);

  if (!open) return null;

  const toggleMember = (uid: string) => {
    setSelectedUids((prev) =>
      prev.includes(uid) ? prev.filter((id) => id !== uid) : [...prev, uid].slice(0, 100)
    );
  };

  const toggleDept = (dept: string) => {
    setSelectedDepartments((prev) =>
      prev.includes(dept) ? prev.filter((d) => d !== dept) : [...prev, dept]
    );
  };

  const toggleYear = (yr: string) => {
    setSelectedAcademicYears((prev) =>
      prev.includes(yr) ? prev.filter((y) => y !== yr) : [...prev, yr]
    );
  };

  const toggleSec = (sec: string) => {
    setSelectedSections((prev) =>
      prev.includes(sec) ? prev.filter((s) => s !== sec) : [...prev, sec]
    );
  };

  const handleImagePick = (e: React.ChangeEvent<HTMLInputElement>) => {
    const files = Array.from(e.target.files || []).filter((f) => f.type.startsWith('image/'));
    const slots = Math.max(0, MAX_DESCRIPTION_IMAGES - existingImages.length - pendingFiles.length);
    if (files.length > 0 && slots > 0) {
      setPendingFiles((prev) => [...prev, ...files.slice(0, slots)]);
    }
    e.target.value = '';
  };

  const handleReferenceFilePick = (e: React.ChangeEvent<HTMLInputElement>) => {
    const picked = Array.from(e.target.files || []);
    e.target.value = '';
    if (picked.length === 0) return;
    setError(null);
    const valid: File[] = [];
    for (const f of picked) {
      try {
        validateTaskOrWorkspaceFile(f);
        valid.push(f);
      } catch (err: unknown) {
        setError(err instanceof Error ? err.message : 'Unsupported reference file.');
      }
    }
    if (valid.length > 0) {
      setPendingReferenceFiles((prev) => [...prev, ...valid].slice(0, 10));
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    const chosen = eligibleMembers.filter((m) => selectedUids.includes(m.uid));
    if (title.trim().length < 2) {
      setError('Task title must be at least 2 characters.');
      return;
    }

    let publishMillis = 0;
    if (isScheduled) {
      publishMillis = parseIstDateTimeToMillis(publishDate, publishTime) ?? 0;
      if (!publishMillis || publishMillis < Date.now() - 300000) {
        setError('Please pick a valid future publication date and time (IST).');
        return;
      }
      if (targetMode === 'INDIVIDUAL' && chosen.length === 0) {
        setError('Please select at least one student for individual targeting.');
        return;
      }
      if (targetMode === 'DEPARTMENT' && selectedDepartments.length === 0) {
        setError('Please select at least one department.');
        return;
      }
      if (targetMode === 'ACADEMIC_YEAR' && selectedAcademicYears.length === 0) {
        setError('Please select at least one academic year.');
        return;
      }
      if (targetMode === 'SECTION' && selectedSections.length === 0) {
        setError('Please select at least one section.');
        return;
      }
    } else {
      if (chosen.length === 0) {
        setError('Select at least one active Member assignee.');
        return;
      }
    }

    let parsedMaxPoints: number | null = null;
    if (maxPointsInput.trim()) {
      const val = Number(maxPointsInput.trim());
      if (!Number.isFinite(val) || val <= 0 || val > 10000) {
        setError('Total points must be a number between 1 and 10,000.');
        return;
      }
      parsedMaxPoints = val;
    }

    const cleanTags = tagsInput
      .split(',')
      .map((t) => t.trim())
      .filter(Boolean)
      .slice(0, 10);

    setSubmitting(true);
    try {
      await onSave({
        title: title.trim(),
        description: description.trim(),
        instructions: instructions.trim(),
        category: category.trim() || 'General',
        tags: cleanTags,
        priority,
        assignees: chosen,
        startDate: isScheduled ? publishDate : startDate,
        startTime: isScheduled ? publishTime : startTime,
        dueDate,
        dueTime,
        estimatedHours: parseEstimatedHours(estimatedHours, 2),
        maxPointsOverride: parsedMaxPoints,
        existingDescriptionImageUrls: existingImages,
        pendingImageFiles: pendingFiles,
        pendingReferenceFiles,
        isScheduled,
        scheduledPublishDate: publishDate,
        scheduledPublishTime: publishTime,
        scheduledPublishAtMillis: publishMillis,
        targetMode,
        targetDepartments: selectedDepartments,
        targetAcademicYears: selectedAcademicYears,
        targetSections: selectedSections,
        dueDurationHours: Number(dueDurationHours) || 24,
      });
      onClose();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Failed to save task.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-xs p-4">
      <form
        onSubmit={handleSubmit}
        className="w-full max-w-2xl max-h-[90vh] overflow-y-auto rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-5 shadow-xl"
      >
        <div className="flex items-center justify-between border-b border-[#EBE7E5] pb-3">
          <div>
            <h3 className="text-lg font-bold text-[#171717]">
              {editingTask ? 'Edit Task' : isScheduled ? 'Schedule Task (IST)' : 'Create Workspace Task'}
            </h3>
            <p className="text-xs text-[#777777]">
              {isScheduled
                ? 'Queues task in Asia/Kolkata (IST) for Admin dashboard reminder & manual publication'
                : 'Assign active team members with an IST deadline & auto-points target'}
            </p>
          </div>
          <button
            type="button"
            disabled={submitting}
            onClick={() => !submitting && onClose()}
            className="h-9 w-9 rounded-full bg-[#F7F4F3] hover:bg-[#EBE7E5] flex items-center justify-center disabled:opacity-50"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        {error && (
          <div className="rounded-2xl bg-[#FEE2E2] text-[#B91C1C] px-4 py-2.5 text-xs font-semibold">
            {error}
          </div>
        )}

        {!editingTask && (
          <div className="grid grid-cols-2 gap-2 p-1 rounded-2xl bg-[#F7F4F3] border border-[#EBE7E5]">
            <button
              type="button"
              onClick={() => setIsScheduled(false)}
              className={`flex items-center justify-center gap-2 rounded-xl py-2 text-xs font-bold transition ${
                !isScheduled ? 'bg-[#171717] text-white shadow-xs' : 'text-[#525252] hover:text-[#171717]'
              }`}
            >
              <Zap className="h-3.5 w-3.5" /> Assign Immediately
            </button>
            <button
              type="button"
              onClick={() => setIsScheduled(true)}
              className={`flex items-center justify-center gap-2 rounded-xl py-2 text-xs font-bold transition ${
                isScheduled ? 'bg-[#171717] text-[#C8DE75] shadow-xs' : 'text-[#525252] hover:text-[#171717]'
              }`}
            >
              <Clock className="h-3.5 w-3.5" /> Schedule for Later (IST)
            </button>
          </div>
        )}

        <div className="space-y-4">
          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">Task Title *</label>
            <input
              type="text"
              required
              maxLength={120}
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder="e.g., Finalize Q4 Android & Web Release Checklist"
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm text-[#171717] focus:outline-none focus:ring-2 focus:ring-[#3478E8]"
            />
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <div>
              <label className="block text-xs font-semibold text-[#525252] mb-1">Category</label>
              <select
                value={CATEGORIES.includes(category) ? category : 'General'}
                onChange={(e) => setCategory(e.target.value)}
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2.5 text-sm text-[#171717]"
              >
                {CATEGORIES.map((c) => (
                  <option key={c} value={c}>
                    {c}
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="block text-xs font-semibold text-[#525252] mb-1">Priority</label>
              <select
                value={priority}
                onChange={(e) => setPriority(e.target.value as TaskPriority)}
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2.5 text-sm text-[#171717]"
              >
                {(['LOW', 'MEDIUM', 'HIGH', 'URGENT'] as TaskPriority[]).map((p) => (
                  <option key={p} value={p}>
                    {TASK_PRIORITY_LABELS[p]}
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="block text-xs font-semibold text-[#525252] mb-1">
                Total Points (optional)
              </label>
              <input
                type="number"
                min="1"
                max="10000"
                step="0.5"
                value={maxPointsInput}
                onChange={(e) => setMaxPointsInput(e.target.value)}
                placeholder="Auto by deadline"
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2.5 text-sm text-[#171717]"
              />
            </div>
          </div>

          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">
              Tags (comma-separated, optional)
            </label>
            <input
              type="text"
              maxLength={200}
              value={tagsInput}
              onChange={(e) => setTagsInput(e.target.value)}
              placeholder="e.g., frontend, urgent, milestone"
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2 text-sm text-[#171717]"
            />
          </div>

          {isScheduled && (
            <div className="rounded-2xl border border-[#3478E8]/30 bg-[#E8F1FD]/40 p-4 space-y-4">
              <div className="flex items-center justify-between">
                <span className="text-xs font-bold text-[#1D4ED8] flex items-center gap-1.5">
                  <Calendar className="h-3.5 w-3.5" /> Scheduled Publication Queue (IST)
                </span>
                <span className="text-[11px] font-semibold text-[#525252]">Asia/Kolkata</span>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                <div>
                  <label className="block text-xs font-semibold text-[#525252] mb-1">Publish Date (IST)</label>
                  <input
                    type="date"
                    required
                    value={publishDate}
                    onChange={(e) => setPublishDate(e.target.value)}
                    className="w-full rounded-2xl border border-[#EBE7E5] bg-white px-3 py-2 text-xs text-[#171717]"
                  />
                </div>
                <div>
                  <label className="block text-xs font-semibold text-[#525252] mb-1">Publish Time (IST)</label>
                  <input
                    type="time"
                    required
                    value={publishTime}
                    onChange={(e) => setPublishTime(e.target.value)}
                    className="w-full rounded-2xl border border-[#EBE7E5] bg-white px-3 py-2 text-xs text-[#171717]"
                  />
                </div>
                <div>
                  <label className="block text-xs font-semibold text-[#525252] mb-1">Deadline Window (hrs)</label>
                  <input
                    type="number"
                    min="1"
                    max="8760"
                    value={dueDurationHours}
                    onChange={(e) => setDueDurationHours(e.target.value)}
                    placeholder="24"
                    className="w-full rounded-2xl border border-[#EBE7E5] bg-white px-3 py-2 text-xs text-[#171717]"
                  />
                </div>
              </div>

              <div>
                <label className="block text-xs font-semibold text-[#525252] mb-1.5">Target Audience Mode</label>
                <div className="flex flex-wrap gap-1.5">
                  {(['ALL', 'DEPARTMENT', 'ACADEMIC_YEAR', 'SECTION', 'INDIVIDUAL'] as ScheduleTargetMode[]).map(
                    (mode) => (
                      <button
                        key={mode}
                        type="button"
                        onClick={() => setTargetMode(mode)}
                        className={`rounded-xl px-3 py-1.5 text-xs font-semibold transition ${
                          targetMode === mode
                            ? 'bg-[#3478E8] text-white'
                            : 'bg-white border border-[#EBE7E5] text-[#525252] hover:bg-[#F7F4F3]'
                        }`}
                      >
                        {SCHEDULE_TARGET_MODE_LABELS[mode]}
                      </button>
                    )
                  )}
                </div>
              </div>

              {targetMode === 'DEPARTMENT' && (
                <div>
                  <label className="block text-xs font-semibold text-[#525252] mb-1.5">Select Departments</label>
                  <div className="flex flex-wrap gap-1.5">
                    {DEPARTMENTS.map((dept) => {
                      const active = selectedDepartments.includes(dept);
                      return (
                        <button
                          key={dept}
                          type="button"
                          onClick={() => toggleDept(dept)}
                          className={`inline-flex items-center gap-1 rounded-xl px-3 py-1.5 text-xs font-semibold transition ${
                            active ? 'bg-[#171717] text-white' : 'bg-white border border-[#EBE7E5] text-[#525252]'
                          }`}
                        >
                          {active && <Check className="h-3 w-3" />} {dept}
                        </button>
                      );
                    })}
                  </div>
                </div>
              )}

              {targetMode === 'ACADEMIC_YEAR' && (
                <div>
                  <label className="block text-xs font-semibold text-[#525252] mb-1.5">Select Academic Years</label>
                  <div className="flex flex-wrap gap-1.5">
                    {ACADEMIC_YEARS.map((yr) => {
                      const active = selectedAcademicYears.includes(yr);
                      return (
                        <button
                          key={yr}
                          type="button"
                          onClick={() => toggleYear(yr)}
                          className={`inline-flex items-center gap-1 rounded-xl px-3 py-1.5 text-xs font-semibold transition ${
                            active ? 'bg-[#171717] text-white' : 'bg-white border border-[#EBE7E5] text-[#525252]'
                          }`}
                        >
                          {active && <Check className="h-3 w-3" />} {yr}
                        </button>
                      );
                    })}
                  </div>
                </div>
              )}

              {targetMode === 'SECTION' && (
                <div>
                  <label className="block text-xs font-semibold text-[#525252] mb-1.5">Select Sections</label>
                  <div className="flex flex-wrap gap-1.5">
                    {SECTIONS.map((sec) => {
                      const active = selectedSections.includes(sec);
                      return (
                        <button
                          key={sec}
                          type="button"
                          onClick={() => toggleSec(sec)}
                          className={`inline-flex items-center gap-1 rounded-xl px-3 py-1.5 text-xs font-semibold transition ${
                            active ? 'bg-[#171717] text-white' : 'bg-white border border-[#EBE7E5] text-[#525252]'
                          }`}
                        >
                          {active && <Check className="h-3 w-3" />} {sec}
                        </button>
                      );
                    })}
                  </div>
                </div>
              )}
            </div>
          )}

          {(!isScheduled || targetMode === 'INDIVIDUAL') && (
            <div>
              {eligibleMembers.length > 0 && (
                <div className="flex items-center justify-between mb-2 pb-2 border-b border-[#EBE7E5]">
                  <label className="flex items-center gap-2.5 text-xs font-bold text-[#171717] cursor-pointer">
                    <input
                      type="checkbox"
                      checked={eligibleMembers.length > 0 && eligibleMembers.every((m) => selectedUids.includes(m.uid))}
                      onChange={(e) => {
                        if (e.target.checked) {
                          setSelectedUids(eligibleMembers.map((m) => m.uid));
                        } else {
                          setSelectedUids([]);
                        }
                      }}
                      className="h-4 w-4 accent-[#3478E8] rounded-sm"
                    />
                    All Members ({selectedUids.length} of {eligibleMembers.length} selected)
                  </label>
                </div>
              )}
              {eligibleMembers.length === 0 ? (
                <p className="rounded-2xl bg-[#FEF3C7] text-[#B45309] px-4 py-3 text-xs font-medium">
                  No active Member accounts exist in this workspace yet. Invite members from the Team or Workspace page first (Owners/Admins are reviewers, not assignees).
                </p>
              ) : (
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2 max-h-40 overflow-y-auto pr-1">
                  {eligibleMembers.map((m) => {
                    const checked = selectedUids.includes(m.uid);
                    return (
                      <button
                        key={m.uid}
                        type="button"
                        onClick={() => toggleMember(m.uid)}
                        className={`flex items-center gap-2.5 rounded-2xl border px-3 py-2 text-left transition ${
                          checked
                            ? 'border-[#3478E8] bg-[#E8F1FD]'
                            : 'border-[#EBE7E5] bg-[#F7F4F3] hover:bg-[#EBE7E5]/70'
                        }`}
                      >
                        <MemberAvatarBadge name={m.displayName} photoUrl={m.photoUrl} size="sm" />
                        <div className="min-w-0 flex-1">
                          <p className="text-xs font-bold text-[#171717] truncate">{m.displayName}</p>
                          <p className="text-[11px] text-[#777777] truncate">
                            {[m.jobTitle, extractYearFromSkills(m.skills)].filter(Boolean).join(' • ') || m.email}
                          </p>
                        </div>
                        <input
                          type="checkbox"
                          checked={checked}
                          readOnly
                          className="h-4 w-4 accent-[#3478E8]"
                        />
                      </button>
                    );
                  })}
                </div>
              )}
            </div>
          )}

          <div className={`grid grid-cols-2 ${isScheduled ? 'sm:grid-cols-3' : 'sm:grid-cols-5'} gap-3`}>
            {!isScheduled && (
              <div>
                <label className="block text-xs font-semibold text-[#525252] mb-1">Start Date</label>
                <input
                  type="date"
                  required
                  value={startDate}
                  onChange={(e) => setStartDate(e.target.value)}
                  className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-xs text-[#171717]"
                />
              </div>
            )}
            {!isScheduled && (
              <div>
                <label className="block text-xs font-semibold text-[#525252] mb-1">Start Time (IST)</label>
                <input
                  type="time"
                  required
                  value={startTime}
                  onChange={(e) => setStartTime(e.target.value)}
                  className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-xs text-[#171717]"
                />
              </div>
            )}
            <div>
              <label className="block text-xs font-semibold text-[#525252] mb-1">
                {isScheduled ? 'Fallback Due Date' : 'Due Date (IST)'}
              </label>
              <input
                type="date"
                required={!isScheduled}
                value={dueDate}
                onChange={(e) => setDueDate(e.target.value)}
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-xs text-[#171717]"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-[#525252] mb-1">
                {isScheduled ? 'Fallback Due Time' : 'Due Time (IST)'}
              </label>
              <input
                type="time"
                required={!isScheduled}
                value={dueTime}
                onChange={(e) => setDueTime(e.target.value)}
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-xs text-[#171717]"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-[#525252] mb-1">Est. Hours</label>
              <input
                type="number"
                min="0"
                max="500"
                step="0.5"
                value={estimatedHours}
                onChange={(e) => setEstimatedHours(e.target.value)}
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-xs text-[#171717]"
              />
            </div>
          </div>
          <p className="text-[11px] text-[#777777]">
            Unopened member tasks lock automatically after Start Time + Est. Hours (set Est. Hours to 0 for no access-window limit).
          </p>

          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">Description</label>
            <textarea
              rows={3}
              maxLength={2000}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Context, deliverables, and acceptance expectations..."
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm text-[#171717]"
            />
          </div>

          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">
              Instructions / Checklist Notes
            </label>
            <textarea
              rows={2}
              maxLength={2000}
              value={instructions}
              onChange={(e) => setInstructions(e.target.value)}
              placeholder="Step-by-step instructions or required proof..."
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm text-[#171717]"
            />
          </div>

          {!isScheduled && (
            <div className="space-y-2">
              <div className="flex items-center justify-between">
                <label className="text-xs font-semibold text-[#525252] flex items-center gap-1.5">
                  <Paperclip className="h-3.5 w-3.5 text-[#3478E8]" />
                  Reference Attachments ({pendingReferenceFiles.length}/10)
                </label>
                {pendingReferenceFiles.length < 10 && (
                  <label className="cursor-pointer inline-flex items-center gap-1 rounded-xl bg-[#F7F4F3] border border-[#EBE7E5] text-[#171717] px-3 py-1.5 text-xs font-semibold hover:bg-[#EBE7E5]">
                    <Upload className="h-3.5 w-3.5" /> Add Files
                    <input
                      type="file"
                      accept={ACCEPT_ALL_SUPPORTED_FILES}
                      multiple
                      onChange={handleReferenceFilePick}
                      className="hidden"
                    />
                  </label>
                )}
              </div>
              <p className="text-[11px] text-[#777777]">
                Supports PNG, JPG, WEBP, GIF, PDF, DOC/DOCX, PPT/PPTX, XLS/XLSX, TXT, CSV, ZIP, RTF (max 10 MB/file).
              </p>
              {pendingReferenceFiles.length > 0 && (
                <div className="space-y-1.5">
                  {pendingReferenceFiles.map((file, idx) => (
                    <div
                      key={`${file.name}-${idx}`}
                      className="rounded-xl bg-[#F7F4F3] border border-[#EBE7E5] px-3 py-2 text-xs flex items-center justify-between gap-2"
                    >
                      <div className="min-w-0">
                        <span className="font-semibold text-[#171717] truncate block">{file.name}</span>
                        <span className="text-[11px] text-[#777777]">
                          {formatBytes(file.size)} • {file.type || 'Document'}
                        </span>
                      </div>
                      <button
                        type="button"
                        onClick={() => setPendingReferenceFiles((p) => p.filter((_, i) => i !== idx))}
                        className="text-red-600 hover:bg-red-50 rounded-lg px-2 py-1 text-xs font-bold"
                      >
                        Remove
                      </button>
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}

          <div>
            <div className="flex items-center justify-between mb-1.5">
              <label className="text-xs font-semibold text-[#525252] flex items-center gap-1.5">
                <ImageIcon className="h-3.5 w-3.5 text-[#3478E8]" />
                Reference Photos ({existingImages.length + pendingFiles.length}/{MAX_DESCRIPTION_IMAGES})
              </label>
              {existingImages.length + pendingFiles.length < MAX_DESCRIPTION_IMAGES && (
                <label className="cursor-pointer inline-flex items-center gap-1 rounded-xl bg-[#E8F1FD] text-[#1D4ED8] px-3 py-1.5 text-xs font-semibold hover:bg-blue-100">
                  <Upload className="h-3.5 w-3.5" /> Add Photo
                  <input type="file" accept="image/*" multiple onChange={handleImagePick} className="hidden" />
                </label>
              )}
            </div>
            {(existingImages.length > 0 || pendingFiles.length > 0) && (
              <div className="flex flex-wrap gap-2">
                {existingImages.map((url) => (
                  <div key={url} className="relative h-16 w-16 rounded-xl overflow-hidden border border-[#EBE7E5]">
                    <img src={url} alt="Task reference" className="h-full w-full object-cover" />
                    <button
                      type="button"
                      onClick={() => setExistingImages((p) => p.filter((u) => u !== url))}
                      className="absolute top-0.5 right-0.5 h-5 w-5 rounded-full bg-black/70 text-white flex items-center justify-center"
                    >
                      <Trash2 className="h-3 w-3" />
                    </button>
                  </div>
                ))}
                {pendingFiles.map((file, idx) => (
                  <div
                    key={`${file.name}-${idx}`}
                    className="relative rounded-xl bg-[#F7F4F3] border border-[#EBE7E5] px-2.5 py-2 text-[11px] flex items-center gap-1.5"
                  >
                    <span className="max-w-28 truncate">{file.name}</span>
                    <button
                      type="button"
                      onClick={() => setPendingFiles((p) => p.filter((_, i) => i !== idx))}
                      className="text-red-600 font-bold"
                    >
                      ×
                    </button>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>

        <div className="flex items-center justify-end gap-3 pt-2 border-t border-[#EBE7E5]">
          <button
            type="button"
            disabled={submitting}
            onClick={() => !submitting && onClose()}
            className="rounded-2xl border border-[#EBE7E5] px-5 py-2.5 text-sm font-semibold text-[#525252] hover:bg-[#F7F4F3] disabled:opacity-50"
          >
            Cancel
          </button>
          <button
            type="submit"
            disabled={
              submitting ||
              ((!isScheduled || targetMode === 'INDIVIDUAL') && eligibleMembers.length === 0)
            }
            className="rounded-2xl bg-[#171717] hover:bg-black text-white px-6 py-2.5 text-sm font-semibold disabled:opacity-50"
          >
            {submitting
              ? 'Saving...'
              : editingTask
                ? 'Save Changes'
                : isScheduled
                  ? 'Schedule Task'
                  : 'Create & Assign'}
          </button>
        </div>
      </form>
    </div>
  );
};

export const RescheduleTaskModal: React.FC<{
  open: boolean;
  taskTitle: string;
  initialDate: string;
  initialTime: string;
  onClose: () => void;
  onConfirm: (newDate: string, newTime: string, newMillis: number) => Promise<void>;
}> = ({ open, taskTitle, initialDate, initialTime, onClose, onConfirm }) => {
  const [date, setDate] = useState(initialDate || todayDate());
  const [time, setTime] = useState(initialTime || '09:00');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (open) {
      setDate(initialDate || todayDate());
      setTime(initialTime || '09:00');
      setError(null);
    }
  }, [open, initialDate, initialTime]);

  if (!open) return null;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    const millis = parseIstDateTimeToMillis(date, time) ?? 0;
    if (!millis || millis < Date.now() - 60_000) {
      setError('Pick a valid future publication date and time in IST.');
      return;
    }
    setSubmitting(true);
    try {
      await onConfirm(date, time, millis);
      onClose();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Failed to reschedule task.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-xs p-4">
      <form
        onSubmit={handleSubmit}
        className="w-full max-w-md rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-4 shadow-xl"
      >
        <div className="flex items-center justify-between border-b border-[#EBE7E5] pb-3">
          <div>
            <p className="text-xs font-bold uppercase tracking-wider text-[#3478E8]">
              Reschedule Publication (IST)
            </p>
            <h3 className="text-base font-bold text-[#171717] line-clamp-1">{taskTitle}</h3>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="h-9 w-9 rounded-full bg-[#F7F4F3] flex items-center justify-center"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        {error && (
          <div className="rounded-2xl bg-[#FEE2E2] text-[#B91C1C] px-4 py-2 text-xs font-semibold">
            {error}
          </div>
        )}

        <div className="grid grid-cols-2 gap-3">
          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">
              New Date (IST)
            </label>
            <input
              type="date"
              required
              value={date}
              onChange={(e) => setDate(e.target.value)}
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-sm text-[#171717]"
            />
          </div>
          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">
              New Time (IST)
            </label>
            <input
              type="time"
              required
              value={time}
              onChange={(e) => setTime(e.target.value)}
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-sm text-[#171717]"
            />
          </div>
        </div>

        <div className="flex justify-end gap-3 pt-2">
          <button
            type="button"
            onClick={onClose}
            className="rounded-2xl border border-[#EBE7E5] px-4 py-2 text-sm font-semibold text-[#525252]"
          >
            Cancel
          </button>
          <button
            type="submit"
            disabled={submitting}
            className="rounded-2xl bg-[#171717] hover:bg-black text-white px-5 py-2 text-sm font-semibold disabled:opacity-50"
          >
            {submitting ? 'Saving...' : 'Save New Schedule'}
          </button>
        </div>
      </form>
    </div>
  );
};

export const SubmitWorkModal: React.FC<{
  open: boolean;
  task: TaskItem;
  nextRevisionNumber: number;
  onClose: () => void;
  onSubmit: (payload: {
    revisionNumber: number;
    workCompleted: string;
    progressPercent: number;
    hoursSpent: number;
    explanation: string;
    challenges: string;
    blockers: string;
    nextAction: string;
    proofFiles: File[];
  }) => Promise<void>;
}> = ({ open, task, nextRevisionNumber, onClose, onSubmit }) => {
  const [workCompleted, setWorkCompleted] = useState('');
  const [progressPercent, setProgressPercent] = useState(100);
  const [hoursSpent, setHoursSpent] = useState('1.5');
  const [explanation, setExplanation] = useState('');
  const [challenges, setChallenges] = useState('');
  const [blockers, setBlockers] = useState('');
  const [nextAction, setNextAction] = useState('');
  const [proofFiles, setProofFiles] = useState<File[]>([]);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!open) return;
    setWorkCompleted('');
    setProgressPercent(100);
    setHoursSpent('1.5');
    setExplanation('');
    setChallenges('');
    setBlockers('');
    setNextAction('');
    setProofFiles([]);
    setSubmitting(false);
    setError(null);
  }, [open, task.id, nextRevisionNumber]);

  if (!open) return null;

  const handleProofFilePick = (e: React.ChangeEvent<HTMLInputElement>) => {
    const picked = Array.from(e.target.files || []);
    e.target.value = '';
    if (picked.length === 0) return;
    setError(null);
    const valid: File[] = [];
    for (const f of picked) {
      try {
        validateTaskOrWorkspaceFile(f);
        valid.push(f);
      } catch (err: unknown) {
        setError(err instanceof Error ? err.message : 'Unsupported proof file.');
      }
    }
    if (valid.length > 0) {
      setProofFiles((prev) => [...prev, ...valid].slice(0, 10));
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!workCompleted.trim()) {
      setError('Describe the work completed for this submission.');
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await onSubmit({
        revisionNumber: nextRevisionNumber,
        workCompleted: workCompleted.trim(),
        progressPercent,
        hoursSpent: Number(hoursSpent) || 0,
        explanation: explanation.trim(),
        challenges: challenges.trim(),
        blockers: blockers.trim(),
        nextAction: nextAction.trim(),
        proofFiles,
      });
      setProofFiles([]);
      onClose();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Submission failed.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-xs p-4">
      <form
        onSubmit={handleSubmit}
        className="w-full max-w-lg max-h-[90vh] overflow-y-auto rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-4 shadow-xl"
      >
        <div className="flex items-center justify-between">
          <div>
            <p className="text-xs font-bold uppercase tracking-wider text-[#3478E8]">
              Submission Rev #{nextRevisionNumber}
            </p>
            <h3 className="text-lg font-bold text-[#171717]">{task.title}</h3>
          </div>
          <button
            type="button"
            disabled={submitting}
            onClick={() => !submitting && onClose()}
            className="h-9 w-9 rounded-full bg-[#F7F4F3] flex items-center justify-center disabled:opacity-50"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        {error && (
          <div className="rounded-2xl bg-[#FEE2E2] text-[#B91C1C] px-4 py-2 text-xs font-semibold">
            {error}
          </div>
        )}

        <div>
          <label className="block text-xs font-semibold text-[#525252] mb-1">Work Completed *</label>
          <textarea
            rows={3}
            required
            maxLength={2000}
            value={workCompleted}
            onChange={(e) => setWorkCompleted(e.target.value)}
            placeholder="Summarize completed deliverables & verification notes..."
            className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm"
          />
        </div>

        <div className="grid grid-cols-2 gap-3">
          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">
              Progress: {progressPercent}%
            </label>
            <input
              type="range"
              min={0}
              max={100}
              step={5}
              value={progressPercent}
              onChange={(e) => setProgressPercent(Number(e.target.value))}
              className="w-full accent-[#3478E8]"
            />
          </div>
          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">Hours Spent</label>
            <input
              type="number"
              min="0"
              max="500"
              step="0.25"
              value={hoursSpent}
              onChange={(e) => setHoursSpent(e.target.value)}
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-sm"
            />
          </div>
        </div>

        <div>
          <label className="block text-xs font-semibold text-[#525252] mb-1">
            Detailed Explanation (optional)
          </label>
          <textarea
            rows={2}
            maxLength={2000}
            value={explanation}
            onChange={(e) => setExplanation(e.target.value)}
            className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2 text-sm"
          />
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">Challenges</label>
            <input
              type="text"
              value={challenges}
              onChange={(e) => setChallenges(e.target.value)}
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-sm"
            />
          </div>
          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">Blockers</label>
            <input
              type="text"
              value={blockers}
              onChange={(e) => setBlockers(e.target.value)}
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-sm"
            />
          </div>
        </div>

        <div>
          <label className="block text-xs font-semibold text-[#525252] mb-1">Next Action</label>
          <input
            type="text"
            value={nextAction}
            onChange={(e) => setNextAction(e.target.value)}
            className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-sm"
          />
        </div>

        <div className="space-y-2">
          <div className="flex items-center justify-between">
            <label className="text-xs font-semibold text-[#525252] flex items-center gap-1.5">
              <Paperclip className="h-3.5 w-3.5 text-[#3478E8]" />
              Proof Files ({proofFiles.length}/10)
            </label>
            {proofFiles.length < 10 && (
              <label className="cursor-pointer inline-flex items-center gap-1 rounded-xl bg-[#E8F1FD] text-[#1D4ED8] px-3 py-1.5 text-xs font-semibold hover:bg-blue-100">
                <Upload className="h-3.5 w-3.5" /> Attach Proof
                <input
                  type="file"
                  accept={ACCEPT_ALL_SUPPORTED_FILES}
                  multiple
                  onChange={handleProofFilePick}
                  className="hidden"
                />
              </label>
            )}
          </div>
          <p className="text-[11px] text-[#777777]">
            PNG, JPG, WEBP, GIF, PDF, DOC/DOCX, PPT/PPTX, XLS/XLSX, TXT, CSV, ZIP, RTF (max 10 MB/file).
          </p>
          {proofFiles.length > 0 && (
            <div className="space-y-1.5">
              {proofFiles.map((file, idx) => (
                <div
                  key={`${file.name}-${idx}`}
                  className="rounded-xl bg-[#F7F4F3] border border-[#EBE7E5] px-3 py-2 text-xs flex items-center justify-between gap-2"
                >
                  <div className="min-w-0">
                    <span className="font-semibold text-[#171717] truncate block">{file.name}</span>
                    <span className="text-[11px] text-[#777777]">
                      {formatBytes(file.size)} • {file.type || 'Proof file'}
                    </span>
                  </div>
                  <button
                    type="button"
                    onClick={() => setProofFiles((p) => p.filter((_, i) => i !== idx))}
                    className="text-red-600 hover:bg-red-50 rounded-lg px-2 py-1 text-xs font-bold"
                  >
                    Remove
                  </button>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="flex justify-end gap-3 pt-2">
          <button
            type="button"
            disabled={submitting}
            onClick={() => !submitting && onClose()}
            className="rounded-2xl border border-[#EBE7E5] px-4 py-2.5 text-sm font-semibold text-[#525252] disabled:opacity-50"
          >
            Cancel
          </button>
          <button
            type="submit"
            disabled={submitting}
            className="rounded-2xl bg-[#3478E8] hover:bg-[#2563EB] text-white px-5 py-2.5 text-sm font-semibold disabled:opacity-50"
          >
            {submitting ? 'Submitting...' : 'Submit For Approval'}
          </button>
        </div>
      </form>
    </div>
  );
};

export const ReviewSubmissionModal: React.FC<{
  open: boolean;
  team: Team;
  task: TaskItem;
  submission: TaskSubmission;
  onClose: () => void;
  onSaveObtainedMarks?: (obtainedMarks: number) => Promise<void>;
  onReview: (payload: {
    decision: SubmissionReviewStatus;
    feedback: string;
    manualAdjustedPoints: number | null;
    adjustmentReason: string;
  }) => Promise<void>;
  onShowToast: (msg: string, tone?: 'info' | 'success' | 'error') => void;
}> = ({ open, team, task, submission, onClose, onSaveObtainedMarks, onReview, onShowToast }) => {
  const assignedMs = effectiveAssignedAtMillis(task);
  const deadlineMs = effectiveDeadlineAtMillis(task);
  const maxPoints = effectiveMaxPoints(task);
  const firstSubMs =
    submission.submittedAtMillis > 0
      ? submission.submittedAtMillis
      : timestampToMillis(submission.createdAt) || Date.now();
  const autoPts = calculateAutoEarnedPoints(assignedMs, deadlineMs, firstSubMs);

  const [decision, setDecision] = useState<SubmissionReviewStatus>('APPROVED');
  const [feedback, setFeedback] = useState('');
  const [obtainedMarksInput, setObtainedMarksInput] = useState(
    submission.obtainedMarks != null
      ? formatMarkNumber(submission.obtainedMarks)
      : formatMarkNumber(autoPts)
  );
  const [savedMarks, setSavedMarks] = useState<number | null>(submission.obtainedMarks ?? null);
  const [savingMarks, setSavingMarks] = useState(false);
  const [overridePoints, setOverridePoints] = useState(false);
  const [manualPoints, setManualPoints] = useState(
    String(submission.obtainedMarks ?? autoPts)
  );
  const [reason, setReason] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [attachments, setAttachments] = useState<TaskAttachment[]>([]);
  const [previewAtt, setPreviewAtt] = useState<TaskAttachment | null>(null);

  useEffect(() => {
    if (!open) return;
    setDecision('APPROVED');
    setFeedback('');
    setSavedMarks(submission.obtainedMarks ?? null);
    setObtainedMarksInput(
      submission.obtainedMarks != null
        ? formatMarkNumber(submission.obtainedMarks)
        : formatMarkNumber(autoPts)
    );
    setSavingMarks(false);
    setOverridePoints(false);
    setManualPoints(String(submission.obtainedMarks ?? autoPts));
    setReason('');
    setSubmitting(false);
    setError(null);
    setPreviewAtt(null);
  }, [open, submission.id, submission.obtainedMarks, autoPts]);

  useEffect(() => {
    if (!open || !team || !task) return;
    async function loadAtts() {
      try {
        const atts = await fetchAttachmentsForTask(team.id, task.id, team.adminUid, true, '');
        setAttachments(atts);
      } catch {
        setAttachments([]);
      }
    }
    void loadAtts();
  }, [open, team, task]);

  if (!open) return null;

  const busy = submitting || savingMarks;

  const handleSaveMarks = async () => {
    if (!onSaveObtainedMarks) return;
    setError(null);
    const val = Number(obtainedMarksInput.trim());
    if (!Number.isFinite(val) || val < 0) {
      setError('Enter valid non-negative obtained marks.');
      return;
    }
    if (maxPoints > 0 && val > maxPoints) {
      setError(`Obtained marks cannot exceed total task points (${formatPoints(maxPoints)}).`);
      return;
    }
    setSavingMarks(true);
    try {
      await onSaveObtainedMarks(val);
      setSavedMarks(val);
      setManualPoints(formatMarkNumber(val));
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Failed to save obtained marks.');
    } finally {
      setSavingMarks(false);
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    if ((decision === 'REJECTED' || decision === 'CHANGES_REQUESTED') && !feedback.trim()) {
      setError('Feedback is required when requesting changes or rejecting.');
      return;
    }
    if (decision === 'APPROVED' && overridePoints) {
      const val = Number(manualPoints);
      if (!Number.isFinite(val) || val < 0) {
        setError('Enter a valid non-negative points value.');
        return;
      }
      if (!reason.trim()) {
        setError('Provide a reason for manual points override.');
        return;
      }
    }
    setSubmitting(true);
    try {
      await onReview({
        decision,
        feedback: feedback.trim(),
        manualAdjustedPoints:
          decision === 'APPROVED' && overridePoints ? Number(manualPoints) : null,
        adjustmentReason: reason.trim(),
      });
      onClose();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Failed to save review.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-xs p-4">
      <form
        onSubmit={handleSubmit}
        className="w-full max-w-lg max-h-[90vh] overflow-y-auto rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-4 shadow-xl"
      >
        <div className="flex items-center justify-between">
          <div>
            <p className="text-xs font-bold uppercase tracking-wider text-[#A66BE8]">
              Review Rev #{submission.revisionNumber} by {submission.memberName}
            </p>
            <h3 className="text-lg font-bold text-[#171717]">{task.title}</h3>
          </div>
          <button
            type="button"
            disabled={busy}
            onClick={() => !busy && onClose()}
            className="h-9 w-9 rounded-full bg-[#F7F4F3] flex items-center justify-center disabled:opacity-50"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="rounded-2xl bg-[#F7F4F3] p-3.5 text-xs space-y-1">
          <p className="font-semibold text-[#171717]">{submission.workCompleted}</p>
          <p className="text-[#777777]">
            Submitted {formatMillisIst(firstSubMs)} • Total Task Points:{' '}
            <strong className="text-[#171717]">{formatPoints(maxPoints)}</strong> • Auto reward:{' '}
            <strong className="text-[#171717]">{formatPoints(autoPts)}</strong>
          </p>
          {savedMarks !== null && (
            <p className="text-[#3F6212] font-bold">
              Saved Obtained Marks (Pending): {formatObtainedOverTotal(savedMarks, maxPoints)}
            </p>
          )}
        </div>

        {/* Submitted Attachments & Proofs */}
        <div className="space-y-2">
          <label className="block text-xs font-semibold text-[#525252]">
            Submitted Proofs &amp; Documents ({attachments.length})
          </label>
          {attachments.length === 0 ? (
            <p className="text-xs text-[#777777] italic bg-[#F7F4F3] p-3 rounded-2xl text-center">
              No proof files attached to this submission.
            </p>
          ) : (
            <div className="space-y-2 max-h-36 overflow-y-auto pr-1">
              {attachments.map((att) => (
                <div key={att.id} className="flex items-center justify-between gap-2 rounded-2xl bg-[#F7F4F3] p-3">
                  <div className="min-w-0 flex-1">
                    <p className="text-xs font-bold text-[#171717] truncate">{att.fileName}</p>
                    <p className="text-[11px] text-[#777777]">
                      {att.uploaderName} • {(att.sizeBytes / 1024).toFixed(1)} KB
                    </p>
                  </div>
                  <div className="flex items-center gap-1.5 shrink-0">
                    <button
                      type="button"
                      onClick={() => setPreviewAtt(att)}
                      className="inline-flex items-center gap-1 rounded-xl bg-white px-2.5 py-1 text-xs font-bold text-[#3478E8] shadow-xs hover:bg-[#E8F1FD]"
                    >
                      <Eye className="h-3.5 w-3.5" /> Preview
                    </button>
                    {att.downloadUrl && (
                      <a
                        href={att.downloadUrl}
                        target="_blank"
                        rel="noopener noreferrer"
                        download={att.fileName}
                        className="inline-flex items-center gap-1 rounded-xl bg-[#171717] text-white px-2.5 py-1 text-xs font-bold shadow-xs hover:bg-black"
                      >
                        <Download className="h-3.5 w-3.5 text-[#C8DE75]" /> Download
                      </a>
                    )}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>

        <FilePreviewModal
          open={Boolean(previewAtt)}
          attachment={previewAtt}
          onClose={() => setPreviewAtt(null)}
          onShowToast={onShowToast}
        />

        {error && (
          <div className="rounded-2xl bg-[#FEE2E2] text-[#B91C1C] px-4 py-2 text-xs font-semibold">
            {error}
          </div>
        )}

        {onSaveObtainedMarks && (
          <div className="rounded-2xl border border-[#EBE7E5] bg-[#FAF8F7] p-3.5 space-y-2">
            <label className="block text-xs font-bold text-[#171717]">
              Grade Obtained Marks (0 – {formatMarkNumber(maxPoints)} pts) without approving
            </label>
            <div className="flex items-center gap-2">
              <input
                type="number"
                step="0.5"
                min="0"
                max={maxPoints > 0 ? maxPoints : 10000}
                value={obtainedMarksInput}
                onChange={(e) => {
                  setObtainedMarksInput(e.target.value);
                  setError(null);
                }}
                placeholder="Obtained marks"
                className="flex-1 rounded-xl border border-[#EBE7E5] bg-white px-3 py-2 text-xs"
              />
              <button
                type="button"
                disabled={busy}
                onClick={() => void handleSaveMarks()}
                className="rounded-xl bg-[#E6D9F5] hover:bg-[#d8c4f0] text-[#5B21B6] px-3.5 py-2 text-xs font-bold disabled:opacity-50"
              >
                {savingMarks ? 'Saving...' : 'Save Marks'}
              </button>
            </div>
            <p className="text-[11px] text-[#777777]">
              Saves obtained marks while keeping submission Pending until final approval.
            </p>
          </div>
        )}

        <div className="grid grid-cols-3 gap-2">
          {(['APPROVED', 'CHANGES_REQUESTED', 'REJECTED'] as SubmissionReviewStatus[]).map((d) => (
            <button
              key={d}
              type="button"
              disabled={busy}
              onClick={() => setDecision(d)}
              className={`rounded-2xl py-2.5 px-2 text-xs font-bold border transition ${
                decision === d
                  ? d === 'APPROVED'
                    ? 'bg-[#ECF7D4] border-[#65A30D] text-[#3F6212]'
                    : d === 'CHANGES_REQUESTED'
                      ? 'bg-[#FEF3C7] border-[#D97706] text-[#B45309]'
                      : 'bg-[#FEE2E2] border-[#DC2626] text-[#B91C1C]'
                  : 'bg-white border-[#EBE7E5] text-[#525252]'
              }`}
            >
              {d === 'APPROVED' ? 'Approve' : d === 'CHANGES_REQUESTED' ? 'Request Changes' : 'Reject'}
            </button>
          ))}
        </div>

        {decision === 'APPROVED' && (
          <div className="rounded-2xl border border-[#EBE7E5] p-3.5 space-y-2.5">
            <label className="flex items-center gap-2 text-xs font-semibold text-[#171717] cursor-pointer">
              <input
                type="checkbox"
                checked={overridePoints}
                onChange={(e) => setOverridePoints(e.target.checked)}
                className="h-4 w-4 accent-[#3478E8]"
              />
              Manually override approval points ({formatPoints(savedMarks ?? autoPts)})
            </label>
            {overridePoints && (
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5 pt-1">
                <input
                  type="number"
                  step="0.5"
                  min="0"
                  max="10000"
                  value={manualPoints}
                  onChange={(e) => setManualPoints(e.target.value)}
                  placeholder="Adjusted points"
                  className="rounded-xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-xs"
                />
                <input
                  type="text"
                  value={reason}
                  onChange={(e) => setReason(e.target.value)}
                  placeholder="Audit reason *"
                  className="rounded-xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-xs"
                />
              </div>
            )}
          </div>
        )}

        <div>
          <label className="block text-xs font-semibold text-[#525252] mb-1">
            Review Feedback {decision !== 'APPROVED' ? '*' : '(optional)'}
          </label>
          <textarea
            rows={3}
            maxLength={1000}
            value={feedback}
            onChange={(e) => setFeedback(e.target.value)}
            placeholder="Share specific feedback for the member..."
            className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm"
          />
        </div>

        <div className="flex justify-end gap-3 pt-1">
          <button
            type="button"
            disabled={busy}
            onClick={() => !busy && onClose()}
            className="rounded-2xl border border-[#EBE7E5] px-4 py-2.5 text-sm font-semibold text-[#525252] disabled:opacity-50"
          >
            Cancel
          </button>
          <button
            type="submit"
            disabled={busy}
            className="rounded-2xl bg-[#171717] hover:bg-black text-white px-5 py-2.5 text-sm font-semibold disabled:opacity-50"
          >
            {submitting ? 'Submitting...' : 'Confirm Decision'}
          </button>
        </div>
      </form>
    </div>
  );
};

export const ManualPointsAdjustmentModal: React.FC<{
  open: boolean;
  task: TaskItem;
  assignment: TaskAssignment;
  onClose: () => void;
  onAdjust: (adjustedPoints: number, reason: string) => Promise<void>;
}> = ({ open, task, assignment, onClose, onAdjust }) => {
  const [points, setPoints] = useState(String(assignment.finalPoints));
  const [reason, setReason] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!open) return;
    setPoints(String(assignment.finalPoints));
    setReason('');
    setSubmitting(false);
    setError(null);
  }, [open, assignment.id, assignment.finalPoints]);

  if (!open) return null;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const num = Number(points);
    if (!Number.isFinite(num) || num < 0 || num > 10000) {
      setError('Enter points between 0 and 10,000.');
      return;
    }
    if (reason.trim().length < 2) {
      setError('Enter an audit reason (min 2 chars).');
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await onAdjust(num, reason.trim());
      onClose();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Failed to adjust points.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-xs p-4">
      <form
        onSubmit={handleSubmit}
        className="w-full max-w-md rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-4 shadow-xl"
      >
        <div className="flex items-center justify-between">
          <div>
            <p className="text-xs font-bold uppercase tracking-wider text-[#3478E8]">
              Adjust Leaderboard Points
            </p>
            <h3 className="text-base font-bold text-[#171717]">
              {assignment.memberName} • {task.title}
            </h3>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="h-9 w-9 rounded-full bg-[#F7F4F3] flex items-center justify-center"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <p className="text-xs text-[#777777]">
          Auto Points: <strong>{formatPoints(assignment.autoPoints)}</strong> • Current Final:{' '}
          <strong>{formatPoints(assignment.finalPoints)}</strong>
        </p>

        {error && (
          <div className="rounded-2xl bg-[#FEE2E2] text-[#B91C1C] px-3 py-2 text-xs font-semibold">
            {error}
          </div>
        )}

        <div>
          <label className="block text-xs font-semibold text-[#525252] mb-1">New Final Points</label>
          <input
            type="number"
            step="0.5"
            min="0"
            max="10000"
            required
            value={points}
            onChange={(e) => setPoints(e.target.value)}
            className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm"
          />
        </div>
        <div>
          <label className="block text-xs font-semibold text-[#525252] mb-1">Audit Reason *</label>
          <textarea
            rows={2}
            required
            maxLength={500}
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            placeholder="e.g., Bonus for early QA & documentation..."
            className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm"
          />
        </div>

        <div className="flex justify-end gap-3">
          <button
            type="button"
            onClick={onClose}
            className="rounded-2xl border border-[#EBE7E5] px-4 py-2 text-sm font-semibold text-[#525252]"
          >
            Cancel
          </button>
          <button
            type="submit"
            disabled={submitting}
            className="rounded-2xl bg-[#171717] text-white px-5 py-2 text-sm font-semibold"
          >
            {submitting ? 'Updating...' : 'Save Adjustment'}
          </button>
        </div>
      </form>
    </div>
  );
};

export const LeaderboardPointAdjustmentModal: React.FC<{
  open: boolean;
  members: TeamMember[];
  entries: LeaderboardEntry[];
  initialMemberUid?: string | null;
  onClose: () => void;
  onAdjust: (payload: { member: TeamMember; deltaPoints: number; reason: string }) => Promise<void>;
}> = ({ open, members, entries, initialMemberUid, onClose, onAdjust }) => {
  const eligibleMembers = useMemo(
    () =>
      members.filter(
        (m) => parseMemberRole(m.role) === 'MEMBER' && parseAccountStatus(m.accountStatus) === 'ACTIVE'
      ),
    [members]
  );

  const [selectedUid, setSelectedUid] = useState(initialMemberUid || eligibleMembers[0]?.uid || '');
  const [deltaInput, setDeltaInput] = useState('10');
  const [reason, setReason] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!open) return;
    setSelectedUid(initialMemberUid || eligibleMembers[0]?.uid || '');
    setDeltaInput('10');
    setReason('');
    setSubmitting(false);
    setError(null);
  }, [open, initialMemberUid, eligibleMembers]);

  if (!open) return null;

  const selectedMember = eligibleMembers.find((m) => m.uid === selectedUid) || null;
  const selectedEntry = entries.find((e) => e.memberUid === selectedUid) || null;
  const currentTotal = selectedEntry?.totalPoints ?? 0;
  const parsedDelta = Number(deltaInput);
  const previewScore = Number.isFinite(parsedDelta)
    ? round2(Math.max(0, currentTotal + parsedDelta))
    : currentTotal;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedMember) {
      setError('Select an active member to adjust points.');
      return;
    }
    if (!Number.isFinite(parsedDelta) || parsedDelta === 0 || parsedDelta < -10000 || parsedDelta > 10000) {
      setError('Enter a valid non-zero point adjustment between -10000 and +10000.');
      return;
    }
    if (reason.trim().length < 3) {
      setError('Provide an audit reason (at least 3 characters).');
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await onAdjust({
        member: selectedMember,
        deltaPoints: round2(parsedDelta),
        reason: reason.trim(),
      });
      onClose();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Failed to save leaderboard adjustment.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-xs p-4">
      <form
        onSubmit={handleSubmit}
        className="w-full max-w-md rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-4 shadow-xl"
      >
        <div className="flex items-center justify-between">
          <div>
            <h3 className="text-lg font-bold text-[#171717]">Leaderboard Point Adjustment</h3>
            <p className="text-xs text-[#777777]">Add bonus points or apply deductions with an audit log.</p>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="h-9 w-9 rounded-full bg-[#F7F4F3] flex items-center justify-center"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        {error && (
          <div className="rounded-2xl bg-[#FEE2E2] text-[#B91C1C] px-4 py-2 text-xs font-semibold">
            {error}
          </div>
        )}

        {eligibleMembers.length === 0 ? (
          <p className="rounded-2xl bg-[#FEF3C7] text-[#B45309] p-4 text-xs font-semibold">
            No active members found on the leaderboard.
          </p>
        ) : (
          <>
            <div>
              <label className="block text-xs font-semibold text-[#525252] mb-1">Member *</label>
              <select
                value={selectedUid}
                onChange={(e) => setSelectedUid(e.target.value)}
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2.5 text-sm text-[#171717]"
              >
                {eligibleMembers.map((m) => (
                  <option key={m.uid} value={m.uid}>
                    {m.displayName} ({m.email})
                  </option>
                ))}
              </select>
            </div>

            {selectedEntry && (
              <div className="rounded-2xl bg-[#F7F4F3] p-3 text-xs space-y-1">
                <p>
                  Current Total: <strong>{formatPoints(currentTotal)}</strong> (Rank #{selectedEntry.rank})
                </p>
                <p className="text-[#525252]">
                  Auto Earned: {formatPoints(selectedEntry.autoPointsTotal)} • Prior Adjustments:{' '}
                  {selectedEntry.adjustmentDeltaTotal >= 0 ? '+' : ''}
                  {formatPoints(selectedEntry.adjustmentDeltaTotal)}
                </p>
              </div>
            )}

            <div>
              <label className="block text-xs font-semibold text-[#525252] mb-1">
                Point Delta (+ bonus / - deduction) *
              </label>
              <input
                type="number"
                step="0.5"
                min="-10000"
                max="10000"
                required
                value={deltaInput}
                onChange={(e) => setDeltaInput(e.target.value)}
                placeholder="e.g., 10 or -5"
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm font-bold text-[#171717]"
              />
              <p className="text-[11px] text-[#3F6212] font-semibold mt-1">
                Preview New Score: {formatPoints(previewScore)} (clamped ≥ 0)
              </p>
            </div>

            <div>
              <label className="block text-xs font-semibold text-[#525252] mb-1">Reason *</label>
              <textarea
                rows={2}
                required
                maxLength={500}
                value={reason}
                onChange={(e) => setReason(e.target.value)}
                placeholder="e.g., Outstanding standup consistency or missed deadline penalty..."
                className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm text-[#171717]"
              />
            </div>

            <div className="flex justify-end gap-3 pt-1">
              <button
                type="button"
                onClick={onClose}
                className="rounded-2xl border border-[#EBE7E5] px-4 py-2 text-sm font-semibold text-[#525252]"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={submitting}
                className="rounded-2xl bg-[#171717] text-white px-5 py-2 text-sm font-semibold disabled:opacity-50"
              >
                {submitting ? 'Applying...' : 'Apply Adjustment'}
              </button>
            </div>
          </>
        )}
      </form>
    </div>
  );
};

export const DailyUpdateModal: React.FC<{
  open: boolean;
  existing?: DailyUpdate | null;
  onClose: () => void;
  onSubmit: (payload: {
    date: string;
    completedToday: string;
    workInProgress: string;
    pendingTasks: string;
    challenges: string;
    blockers: string;
    tomorrowPlan: string;
    hoursWorked: number;
    attachmentName: string;
    attachmentFile?: File | null;
  }) => Promise<void>;
}> = ({ open, existing, onClose, onSubmit }) => {
  const [date, setDate] = useState(existing?.date || todayDate());
  const [completedToday, setCompletedToday] = useState(existing?.completedToday || '');
  const [workInProgress, setWorkInProgress] = useState(existing?.workInProgress || '');
  const [pendingTasks, setPendingTasks] = useState(existing?.pendingTasks || '');
  const [challenges, setChallenges] = useState(existing?.challenges || '');
  const [blockers, setBlockers] = useState(existing?.blockers || '');
  const [tomorrowPlan, setTomorrowPlan] = useState(existing?.tomorrowPlan || '');
  const [hoursWorked, setHoursWorked] = useState(String(existing?.hoursWorked ?? 8));
  const [attachmentName, setAttachmentName] = useState(existing?.attachmentName || '');
  const [attachmentFile, setAttachmentFile] = useState<File | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!open) return;
    setDate(existing?.date || todayDate());
    setCompletedToday(existing?.completedToday || '');
    setWorkInProgress(existing?.workInProgress || '');
    setPendingTasks(existing?.pendingTasks || '');
    setChallenges(existing?.challenges || '');
    setBlockers(existing?.blockers || '');
    setTomorrowPlan(existing?.tomorrowPlan || '');
    setHoursWorked(String(existing?.hoursWorked ?? 8));
    setAttachmentName(existing?.attachmentName || '');
    setAttachmentFile(null);
    setSubmitting(false);
    setError(null);
  }, [open, existing]);

  if (!open) return null;

  const handleFilePick = (e: React.ChangeEvent<HTMLInputElement>) => {
    const picked = e.target.files?.[0];
    e.target.value = '';
    if (!picked) return;
    setError(null);
    try {
      validateTaskOrWorkspaceFile(picked);
      setAttachmentFile(picked);
      if (!attachmentName.trim()) {
        setAttachmentName(picked.name);
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Unsupported attachment file.');
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!completedToday.trim()) {
      setError('Enter what you completed today.');
      return;
    }
    const parsedHours = Number(hoursWorked);
    const cleanHours = Number.isFinite(parsedHours) ? Math.max(0, Math.min(24, parsedHours)) : 0;
    setSubmitting(true);
    setError(null);
    try {
      await onSubmit({
        date,
        completedToday: completedToday.trim(),
        workInProgress: workInProgress.trim(),
        pendingTasks: pendingTasks.trim(),
        challenges: challenges.trim(),
        blockers: blockers.trim(),
        tomorrowPlan: tomorrowPlan.trim(),
        hoursWorked: cleanHours,
        attachmentName: attachmentName.trim(),
        attachmentFile,
      });
      onClose();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Failed to save update.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-xs p-4">
      <form
        onSubmit={handleSubmit}
        className="w-full max-w-xl max-h-[90vh] overflow-y-auto rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-4 shadow-xl"
      >
        <div className="flex items-center justify-between">
          <div>
            <h3 className="text-lg font-bold text-[#171717]">
              {existing ? `Revise Daily Update (Rev #${existing.revisionCount + 1})` : 'Log Daily Standup Update'}
            </h3>
            <p className="text-xs text-[#777777]">Every submission writes an immutable revision record.</p>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="h-9 w-9 rounded-full bg-[#F7F4F3] flex items-center justify-center"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        {error && (
          <div className="rounded-2xl bg-[#FEE2E2] text-[#B91C1C] px-4 py-2 text-xs font-semibold">
            {error}
          </div>
        )}

        <div className="grid grid-cols-2 gap-3">
          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">Date (IST)</label>
            <input
              type="date"
              disabled={Boolean(existing)}
              value={date}
              onChange={(e) => setDate(e.target.value)}
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-sm disabled:opacity-60"
            />
          </div>
          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">Hours Worked</label>
            <input
              type="number"
              min="0"
              max="24"
              step="0.5"
              value={hoursWorked}
              onChange={(e) => setHoursWorked(e.target.value)}
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-sm"
            />
          </div>
        </div>

        <div>
          <label className="block text-xs font-semibold text-[#525252] mb-1">Completed Today *</label>
          <textarea
            rows={3}
            required
            maxLength={2000}
            value={completedToday}
            onChange={(e) => setCompletedToday(e.target.value)}
            placeholder="Key accomplishments and shipped work..."
            className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-4 py-2.5 text-sm"
          />
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">In Progress</label>
            <textarea
              rows={2}
              value={workInProgress}
              onChange={(e) => setWorkInProgress(e.target.value)}
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-sm"
            />
          </div>
          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">Tomorrow Plan</label>
            <textarea
              rows={2}
              value={tomorrowPlan}
              onChange={(e) => setTomorrowPlan(e.target.value)}
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-sm"
            />
          </div>
        </div>

        <div>
          <label className="block text-xs font-semibold text-[#525252] mb-1">Pending Tasks</label>
          <input
            type="text"
            value={pendingTasks}
            onChange={(e) => setPendingTasks(e.target.value)}
            className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-sm"
          />
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">Challenges</label>
            <input
              type="text"
              value={challenges}
              onChange={(e) => setChallenges(e.target.value)}
              placeholder="Technical or coordination challenges..."
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-sm"
            />
          </div>
          <div>
            <label className="block text-xs font-semibold text-[#525252] mb-1">Blockers</label>
            <input
              type="text"
              value={blockers}
              onChange={(e) => setBlockers(e.target.value)}
              placeholder="Dependencies blocking progress..."
              className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-sm"
            />
          </div>
        </div>

        <div className="space-y-2">
          <div className="flex items-center justify-between gap-2">
            <label className="block text-xs font-semibold text-[#525252]">
              Attachment / Supporting File (optional, max 10 MB)
            </label>
            <label className="cursor-pointer inline-flex items-center gap-1 rounded-xl bg-[#E8F1FD] text-[#1D4ED8] px-3 py-1.5 text-xs font-semibold hover:bg-blue-100">
              <Upload className="h-3.5 w-3.5" />
              {attachmentFile ? 'Replace File' : 'Upload File'}
              <input
                type="file"
                accept={ACCEPT_ALL_SUPPORTED_FILES}
                onChange={handleFilePick}
                className="hidden"
              />
            </label>
          </div>
          {attachmentFile && (
            <div className="rounded-2xl bg-[#ECF7D4]/60 border border-[#C8DE75] px-3 py-2 flex items-center justify-between gap-2 text-xs">
              <span className="font-semibold text-[#3F6212] truncate">
                {attachmentFile.name} ({formatBytes(attachmentFile.size)})
              </span>
              <button
                type="button"
                onClick={() => setAttachmentFile(null)}
                className="text-[#B91C1C] font-bold hover:underline shrink-0"
              >
                Remove
              </button>
            </div>
          )}
          <input
            type="text"
            maxLength={200}
            value={attachmentName}
            onChange={(e) => setAttachmentName(e.target.value)}
            placeholder="PR #42, design-spec.pdf, or optional label..."
            className="w-full rounded-2xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-sm"
          />
        </div>

        <div className="flex justify-end gap-3 pt-2">
          <button
            type="button"
            onClick={onClose}
            className="rounded-2xl border border-[#EBE7E5] px-4 py-2.5 text-sm font-semibold text-[#525252]"
          >
            Cancel
          </button>
          <button
            type="submit"
            disabled={submitting}
            className="rounded-2xl bg-[#171717] text-white px-5 py-2.5 text-sm font-semibold disabled:opacity-50"
          >
            {submitting ? 'Saving...' : existing ? 'Save Revision' : 'Submit Update'}
          </button>
        </div>
      </form>
    </div>
  );
};

export const RevisionHistoryModal: React.FC<{
  open: boolean;
  update: DailyUpdate | null;
  revisions: DailyUpdateRevision[];
  onClose: () => void;
}> = ({ open, update, revisions, onClose }) => {
  if (!open || !update) return null;
  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-xs p-4">
      <div className="w-full max-w-lg max-h-[85vh] overflow-y-auto rounded-3xl bg-white border border-[#EBE7E5] p-6 space-y-4 shadow-xl">
        <div className="flex items-center justify-between">
          <div>
            <p className="text-xs font-bold uppercase tracking-wider text-[#A66BE8]">
              Immutable Revision History
            </p>
            <h3 className="text-base font-bold text-[#171717]">
              {update.memberName} • {update.date}
            </h3>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="h-9 w-9 rounded-full bg-[#F7F4F3] flex items-center justify-center"
          >
            <X className="h-4 w-4" />
          </button>
        </div>
        {revisions.length === 0 ? (
          <p className="text-xs text-[#777777] py-6 text-center">No revisions recorded yet.</p>
        ) : (
          <div className="space-y-3">
            {revisions.map((r) => (
              <div key={r.id} className="rounded-2xl bg-[#F7F4F3] p-4 space-y-1.5 text-xs">
                <div className="flex items-center justify-between">
                  <span className="font-bold text-[#171717]">Revision #{r.revisionNumber}</span>
                  <span className="text-[#777777]">{r.hoursWorked.toFixed(1)}h logged</span>
                </div>
                <p className="text-[#171717]">{r.completedToday}</p>
                {r.workInProgress && <p className="text-[#525252]">In Progress: {r.workInProgress}</p>}
                {r.tomorrowPlan && <p className="text-[#525252]">Next: {r.tomorrowPlan}</p>}
                {r.blockers && <p className="text-[#B91C1C]">Blockers: {r.blockers}</p>}
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
};
