const test = require("node:test");
const assert = require("node:assert");
const {
  PUSH_ELIGIBLE_TYPES,
  channelIdForType,
  buildWebPushLink,
  validateNotificationDispatch,
  deduplicateTokenDocs,
  buildFcmMulticastMessage,
  collectInvalidTokenRefs,
} = require("./notificationHelpers");

test("channelIdForType maps assignment, approval, and alert channels consistently", () => {
  assert.strictEqual(channelIdForType("TASK_ASSIGNED"), "teamflow_task_assignments");
  assert.strictEqual(channelIdForType("TASK_ASSIGNMENT_UPDATED"), "teamflow_task_assignments");
  assert.strictEqual(channelIdForType("SCHEDULED_TASK_PUBLISHED"), "teamflow_task_assignments");
  assert.strictEqual(channelIdForType("SUBMISSION_APPROVED"), "teamflow_task_approvals");
  assert.strictEqual(channelIdForType("SUBMISSION_RECEIVED"), "teamflow_task_approvals");
  assert.strictEqual(channelIdForType("SUBMISSION_REJECTED"), "teamflow_task_approvals");
  assert.strictEqual(channelIdForType("CHANGES_REQUESTED"), "teamflow_task_approvals");
  assert.strictEqual(channelIdForType("TASK_REJECTED"), "teamflow_task_approvals");
  assert.strictEqual(channelIdForType("ANNOUNCEMENT"), "teamflow_alerts");
  assert.ok(PUSH_ELIGIBLE_TYPES.has("TASK_REMINDER"));
  assert.ok(PUSH_ELIGIBLE_TYPES.has("SCHEDULED_TASK_PUBLISHED"));
  assert.ok(PUSH_ELIGIBLE_TYPES.has("TASK_CANCELLED"));
  assert.ok(PUSH_ELIGIBLE_TYPES.has("JOIN_REQUEST_REJECTED"));
  assert.ok(PUSH_ELIGIBLE_TYPES.has("DAILY_UPDATE_APPROVED"));
  assert.ok(PUSH_ELIGIBLE_TYPES.has("DAILY_UPDATE_REJECTED"));
  assert.ok(PUSH_ELIGIBLE_TYPES.has("DAILY_UPDATE_REVIEWED"));
  assert.ok(PUSH_ELIGIBLE_TYPES.has("LEADERBOARD_ADJUSTED"));
});

test("validateNotificationDispatch enforces workspace isolation and active assignee checks", () => {
  const baseTeam = {
    adminUid: "admin_1",
    memberUids: ["admin_1", "member_1"],
  };

  // Valid task assignment
  const ok = validateNotificationDispatch({
    paramTeamId: "team_1",
    notif: {
      teamId: "team_1",
      recipientUid: "member_1",
      type: "TASK_ASSIGNED",
      targetType: "TASK",
      targetId: "task_1",
    },
    teamData: baseTeam,
    memberData: { accountStatus: "ACTIVE" },
    taskData: { teamId: "team_1", assigneeUids: ["member_1"] },
    assignmentData: { assignmentStatus: "ASSIGNED" },
  });
  assert.strictEqual(ok.valid, true);

  // Cross-workspace teamId mismatch rejected
  const mismatch = validateNotificationDispatch({
    paramTeamId: "team_1",
    notif: {
      teamId: "team_2",
      recipientUid: "member_1",
      type: "TASK_ASSIGNED",
      targetType: "TASK",
      targetId: "task_1",
    },
    teamData: baseTeam,
    taskData: { teamId: "team_1", assigneeUids: ["member_1"] },
  });
  assert.strictEqual(mismatch.valid, false);

  // Outsider recipient rejected
  const outsider = validateNotificationDispatch({
    paramTeamId: "team_1",
    notif: {
      teamId: "team_1",
      recipientUid: "outsider_99",
      type: "TASK_ASSIGNED",
      targetType: "TASK",
      targetId: "task_1",
    },
    teamData: baseTeam,
    taskData: { teamId: "team_1", assigneeUids: ["outsider_99"] },
  });
  assert.strictEqual(outsider.valid, false);

  // Deactivated member rejected
  const deactivated = validateNotificationDispatch({
    paramTeamId: "team_1",
    notif: {
      teamId: "team_1",
      recipientUid: "member_1",
      type: "TASK_ASSIGNED",
      targetType: "TASK",
      targetId: "task_1",
    },
    teamData: baseTeam,
    memberData: { accountStatus: "DEACTIVATED" },
    taskData: { teamId: "team_1", assigneeUids: ["member_1"] },
  });
  assert.strictEqual(deactivated.valid, false);

  // Removed assignee rejected
  const removed = validateNotificationDispatch({
    paramTeamId: "team_1",
    notif: {
      teamId: "team_1",
      recipientUid: "member_1",
      type: "TASK_ASSIGNED",
      targetType: "TASK",
      targetId: "task_1",
    },
    teamData: baseTeam,
    memberData: { accountStatus: "ACTIVE" },
    taskData: { teamId: "team_1", assigneeUids: ["member_2"] },
  });
  assert.strictEqual(removed.valid, false);
});

test("deduplicateTokenDocs removes empty and duplicate tokens while keeping refs", () => {
  const mkDoc = (id, token) => ({
    ref: { id },
    get: (k) => (k === "token" ? token : undefined),
  });
  const unique = deduplicateTokenDocs([
    mkDoc("d1", "token_abcdef_123456"),
    mkDoc("d2", "token_abcdef_123456"),
    mkDoc("d3", "short"),
    mkDoc("d4", "token_uvwxyz_789012"),
  ]);
  assert.strictEqual(unique.length, 2);
  assert.deepStrictEqual(
    unique.map((u) => u.doc.ref.id),
    ["d1", "d4"]
  );
});

test("buildFcmMulticastMessage sets high-priority Android + WebPush payloads and deep link", () => {
  const expectedLink = buildWebPushLink({
    notificationId: "notif_1",
    teamId: "team_1",
    taskId: "task_42",
    type: "TASK_ASSIGNED",
    targetType: "TASK",
  });
  const msg = buildFcmMulticastMessage({
    tokens: ["token_abcdef_123456"],
    notificationId: "notif_1",
    teamId: "team_1",
    notif: {
      type: "TASK_ASSIGNED",
      title: "New Task Assigned: Audit FCM",
      message: "Due today at 6 PM",
      targetType: "TASK",
      targetId: "task_42",
      actorName: "Admin Lead",
    },
    nowMillis: 1700000000000,
  });

  assert.strictEqual(msg.notification.title, "New Task Assigned: Audit FCM");
  assert.strictEqual(msg.android.priority, "high");
  assert.strictEqual(msg.android.notification.channelId, "teamflow_task_assignments");
  assert.strictEqual(msg.android.notification.tag, "teamflow_notif_1");
  assert.strictEqual(msg.webpush.headers.Urgency, "high");
  assert.strictEqual(msg.webpush.notification.icon, "/assets/issac-ttm-logo-192.png");
  assert.strictEqual(msg.webpush.notification.tag, "teamflow_notif_1");
  assert.strictEqual(msg.webpush.fcmOptions.link, expectedLink);
  assert.strictEqual(msg.data.link, expectedLink);
  assert.strictEqual(msg.data.teamId, "team_1");
  assert.strictEqual(msg.data.workspaceId, "team_1");
  assert.strictEqual(msg.data.taskId, "task_42");
  assert.strictEqual(msg.data.type, "TASK_ASSIGNED");
  assert.strictEqual(msg.data.notificationType, "TASK_ASSIGNED");
  assert.strictEqual(msg.data.timestamp, "1700000000000");
});

test("collectInvalidTokenRefs deletes only unregistered or invalid token docs", () => {
  const entries = [
    { doc: { ref: "ref_valid" }, token: "tok1" },
    { doc: { ref: "ref_unreg" }, token: "tok2" },
    { doc: { ref: "ref_invalid" }, token: "tok3" },
    { doc: { ref: "ref_transient" }, token: "tok4" },
  ];
  const refs = collectInvalidTokenRefs(entries, [
    { success: true },
    { success: false, error: { code: "messaging/registration-token-not-registered" } },
    { success: false, error: { code: "messaging/invalid-registration-token" } },
    { success: false, error: { code: "messaging/internal-error" } },
  ]);
  assert.deepStrictEqual(refs, ["ref_unreg", "ref_invalid"]);
});
