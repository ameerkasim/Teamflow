import React, { useState } from 'react';
import { Sparkles, RefreshCw, Lock, Unlock, ShieldCheck, Send, Check } from 'lucide-react';
import {
  type AdminAiReviewNote,
  type TaskAiEvaluation,
  type TaskItem,
  type TaskSubmission,
  type TeamMember,
} from '../types/models';
import { timestampToMillis } from '../types/models';

interface AiEvaluationSectionProps {
  teamId: string;
  task: TaskItem;
  submission: TaskSubmission | null;
  evaluations: TaskAiEvaluation[];
  adminNotes: AdminAiReviewNote[];
  uid: string;
  isPrivileged: boolean;
  members: TeamMember[];
  onTriggerAiEval: (taskId: string, submissionId: string) => Promise<void>;
  onSaveReview: (
    evaluationId: string,
    payload: {
      adminDecision: 'ACCEPTED' | 'OVERRIDDEN' | 'REJECTED';
      adminOverrideScore?: number | null;
      adminPublicComment?: string;
      releasedToMember: boolean;
      reviewerName: string;
    }
  ) => Promise<void>;
  onSaveAdminNote: (evaluationId: string, noteText: string) => Promise<void>;
  onShowToast: (msg: string, tone?: 'info' | 'success' | 'error') => void;
}

export const AiEvaluationSection: React.FC<AiEvaluationSectionProps> = ({
  task,
  submission,
  evaluations,
  adminNotes,
  uid,
  isPrivileged,
  members,
  onTriggerAiEval,
  onSaveReview,
  onSaveAdminNote,
  onShowToast,
}) => {
  const [running, setRunning] = useState(false);
  const [overrideScoreInput, setOverrideScoreInput] = useState('');
  const [decision, setDecision] = useState<'ACCEPTED' | 'OVERRIDDEN' | 'REJECTED'>('ACCEPTED');
  const [publicComment, setPublicComment] = useState('');
  const [released, setReleased] = useState(false);
  const [newNote, setNewNote] = useState('');
  const [savingReview, setSavingReview] = useState(false);

  const aiConfig = task.aiEvaluationConfig;
  if (!aiConfig || !aiConfig.enabled) return null;

  const evaluation = submission ? evaluations.find((e) => e.submissionId === submission.id) : null;
  const currentUserName = members.find((m) => m.uid === uid)?.displayName || 'Admin';

  const handleRun = async () => {
    if (!submission) {
      onShowToast('Submit task work first before triggering AI evaluation.', 'info');
      return;
    }
    setRunning(true);
    try {
      await onTriggerAiEval(task.id, submission.id);
      onShowToast('AI task evaluation completed successfully!', 'success');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'AI evaluation failed.', 'error');
    } finally {
      setRunning(false);
    }
  };

  const handleSaveAdminReview = async (evalId: string) => {
    setSavingReview(true);
    try {
      const scoreNum = overrideScoreInput.trim() !== '' ? Number(overrideScoreInput) : null;
      await onSaveReview(evalId, {
        adminDecision: decision,
        adminOverrideScore: scoreNum,
        adminPublicComment: publicComment,
        releasedToMember: released,
        reviewerName: currentUserName,
      });
      onShowToast('AI review & release state updated.', 'success');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Failed to save review.', 'error');
    } finally {
      setSavingReview(false);
    }
  };

  const handleAddPrivateNote = async (evalId: string) => {
    if (!newNote.trim()) return;
    try {
      await onSaveAdminNote(evalId, newNote);
      setNewNote('');
      onShowToast('Private admin note saved.', 'success');
    } catch (err: unknown) {
      onShowToast(err instanceof Error ? err.message : 'Failed to save note.', 'error');
    }
  };

  return (
    <div className="rounded-3xl bg-gradient-to-br from-[#F5F3FF] to-white border border-purple-200 p-5 space-y-4 shadow-sm">
      <div className="flex items-center justify-between">
        <div className="flex items-center gap-2.5">
          <div className="h-9 w-9 rounded-2xl bg-[#7C3AED] text-white flex items-center justify-center">
            <Sparkles className="h-4 w-4" />
          </div>
          <div>
            <h4 className="text-sm font-bold text-[#171717]">AI Task Evaluation (Gemini 2.5 Flash)</h4>
            <p className="text-xs text-[#6D28D9]">
              {aiConfig.objective ? aiConfig.objective : 'Evaluated against defined rubric criteria'}
            </p>
          </div>
        </div>

        {isPrivileged && submission && (
          <button
            type="button"
            disabled={running}
            onClick={handleRun}
            className="inline-flex items-center gap-1.5 rounded-2xl bg-[#7C3AED] hover:bg-[#6D28D9] text-white px-4 py-2 text-xs font-bold shadow-xs disabled:opacity-50"
          >
            {running ? <RefreshCw className="h-3.5 w-3.5 animate-spin" /> : <Sparkles className="h-3.5 w-3.5 text-[#C8DE75]" />}
            {evaluation ? 'Re-run AI Evaluation' : 'Evaluate with AI'}
          </button>
        )}
      </div>

      {/* No Submission / Pending State */}
      {!submission && (
        <div className="rounded-2xl bg-white border border-purple-100 p-4 text-center text-xs text-[#525252]">
          Submit work for this task to run automated AI grading and rubric analysis.
        </div>
      )}

      {submission && !evaluation && (
        <div className="rounded-2xl bg-white border border-purple-100 p-4 flex items-center justify-between gap-3 text-xs">
          <div>
            <p className="font-bold text-[#171717]">AI Evaluation Pending</p>
            <p className="text-[#777777]">Work submitted. Run evaluation to grade deliverables.</p>
          </div>
          {isPrivileged && (
            <button
              type="button"
              disabled={running}
              onClick={handleRun}
              className="inline-flex items-center gap-1 rounded-xl bg-[#7C3AED] text-white px-3.5 py-2 text-xs font-bold"
            >
              <Sparkles className="h-3.5 w-3.5" /> Run AI Evaluation
            </button>
          )}
        </div>
      )}

      {/* Evaluation Results Render */}
      {evaluation && (
        <div className="space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <div className="rounded-2xl bg-white border border-purple-100 p-4 space-y-1">
              <p className="text-[11px] font-bold uppercase tracking-wider text-[#777777]">AI Score</p>
              <p className="text-2xl font-extrabold text-[#7C3AED]">
                {evaluation.overallScore} <span className="text-xs text-[#777777]">/ {evaluation.maxScore}</span>
              </p>
              <p className="text-[11px] text-[#777777]">Confidence: {evaluation.confidence || 'HIGH'}</p>
            </div>

            <div className="rounded-2xl bg-white border border-purple-100 p-4 space-y-1">
              <p className="text-[11px] font-bold uppercase tracking-wider text-[#777777]">Release Status</p>
              <p className="text-sm font-bold text-[#171717] flex items-center gap-1.5">
                {evaluation.releasedToMember ? (
                  <>
                    <Unlock className="h-4 w-4 text-[#65A30D]" /> Released to Member
                  </>
                ) : (
                  <>
                    <Lock className="h-4 w-4 text-[#D97706]" /> Hidden from Member
                  </>
                )}
              </p>
              <p className="text-[11px] text-[#777777]">Model: {evaluation.model || 'gemini-2.5-flash'}</p>
            </div>

            <div className="rounded-2xl bg-white border border-purple-100 p-4 space-y-1">
              <p className="text-[11px] font-bold uppercase tracking-wider text-[#777777]">Admin Decision</p>
              <p className="text-sm font-bold text-[#3478E8]">
                {evaluation.adminDecision || 'PENDING'}
                {evaluation.adminOverrideScore !== null && evaluation.adminOverrideScore !== undefined
                  ? ` (Override: ${evaluation.adminOverrideScore})`
                  : ''}
              </p>
              <p className="text-[11px] text-[#777777]">Authoritative approval workflow</p>
            </div>
          </div>

          {/* Summary & Rubric Breakdown */}
          <div className="rounded-2xl bg-white border border-purple-100 p-4 space-y-3">
            <h5 className="text-xs font-bold text-[#171717] uppercase tracking-wider">AI Summary &amp; Feedback</h5>
            <p className="text-xs text-[#525252] leading-relaxed">{evaluation.summary}</p>

            {evaluation.criterionScores && evaluation.criterionScores.length > 0 && (
              <div className="space-y-2 pt-2 border-t border-purple-50">
                <p className="text-[11px] font-bold text-[#171717]">Rubric Criterion Breakdown</p>
                <div className="grid grid-cols-1 md:grid-cols-2 gap-2">
                  {evaluation.criterionScores.map((c, idx) => (
                    <div key={`${c.title}-${idx}`} className="rounded-xl bg-[#FAF8F7] p-3 space-y-1 text-xs">
                      <div className="flex items-center justify-between font-bold text-[#171717]">
                        <span>{c.title}</span>
                        <span className="text-[#7C3AED]">
                          {c.awardedMarks} / {c.maxMarks}
                        </span>
                      </div>
                      <p className="text-[11px] text-[#777777]">{c.rationale}</p>
                    </div>
                  ))}
                </div>
              </div>
            )}

            {evaluation.strengths && evaluation.strengths.length > 0 && (
              <div className="pt-2 border-t border-purple-50 space-y-1">
                <p className="text-[11px] font-bold text-[#3F6212]">Strengths Identified</p>
                <ul className="list-disc list-inside text-xs text-[#525252] space-y-0.5">
                  {evaluation.strengths.map((s, i) => (
                    <li key={i}>{s}</li>
                  ))}
                </ul>
              </div>
            )}

            {evaluation.improvementSuggestions && evaluation.improvementSuggestions.length > 0 && (
              <div className="pt-2 border-t border-purple-50 space-y-1">
                <p className="text-[11px] font-bold text-[#9A3412]">Improvement Suggestions</p>
                <ul className="list-disc list-inside text-xs text-[#525252] space-y-0.5">
                  {evaluation.improvementSuggestions.map((s, i) => (
                    <li key={i}>{s}</li>
                  ))}
                </ul>
              </div>
            )}
          </div>

          {/* Admin Review & Release Controls (Privileged Only) */}
          {isPrivileged && (
            <div className="rounded-2xl bg-white border border-purple-200 p-4 space-y-3">
              <h5 className="text-xs font-bold text-[#171717] uppercase tracking-wider flex items-center gap-1.5">
                <ShieldCheck className="h-4 w-4 text-[#7C3AED]" /> Admin AI Review &amp; Release
              </h5>

              <div className="grid grid-cols-1 sm:grid-cols-3 gap-3 text-xs">
                <div>
                  <label className="block font-semibold text-[#525252] mb-1">Decision</label>
                  <select
                    value={decision}
                    onChange={(e) => setDecision(e.target.value as any)}
                    className="w-full rounded-xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-xs font-semibold"
                  >
                    <option value="ACCEPTED">Accept AI Evaluation</option>
                    <option value="OVERRIDDEN">Override Score</option>
                    <option value="REJECTED">Reject AI Feedback</option>
                  </select>
                </div>

                <div>
                  <label className="block font-semibold text-[#525252] mb-1">Override Score (opt)</label>
                  <input
                    type="number"
                    placeholder={`e.g. 95 (max ${evaluation.maxScore})`}
                    value={overrideScoreInput}
                    onChange={(e) => setOverrideScoreInput(e.target.value)}
                    className="w-full rounded-xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-xs"
                  />
                </div>

                <div className="flex items-end">
                  <label className="flex items-center gap-2 font-semibold text-[#171717] cursor-pointer pb-2">
                    <input
                      type="checkbox"
                      checked={released}
                      onChange={(e) => setReleased(e.target.checked)}
                      className="h-4 w-4 accent-[#7C3AED]"
                    />
                    Release results to member
                  </label>
                </div>
              </div>

              <div>
                <label className="block text-xs font-semibold text-[#525252] mb-1">Public Admin Comment (Visible to Member)</label>
                <input
                  type="text"
                  placeholder="Great work on the architecture design..."
                  value={publicComment}
                  onChange={(e) => setPublicComment(e.target.value)}
                  className="w-full rounded-xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-xs"
                />
              </div>

              <div className="flex justify-end pt-1">
                <button
                  type="button"
                  disabled={savingReview}
                  onClick={() => handleSaveAdminReview(evaluation.id)}
                  className="inline-flex items-center gap-1.5 rounded-xl bg-[#171717] hover:bg-black text-white px-4 py-2 text-xs font-bold disabled:opacity-50"
                >
                  <Check className="h-3.5 w-3.5 text-[#C8DE75]" />
                  {savingReview ? 'Saving Review...' : 'Save Review & Release State'}
                </button>
              </div>

              {/* Private Admin-only Notes Subcollection */}
              <div className="pt-3 border-t border-purple-100 space-y-2">
                <p className="text-xs font-bold text-[#171717] flex items-center gap-1.5">
                  <Lock className="h-3.5 w-3.5 text-[#D97706]" /> Private Admin-Only Notes (Strictly Hidden from Members)
                </p>
                <div className="space-y-1.5 max-h-40 overflow-y-auto">
                  {adminNotes.map((note) => {
                    const millis = timestampToMillis(note.createdAt);
                    return (
                      <div key={note.id} className="rounded-xl bg-[#FEF3C7] border border-amber-200 p-2.5 text-xs text-amber-900 space-y-0.5">
                        <div className="flex justify-between font-semibold text-[11px] opacity-80">
                          <span>{note.authorName}</span>
                          <span>{millis > 0 ? new Date(millis).toLocaleTimeString() : ''}</span>
                        </div>
                        <p>{note.note}</p>
                      </div>
                    );
                  })}
                  {adminNotes.length === 0 && (
                    <p className="text-xs text-[#777777]">No private admin calibration notes recorded yet.</p>
                  )}
                </div>

                <div className="flex gap-2 pt-1">
                  <input
                    type="text"
                    placeholder="Add private admin note (e.g., grading calibration)..."
                    value={newNote}
                    onChange={(e) => setNewNote(e.target.value)}
                    className="flex-1 rounded-xl border border-[#EBE7E5] bg-[#F7F4F3] px-3 py-2 text-xs"
                  />
                  <button
                    type="button"
                    onClick={() => handleAddPrivateNote(evaluation.id)}
                    className="inline-flex items-center gap-1 rounded-xl bg-[#D97706] hover:bg-amber-700 text-white px-3.5 py-2 text-xs font-bold"
                  >
                    <Send className="h-3.5 w-3.5" /> Save Note
                  </button>
                </div>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
};
