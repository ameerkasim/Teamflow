const PUSH_ELIGIBLE_TYPES = new Set([
  "TASK_ASSIGNED",
  "TASK_UPDATED",
  "TASK_ASSIGNMENT_UPDATED",
  "TASK_DEADLINE_CHANGED",
  "TASK_DUE_REMINDER",
  "TASK_SUBMITTED",
  "SUBMISSION_RECEIVED",
  "SUBMISSION_APPROVED",
  "TASK_APPROVED",
  "CHANGES_REQUESTED",
  "SUBMISSION_REJECTED",
  "ANNOUNCEMENT_PUBLISHED",
  "ANNOUNCEMENT",
  "JOIN_REQUEST_SUBMITTED",
  "JOIN_REQUEST_APPROVED",
  "ROLE_UPDATED",
  "OWNERSHIP_TRANSFERRED",
  "POINTS_ADJUSTED",
  "FEEDBACK_ADDED",
]);

const INVALID_TOKEN_CODES = new Set([
  "messaging/registration-token-not-registered",
  "messaging/invalid-registration-token",
]);

function channelIdForType(type) {
  if (type === "TASK_ASSIGNED") return "teamflow_task_assignments";
  if (
    type === "SUBMISSION_APPROVED" ||
    type === "TASK_APPROVED" ||
    type === "SUBMISSION_RECEIVED" ||
    type === "TASK_SUBMITTED"
  ) {
    return "teamflow_task_approvals";
  }
  return "teamflow_alerts";
}

/**
 * Validates notification doc fields and workspace membership isolation rules.
 * Returns { valid: true } or { valid: false, reason: string }.
 */
function validateNotificationDispatch({
  paramTeamId,
  notif,
  teamData,
  memberData,
  taskData,
  assignmentData,
}) {
  const type = String(notif?.type || "").trim();
  if (!PUSH_ELIGIBLE_TYPES.has(type)) {
    return { valid: false, reason: `Unsupported notification type: ${type}` };
  }

  const expectedTeamId = String(paramTeamId || "").trim();
  const docTeamId = String(notif?.teamId || expectedTeamId).trim();
  const recipientUid = String(notif?.recipientUid || "").trim();

  if (!expectedTeamId || !recipientUid) {
    return { valid: false, reason: "Missing teamId or recipientUid" };
  }
  if (docTeamId !== expectedTeamId) {
    return { valid: false, reason: `teamId mismatch (${docTeamId} != ${expectedTeamId})` };
  }

  if (!teamData) {
    return { valid: false, reason: "Workspace team document not found" };
  }

  const memberUids = Array.isArray(teamData.memberUids) ? teamData.memberUids : [];
  const adminUids = Array.isArray(teamData.adminUids) ? teamData.adminUids : [];
  const isAdmin =
    teamData.adminUid === recipientUid ||
    teamData.ownerUid === recipientUid ||
    adminUids.includes(recipientUid);

  if (type === "JOIN_REQUEST_SUBMITTED") {
    if (!isAdmin) {
      return { valid: false, reason: "JOIN_REQUEST_SUBMITTED recipient is not workspace admin" };
    }
  } else if (!memberUids.includes(recipientUid) && !isAdmin) {
    return { valid: false, reason: "Recipient is not an active member of target workspace" };
  }

  if (memberData && String(memberData.accountStatus || "ACTIVE").toUpperCase() === "DEACTIVATED") {
    return { valid: false, reason: "Recipient account is deactivated in workspace" };
  }

  const targetType = String(notif?.targetType || "TASK").trim().toUpperCase();
  const taskId = String(notif?.targetId || "").trim();
  if (type === "TASK_ASSIGNED" && targetType === "TASK" && taskId) {
    if (!taskData) {
      return { valid: false, reason: "Assigned task document not found" };
    }
    if (String(taskData.teamId || expectedTeamId) !== expectedTeamId) {
      return { valid: false, reason: "Task belongs to another workspace" };
    }
    const assigneeUids = Array.isArray(taskData.assigneeUids) ? taskData.assigneeUids : [];
    const assignmentActive =
      !assignmentData || String(assignmentData.assignmentStatus || "ASSIGNED").toUpperCase() !== "REMOVED";
    if (!assigneeUids.includes(recipientUid) || !assignmentActive) {
      return { valid: false, reason: "Recipient is not an active assignee on task" };
    }
  }

  return { valid: true };
}

/**
 * Deduplicates FCM tokens while preserving reference pairs for invalid-token cleanup.
 */
function deduplicateTokenDocs(tokenDocs) {
  const seen = new Set();
  const uniqueDocs = [];
  for (const docItem of tokenDocs || []) {
    const rawToken = typeof docItem?.get === "function" ? docItem.get("token") : docItem?.token;
    const token = String(rawToken || "").trim();
    if (token.length < 10 || seen.has(token)) continue;
    seen.add(token);
    uniqueDocs.push({ doc: docItem, token });
  }
  return uniqueDocs;
}

/**
 * Builds the FCM multicast message payload compatible with Android foreground,
 * background, and killed-app system tray + Intent.extras deep-link extraction.
 */
function buildFcmMulticastMessage({ tokens, notificationId, teamId, notif, nowMillis = Date.now() }) {
  const type = String(notif?.type || "TASK_ASSIGNED").trim();
  const title = String(notif?.title || "TeamFlow Update");
  const body = String(notif?.message || "You have a new workspace update.");
  const targetType = String(notif?.targetType || "TASK");
  const taskId = String(notif?.targetId || "");
  const actorName = String(notif?.actorName || "TeamFlow");
  const channelId = channelIdForType(type);

  return {
    tokens,
    notification: {
      title,
      body,
    },
    data: {
      notificationId: String(notificationId || ""),
      teamId: String(teamId || ""),
      workspaceId: String(teamId || ""),
      taskId,
      targetId: taskId,
      type,
      notificationType: type,
      targetType,
      title,
      body,
      actorName,
      timestamp: String(nowMillis),
    },
    android: {
      priority: "high",
      notification: {
        channelId,
        tag: `teamflow_${notificationId}`,
        defaultSound: true,
      },
    },
  };
}

/**
 * Identifies document references whose FCM tokens returned permanent unregistered/invalid errors.
 */
function collectInvalidTokenRefs(uniqueTokenEntries, multicastResponses) {
  const refsToDelete = [];
  if (!Array.isArray(multicastResponses)) return refsToDelete;
  multicastResponses.forEach((res, idx) => {
    if (!res?.success && res?.error && INVALID_TOKEN_CODES.has(res.error.code)) {
      const entry = uniqueTokenEntries[idx];
      if (entry?.doc?.ref) {
        refsToDelete.push(entry.doc.ref);
      }
    }
  });
  return refsToDelete;
}

module.exports = {
  PUSH_ELIGIBLE_TYPES,
  INVALID_TOKEN_CODES,
  channelIdForType,
  validateNotificationDispatch,
  deduplicateTokenDocs,
  buildFcmMulticastMessage,
  collectInvalidTokenRefs,
};
