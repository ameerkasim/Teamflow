const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const { logger } = require("firebase-functions");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const {
  PUSH_ELIGIBLE_TYPES,
  validateNotificationDispatch,
  deduplicateTokenDocs,
  buildFcmMulticastMessage,
  collectInvalidTokenRefs,
} = require("./notificationHelpers");
const { validateEvaluationRequest, buildEvaluationPrompt, normalizeEvaluationResult } = require("./evaluationHelpers");
const { publishSingleScheduledTask } = require("./scheduledTaskHelpers");

initializeApp();

const DATABASE_ID = "ai-studio-android-teamflow-4c668978-1e7b-4016-9269-c916ec506d41";

/**
 * Real-time FCM dispatcher triggered when a TeamFlow task assignment or
 * approval notification document is created in Firestore.
 */
exports.sendTeamFlowPushNotification = onDocumentCreated(
  {
    document: "teams/{teamId}/notifications/{notificationId}",
    database: DATABASE_ID,
    region: "us-central1",
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;

    const notif = snap.data() || {};
    const type = String(notif.type || "").trim();
    if (!PUSH_ELIGIBLE_TYPES.has(type)) {
      return;
    }

    const paramTeamId = String(event.params.teamId || "").trim();
    const notificationId = String(event.params.notificationId || "").trim();
    const recipientUid = String(notif.recipientUid || "").trim();
    const targetType = String(notif.targetType || "TASK").trim().toUpperCase();
    const taskId = String(notif.targetId || "").trim();

    if (!paramTeamId || !notificationId || !recipientUid) {
      logger.warn("Missing paramTeamId, notificationId, or recipientUid", {
        paramTeamId,
        notificationId,
      });
      return;
    }

    const db = getFirestore(DATABASE_ID);
    const teamRef = db.collection("teams").doc(paramTeamId);
    const memberRef = teamRef.collection("members").doc(recipientUid);
    const taskRef = targetType === "TASK" && taskId ? teamRef.collection("tasks").doc(taskId) : null;
    const assignRef =
      type === "TASK_ASSIGNED" && taskId
        ? teamRef.collection("task_assignments").doc(`${taskId}_${recipientUid}`)
        : null;

    const [teamSnap, memberSnap, taskSnap, assignSnap] = await Promise.all([
      teamRef.get(),
      memberRef.get(),
      taskRef ? taskRef.get() : Promise.resolve(null),
      assignRef ? assignRef.get() : Promise.resolve(null),
    ]);

    const validation = validateNotificationDispatch({
      paramTeamId,
      notif,
      teamData: teamSnap.exists ? teamSnap.data() : null,
      memberData: memberSnap.exists ? memberSnap.data() : null,
      taskData: taskSnap && taskSnap.exists ? taskSnap.data() : null,
      assignmentData: assignSnap && assignSnap.exists ? assignSnap.data() : null,
    });

    if (!validation.valid) {
      logger.warn("Rejected FCM dispatch during workspace validation", {
        paramTeamId,
        notificationId,
        recipientUid,
        type,
        reason: validation.reason,
      });
      return;
    }

    // Respect recipient's global notification preference
    const userSnap = await db.collection("users").doc(recipientUid).get();
    if (userSnap.exists && userSnap.get("notificationsEnabled") === false) {
      logger.info("Skipping FCM push; user disabled workspace alerts", {
        recipientUid,
        notificationId,
      });
      return;
    }

    const tokenSnap = await db
      .collection("users")
      .doc(recipientUid)
      .collection("fcm_tokens")
      .where("notificationsEnabled", "==", true)
      .get();

    const uniqueTokenEntries = deduplicateTokenDocs(tokenSnap.docs);
    if (uniqueTokenEntries.length === 0) {
      logger.info("No active FCM device tokens found for recipient", {
        recipientUid,
        notificationId,
      });
      return;
    }

    // Idempotency lock prevents duplicate pushes if Eventarc retries the trigger
    const dispatchRef = db.collection("_push_dispatches").doc(`${paramTeamId}_${notificationId}`);
    const claimed = await db.runTransaction(async (tx) => {
      const existing = await tx.get(dispatchRef);
      if (existing.exists) {
        const status = existing.get("status");
        if (status === "SENT" || status === "PROCESSING") {
          return false;
        }
      }
      tx.set(dispatchRef, {
        teamId: paramTeamId,
        notificationId,
        recipientUid,
        type,
        eventId: event.id || "",
        status: "PROCESSING",
        updatedAt: FieldValue.serverTimestamp(),
      });
      return true;
    });

    if (!claimed) {
      logger.info("Skipping duplicate FCM trigger for already-dispatched notification", {
        paramTeamId,
        notificationId,
        recipientUid,
      });
      return;
    }

    const tokens = uniqueTokenEntries.map((entry) => entry.token);
    const message = buildFcmMulticastMessage({
      tokens,
      notificationId,
      teamId: paramTeamId,
      notif,
    });

    try {
      const response = await getMessaging().sendEachForMulticast(message);
      await dispatchRef.set(
        {
          status: "SENT",
          successCount: response.successCount,
          failureCount: response.failureCount,
          sentAt: FieldValue.serverTimestamp(),
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );

      logger.info("Dispatched FCM push notification", {
        notificationId,
        type,
        teamId: paramTeamId,
        recipientUid,
        successCount: response.successCount,
        failureCount: response.failureCount,
      });

      const invalidRefs = collectInvalidTokenRefs(uniqueTokenEntries, response.responses);
      if (invalidRefs.length > 0) {
        await Promise.allSettled(invalidRefs.map((ref) => ref.delete()));
        logger.info("Removed stale/invalid FCM device tokens", {
          recipientUid,
          removedCount: invalidRefs.length,
        });
      }
    } catch (err) {
      await dispatchRef.delete().catch(() => {});
      throw err;
    }
  }
);

/**
 * Secure Server-Side AI Task Evaluation using Gemini 2.5 Flash via Firebase Functions (v2 Callable).
 * Runs with server secret GEMINI_API_KEY. AI never auto-approves tasks; Admin review remains authoritative.
 */
exports.evaluateTaskSubmission = onCall(
  {
    database: DATABASE_ID,
    region: "us-central1",
    secrets: ["GEMINI_API_KEY"],
  },
  async (request) => {
    const { teamId, taskId, submissionId, uid } = validateEvaluationRequest(request.data, request.auth);
    const db = getFirestore(DATABASE_ID);

    // 1. Verify team membership
    const teamRef = db.collection("teams").doc(teamId);
    const teamSnap = await teamRef.get();
    if (!teamSnap.exists) {
      throw new HttpsError("not-found", "Workspace team not found.");
    }
    const teamData = teamSnap.data() || {};
    const memberUids = Array.isArray(teamData.memberUids) ? teamData.memberUids : [];
    const adminUids = Array.isArray(teamData.adminUids) ? teamData.adminUids : [teamData.adminUid];
    const isOwnerOrAdmin = adminUids.includes(uid) || teamData.adminUid === uid || teamData.ownerUid === uid;

    if (!memberUids.includes(uid)) {
      throw new HttpsError("permission-denied", "User is not a member of this workspace.");
    }

    // 2. Fetch Task and Submission
    const taskRef = teamRef.collection("tasks").doc(taskId);
    const subRef = taskRef.collection("submissions").doc(submissionId);
    const [taskSnap, subSnap] = await Promise.all([taskRef.get(), subRef.get()]);

    if (!taskSnap.exists || !subSnap.exists) {
      throw new HttpsError("not-found", "Task or work submission record not found.");
    }

    const task = taskSnap.data() || {};
    const submission = subSnap.data() || {};

    const assigneeUids = Array.isArray(task.assigneeUids) ? task.assigneeUids : [];
    if (!isOwnerOrAdmin && submission.memberUid !== uid && !assigneeUids.includes(uid)) {
      throw new HttpsError("permission-denied", "Unauthorized to trigger evaluation for this submission.");
    }

    const aiConfig = task.aiEvaluationConfig;
    if (!aiConfig || aiConfig.enabled !== true) {
      throw new HttpsError("failed-precondition", "AI evaluation is not enabled for this task.");
    }

    // 3. Fetch attachments for inspection
    const attSnap = await taskRef.collection("attachments").where("submissionId", "==", submissionId).get();
    const attachments = attSnap.docs.map((d) => d.data());

    // 4. Update status to RUNNING
    const evalRef = taskRef.collection("ai_evaluations").doc(submissionId);
    await evalRef.set(
      {
        teamId,
        taskId,
        submissionId,
        memberUid: submission.memberUid || uid,
        memberName: submission.memberName || "Member",
        assigneeUids: assigneeUids.length > 0 ? assigneeUids : [uid],
        status: "RUNNING",
        overallScore: 0,
        maxScore: Number(aiConfig.maxScore) > 0 ? Number(aiConfig.maxScore) : 100,
        summary: "Evaluating submission against AI criteria...",
        releasedToMember: false,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    await subRef.update({ aiEvaluationStatus: "RUNNING", aiEvaluationId: submissionId, updatedAt: FieldValue.serverTimestamp() });

    // 5. Check GEMINI_API_KEY secret
    const apiKey = process.env.GEMINI_API_KEY;
    if (!apiKey || !apiKey.trim()) {
      const errReason = "GEMINI_API_KEY secret is not configured on Firebase Functions.";
      logger.error(errReason, { teamId, taskId, submissionId });
      await evalRef.update({
        status: "FAILED",
        errorMessage: errReason,
        updatedAt: FieldValue.serverTimestamp(),
      });
      await subRef.update({ aiEvaluationStatus: "FAILED", updatedAt: FieldValue.serverTimestamp() });
      throw new HttpsError("failed-precondition", errReason);
    }

    try {
      const prompt = buildEvaluationPrompt(task, submission, attachments);
      const url = `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${apiKey.trim()}`;
      
      const payload = {
        contents: [{ role: "user", parts: [{ text: prompt }] }],
        generationConfig: {
          responseMimeType: "application/json",
          temperature: 0.2,
        },
      };

      const res = await fetch(url, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(payload),
      });

      if (!res.ok) {
        const txt = await res.text();
        throw new Error(`Gemini API HTTP ${res.status}: ${txt}`);
      }

      const json = await res.json();
      const candidateText = json?.candidates?.[0]?.content?.parts?.[0]?.text;
      if (!candidateText) {
        throw new Error("Empty response received from Gemini model.");
      }

      const parsed = JSON.parse(candidateText);
      const normalized = normalizeEvaluationResult(parsed, aiConfig.maxScore);

      const evaluationDoc = {
        teamId,
        taskId,
        submissionId,
        memberUid: submission.memberUid || uid,
        memberName: submission.memberName || "Member",
        assigneeUids: assigneeUids.length > 0 ? assigneeUids : [uid],
        status: "COMPLETED",
        ...normalized,
        inspectedAttachments: attachments.map((a) => a.fileName),
        skippedAttachments: [],
        adminDecision: "PENDING",
        adminOverrideScore: null,
        adminPublicComment: "",
        releasedToMember: false,
        reviewedByUid: null,
        reviewedByName: null,
        reviewedAtMillis: null,
        errorMessage: null,
        updatedAt: FieldValue.serverTimestamp(),
      };

      await evalRef.set(evaluationDoc, { merge: true });
      await subRef.update({
        aiEvaluationStatus: "COMPLETED",
        aiEvaluationId: submissionId,
        updatedAt: FieldValue.serverTimestamp(),
      });

      logger.info("Successfully evaluated task submission with Gemini", { teamId, taskId, submissionId, score: normalized.overallScore });
      return { success: true, evaluation: evaluationDoc };
    } catch (err) {
      const errMsg = err instanceof Error ? err.message : String(err);
      logger.error("AI Evaluation failed", { teamId, taskId, submissionId, error: errMsg });
      await evalRef.update({
        status: "FAILED",
        errorMessage: errMsg.slice(0, 500),
        updatedAt: FieldValue.serverTimestamp(),
      });
      await subRef.update({ aiEvaluationStatus: "FAILED", updatedAt: FieldValue.serverTimestamp() });
      throw new HttpsError("internal", `AI Evaluation failed: ${errMsg}`);
    }
  }
);

/**
 * Dashboard-Based Secure Admin Reminder Dispatcher.
 * Runs on-demand when an authorized Admin opens the dashboard or triggers a check.
 * Identifies pending scheduled tasks whose scheduledPublishAtMillis <= now and reminderSent != true,
 * and atomically dispatches a single TASK_REMINDER notification to the workspace Admin.
 */
exports.checkAndSendAdminReminders = onCall(
  {
    database: DATABASE_ID,
    region: "us-central1",
  },
  async (request) => {
    if (!request.auth || !request.auth.uid) {
      throw new HttpsError("unauthenticated", "User must be authenticated.");
    }

    const { teamId } = request.data || {};
    if (!teamId) {
      throw new HttpsError("invalid-argument", "Missing teamId parameter.");
    }

    const db = getFirestore(DATABASE_ID);
    const uid = request.auth.uid;

    const teamRef = db.collection("teams").doc(teamId);
    const teamSnap = await teamRef.get();
    if (!teamSnap.exists) {
      throw new HttpsError("not-found", "Workspace team not found.");
    }

    const teamData = teamSnap.data() || {};
    const adminUids = Array.isArray(teamData.adminUids) ? teamData.adminUids : [teamData.adminUid];
    const isOwnerOrAdmin = adminUids.includes(uid) || teamData.adminUid === uid || teamData.ownerUid === uid;

    if (!isOwnerOrAdmin) {
      throw new HttpsError("permission-denied", "Only workspace administrators can trigger admin reminders.");
    }

    const now = Date.now();
    const scheduledCol = teamRef.collection("scheduled_tasks");
    const snapshot = await scheduledCol
      .where("status", "==", "PENDING")
      .where("scheduledPublishAtMillis", "<=", now)
      .limit(20)
      .get();

    let remindedCount = 0;

    for (const docSnap of snapshot.docs) {
      const data = docSnap.data();
      if (data.reminderSent === true) continue;

      const scheduleId = docSnap.id;
      const lockRef = db.collection("_schedule_locks").doc(`${teamId}_remind_${scheduleId}`);

      const acquired = await db.runTransaction(async (tx) => {
        const lockSnap = await tx.get(lockRef);
        if (lockSnap.exists) return false;

        const freshSchedSnap = await tx.get(docSnap.ref);
        if (!freshSchedSnap.exists || freshSchedSnap.data().status !== "PENDING" || freshSchedSnap.data().reminderSent === true) {
          return false;
        }

        tx.set(lockRef, {
          teamId,
          scheduleId,
          status: "REMINDED",
          timestamp: FieldValue.serverTimestamp(),
        });

        tx.update(docSnap.ref, {
          reminderSent: true,
          updatedAt: FieldValue.serverTimestamp(),
        });

        const notifRef = teamRef.collection("notifications").doc();
        tx.set(notifRef, {
          teamId,
          recipientUid: uid,
          adminUid: teamData.adminUid,
          type: "TASK_REMINDER",
          title: `Scheduled Task Reminder: ${data.title}`,
          message: `Scheduled task "${data.title}" is due for publishing (Target: ${data.scheduledPublishDate} ${data.scheduledPublishTime}). Click Publish to assign to members.`,
          targetType: "SCHEDULED_TASK",
          targetId: scheduleId,
          read: false,
          actorName: "System Reminder",
          createdAt: FieldValue.serverTimestamp(),
          updatedAt: FieldValue.serverTimestamp(),
        });

        return true;
      });

      if (acquired) {
        remindedCount++;
      }
    }

    logger.info("Admin checked and received scheduled task reminders", { teamId, uid, remindedCount });
    return { success: true, remindedCount };
  }
);

/**
 * On-demand manual publish trigger for Workspace Admins.
 * Allows an Admin/Faculty to immediately publish a scheduled task without waiting for the next cron tick.
 */
exports.triggerScheduledTaskPublish = onCall(
  {
    database: DATABASE_ID,
    region: "us-central1",
  },
  async (request) => {
    if (!request.auth || !request.auth.uid) {
      throw new HttpsError("unauthenticated", "User must be authenticated.");
    }

    const { teamId, scheduleId } = request.data || {};
    if (!teamId || !scheduleId) {
      throw new HttpsError("invalid-argument", "Missing teamId or scheduleId parameter.");
    }

    const db = getFirestore(DATABASE_ID);
    const uid = request.auth.uid;

    const teamRef = db.collection("teams").doc(teamId);
    const teamSnap = await teamRef.get();
    if (!teamSnap.exists) {
      throw new HttpsError("not-found", "Workspace team not found.");
    }

    const teamData = teamSnap.data() || {};
    const adminUids = Array.isArray(teamData.adminUids) ? teamData.adminUids : [teamData.adminUid];
    const isOwnerOrAdmin = adminUids.includes(uid) || teamData.adminUid === uid || teamData.ownerUid === uid;

    if (!isOwnerOrAdmin) {
      throw new HttpsError("permission-denied", "Only workspace administrators can trigger scheduled task publication.");
    }

    try {
      const res = await publishSingleScheduledTask(db, teamId, scheduleId, Date.now());
      logger.info("Admin triggered scheduled task publication", { teamId, scheduleId, uid, res });
      return res;
    } catch (err) {
      const errMsg = err instanceof Error ? err.message : String(err);
      throw new HttpsError("internal", errMsg);
    }
  }
);

