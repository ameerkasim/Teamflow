const test = require("node:test");
const assert = require("node:assert");
const { validateEvaluationRequest, buildEvaluationPrompt, normalizeEvaluationResult } = require("./evaluationHelpers");

test("validateEvaluationRequest throws on missing auth or args", () => {
  assert.throws(() => validateEvaluationRequest({}, null), /authenticated/);
  assert.throws(() => validateEvaluationRequest({ teamId: "", taskId: "t1", submissionId: "s1" }, { uid: "u1" }), /Missing teamId/);
});

test("buildEvaluationPrompt constructs clear prompt with criteria and attachments", () => {
  const task = {
    title: "Build API",
    aiEvaluationConfig: {
      objective: "Build REST API",
      expectedOutcome: "Endpoints working",
      maxScore: 50,
      criteria: [{ id: "c1", title: "Correctness", maxMarks: 50 }],
    },
  };
  const sub = { workCompleted: "Implemented all controllers.", hoursSpent: 4 };
  const atts = [{ fileName: "spec.pdf", mimeType: "application/pdf", sizeBytes: 150000 }];
  const prompt = buildEvaluationPrompt(task, sub, atts);
  assert.ok(prompt.includes("Build API"));
  assert.ok(prompt.includes("Correctness"));
  assert.ok(prompt.includes("spec.pdf"));
});

test("normalizeEvaluationResult clamps scores and ensures valid structure", () => {
  const raw = {
    overallScore: 120,
    maxScore: 100,
    summary: "Fantastic work",
    criterionScores: [{ criterionId: "c1", title: "Quality", awardedMarks: 95, maxMarks: 100, rationale: "Great" }],
    strengths: ["Clean code"],
  };
  const normalized = normalizeEvaluationResult(raw, 100);
  assert.strictEqual(normalized.overallScore, 100); // clamped to maxScore
  assert.strictEqual(normalized.maxScore, 100);
  assert.strictEqual(normalized.criterionScores.length, 1);
  assert.strictEqual(normalized.strengths[0], "Clean code");
});
