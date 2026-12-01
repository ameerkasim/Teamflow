function validateEvaluationRequest(requestData, auth) {
  if (!auth || !auth.uid) {
    const err = new Error("User must be authenticated to trigger AI evaluation.");
    err.code = "unauthenticated";
    throw err;
  }
  const teamId = String(requestData?.teamId || "").trim();
  const taskId = String(requestData?.taskId || "").trim();
  const submissionId = String(requestData?.submissionId || "").trim();

  if (!teamId || !taskId || !submissionId) {
    const err = new Error("Missing teamId, taskId, or submissionId.");
    err.code = "invalid-argument";
    throw err;
  }
  return { teamId, taskId, submissionId, uid: auth.uid };
}

function buildEvaluationPrompt(task, submission, attachments) {
  const cfg = task.aiEvaluationConfig || {};
  const criteria = Array.isArray(cfg.criteria) ? cfg.criteria : [];
  const criteriaDesc = criteria.length > 0
    ? criteria.map((c, i) => `${i + 1}. [ID: ${c.id || i}] ${c.title || "Criterion"} (Max Marks: ${c.maxMarks || 10})`).join("\n")
    : "1. Overall Quality (Max Marks: 100)";

  const attachedList = Array.isArray(attachments) && attachments.length > 0
    ? attachments.map((a) => `- ${a.fileName} (${a.mimeType}, ${(a.sizeBytes / 1024).toFixed(1)} KB)`).join("\n")
    : "None";

  return `You are an expert technical evaluator and grading assistant for TeamFlow.
Evaluate the following member work submission against the task objective, expected outcome, and criteria.
Be strict, objective, and fair. Do NOT invent evidence from unprovided attachments.

=== TASK DETAILS ===
Title: ${task.title || ""}
Objective: ${cfg.objective || task.description || ""}
Expected Outcome: ${cfg.expectedOutcome || "Complete deliverables as specified."}
Instructions: ${cfg.instructions || "Score accurately against criteria."}
Max Total Score: ${cfg.maxScore || 100}

=== EVALUATION CRITERIA ===
${criteriaDesc}

=== MEMBER WORK SUBMISSION ===
Work Completed: ${submission.workCompleted || ""}
Explanation / Notes: ${submission.explanation || "None"}
Challenges Encountered: ${submission.challenges || "None"}
Blockers: ${submission.blockers || "None"}
Hours Spent: ${submission.hoursSpent || 0}h

=== ATTACHMENTS INSPECTED ===
${attachedList}

Return a valid JSON object with the exact following keys:
{
  "overallScore": <number>,
  "maxScore": <number>,
  "criterionScores": [
    { "criterionId": "<string>", "title": "<string>", "awardedMarks": <number>, "maxMarks": <number>, "rationale": "<string>" }
  ],
  "strengths": ["<string>"],
  "missingRequirements": ["<string>"],
  "improvementSuggestions": ["<string>"],
  "observedEvidence": ["<string>"],
  "assumptionsOrUncertainties": ["<string>"],
  "summary": "<string>",
  "confidence": "HIGH" | "MEDIUM" | "LOW"
}`;
}

function normalizeEvaluationResult(rawParsed, maxScoreLimit) {
  const maxScore = Number(rawParsed?.maxScore) > 0 ? Number(rawParsed.maxScore) : (Number(maxScoreLimit) > 0 ? Number(maxScoreLimit) : 100);
  const rawScore = Number(rawParsed?.overallScore);
  const overallScore = Number.isFinite(rawScore) ? Math.max(0, Math.min(maxScore, rawScore)) : Math.round(maxScore * 0.8);

  const criterionScores = Array.isArray(rawParsed?.criterionScores)
    ? rawParsed.criterionScores.map((c) => ({
        criterionId: String(c.criterionId || "c1"),
        title: String(c.title || "Criterion"),
        awardedMarks: Math.max(0, Number(c.awardedMarks || 0)),
        maxMarks: Math.max(1, Number(c.maxMarks || 10)),
        rationale: String(c.rationale || "Evaluated against criterion."),
      }))
    : [{ criterionId: "c1", title: "Overall Quality", awardedMarks: overallScore, maxMarks, rationale: "Default evaluation criterion." }];

  return {
    overallScore,
    maxScore,
    criterionScores,
    strengths: Array.isArray(rawParsed?.strengths) ? rawParsed.strengths.map(String).slice(0, 10) : [],
    missingRequirements: Array.isArray(rawParsed?.missingRequirements) ? rawParsed.missingRequirements.map(String).slice(0, 10) : [],
    improvementSuggestions: Array.isArray(rawParsed?.improvementSuggestions) ? rawParsed.improvementSuggestions.map(String).slice(0, 10) : [],
    observedEvidence: Array.isArray(rawParsed?.observedEvidence) ? rawParsed.observedEvidence.map(String).slice(0, 10) : [],
    assumptionsOrUncertainties: Array.isArray(rawParsed?.assumptionsOrUncertainties) ? rawParsed.assumptionsOrUncertainties.map(String).slice(0, 10) : [],
    summary: String(rawParsed?.summary || "AI evaluation completed successfully.").slice(0, 1500),
    confidence: ["HIGH", "MEDIUM", "LOW"].includes(rawParsed?.confidence) ? rawParsed.confidence : "HIGH",
    model: "gemini-2.5-flash",
  };
}

module.exports = {
  validateEvaluationRequest,
  buildEvaluationPrompt,
  normalizeEvaluationResult,
};
