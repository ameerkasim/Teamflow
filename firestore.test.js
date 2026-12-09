const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_user_01";
const MEMBER_A_UID = "member_alice_02";
const MEMBER_B_UID = "member_bob_03";
const OUTSIDER_UID = "outsider_eve_04";
const TEAM_ID = "team_alpha_01";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

async function seedTeamAndMembers() {
  const now = pastDate(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("teams").doc(TEAM_ID).set({
      name: "Core Product Team",
      description: "Mobile and platform squad",
      timezone: "Asia/Kolkata",
      adminUid: ADMIN_UID,
      adminEmail: "admin@teamflow.app",
      memberUids: [ADMIN_UID, MEMBER_A_UID, MEMBER_B_UID],
      memberEmails: ["admin@teamflow.app", "alice@teamflow.app", "bob@teamflow.app"],
      weeklyTargetHours: 40,
      allowSelfRevision: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("teams").doc(TEAM_ID).collection("members").doc(ADMIN_UID).set({
      teamId: TEAM_ID,
      uid: ADMIN_UID,
      adminUid: ADMIN_UID,
      email: "admin@teamflow.app",
      displayName: "Admin Lead",
      role: "ADMIN",
      accountStatus: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("teams").doc(TEAM_ID).collection("members").doc(MEMBER_A_UID).set({
      teamId: TEAM_ID,
      uid: MEMBER_A_UID,
      adminUid: ADMIN_UID,
      email: "alice@teamflow.app",
      displayName: "Alice",
      role: "MEMBER",
      accountStatus: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("teams").doc(TEAM_ID).collection("members").doc(MEMBER_B_UID).set({
      teamId: TEAM_ID,
      uid: MEMBER_B_UID,
      adminUid: ADMIN_UID,
      email: "bob@teamflow.app",
      displayName: "Bob",
      role: "MEMBER",
      accountStatus: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    });
  });
}

test("Unauthenticated requests are denied across all collections", async () => {
  await seedTeamAndMembers();
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ADMIN_UID).get());
  await assertFails(unauth.collection("teams").where("memberUids", "array-contains", ADMIN_UID).get());
  await assertFails(unauth.collection("teams").doc(TEAM_ID).collection("tasks").get());
});

test("User profiles: owner read/write succeeds, cross-user read/write fails, @DocumentId id rejected", async () => {
  const alice = testEnv.authenticatedContext(MEMBER_A_UID, {
    email: "alice@teamflow.app",
    email_verified: true,
  }).firestore();
  const bob = testEnv.authenticatedContext(MEMBER_B_UID, {
    email: "bob@teamflow.app",
    email_verified: true,
  }).firestore();

  const ts = pastDate(3000);
  await assertSucceeds(
    alice.collection("users").doc(MEMBER_A_UID).set({
      userId: MEMBER_A_UID,
      displayName: "Alice Sharma",
      email: "alice@teamflow.app",
      timezone: "Asia/Kolkata",
      notificationsEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject ghost field / @DocumentId id
  await assertFails(
    bob.collection("users").doc(MEMBER_B_UID).set({
      id: MEMBER_B_UID,
      userId: MEMBER_B_UID,
      displayName: "Bob",
      email: "bob@teamflow.app",
      timezone: "Asia/Kolkata",
      notificationsEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user PII read denied
  await assertFails(bob.collection("users").doc(MEMBER_A_UID).get());
});

test("Teams and invitations: verified email only, no self-admin escalation", async () => {
  const admin = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin@teamflow.app",
    email_verified: true,
  }).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).set({
      name: "TeamFlow Core",
      timezone: "Asia/Kolkata",
      adminUid: ADMIN_UID,
      adminEmail: "admin@teamflow.app",
      memberUids: [ADMIN_UID],
      memberEmails: ["admin@teamflow.app"],
      weeklyTargetHours: 40,
      allowSelfRevision: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Unverified email spoof cannot list or join via memberEmails
  const spoofAlice = testEnv.authenticatedContext(MEMBER_A_UID, {
    email: "alice@teamflow.app",
    email_verified: false,
  }).firestore();
  await assertFails(
    spoofAlice.collection("teams").where("memberEmails", "array-contains", "alice@teamflow.app").get()
  );

  // Admin invites Alice as MEMBER
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).update({
      memberEmails: ["admin@teamflow.app", "alice@teamflow.app"],
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("invitations").doc("inv_1").set({
      teamId: TEAM_ID,
      teamName: "TeamFlow Core",
      email: "alice@teamflow.app",
      invitedName: "Alice",
      role: "MEMBER",
      status: "PENDING",
      adminUid: ADMIN_UID,
      invitedByName: "Admin Lead",
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );

  // Verified Alice can join team and create her MEMBER doc, but NEVER ADMIN role
  const verifiedAlice = testEnv.authenticatedContext(MEMBER_A_UID, {
    email: "alice@teamflow.app",
    email_verified: true,
  }).firestore();
  await assertSucceeds(
    verifiedAlice.collection("teams").doc(TEAM_ID).update({
      memberUids: [ADMIN_UID, MEMBER_A_UID],
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    verifiedAlice.collection("teams").doc(TEAM_ID).collection("members").doc(MEMBER_A_UID).set({
      teamId: TEAM_ID,
      uid: MEMBER_A_UID,
      adminUid: ADMIN_UID,
      email: "alice@teamflow.app",
      displayName: "Alice",
      role: "ADMIN",
      accountStatus: "ACTIVE",
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    verifiedAlice.collection("teams").doc(TEAM_ID).collection("members").doc(MEMBER_A_UID).set({
      teamId: TEAM_ID,
      uid: MEMBER_A_UID,
      adminUid: ADMIN_UID,
      email: "alice@teamflow.app",
      displayName: "Alice",
      role: "MEMBER",
      accountStatus: "ACTIVE",
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
});

test("Tasks & Submissions: strict member isolation, no self-approval, immutable terminal state", async () => {
  await seedTeamAndMembers();
  const admin = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin@teamflow.app",
    email_verified: true,
  }).firestore();
  const alice = testEnv.authenticatedContext(MEMBER_A_UID, {
    email: "alice@teamflow.app",
    email_verified: true,
  }).firestore();
  const bob = testEnv.authenticatedContext(MEMBER_B_UID, {
    email: "bob@teamflow.app",
    email_verified: true,
  }).firestore();

  const taskRef = admin.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_1");
  const ts = pastDate(4000);

  // Member cannot create tasks
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_hack").set({
      teamId: TEAM_ID,
      adminUid: ADMIN_UID,
      title: "Unauthorized Task",
      category: "Engineering",
      priority: "HIGH",
      status: "ASSIGNED",
      assigneeUids: [MEMBER_A_UID],
      assigneeNames: ["Alice"],
      createdByUid: MEMBER_A_UID,
      createdByName: "Alice",
      startDate: "2026-11-25",
      dueDate: "2026-11-28",
      dueTime: "18:00",
      estimatedHours: 4,
      loggedHours: 0,
      progressPercent: 0,
      archived: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin creates task for Alice
  await assertSucceeds(
    taskRef.set({
      teamId: TEAM_ID,
      adminUid: ADMIN_UID,
      title: "Build Auth Module",
      description: "Implement Google Sign-In",
      category: "Engineering",
      priority: "HIGH",
      status: "ASSIGNED",
      assigneeUids: [MEMBER_A_UID],
      assigneeNames: ["Alice"],
      createdByUid: ADMIN_UID,
      createdByName: "Admin Lead",
      startDate: "2026-11-25",
      dueDate: "2026-11-28",
      dueTime: "18:00",
      estimatedHours: 6,
      loggedHours: 0,
      progressPercent: 0,
      archived: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob cannot read Alice's private task or list all tasks
  await assertFails(bob.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_1").get());
  await assertFails(bob.collection("teams").doc(TEAM_ID).collection("tasks").get());

  // Aligned queries succeed
  await assertSucceeds(
    alice.collection("teams").doc(TEAM_ID).collection("tasks").where("assigneeUids", "array-contains", MEMBER_A_UID).get()
  );
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("tasks").where("adminUid", "==", ADMIN_UID).get()
  );

  // Alice starts task & submits work, CANNOT self-approve
  await assertSucceeds(
    alice.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_1").update({
      status: "IN_PROGRESS",
      progressPercent: 50,
      loggedHours: 3,
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_1").update({
      status: "APPROVED",
      progressPercent: 100,
      updatedAt: pastDate(1500),
    })
  );

  await assertSucceeds(
    alice.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_1").collection("submissions").doc("sub_1").set({
      teamId: TEAM_ID,
      taskId: "task_1",
      adminUid: ADMIN_UID,
      memberUid: MEMBER_A_UID,
      memberName: "Alice",
      assigneeUids: [MEMBER_A_UID],
      revisionNumber: 1,
      workCompleted: "Auth flow complete",
      progressPercent: 100,
      hoursSpent: 6,
      reviewStatus: "PENDING",
      createdAt: pastDate(1200),
      updatedAt: pastDate(1200),
    })
  );

  // Alice cannot approve her own submission
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_1").collection("submissions").doc("sub_1").update({
      reviewStatus: "APPROVED",
      updatedAt: pastDate(1000),
    })
  );

  // Admin approves submission & task; immutable terminal state blocks Alice edits afterward
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_1").collection("submissions").doc("sub_1").update({
      reviewStatus: "APPROVED",
      reviewFeedback: "Clean work",
      reviewedByUid: ADMIN_UID,
      reviewedByName: "Admin Lead",
      reviewedAt: pastDate(900),
      updatedAt: pastDate(900),
    })
  );
  await assertSucceeds(
    taskRef.update({
      status: "APPROVED",
      progressPercent: 100,
      latestFeedback: "Clean work",
      approvedAt: pastDate(800),
      approvedByUid: ADMIN_UID,
      approvedByName: "Admin Lead",
      updatedAt: pastDate(800),
    })
  );

  // Alice cannot reopen an approved task
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_1").update({
      status: "IN_PROGRESS",
      updatedAt: pastDate(500),
    })
  );
});

test("Daily updates, announcements, notifications, and immutable audit logs", async () => {
  await seedTeamAndMembers();
  const admin = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin@teamflow.app",
    email_verified: true,
  }).firestore();
  const alice = testEnv.authenticatedContext(MEMBER_A_UID, {
    email: "alice@teamflow.app",
    email_verified: true,
  }).firestore();
  const bob = testEnv.authenticatedContext(MEMBER_B_UID, {
    email: "bob@teamflow.app",
    email_verified: true,
  }).firestore();

  // Daily update: Alice creates, Bob cannot read
  await assertSucceeds(
    alice.collection("teams").doc(TEAM_ID).collection("daily_updates").doc("upd_1").set({
      teamId: TEAM_ID,
      adminUid: ADMIN_UID,
      memberUid: MEMBER_A_UID,
      memberName: "Alice",
      date: "2026-11-25",
      completedToday: "Finished Firestore rules",
      hoursWorked: 7.5,
      revisionCount: 1,
      createdAt: pastDate(3000),
      updatedAt: pastDate(3000),
    })
  );
  await assertFails(bob.collection("teams").doc(TEAM_ID).collection("daily_updates").doc("upd_1").get());
  await assertSucceeds(admin.collection("teams").doc(TEAM_ID).collection("daily_updates").where("adminUid", "==", ADMIN_UID).get());

  // Announcement: Admin publishes, Member marks as read, Member cannot edit title
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("announcements").doc("ann_1").set({
      teamId: TEAM_ID,
      adminUid: ADMIN_UID,
      title: "Sprint Review Friday",
      content: "Please submit all pending tasks by 5 PM IST.",
      authorUid: ADMIN_UID,
      authorName: "Admin Lead",
      priority: "IMPORTANT",
      pinned: true,
      readByUids: [ADMIN_UID],
      memberUids: [ADMIN_UID, MEMBER_A_UID, MEMBER_B_UID],
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    alice.collection("teams").doc(TEAM_ID).collection("announcements").doc("ann_1").update({
      readByUids: [ADMIN_UID, MEMBER_A_UID],
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("announcements").doc("ann_1").update({
      title: "Hijacked",
      updatedAt: pastDate(900),
    })
  );

  // Activity log: immutable after create
  await assertSucceeds(
    alice.collection("teams").doc(TEAM_ID).collection("activity_logs").doc("log_1").set({
      teamId: TEAM_ID,
      adminUid: ADMIN_UID,
      actorUid: MEMBER_A_UID,
      actorName: "Alice",
      actorRole: "MEMBER",
      action: "TASK_SUBMITTED",
      targetType: "TASK",
      targetId: "task_1",
      targetTitle: "Build Auth Module",
      details: "Submitted revision 1",
      createdAt: pastDate(1000),
    })
  );
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("activity_logs").doc("log_1").update({
      details: "Tampered",
    })
  );
  await assertFails(
    admin.collection("teams").doc(TEAM_ID).collection("activity_logs").doc("log_1").delete()
  );
});

test("Reports: Admin can create and delete single report while preserving others; Members denied", async () => {
  await seedTeamAndMembers();
  const admin = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin@teamflow.app",
    email_verified: true,
  }).firestore();
  const alice = testEnv.authenticatedContext(MEMBER_A_UID, {
    email: "alice@teamflow.app",
    email_verified: true,
  }).firestore();
  const reportsCol = admin.collection("teams").doc(TEAM_ID).collection("reports");
  const ts = pastDate(3000);

  await assertSucceeds(
    reportsCol.doc("rep_1").set({
      teamId: TEAM_ID,
      adminUid: ADMIN_UID,
      title: "Weekly Sprint Report",
      reportType: "WEEKLY_TEAM",
      dateRangeLabel: "Last 7 Days",
      taskCount: 5,
      approvedCount: 3,
      dailyUpdatesCount: 8,
      totalHours: 32.5,
      fileName: "weekly_report.pdf",
      generatedByUid: ADMIN_UID,
      generatedByName: "Admin Lead",
      createdAt: ts,
    })
  );
  await assertSucceeds(
    reportsCol.doc("rep_2").set({
      teamId: TEAM_ID,
      adminUid: ADMIN_UID,
      title: "Daily Team Report",
      reportType: "DAILY_TEAM",
      dateRangeLabel: "Today",
      taskCount: 2,
      approvedCount: 1,
      dailyUpdatesCount: 3,
      totalHours: 12.0,
      fileName: "daily_report.pdf",
      generatedByUid: ADMIN_UID,
      generatedByName: "Admin Lead",
      createdAt: ts,
    })
  );

  // Member cannot create, read, or delete reports
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("reports").doc("rep_1").get()
  );
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("reports").doc("rep_1").delete()
  );

  // Admin deletes only rep_1; rep_2 remains intact
  await assertSucceeds(reportsCol.doc("rep_1").delete());
  const rep2Snap = await assertSucceeds(reportsCol.doc("rep_2").get());
  if (!rep2Snap.exists) {
    throw new Error("Expected rep_2 to be preserved after deleting rep_1");
  }
});

test("TaskAssignments & Member Deletion: independent per-assignee state, no member point tampering", async () => {
  await seedTeamAndMembers();
  const admin = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin@teamflow.app",
    email_verified: true,
  }).firestore();
  const alice = testEnv.authenticatedContext(MEMBER_A_UID, {
    email: "alice@teamflow.app",
    email_verified: true,
  }).firestore();
  const bob = testEnv.authenticatedContext(MEMBER_B_UID, {
    email: "bob@teamflow.app",
    email_verified: true,
  }).firestore();
  const ts = pastDate(5000);
  const assignedAt = Date.now() - 3_600_000 * 6;
  const deadlineAt = assignedAt + 3_600_000 * 24;

  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_multi").set({
      teamId: TEAM_ID,
      adminUid: ADMIN_UID,
      title: "Multi-Member Release Prep",
      category: "Release",
      priority: "HIGH",
      status: "ASSIGNED",
      assigneeUids: [MEMBER_A_UID, MEMBER_B_UID],
      assigneeNames: ["Alice", "Bob"],
      createdByUid: ADMIN_UID,
      createdByName: "Admin Lead",
      startDate: "2026-11-25",
      dueDate: "2026-11-26",
      dueTime: "18:00",
      estimatedHours: 8,
      loggedHours: 0,
      progressPercent: 0,
      assignedAtMillis: assignedAt,
      deadlineAtMillis: deadlineAt,
      maxPoints: 12.0,
      archived: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  const aliceAssignRef = admin.collection("teams").doc(TEAM_ID).collection("task_assignments").doc(`task_multi_${MEMBER_A_UID}`);
  const bobAssignRef = admin.collection("teams").doc(TEAM_ID).collection("task_assignments").doc(`task_multi_${MEMBER_B_UID}`);

  await assertSucceeds(
    aliceAssignRef.set({
      teamId: TEAM_ID,
      taskId: "task_multi",
      taskTitle: "Multi-Member Release Prep",
      adminUid: ADMIN_UID,
      memberUid: MEMBER_A_UID,
      memberName: "Alice",
      assignmentStatus: "ASSIGNED",
      workStatus: "NOT_STARTED",
      progressPercent: 0,
      loggedHours: 0,
      submissionStatus: "NOT_SUBMITTED",
      submissionCount: 0,
      assignedAtMillis: assignedAt,
      deadlineAtMillis: deadlineAt,
      maxPoints: 12.0,
      autoPoints: 0.0,
      finalPoints: 0.0,
      approvalStatus: "NOT_SUBMITTED",
      proofStatus: "NONE",
      proofCount: 0,
      seen: false,
      seenAtMillis: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobAssignRef.set({
      teamId: TEAM_ID,
      taskId: "task_multi",
      taskTitle: "Multi-Member Release Prep",
      adminUid: ADMIN_UID,
      memberUid: MEMBER_B_UID,
      memberName: "Bob",
      assignmentStatus: "ASSIGNED",
      workStatus: "NOT_STARTED",
      progressPercent: 0,
      loggedHours: 0,
      submissionStatus: "NOT_SUBMITTED",
      submissionCount: 0,
      assignedAtMillis: assignedAt,
      deadlineAtMillis: deadlineAt,
      maxPoints: 12.0,
      autoPoints: 0.0,
      finalPoints: 0.0,
      approvalStatus: "NOT_SUBMITTED",
      proofStatus: "NONE",
      proofCount: 0,
      seen: false,
      seenAtMillis: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice can mark ONLY her own assignment Seen once; Bob cannot read or mark Alice's assignment Seen
  await assertFails(
    bob.collection("teams").doc(TEAM_ID).collection("task_assignments").doc(`task_multi_${MEMBER_A_UID}`).get()
  );
  await assertFails(
    bob.collection("teams").doc(TEAM_ID).collection("task_assignments").doc(`task_multi_${MEMBER_A_UID}`).update({
      seen: true,
      seenAtMillis: Date.now(),
      updatedAt: pastDate(1800),
    })
  );
  const aliceSeenAtMillis = assignedAt + 60_000;
  await assertSucceeds(
    alice.collection("teams").doc(TEAM_ID).collection("task_assignments").doc(`task_multi_${MEMBER_A_UID}`).update({
      seen: true,
      seenAt: pastDate(1800),
      seenAtMillis: aliceSeenAtMillis,
      updatedAt: pastDate(1800),
    })
  );
  // Original seenAtMillis cannot be overwritten later by the member
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("task_assignments").doc(`task_multi_${MEMBER_A_UID}`).update({
      seen: true,
      seenAtMillis: aliceSeenAtMillis + 90_000,
      updatedAt: pastDate(1700),
    })
  );
  // Admin can read team-wide task_assignments including Alice (Seen) and Bob (Not Seen)
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("task_assignments").get()
  );

  // Alice can submit her own assignment while preserving original seenAtMillis, and cannot tamper with finalPoints / APPROVED status or erase seen
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("task_assignments").doc(`task_multi_${MEMBER_A_UID}`).update({
      seen: false,
      seenAtMillis: 0,
      workStatus: "SUBMITTED",
      updatedAt: pastDate(1550),
    })
  );
  await assertSucceeds(
    alice.collection("teams").doc(TEAM_ID).collection("task_assignments").doc(`task_multi_${MEMBER_A_UID}`).update({
      workStatus: "SUBMITTED",
      progressPercent: 100,
      loggedHours: 4,
      submissionStatus: "SUBMITTED",
      submissionCount: 1,
      firstSubmittedAtMillis: assignedAt + 3_600_000 * 4,
      lastSubmittedAtMillis: assignedAt + 3_600_000 * 4,
      timeTakenMillis: 3_600_000 * 4,
      autoPoints: 10.0,
      approvalStatus: "PENDING",
      updatedAt: pastDate(1500),
    })
  );
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("task_assignments").doc(`task_multi_${MEMBER_A_UID}`).update({
      finalPoints: 99.0,
      approvalStatus: "APPROVED",
      updatedAt: pastDate(1000),
    })
  );
  // Admin approves Alice's assignment cleanly
  await assertSucceeds(
    aliceAssignRef.update({
      workStatus: "APPROVED",
      approvalStatus: "APPROVED",
      finalPoints: 10.0,
      latestFeedback: "Great delivery",
      reviewedByUid: ADMIN_UID,
      reviewedByName: "Admin Lead",
      reviewedAtMillis: Date.now(),
      updatedAt: pastDate(800),
    })
  );

  // Admin can permanently delete Bob's unapproved member record and assignment, while Alice cannot delete anyone
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("members").doc(MEMBER_B_UID).delete()
  );
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("members").doc(MEMBER_B_UID).delete()
  );
  await assertSucceeds(bobAssignRef.delete());
});

test("PointTransactions & PointAdjustments: Admin-only writes, immutable adjustments, team-visible leaderboard", async () => {
  await seedTeamAndMembers();
  const admin = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin@teamflow.app",
    email_verified: true,
  }).firestore();
  const alice = testEnv.authenticatedContext(MEMBER_A_UID, {
    email: "alice@teamflow.app",
    email_verified: true,
  }).firestore();
  const outsider = testEnv.authenticatedContext(OUTSIDER_UID, {
    email: "eve@outsider.app",
    email_verified: true,
  }).firestore();

  const ts = pastDate(3000);
  const assignedAt = Date.now() - 3_600_000 * 10;
  const deadlineAt = assignedAt + 3_600_000 * 24;
  const submittedAt = assignedAt + 3_600_000 * 6;
  const txRef = admin.collection("teams").doc(TEAM_ID).collection("point_transactions").doc(`task_1_${MEMBER_A_UID}`);

  // Member cannot create point transaction or edit their totalFinalizedPoints
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("members").doc(MEMBER_A_UID).update({
      totalFinalizedPoints: 500,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("point_transactions").doc(`task_1_${MEMBER_A_UID}`).set({
      teamId: TEAM_ID,
      taskId: "task_1",
      taskTitle: "Auth",
      adminUid: ADMIN_UID,
      memberUid: MEMBER_A_UID,
      memberName: "Alice",
      memberUids: [ADMIN_UID, MEMBER_A_UID, MEMBER_B_UID],
      autoPoints: 9.0,
      finalPoints: 9.0,
      assignedAtMillis: assignedAt,
      deadlineAtMillis: deadlineAt,
      firstSubmittedAtMillis: submittedAt,
      awardedAtMillis: submittedAt,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin creates deterministic point transaction
  await assertSucceeds(
    txRef.set({
      teamId: TEAM_ID,
      taskId: "task_1",
      taskTitle: "Auth",
      adminUid: ADMIN_UID,
      memberUid: MEMBER_A_UID,
      memberName: "Alice",
      memberUids: [ADMIN_UID, MEMBER_A_UID, MEMBER_B_UID],
      autoPoints: 9.0,
      finalPoints: 9.0,
      assignedAtMillis: assignedAt,
      deadlineAtMillis: deadlineAt,
      firstSubmittedAtMillis: submittedAt,
      awardedAtMillis: submittedAt,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Team members can query leaderboard; outsider is denied
  await assertSucceeds(
    alice.collection("teams").doc(TEAM_ID).collection("point_transactions").where("memberUids", "array-contains", MEMBER_A_UID).get()
  );
  await assertFails(
    outsider.collection("teams").doc(TEAM_ID).collection("point_transactions").doc(`task_1_${MEMBER_A_UID}`).get()
  );

  // Admin manual adjustment creates immutable audit record & updates transaction; update/delete on audit fails
  const adjRef = admin.collection("teams").doc(TEAM_ID).collection("point_adjustments").doc("adj_1");
  await assertSucceeds(
    adjRef.set({
      teamId: TEAM_ID,
      taskId: "task_1",
      taskTitle: "Auth",
      memberUid: MEMBER_A_UID,
      memberName: "Alice",
      adminUid: ADMIN_UID,
      previousPoints: 9.0,
      originalAutoPoints: 9.0,
      adjustedPoints: 11.5,
      finalPoints: 11.5,
      reason: "Exceptional edge-case security tests included",
      adjustedByUid: ADMIN_UID,
      adjustedByName: "Admin Lead",
      createdAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    txRef.update({
      manualAdjustedPoints: 11.5,
      finalPoints: 11.5,
      adjustmentReason: "Exceptional edge-case security tests included",
      adjustedByUid: ADMIN_UID,
      adjustedByName: "Admin Lead",
      updatedAt: pastDate(900),
    })
  );
  await assertFails(adjRef.update({ adjustedPoints: 50 }));
  await assertFails(adjRef.delete());
});

test("InviteLinks: opaque SHA-256 lookup blocks listing, enforces verified email match, expiry, and single-use accept", async () => {
  await seedTeamAndMembers();
  const owner = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin@teamflow.app",
    email_verified: true,
  }).firestore();
  const outsider = testEnv.authenticatedContext(OUTSIDER_UID, {
    email: "eve@teamflow.app",
    email_verified: true,
  }).firestore();
  const bob = testEnv.authenticatedContext(MEMBER_B_UID, {
    email: "bob@teamflow.app",
    email_verified: true,
  }).firestore();

  const tokenHash = "a".repeat(64);
  const expiredHash = "b".repeat(64);
  const futureExpiry = Date.now() + 86_400_000 * 7;
  const ts = pastDate(3000);

  // Owner prepares team pendingAdminEmails + memberEmails and creates an ADMIN invite link for Eve
  await assertSucceeds(
    owner.collection("teams").doc(TEAM_ID).update({
      ownerUid: ADMIN_UID,
      ownerEmail: "admin@teamflow.app",
      adminUids: [ADMIN_UID],
      memberEmails: ["admin@teamflow.app", "alice@teamflow.app", "bob@teamflow.app", "eve@teamflow.app"],
      pendingAdminEmails: ["eve@teamflow.app"],
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    owner.collection("teams").doc(TEAM_ID).collection("invitations").doc("inv_eve").set({
      teamId: TEAM_ID,
      teamName: "Core Product Team",
      email: "eve@teamflow.app",
      invitedName: "Eve",
      role: "ADMIN",
      status: "PENDING",
      adminUid: ADMIN_UID,
      invitedByUid: ADMIN_UID,
      invitedByName: "Admin Lead",
      tokenHash,
      inviteLink: "teamflow://invite?token=rawtoken123",
      expiresAtMillis: futureExpiry,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    owner.collection("invite_links").doc(tokenHash).set({
      tokenHash,
      teamId: TEAM_ID,
      invitationId: "inv_eve",
      teamName: "Core Product Team",
      invitedEmail: "eve@teamflow.app",
      invitedName: "Eve",
      role: "ADMIN",
      status: "PENDING",
      expiresAtMillis: futureExpiry,
      adminUid: ADMIN_UID,
      invitedByUid: ADMIN_UID,
      invitedByName: "Admin Lead",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Enumeration (list) of invite_links is strictly denied for everyone
  await assertFails(owner.collection("invite_links").get());
  await assertFails(outsider.collection("invite_links").get());

  // Wrong user (Bob) can get by exact hash but CANNOT accept or decline Eve's invite link
  await assertSucceeds(bob.collection("invite_links").doc(tokenHash).get());
  await assertFails(
    bob.collection("invite_links").doc(tokenHash).update({
      status: "ACCEPTED",
      acceptedByUid: MEMBER_B_UID,
      acceptedAtMillis: Date.now(),
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    bob.collection("invite_links").doc(tokenHash).update({
      status: "DECLINED",
      updatedAt: pastDate(1000),
    })
  );

  // Expired link cannot be accepted even by matching email
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("invite_links").doc(expiredHash).set({
      tokenHash: expiredHash,
      teamId: TEAM_ID,
      invitationId: "inv_eve",
      teamName: "Core Product Team",
      invitedEmail: "eve@teamflow.app",
      invitedName: "Eve",
      role: "MEMBER",
      status: "PENDING",
      expiresAtMillis: Date.now() - 60_000,
      adminUid: ADMIN_UID,
      invitedByUid: ADMIN_UID,
      invitedByName: "Admin Lead",
      createdAt: ts,
      updatedAt: ts,
    });
  });
  await assertFails(
    outsider.collection("invite_links").doc(expiredHash).update({
      status: "ACCEPTED",
      acceptedByUid: OUTSIDER_UID,
      acceptedAtMillis: Date.now(),
      updatedAt: pastDate(1000),
    })
  );

  // Matching verified Eve can accept token, join team with ADMIN promotion, create ADMIN member doc, and update invitation
  await assertSucceeds(
    outsider.collection("teams").doc(TEAM_ID).update({
      memberUids: [ADMIN_UID, MEMBER_A_UID, MEMBER_B_UID, OUTSIDER_UID],
      adminUids: [ADMIN_UID, OUTSIDER_UID],
      pendingAdminEmails: [],
      updatedAt: pastDate(900),
    })
  );
  await assertSucceeds(
    outsider.collection("teams").doc(TEAM_ID).collection("members").doc(OUTSIDER_UID).set({
      teamId: TEAM_ID,
      uid: OUTSIDER_UID,
      adminUid: ADMIN_UID,
      email: "eve@teamflow.app",
      displayName: "Eve",
      role: "ADMIN",
      accountStatus: "ACTIVE",
      createdAt: pastDate(900),
      updatedAt: pastDate(900),
    })
  );
  await assertSucceeds(
    outsider.collection("teams").doc(TEAM_ID).collection("invitations").doc("inv_eve").update({
      status: "ACCEPTED",
      acceptedByUid: OUTSIDER_UID,
      acceptedAtMillis: Date.now(),
      updatedAt: pastDate(900),
    })
  );
  await assertSucceeds(
    outsider.collection("invite_links").doc(tokenHash).update({
      status: "ACCEPTED",
      acceptedByUid: OUTSIDER_UID,
      acceptedAtMillis: Date.now(),
      updatedAt: pastDate(900),
    })
  );

  // Re-accepting an already ACCEPTED link is rejected
  await assertFails(
    outsider.collection("invite_links").doc(tokenHash).update({
      status: "ACCEPTED",
      acceptedByUid: OUTSIDER_UID,
      acceptedAtMillis: Date.now(),
      updatedAt: pastDate(500),
    })
  );
});

test("RBAC: Co-Admin vs Owner powers, ownership transfer, member directory read, and invitation history delete", async () => {
  await seedTeamAndMembers();
  const owner = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin@teamflow.app",
    email_verified: true,
  }).firestore();
  const alice = testEnv.authenticatedContext(MEMBER_A_UID, {
    email: "alice@teamflow.app",
    email_verified: true,
  }).firestore();
  const bob = testEnv.authenticatedContext(MEMBER_B_UID, {
    email: "bob@teamflow.app",
    email_verified: true,
  }).firestore();

  const ts = pastDate(4000);

  // Regular workspace member (Bob) can read team members directory
  await assertSucceeds(
    bob.collection("teams").doc(TEAM_ID).collection("members").get()
  );

  // Co-admin promotion: Owner promotes Alice to ADMIN
  await assertSucceeds(
    owner.collection("teams").doc(TEAM_ID).update({
      ownerUid: ADMIN_UID,
      ownerEmail: "admin@teamflow.app",
      adminUids: [ADMIN_UID, MEMBER_A_UID],
      updatedAt: pastDate(3000),
    })
  );
  await assertSucceeds(
    owner.collection("teams").doc(TEAM_ID).collection("members").doc(MEMBER_A_UID).update({
      role: "ADMIN",
      updatedAt: pastDate(3000),
    })
  );

  // Co-Admin Alice can create a task and create a MEMBER invitation
  await assertSucceeds(
    alice.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_coadmin").set({
      teamId: TEAM_ID,
      adminUid: ADMIN_UID,
      title: "Co-Admin Task",
      category: "Ops",
      priority: "MEDIUM",
      status: "ASSIGNED",
      assigneeUids: [MEMBER_B_UID],
      assigneeNames: ["Bob"],
      createdByUid: MEMBER_A_UID,
      createdByName: "Alice",
      startDate: "2026-11-26",
      dueDate: "2026-11-29",
      dueTime: "18:00",
      estimatedHours: 3,
      loggedHours: 0,
      progressPercent: 0,
      archived: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    alice.collection("teams").doc(TEAM_ID).collection("invitations").doc("inv_coadmin").set({
      teamId: TEAM_ID,
      teamName: "Core Product Team",
      email: "newmember@teamflow.app",
      invitedName: "New Member",
      role: "MEMBER",
      status: "PENDING",
      adminUid: ADMIN_UID,
      invitedByUid: MEMBER_A_UID,
      invitedByName: "Alice",
      tokenHash: "c".repeat(64),
      expiresAtMillis: Date.now() + 86_400_000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Co-Admin Alice CANNOT invite ADMIN, promote Bob, delete Owner, or delete team
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("invitations").doc("inv_admin_illegal").set({
      teamId: TEAM_ID,
      teamName: "Core Product Team",
      email: "boss2@teamflow.app",
      invitedName: "Illegal Admin",
      role: "ADMIN",
      status: "PENDING",
      adminUid: ADMIN_UID,
      invitedByUid: MEMBER_A_UID,
      invitedByName: "Alice",
      tokenHash: "d".repeat(64),
      expiresAtMillis: Date.now() + 86_400_000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("members").doc(MEMBER_B_UID).update({
      role: "ADMIN",
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("members").doc(ADMIN_UID).delete()
  );
  await assertFails(alice.collection("teams").doc(TEAM_ID).delete());

  // Co-Admin can delete a single invitation history entry without deleting members
  await assertSucceeds(
    alice.collection("teams").doc(TEAM_ID).collection("invitations").doc("inv_coadmin").delete()
  );
  const bobDoc = await assertSucceeds(
    alice.collection("teams").doc(TEAM_ID).collection("members").doc(MEMBER_B_UID).get()
  );
  if (!bobDoc.exists) {
    throw new Error("Expected Bob member record to remain intact after invitation delete");
  }

  // Ownership transfer: Owner transfers ownership to Alice and demotes former owner to MEMBER
  await assertSucceeds(
    owner.collection("teams").doc(TEAM_ID).update({
      ownerUid: MEMBER_A_UID,
      ownerEmail: "alice@teamflow.app",
      adminUids: [MEMBER_A_UID],
      updatedAt: pastDate(1000),
    })
  );

  // Alice (now Owner) can update member roles cleanly; former owner cannot promote anyone
  await assertSucceeds(
    alice.collection("teams").doc(TEAM_ID).collection("members").doc(MEMBER_B_UID).update({
      role: "ADMIN",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    owner.collection("teams").doc(TEAM_ID).collection("members").doc(MEMBER_B_UID).update({
      role: "MEMBER",
      updatedAt: pastDate(400),
    })
  );

  // Former owner and regular member CANNOT delete the workspace, while the current Owner CAN delete it
  await assertFails(owner.collection("teams").doc(TEAM_ID).delete());
  await assertFails(
    testEnv.authenticatedContext(MEMBER_B_UID, { email: "bob@teamflow.app", email_verified: true })
      .firestore().collection("teams").doc(TEAM_ID).delete()
  );
  await assertSucceeds(alice.collection("teams").doc(TEAM_ID).delete());
});

test("FCM Device Tokens & Push Notifications: owner-only token registration, toggle, cleanup, and member-scoped alerts", async () => {
  await seedTeamAndMembers();
  const admin = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin@teamflow.app",
    email_verified: true,
  }).firestore();
  const alice = testEnv.authenticatedContext(MEMBER_A_UID, {
    email: "alice@teamflow.app",
    email_verified: true,
  }).firestore();
  const bob = testEnv.authenticatedContext(MEMBER_B_UID, {
    email: "bob@teamflow.app",
    email_verified: true,
  }).firestore();
  const unauth = testEnv.unauthenticatedContext().firestore();

  const tokenHashA = "e".repeat(64);
  const ts = pastDate(3000);

  // Unauthenticated and cross-user access to FCM tokens is denied
  await assertFails(
    unauth.collection("users").doc(MEMBER_A_UID).collection("fcm_tokens").doc(tokenHashA).set({
      userId: MEMBER_A_UID,
      token: "fcm_token_valid_sample_1234567890",
      platform: "ANDROID",
      notificationsEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Unsupported platform is rejected
  await assertFails(
    alice.collection("users").doc(MEMBER_A_UID).collection("fcm_tokens").doc(tokenHashA).set({
      userId: MEMBER_A_UID,
      token: "fcm_token_valid_sample_1234567890",
      platform: "IOS_UNSUPPORTED",
      notificationsEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner registers ANDROID & WEB device tokens successfully
  await assertSucceeds(
    alice.collection("users").doc(MEMBER_A_UID).collection("fcm_tokens").doc(tokenHashA).set({
      userId: MEMBER_A_UID,
      token: "fcm_token_valid_sample_1234567890",
      platform: "ANDROID",
      notificationsEnabled: true,
      appVersion: "1.0.6",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  const webTokenHashA = "w".repeat(64);
  await assertSucceeds(
    alice.collection("users").doc(MEMBER_A_UID).collection("fcm_tokens").doc(webTokenHashA).set({
      userId: MEMBER_A_UID,
      token: "fcm_web_token_valid_sample_1234567890",
      platform: "WEB",
      notificationsEnabled: true,
      appVersion: "1.0.6",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner can list/get and toggle notificationsEnabled cleanly
  await assertSucceeds(
    alice.collection("users").doc(MEMBER_A_UID).collection("fcm_tokens").get()
  );
  await assertSucceeds(
    alice.collection("users").doc(MEMBER_A_UID).collection("fcm_tokens").doc(tokenHashA).update({
      notificationsEnabled: false,
      updatedAt: pastDate(1500),
    })
  );

  // Immutable userId / createdAt cannot be overwritten
  await assertFails(
    alice.collection("users").doc(MEMBER_A_UID).collection("fcm_tokens").doc(tokenHashA).update({
      userId: MEMBER_B_UID,
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user read/write/delete is strictly denied
  await assertFails(
    bob.collection("users").doc(MEMBER_A_UID).collection("fcm_tokens").doc(tokenHashA).get()
  );
  await assertFails(
    bob.collection("users").doc(MEMBER_A_UID).collection("fcm_tokens").doc(tokenHashA).delete()
  );

  // Owner deletes own Android & Web tokens on sign-out
  await assertSucceeds(
    alice.collection("users").doc(MEMBER_A_UID).collection("fcm_tokens").doc(tokenHashA).delete()
  );
  await assertSucceeds(
    alice.collection("users").doc(MEMBER_A_UID).collection("fcm_tokens").doc(webTokenHashA).delete()
  );

  // Team notifications for TASK_ASSIGNED, TASK_UPDATED & SUBMISSION_APPROVED remain recipient-isolated
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("notifications").doc("notif_assign_1").set({
      teamId: TEAM_ID,
      recipientUid: MEMBER_A_UID,
      adminUid: ADMIN_UID,
      type: "TASK_ASSIGNED",
      title: "New Task Assigned: Build FCM",
      message: "Priority: HIGH • Due 2026-12-01 at 18:00",
      targetType: "TASK",
      targetId: "task_1",
      read: false,
      actorName: "Admin Lead",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("notifications").doc("notif_update_1").set({
      teamId: TEAM_ID,
      recipientUid: MEMBER_A_UID,
      adminUid: ADMIN_UID,
      type: "TASK_UPDATED",
      title: "Task Updated: Build FCM",
      message: "Deadline updated to 2026-12-02 at 18:00",
      targetType: "TASK",
      targetId: "task_1",
      read: false,
      actorName: "Admin Lead",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("notifications").doc("notif_cancel_1").set({
      teamId: TEAM_ID,
      recipientUid: MEMBER_A_UID,
      adminUid: ADMIN_UID,
      type: "TASK_CANCELLED",
      title: "Task Cancelled: Build FCM",
      message: "Cancelled by Admin Lead",
      targetType: "TASK",
      targetId: "task_1",
      read: false,
      actorName: "Admin Lead",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("notifications").doc("notif_join_reject_1").set({
      teamId: TEAM_ID,
      recipientUid: MEMBER_A_UID,
      adminUid: ADMIN_UID,
      type: "JOIN_REQUEST_REJECTED",
      title: "Join Request Declined",
      message: "Your request was declined",
      targetType: "TEAM",
      targetId: TEAM_ID,
      read: false,
      actorName: "Admin Lead",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    alice.collection("teams").doc(TEAM_ID).collection("notifications").doc("notif_assign_1").get()
  );
  await assertFails(
    bob.collection("teams").doc(TEAM_ID).collection("notifications").doc("notif_assign_1").get()
  );
});

test("Task descriptionImageUrls: admin create/edit, assignee attach on open tasks, cap of 6, and post-approval lock", async () => {
  await seedTeamAndMembers();
  const admin = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin@teamflow.app",
    email_verified: true,
  }).firestore();
  const alice = testEnv.authenticatedContext(MEMBER_A_UID, {
    email: "alice@teamflow.app",
    email_verified: true,
  }).firestore();
  const bob = testEnv.authenticatedContext(MEMBER_B_UID, {
    email: "bob@teamflow.app",
    email_verified: true,
  }).firestore();

  const taskRef = admin.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_cam_1");
  const ts = pastDate(5000);
  const initialImg = "https://firebasestorage.googleapis.com/v0/b/test/o/desc_1.jpg?alt=media";
  const secondImg = "https://firebasestorage.googleapis.com/v0/b/test/o/desc_2.jpg?alt=media";

  // Exceeding 6 descriptionImageUrls is rejected
  await assertFails(
    admin.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_cam_bad").set({
      teamId: TEAM_ID,
      adminUid: ADMIN_UID,
      title: "Too Many Photos",
      category: "Design",
      priority: "MEDIUM",
      status: "ASSIGNED",
      assigneeUids: [MEMBER_A_UID],
      assigneeNames: ["Alice"],
      createdByUid: ADMIN_UID,
      createdByName: "Admin Lead",
      startDate: "2026-11-27",
      dueDate: "2026-11-30",
      dueTime: "18:00",
      estimatedHours: 2,
      loggedHours: 0,
      progressPercent: 0,
      descriptionImageUrls: [1, 2, 3, 4, 5, 6, 7].map((i) => `https://example.com/${i}.jpg`),
      archived: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin creates task with an initial camera description image
  await assertSucceeds(
    taskRef.set({
      teamId: TEAM_ID,
      adminUid: ADMIN_UID,
      title: "Hardware Inspection",
      description: "Inspect board layout",
      descriptionImageUrls: [initialImg],
      category: "Engineering",
      priority: "HIGH",
      status: "ASSIGNED",
      assigneeUids: [MEMBER_A_UID],
      assigneeNames: ["Alice"],
      createdByUid: ADMIN_UID,
      createdByName: "Admin Lead",
      startDate: "2026-11-27",
      dueDate: "2026-11-30",
      dueTime: "18:00",
      estimatedHours: 3,
      loggedHours: 0,
      progressPercent: 0,
      archived: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Assigned Alice can attach a second description photo while task is ASSIGNED (status unchanged)
  await assertSucceeds(
    alice.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_cam_1").update({
      descriptionImageUrls: [initialImg, secondImg],
      updatedAt: pastDate(3000),
    })
  );

  // Unassigned Bob cannot tamper with Alice's task descriptionImageUrls
  await assertFails(
    bob.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_cam_1").update({
      descriptionImageUrls: [],
      updatedAt: pastDate(2500),
    })
  );

  // Admin approves task; afterwards Alice cannot alter descriptionImageUrls
  await assertSucceeds(
    taskRef.update({
      status: "APPROVED",
      progressPercent: 100,
      approvedAt: pastDate(1500),
      approvedByUid: ADMIN_UID,
      approvedByName: "Admin Lead",
      updatedAt: pastDate(1500),
    })
  );

  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_cam_1").update({
      descriptionImageUrls: [initialImg],
      updatedAt: pastDate(1000),
    })
  );
});

test("Personal Workspaces: distinct UIDs create isolated personal_<uid> workspaces and cannot access each other's data", async () => {
  const userOneCtx = testEnv.authenticatedContext(MEMBER_A_UID, {
    email: "alice@teamflow.app",
    email_verified: true,
  });
  const userTwoCtx = testEnv.authenticatedContext(MEMBER_B_UID, {
    email: "bob@teamflow.app",
    email_verified: true,
  });
  const dbOne = userOneCtx.firestore();
  const dbTwo = userTwoCtx.firestore();

  const wsOneId = `personal_${MEMBER_A_UID}`;
  const wsTwoId = `personal_${MEMBER_B_UID}`;
  const ts = pastDate(3000);

  // User 1 initializes profile and personal workspace
  await assertSucceeds(
    dbOne.collection("users").doc(MEMBER_A_UID).set({
      userId: MEMBER_A_UID,
      displayName: "Alice",
      email: "alice@teamflow.app",
      timezone: "Asia/Kolkata",
      notificationsEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    dbOne.collection("teams").doc(wsOneId).set({
      name: "Alice's Workspace",
      description: "Personal workspace for Alice",
      timezone: "Asia/Kolkata",
      adminUid: MEMBER_A_UID,
      adminEmail: "alice@teamflow.app",
      ownerUid: MEMBER_A_UID,
      ownerEmail: "alice@teamflow.app",
      adminUids: [MEMBER_A_UID],
      memberUids: [MEMBER_A_UID],
      memberEmails: ["alice@teamflow.app"],
      weeklyTargetHours: 40,
      allowSelfRevision: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    dbOne.collection("teams").doc(wsOneId).collection("members").doc(MEMBER_A_UID).set({
      teamId: wsOneId,
      uid: MEMBER_A_UID,
      adminUid: MEMBER_A_UID,
      email: "alice@teamflow.app",
      displayName: "Alice",
      role: "OWNER",
      accountStatus: "ACTIVE",
      jobTitle: "Workspace Owner",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    dbOne.collection("users").doc(MEMBER_A_UID).update({
      activeTeamId: wsOneId,
      updatedAt: pastDate(2000),
    })
  );

  // User 2 initializes their own separate personal workspace
  await assertSucceeds(
    dbTwo.collection("users").doc(MEMBER_B_UID).set({
      userId: MEMBER_B_UID,
      displayName: "Bob",
      email: "bob@teamflow.app",
      timezone: "Asia/Kolkata",
      notificationsEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    dbTwo.collection("teams").doc(wsTwoId).set({
      name: "Bob's Workspace",
      description: "Personal workspace for Bob",
      timezone: "Asia/Kolkata",
      adminUid: MEMBER_B_UID,
      adminEmail: "bob@teamflow.app",
      ownerUid: MEMBER_B_UID,
      ownerEmail: "bob@teamflow.app",
      adminUids: [MEMBER_B_UID],
      memberUids: [MEMBER_B_UID],
      memberEmails: ["bob@teamflow.app"],
      weeklyTargetHours: 40,
      allowSelfRevision: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    dbTwo.collection("teams").doc(wsTwoId).collection("members").doc(MEMBER_B_UID).set({
      teamId: wsTwoId,
      uid: MEMBER_B_UID,
      adminUid: MEMBER_B_UID,
      email: "bob@teamflow.app",
      displayName: "Bob",
      role: "OWNER",
      accountStatus: "ACTIVE",
      jobTitle: "Workspace Owner",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Each user can query their own workspace and update their own displayName
  await assertSucceeds(
    dbOne.collection("teams").where("memberUids", "array-contains", MEMBER_A_UID).get()
  );
  await assertSucceeds(
    dbOne.collection("teams").doc(wsOneId).collection("members").doc(MEMBER_A_UID).update({
      displayName: "Alice Updated",
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user isolation: User 2 cannot read or overwrite User 1's personal workspace or profile
  await assertFails(dbTwo.collection("teams").doc(wsOneId).get());
  await assertFails(
    dbTwo.collection("teams").doc(wsOneId).update({
      name: "Hijacked Workspace",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(dbTwo.collection("users").doc(MEMBER_A_UID).get());
});

test("Shareable workspace invite preview & Admin-approved join requests enforce strict security and fix permission errors", async () => {
  await seedTeamAndMembers();
  const admin = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin@teamflow.app",
    email_verified: true,
  }).firestore();
  const alice = testEnv.authenticatedContext(MEMBER_A_UID, {
    email: "alice@teamflow.app",
    email_verified: true,
  }).firestore();
  const outsider = testEnv.authenticatedContext(OUTSIDER_UID, {
    email: "eve@teamflow.app",
    email_verified: true,
  }).firestore();
  const unauth = testEnv.unauthenticatedContext().firestore();

  const ts = pastDate(4000);
  const shareableHash = "shareable_hash_0123456789abcdef0123456789abcdef";
  const privateInviteHash = "private_hash_0123456789abcdef0123456789abcdef";
  const expiredHash = "expired_hash_0123456789abcdef0123456789abcdef";
  const futureMs = Date.now() + 7 * 24 * 60 * 60 * 1000;

  // Admin creates shareable invite link, private email invite link, and an expired/revoked link
  await assertSucceeds(
    admin.collection("invite_links").doc(shareableHash).set({
      tokenHash: shareableHash,
      teamId: TEAM_ID,
      invitationId: `shareable_${TEAM_ID}`,
      teamName: "Core Product Team",
      workspaceDescription: "Mobile and platform squad",
      invitedEmail: "",
      invitedName: "Shareable Workspace Link",
      role: "MEMBER",
      status: "PENDING",
      expiresAtMillis: futureMs,
      adminUid: ADMIN_UID,
      invitedByUid: ADMIN_UID,
      invitedByName: "Admin Lead",
      isShareable: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    admin.collection("invite_links").doc(privateInviteHash).set({
      tokenHash: privateInviteHash,
      teamId: TEAM_ID,
      invitationId: "inv_private_1",
      teamName: "Core Product Team",
      invitedEmail: "eve@teamflow.app",
      invitedName: "Eve",
      role: "MEMBER",
      status: "PENDING",
      expiresAtMillis: futureMs,
      adminUid: ADMIN_UID,
      invitedByUid: ADMIN_UID,
      invitedByName: "Admin Lead",
      isShareable: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("invite_links").doc(expiredHash).set({
      tokenHash: expiredHash,
      teamId: TEAM_ID,
      invitationId: "inv_expired_1",
      teamName: "Core Product Team",
      invitedEmail: "",
      role: "MEMBER",
      status: "PENDING",
      expiresAtMillis: Date.now() - 60_000,
      adminUid: ADMIN_UID,
      invitedByUid: ADMIN_UID,
      invitedByName: "Admin Lead",
      isShareable: true,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  // 1. Unauthenticated visitor can read ONLY the public shareable invite document (and missing token lookup)
  await assertSucceeds(unauth.collection("invite_links").doc(shareableHash).get());
  await assertSucceeds(unauth.collection("invite_links").doc("missing_token_hash_0123").get());

  // Unauthenticated visitor CANNOT enumerate invite_links, read email-targeted private invites, or access workspace collections
  await assertFails(unauth.collection("invite_links").get());
  await assertFails(unauth.collection("invite_links").doc(privateInviteHash).get());
  await assertFails(unauth.collection("teams").doc(TEAM_ID).get());
  await assertFails(unauth.collection("teams").doc(TEAM_ID).collection("members").doc(ADMIN_UID).get());
  await assertFails(
    unauth.collection("teams").doc(TEAM_ID).collection("join_requests").doc(`${TEAM_ID}_${OUTSIDER_UID}`).set({
      teamId: TEAM_ID,
      teamName: "Core Product Team",
      applicantUid: OUTSIDER_UID,
      applicantName: "Anon",
      applicantEmail: "anon@teamflow.app",
      status: "PENDING",
      requestedAtMillis: Date.now(),
      requestDate: "Nov 28, 2026",
      tokenHash: shareableHash,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 2. Signed-in non-member can preview invite and check their non-existent join_request doc without PERMISSION_DENIED
  await assertSucceeds(outsider.collection("invite_links").doc(shareableHash).get());
  await assertSucceeds(
    outsider.collection("teams").doc(TEAM_ID).collection("join_requests").doc(`${TEAM_ID}_${OUTSIDER_UID}`).get()
  );

  // Regular workspace member (Alice) CANNOT list all workspace join requests (must not break workspace listener), CAN read her own
  await assertFails(alice.collection("teams").doc(TEAM_ID).collection("join_requests").get());

  // 3. Outsider CANNOT create join request with expired link or self-approve (status ACCEPTED)
  await assertFails(
    outsider.collection("teams").doc(TEAM_ID).collection("join_requests").doc(`${TEAM_ID}_${OUTSIDER_UID}`).set({
      teamId: TEAM_ID,
      teamName: "Core Product Team",
      applicantUid: OUTSIDER_UID,
      applicantName: "Eve",
      applicantEmail: "eve@teamflow.app",
      status: "PENDING",
      requestedAtMillis: Date.now(),
      requestDate: "Nov 28, 2026",
      tokenHash: expiredHash,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    outsider.collection("teams").doc(TEAM_ID).collection("join_requests").doc(`${TEAM_ID}_${OUTSIDER_UID}`).set({
      teamId: TEAM_ID,
      teamName: "Core Product Team",
      applicantUid: OUTSIDER_UID,
      applicantName: "Eve",
      applicantEmail: "eve@teamflow.app",
      status: "ACCEPTED",
      requestedAtMillis: Date.now(),
      requestDate: "Nov 28, 2026",
      tokenHash: shareableHash,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 4. Outsider submits valid PENDING join request for active shareable link
  const reqRefOutsider = outsider.collection("teams").doc(TEAM_ID).collection("join_requests").doc(`${TEAM_ID}_${OUTSIDER_UID}`);
  await assertSucceeds(
    reqRefOutsider.set({
      teamId: TEAM_ID,
      teamName: "Core Product Team",
      applicantUid: OUTSIDER_UID,
      applicantName: "Eve",
      applicantEmail: "eve@teamflow.app",
      status: "PENDING",
      requestedAtMillis: Date.now(),
      requestDate: "Nov 28, 2026",
      tokenHash: shareableHash,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Outsider CANNOT self-approve or become a team member directly without Admin approval
  await assertFails(
    reqRefOutsider.update({
      status: "ACCEPTED",
      reviewedByUid: OUTSIDER_UID,
      reviewedByName: "Eve",
      reviewedAtMillis: Date.now(),
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    outsider.collection("teams").doc(TEAM_ID).update({
      memberUids: [ADMIN_UID, MEMBER_A_UID, MEMBER_B_UID, OUTSIDER_UID],
      updatedAt: pastDate(1000),
    })
  );

  // Non-admin member (Alice) CANNOT approve Eve's join request
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("join_requests").doc(`${TEAM_ID}_${OUTSIDER_UID}`).update({
      status: "ACCEPTED",
      reviewedByUid: MEMBER_A_UID,
      reviewedByName: "Alice",
      reviewedAtMillis: Date.now(),
      updatedAt: pastDate(1000),
    })
  );

  // 5. Authorized Admin rejects, Eve re-submits with active token, then Admin approves & creates MEMBER doc
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("join_requests").doc(`${TEAM_ID}_${OUTSIDER_UID}`).update({
      status: "REJECTED",
      reviewedByUid: ADMIN_UID,
      reviewedByName: "Admin Lead",
      reviewedAtMillis: Date.now(),
      reviewNote: "Confirm role",
      updatedAt: pastDate(1200),
    })
  );

  await assertSucceeds(
    reqRefOutsider.update({
      status: "PENDING",
      applicantName: "Eve Updated",
      applicantEmail: "eve@teamflow.app",
      requestedAtMillis: Date.now(),
      requestDate: "Nov 28, 2026",
      tokenHash: shareableHash,
      updatedAt: pastDate(900),
    })
  );

  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).update({
      memberUids: [ADMIN_UID, MEMBER_A_UID, MEMBER_B_UID, OUTSIDER_UID],
      memberEmails: ["admin@teamflow.app", "alice@teamflow.app", "bob@teamflow.app", "eve@teamflow.app"],
      updatedAt: pastDate(700),
    })
  );
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("members").doc(OUTSIDER_UID).set({
      teamId: TEAM_ID,
      uid: OUTSIDER_UID,
      adminUid: ADMIN_UID,
      email: "eve@teamflow.app",
      displayName: "Eve Updated",
      role: "MEMBER",
      accountStatus: "ACTIVE",
      createdAt: pastDate(700),
      updatedAt: pastDate(700),
    })
  );
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("join_requests").doc(`${TEAM_ID}_${OUTSIDER_UID}`).update({
      status: "ACCEPTED",
      reviewedByUid: ADMIN_UID,
      reviewedByName: "Admin Lead",
      reviewedAtMillis: Date.now(),
      updatedAt: pastDate(600),
    })
  );
});

test("Profile photo metadata and member photoUrl updates are strictly owner-only", async () => {
  await seedTeamAndMembers();
  const admin = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin@teamflow.app",
    email_verified: true,
  }).firestore();
  const alice = testEnv.authenticatedContext(MEMBER_A_UID, {
    email: "alice@teamflow.app",
    email_verified: true,
  }).firestore();
  const ts = pastDate(3000);

  // Alice creates her own profile with valid <= 5MB photo metadata
  await assertSucceeds(
    alice.collection("users").doc(MEMBER_A_UID).set({
      userId: MEMBER_A_UID,
      displayName: "Alice",
      email: "alice@teamflow.app",
      photoUrl: "https://firebasestorage.googleapis.com/v0/b/test/o/avatar.jpg?alt=media",
      photoStoragePath: `users/${MEMBER_A_UID}/profile_photo/avatar.jpg`,
      photoMimeType: "image/jpeg",
      photoSizeBytes: 120_000,
      photoUpdatedAtMillis: Date.now(),
      timezone: "Asia/Kolkata",
      notificationsEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Oversized photoSizeBytes (> 5 MB) is rejected
  await assertFails(
    alice.collection("users").doc(MEMBER_A_UID).update({
      photoSizeBytes: 6_000_000,
      updatedAt: pastDate(1500),
    })
  );

  // Alice updates her own member directory photoUrl
  await assertSucceeds(
    alice.collection("teams").doc(TEAM_ID).collection("members").doc(MEMBER_A_UID).update({
      photoUrl: "https://firebasestorage.googleapis.com/v0/b/test/o/avatar_v2.png?alt=media",
      updatedAt: pastDate(1200),
    })
  );

  // Admin CANNOT overwrite Alice's /users/{uid} profile or Alice's workspace member photoUrl
  await assertFails(
    admin.collection("users").doc(MEMBER_A_UID).update({
      photoUrl: "https://evil.example/avatar.png",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    admin.collection("teams").doc(TEAM_ID).collection("members").doc(MEMBER_A_UID).update({
      photoUrl: "https://evil.example/avatar.png",
      updatedAt: pastDate(1000),
    })
  );
});

test("PDF storage attachments, AI evaluation release gating, and private Admin notes enforce strict access control", async () => {
  await seedTeamAndMembers();
  const admin = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin@teamflow.app",
    email_verified: true,
  }).firestore();
  const alice = testEnv.authenticatedContext(MEMBER_A_UID, {
    email: "alice@teamflow.app",
    email_verified: true,
  }).firestore();
  const bob = testEnv.authenticatedContext(MEMBER_B_UID, {
    email: "bob@teamflow.app",
    email_verified: true,
  }).firestore();
  const ts = pastDate(5000);

  // Admin creates a task with AI Evaluation Config
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_ai_1").set({
      teamId: TEAM_ID,
      adminUid: ADMIN_UID,
      title: "Architecture Spec PDF Review",
      category: "Engineering",
      priority: "HIGH",
      status: "ASSIGNED",
      assigneeUids: [MEMBER_A_UID],
      assigneeNames: ["Alice"],
      createdByUid: ADMIN_UID,
      createdByName: "Admin Lead",
      startDate: "2026-11-29",
      dueDate: "2026-12-03",
      dueTime: "18:00",
      estimatedHours: 4,
      loggedHours: 0,
      progressPercent: 0,
      aiEvaluationConfig: {
        enabled: true,
        objective: "Evaluate architecture diagrams and API schema completeness",
        expectedOutcome: "Complete system architecture PDF",
        instructions: "Score against criteria strictly based on evidence.",
        maxScore: 100,
        criteria: [
          { id: "c1", title: "API Design", maxMarks: 50 },
          { id: "c2", title: "Security", maxMarks: 50 },
        ],
      },
      archived: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice attaches a PDF metadata document with storagePath and downloadUrl
  await assertSucceeds(
    alice.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_ai_1")
      .collection("attachments").doc("att_pdf_1").set({
        teamId: TEAM_ID,
        taskId: "task_ai_1",
        adminUid: ADMIN_UID,
        assigneeUids: [MEMBER_A_UID],
        uploaderUid: MEMBER_A_UID,
        uploaderName: "Alice",
        fileName: "architecture_spec.pdf",
        mimeType: "application/pdf",
        sizeBytes: 245_000,
        storagePath: `teams/${TEAM_ID}/tasks/task_ai_1/attachments/att_pdf_1.pdf`,
        downloadUrl: "https://firebasestorage.googleapis.com/v0/b/test/o/att_pdf_1.pdf?alt=media",
        isReferenceDoc: false,
        submissionId: "sub_ai_1",
        createdAt: ts,
      })
  );

  // Unassigned Bob cannot read Alice's task PDF attachment
  await assertFails(
    bob.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_ai_1")
      .collection("attachments").doc("att_pdf_1").get()
  );

  // Neither Alice nor Admin can forge/create ai_evaluations directly from client
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_ai_1")
      .collection("ai_evaluations").doc("sub_ai_1").set({
        teamId: TEAM_ID,
        taskId: "task_ai_1",
        submissionId: "sub_ai_1",
        memberUid: MEMBER_A_UID,
        assigneeUids: [MEMBER_A_UID],
        status: "COMPLETED",
        overallScore: 100,
        maxScore: 100,
        summary: "Forged score",
        releasedToMember: true,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Cloud Function (Admin SDK) seeds unreleased AI evaluation
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore()
      .collection("teams").doc(TEAM_ID)
      .collection("tasks").doc("task_ai_1")
      .collection("ai_evaluations").doc("sub_ai_1").set({
        teamId: TEAM_ID,
        taskId: "task_ai_1",
        submissionId: "sub_ai_1",
        memberUid: MEMBER_A_UID,
        memberName: "Alice",
        assigneeUids: [MEMBER_A_UID],
        status: "COMPLETED",
        overallScore: 86,
        maxScore: 100,
        criterionScores: [{ title: "API Design", awardedMarks: 44, maxMarks: 50, rationale: "Clear endpoints" }],
        strengths: ["Strong REST conventions"],
        missingRequirements: ["Missing rate-limiting diagram"],
        improvementSuggestions: ["Document token bucket limits"],
        observedEvidence: ["Work summary & architecture_spec.pdf"],
        assumptionsOrUncertainties: [],
        summary: "Solid architecture with minor security omission.",
        confidence: "HIGH",
        model: "gemini-2.5-flash",
        evaluatedAtMillis: Date.now(),
        adminDecision: "PENDING",
        releasedToMember: false,
        createdAt: ts,
        updatedAt: ts,
      });
  });

  // Unreleased evaluation: Admin can read; Alice CANNOT read yet; Admin can write private admin note
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_ai_1")
      .collection("ai_evaluations").doc("sub_ai_1").get()
  );
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_ai_1")
      .collection("ai_evaluations").doc("sub_ai_1").get()
  );

  // Admin writes private admin note
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_ai_1")
      .collection("ai_evaluations").doc("sub_ai_1")
      .collection("admin_notes").doc("note_1").set({
        teamId: TEAM_ID,
        taskId: "task_ai_1",
        evaluationId: "sub_ai_1",
        authorUid: ADMIN_UID,
        authorName: "Admin Lead",
        note: "Internal calibration: verify SLA appendix before final approval.",
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Admin cannot mutate immutable AI score, only admin override/decision/release fields
  await assertFails(
    admin.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_ai_1")
      .collection("ai_evaluations").doc("sub_ai_1").update({
        overallScore: 99,
        updatedAt: pastDate(2000),
      })
  );

  // Admin overrides score, adds public comment, and releases to member
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_ai_1")
      .collection("ai_evaluations").doc("sub_ai_1").update({
        adminDecision: "OVERRIDDEN",
        adminOverrideScore: 90,
        adminPublicComment: "Great architecture diagram; bumped +4 after review.",
        releasedToMember: true,
        reviewedByUid: ADMIN_UID,
        reviewedByName: "Admin Lead",
        reviewedAtMillis: Date.now(),
        updatedAt: pastDate(1500),
      })
  );

  // After release: Alice CAN read her own evaluation (using compliant query too), Bob still CANNOT
  await assertSucceeds(
    alice.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_ai_1")
      .collection("ai_evaluations").doc("sub_ai_1").get()
  );
  await assertSucceeds(
    alice.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_ai_1")
      .collection("ai_evaluations")
      .where("memberUid", "==", MEMBER_A_UID)
      .where("releasedToMember", "==", true)
      .get()
  );
  await assertFails(
    bob.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_ai_1")
      .collection("ai_evaluations").doc("sub_ai_1").get()
  );

  // Even after release, Alice CANNOT read or write private admin_notes
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_ai_1")
      .collection("ai_evaluations").doc("sub_ai_1")
      .collection("admin_notes").doc("note_1").get()
  );
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_ai_1")
      .collection("ai_evaluations").doc("sub_ai_1")
      .collection("admin_notes").get()
  );
});

test("ScheduledTasks & ScheduleLocks: Admin-only scheduling, strict Member/Outsider denial, and lock isolation", async () => {
  await seedTeamAndMembers();

  const admin = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin@teamflow.app",
    email_verified: true,
  }).firestore();
  const alice = testEnv.authenticatedContext(MEMBER_A_UID, {
    email: "alice@teamflow.app",
    email_verified: true,
  }).firestore();
  const outsider = testEnv.authenticatedContext(OUTSIDER_UID, {
    email: "eve@other.com",
    email_verified: true,
  }).firestore();

  const ts = pastDate(3000);
  const baseSchedule = {
    teamId: TEAM_ID,
    adminUid: ADMIN_UID,
    title: "Automated Weekly Lab Quiz",
    description: "Complete before deadline",
    instructions: "Submit PDF report",
    category: "Lab",
    tags: ["ist", "scheduled"],
    priority: "HIGH",
    status: "PENDING",
    createdByUid: ADMIN_UID,
    createdByName: "Admin Lead",
    targetMode: "DEPARTMENT",
    targetDepartments: ["CSE"],
    targetAcademicYears: [],
    targetSections: [],
    targetMemberUids: [],
    targetMemberNames: [],
    scheduledPublishAtMillis: Date.now() + 3_600_000,
    scheduledPublishDate: "2026-12-20",
    scheduledPublishTime: "09:00",
    timezone: "Asia/Kolkata",
    estimatedHours: 2,
    maxPoints: 100,
    dueDurationHours: 24,
    createdAt: ts,
    updatedAt: ts,
  };

  // Member & outsider CANNOT create scheduled tasks
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").doc("sched_member_1").set({
      ...baseSchedule,
      createdByUid: MEMBER_A_UID,
    })
  );
  await assertFails(
    outsider.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").doc("sched_out_1").set(baseSchedule)
  );

  // Admin CANNOT create with non-PENDING initial status or invalid targetMode
  await assertFails(
    admin.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").doc("sched_bad_status").set({
      ...baseSchedule,
      status: "PUBLISHED",
    })
  );
  await assertFails(
    admin.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").doc("sched_bad_mode").set({
      ...baseSchedule,
      targetMode: "INVALID_MODE",
    })
  );

  // Admin CAN create, get, and list PENDING scheduled tasks
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").doc("sched_1").set(baseSchedule)
  );
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").doc("sched_1").get()
  );
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").get()
  );

  // Unpublished scheduled tasks MUST remain invisible and immutable to regular members and outsiders
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").doc("sched_1").get()
  );
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").get()
  );
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").doc("sched_1").update({
      status: "CANCELLED",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").doc("sched_1").delete()
  );
  await assertFails(
    outsider.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").doc("sched_1").get()
  );

  // Admin CAN reschedule and cancel a PENDING task
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").doc("sched_1").update({
      scheduledPublishDate: "2026-12-21",
      scheduledPublishTime: "10:30",
      scheduledPublishAtMillis: Date.now() + 7_200_000,
      status: "PENDING",
      failureReason: "",
      updatedAt: pastDate(1500),
    })
  );
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").doc("sched_1").update({
      status: "CANCELLED",
      updatedAt: pastDate(1000),
    })
  );

  // Admin CAN delete a CANCELLED schedule, and CANNOT mutate a PUBLISHED schedule
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").doc("sched_pub").set(baseSchedule)
  );
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore()
      .collection("teams").doc(TEAM_ID)
      .collection("scheduled_tasks").doc("sched_pub")
      .update({ status: "PUBLISHED", publishedTaskId: "task_pub_1", publishedAtMillis: Date.now() });
  });
  await assertFails(
    admin.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").doc("sched_pub").update({
      status: "PENDING",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    admin.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").doc("sched_pub").delete()
  );
  await assertSucceeds(
    admin.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").doc("sched_1").delete()
  );

  // Client access to server-side _schedule_locks is strictly denied
  await assertFails(
    admin.collection("_schedule_locks").doc(`${TEAM_ID}_sched_pub`).get()
  );
  await assertFails(
    admin.collection("_schedule_locks").doc(`${TEAM_ID}_sched_pub`).set({
      teamId: TEAM_ID,
      scheduleId: "sched_pub",
      status: "COMPLETED",
    })
  );
  await assertFails(
    alice.collection("_schedule_locks").doc(`${TEAM_ID}_sched_pub`).get()
  );
});

test("Notification forgery prevention, per-admin reminded_admins isolation, and scheduled_tasks whitelist", async () => {
  await seedTeamAndMembers();

  const owner = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin@teamflow.app",
    email_verified: true,
  }).firestore();
  const alice = testEnv.authenticatedContext(MEMBER_A_UID, {
    email: "alice@teamflow.app",
    email_verified: true,
  }).firestore();
  const bob = testEnv.authenticatedContext(MEMBER_B_UID, {
    email: "bob@teamflow.app",
    email_verified: true,
  }).firestore();
  const ts = pastDate(3000);

  // Promote Bob to Co-Admin so we can test Admin-vs-Admin isolation and Co-Admin publishing powers
  await assertSucceeds(
    owner.collection("teams").doc(TEAM_ID).update({
      ownerUid: ADMIN_UID,
      adminUids: [ADMIN_UID, MEMBER_B_UID],
      updatedAt: pastDate(2500),
    })
  );
  await assertSucceeds(
    owner.collection("teams").doc(TEAM_ID).collection("members").doc(MEMBER_B_UID).update({
      role: "ADMIN",
      updatedAt: pastDate(2500),
    })
  );

  // Seed one published task assigned only to Alice (not Bob)
  await assertSucceeds(
    owner.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_notif_1").set({
      teamId: TEAM_ID,
      adminUid: ADMIN_UID,
      title: "Notification Security Check",
      category: "Security",
      priority: "HIGH",
      status: "ASSIGNED",
      assigneeUids: [MEMBER_A_UID],
      assigneeNames: ["Alice"],
      createdByUid: ADMIN_UID,
      createdByName: "Admin Lead",
      startDate: "2026-12-01",
      dueDate: "2026-12-05",
      dueTime: "18:00",
      estimatedHours: 3,
      loggedHours: 0,
      progressPercent: 0,
      archived: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 1. Member Alice CANNOT forge admin-only notification types or pre-mark read=true or spoof adminUid
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("notifications").doc("notif_forge_assign").set({
      teamId: TEAM_ID,
      recipientUid: MEMBER_A_UID,
      adminUid: ADMIN_UID,
      type: "TASK_ASSIGNED",
      title: "Fake Task Assigned",
      message: "Forged by member",
      targetType: "TASK",
      targetId: "task_notif_1",
      read: false,
      actorName: "Alice",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("notifications").doc("notif_forge_approve").set({
      teamId: TEAM_ID,
      recipientUid: MEMBER_A_UID,
      adminUid: ADMIN_UID,
      type: "SUBMISSION_APPROVED",
      title: "Self Approved",
      message: "Forged by member",
      targetType: "TASK",
      targetId: "task_notif_1",
      read: false,
      actorName: "Alice",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("notifications").doc("notif_forge_reminder").set({
      teamId: TEAM_ID,
      recipientUid: ADMIN_UID,
      adminUid: ADMIN_UID,
      type: "TASK_REMINDER",
      title: "Fake Reminder",
      message: "Forged",
      targetType: "SCHEDULED_TASK",
      targetId: "sched_due_1",
      read: false,
      actorName: "Alice",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 2. Assigned member Alice CAN notify Admin/Co-Admin for SUBMISSION_RECEIVED on her assigned task,
  //    but CANNOT send SUBMISSION_RECEIVED targeting another regular member or non-existent task
  await assertSucceeds(
    alice.collection("teams").doc(TEAM_ID).collection("notifications").doc("notif_sub_valid").set({
      teamId: TEAM_ID,
      recipientUid: ADMIN_UID,
      adminUid: ADMIN_UID,
      type: "SUBMISSION_RECEIVED",
      title: "Work Submitted",
      message: "Alice submitted revision 1",
      targetType: "TASK",
      targetId: "task_notif_1",
      read: false,
      actorName: "Alice",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("notifications").doc("notif_sub_bad_task").set({
      teamId: TEAM_ID,
      recipientUid: ADMIN_UID,
      adminUid: ADMIN_UID,
      type: "SUBMISSION_RECEIVED",
      title: "Fake Task",
      message: "Missing task",
      targetType: "TASK",
      targetId: "non_existent_task",
      read: false,
      actorName: "Alice",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 3. Scheduled tasks reject arbitrary extra keys on create
  const validSched = {
    teamId: TEAM_ID,
    adminUid: ADMIN_UID,
    title: "Monthly Audit Review",
    description: "Review checklists",
    instructions: "Attach report",
    category: "Audit",
    tags: ["monthly"],
    priority: "HIGH",
    status: "PENDING",
    createdByUid: ADMIN_UID,
    createdByName: "Admin Lead",
    targetMode: "INDIVIDUAL",
    targetDepartments: [],
    targetAcademicYears: [],
    targetSections: [],
    targetMemberUids: [MEMBER_A_UID],
    targetMemberNames: ["Alice"],
    scheduledPublishAtMillis: Date.now() - 60_000,
    scheduledPublishDate: "2026-12-03",
    scheduledPublishTime: "09:00",
    timezone: "Asia/Kolkata",
    estimatedHours: 2,
    maxPoints: 10,
    dueDurationHours: 24,
    createdAt: ts,
    updatedAt: ts,
  };
  await assertFails(
    owner.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").doc("sched_extra_key").set({
      ...validSched,
      rogueField: "injected",
    })
  );
  await assertSucceeds(
    owner.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").doc("sched_due_1").set(validSched)
  );

  // 4. reminded_admins & TASK_REMINDER isolation:
  //    Owner can create own reminder marker & self TASK_REMINDER, CANNOT spoof Bob's reminder or add extra keys
  await assertSucceeds(
    owner.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").doc("sched_due_1")
      .collection("reminded_admins").doc(ADMIN_UID).set({
        teamId: TEAM_ID,
        scheduleId: "sched_due_1",
        adminUid: ADMIN_UID,
        createdAt: ts,
      })
  );
  await assertFails(
    owner.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").doc("sched_due_1")
      .collection("reminded_admins").doc(MEMBER_B_UID).set({
        teamId: TEAM_ID,
        scheduleId: "sched_due_1",
        adminUid: MEMBER_B_UID,
        createdAt: ts,
      })
  );
  await assertFails(
    bob.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").doc("sched_due_1")
      .collection("reminded_admins").doc(ADMIN_UID).get()
  );
  await assertSucceeds(
    owner.collection("teams").doc(TEAM_ID).collection("notifications").doc("notif_rem_owner").set({
      teamId: TEAM_ID,
      recipientUid: ADMIN_UID,
      adminUid: ADMIN_UID,
      type: "TASK_REMINDER",
      title: "Scheduled Task Due",
      message: "Ready for manual publication",
      targetType: "SCHEDULED_TASK",
      targetId: "sched_due_1",
      read: false,
      actorName: "ISSAC TTM",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Admin cannot forge a TASK_REMINDER for another user UID or non-existent schedule
  await assertFails(
    owner.collection("teams").doc(TEAM_ID).collection("notifications").doc("notif_rem_other").set({
      teamId: TEAM_ID,
      recipientUid: MEMBER_B_UID,
      adminUid: ADMIN_UID,
      type: "TASK_REMINDER",
      title: "Scheduled Task Due",
      message: "For someone else",
      targetType: "SCHEDULED_TASK",
      targetId: "sched_due_1",
      read: false,
      actorName: "ISSAC TTM",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Co-Admin Bob CAN publish task (setting createdByUid = Bob) and send TASK_ASSIGNED with adminUid = team.adminUid
  await assertSucceeds(
    bob.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_coadmin_pub").set({
      teamId: TEAM_ID,
      adminUid: ADMIN_UID,
      title: "Monthly Audit Review",
      category: "Audit",
      priority: "HIGH",
      status: "ASSIGNED",
      assigneeUids: [MEMBER_A_UID],
      assigneeNames: ["Alice"],
      createdByUid: MEMBER_B_UID,
      createdByName: "Bob",
      startDate: "2026-12-04",
      dueDate: "2026-12-05",
      dueTime: "09:00",
      estimatedHours: 2,
      loggedHours: 0,
      progressPercent: 0,
      archived: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bob.collection("teams").doc(TEAM_ID).collection("notifications").doc("notif_coadmin_assign").set({
      teamId: TEAM_ID,
      recipientUid: MEMBER_A_UID,
      adminUid: ADMIN_UID,
      type: "TASK_ASSIGNED",
      title: "New Task: Monthly Audit Review",
      message: "Due 2026-12-05",
      targetType: "TASK",
      targetId: "task_coadmin_pub",
      read: false,
      actorName: "Bob",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // If scheduled task is marked PUBLISHED, creating a new reminded_admins doc is rejected
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore()
      .collection("teams").doc(TEAM_ID)
      .collection("scheduled_tasks").doc("sched_due_1")
      .update({ status: "PUBLISHED", publishedTaskId: "task_coadmin_pub", publishedAtMillis: Date.now() });
  });
  await assertFails(
    bob.collection("teams").doc(TEAM_ID).collection("scheduled_tasks").doc("sched_due_1")
      .collection("reminded_admins").doc(MEMBER_B_UID).set({
        teamId: TEAM_ID,
        scheduleId: "sched_due_1",
        adminUid: MEMBER_B_UID,
        createdAt: ts,
      })
  );
});

test("Manual maxPoints, admin obtainedMarks grading without auto-approval, member self-grade block, and seen receipts", async () => {
  await seedTeamAndMembers();
  const owner = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin@teamflow.app",
    email_verified: true,
  }).firestore();
  const alice = testEnv.authenticatedContext(MEMBER_A_UID, {
    email: "alice@teamflow.app",
    email_verified: true,
  }).firestore();
  const ts = pastDate(5000);
  const assignedAt = Date.now() - 3_600_000;
  const deadlineAt = Date.now() + 86_400_000;

  // 1. Admin creates task with explicit manual maxPoints = 100 and custom tags/priority
  await assertSucceeds(
    owner.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_graded_1").set({
      teamId: TEAM_ID,
      adminUid: ADMIN_UID,
      title: "Graded Report Task",
      category: "Engineering",
      tags: ["sprint", "qa"],
      priority: "URGENT",
      status: "ASSIGNED",
      assigneeUids: [MEMBER_A_UID],
      assigneeNames: ["Alice"],
      createdByUid: ADMIN_UID,
      createdByName: "Admin Lead",
      startDate: "2026-12-01",
      dueDate: "2026-12-05",
      dueTime: "18:00",
      estimatedHours: 4,
      loggedHours: 0,
      progressPercent: 0,
      assignedAtMillis: assignedAt,
      deadlineAtMillis: deadlineAt,
      maxPoints: 100,
      archived: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin creates assignment with seen = false and maxPoints = 100
  const assignRefAdmin = owner.collection("teams").doc(TEAM_ID).collection("task_assignments").doc(`task_graded_1_${MEMBER_A_UID}`);
  await assertSucceeds(
    assignRefAdmin.set({
      teamId: TEAM_ID,
      taskId: "task_graded_1",
      taskTitle: "Graded Report Task",
      adminUid: ADMIN_UID,
      memberUid: MEMBER_A_UID,
      memberName: "Alice",
      assignmentStatus: "ASSIGNED",
      workStatus: "NOT_STARTED",
      progressPercent: 0,
      loggedHours: 0,
      submissionStatus: "NOT_SUBMITTED",
      submissionCount: 0,
      assignedAtMillis: assignedAt,
      deadlineAtMillis: deadlineAt,
      maxPoints: 100,
      autoPoints: 0,
      finalPoints: 0,
      approvalStatus: "NOT_SUBMITTED",
      proofStatus: "NONE",
      proofCount: 0,
      seen: false,
      seenAtMillis: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 2. Assignee Alice marks task seen once (Green Tick read receipt)
  const assignRefAlice = alice.collection("teams").doc(TEAM_ID).collection("task_assignments").doc(`task_graded_1_${MEMBER_A_UID}`);
  await assertSucceeds(
    assignRefAlice.update({
      seen: true,
      seenAt: pastDate(4000),
      seenAtMillis: Date.now() - 4000,
      updatedAt: pastDate(4000),
    })
  );

  // Alice CANNOT re-modify seenAtMillis once seen == true
  await assertFails(
    assignRefAlice.update({
      seen: true,
      seenAt: pastDate(3500),
      seenAtMillis: Date.now() - 1000,
      updatedAt: pastDate(3500),
    })
  );

  // 3. Alice CANNOT include obtainedMarks on submission creation
  const subRefAlice = alice.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_graded_1").collection("submissions").doc("sub_alice_forged");
  await assertFails(
    subRefAlice.set({
      teamId: TEAM_ID,
      taskId: "task_graded_1",
      adminUid: ADMIN_UID,
      memberUid: MEMBER_A_UID,
      memberName: "Alice",
      assigneeUids: [MEMBER_A_UID],
      revisionNumber: 1,
      workCompleted: "Completed full QA sweep",
      progressPercent: 100,
      hoursSpent: 3,
      submittedAtMillis: Date.now() - 3000,
      obtainedMarks: 100,
      reviewStatus: "PENDING",
      createdAt: pastDate(3000),
      updatedAt: pastDate(3000),
    })
  );

  // Valid submission by Alice (PENDING)
  const subRefAliceOk = alice.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_graded_1").collection("submissions").doc("sub_alice_1");
  await assertSucceeds(
    subRefAliceOk.set({
      teamId: TEAM_ID,
      taskId: "task_graded_1",
      adminUid: ADMIN_UID,
      memberUid: MEMBER_A_UID,
      memberName: "Alice",
      assigneeUids: [MEMBER_A_UID],
      revisionNumber: 1,
      workCompleted: "Completed full QA sweep",
      progressPercent: 100,
      hoursSpent: 3,
      submittedAtMillis: Date.now() - 3000,
      reviewStatus: "PENDING",
      createdAt: pastDate(3000),
      updatedAt: pastDate(3000),
    })
  );

  // Alice CANNOT self-grade assignment obtainedMarks
  await assertFails(
    assignRefAlice.update({
      obtainedMarks: 95,
      updatedAt: pastDate(2500),
    })
  );

  // 4. Admin saves obtainedMarks = 85 WITHOUT approving (reviewStatus & approvalStatus stay PENDING)
  const subRefAdmin = owner.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_graded_1").collection("submissions").doc("sub_alice_1");
  await assertSucceeds(
    subRefAdmin.update({
      obtainedMarks: 85,
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    assignRefAdmin.update({
      obtainedMarks: 85,
      approvalStatus: "PENDING",
      updatedAt: pastDate(2000),
    })
  );

  // Out-of-bounds obtainedMarks (> 10000 or < 0) rejected
  await assertFails(
    subRefAdmin.update({
      obtainedMarks: 10001,
      updatedAt: pastDate(1500),
    })
  );
});

test("v1.0.9 rules: task manualPriority/startTime/accessWindow lock, LEADERBOARD_MANUAL adjustments, and Daily Update Admin review + attachments", async () => {
  await seedTeamAndMembers();
  const owner = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin@teamflow.app",
    email_verified: true,
  }).firestore();
  const alice = testEnv.authenticatedContext(MEMBER_A_UID, {
    email: "alice@teamflow.app",
    email_verified: true,
  }).firestore();
  const bob = testEnv.authenticatedContext(MEMBER_B_UID, {
    email: "bob@teamflow.app",
    email_verified: true,
  }).firestore();
  const ts = pastDate(5000);
  const now = Date.now();

  // 1. Task with manualPriority, startTime, estimatedHours = 0 (no access window lock), and locked expired task
  await assertSucceeds(
    owner.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_v109_open").set({
      teamId: TEAM_ID,
      adminUid: ADMIN_UID,
      title: "Open Window Task",
      category: "Engineering",
      priority: "LOW",
      manualPriority: "LOW",
      status: "ASSIGNED",
      assigneeUids: [MEMBER_A_UID],
      assigneeNames: ["Alice"],
      createdByUid: ADMIN_UID,
      createdByName: "Admin Lead",
      startDate: "2026-12-09",
      startTime: "09:00",
      dueDate: "2026-12-10",
      dueTime: "18:00",
      estimatedHours: 0,
      loggedHours: 0,
      progressPercent: 0,
      assignedAtMillis: now - 7_200_000,
      deadlineAtMillis: now + 86_400_000,
      accessWindowExpiresAtMillis: 0,
      maxPoints: 50,
      archived: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Expired unopened task blocks Alice from marking seen or starting or submitting
  await assertSucceeds(
    owner.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_v109_locked").set({
      teamId: TEAM_ID,
      adminUid: ADMIN_UID,
      title: "Expired Unopened Task",
      category: "Engineering",
      priority: "MEDIUM",
      manualPriority: "MEDIUM",
      status: "ASSIGNED",
      assigneeUids: [MEMBER_A_UID],
      assigneeNames: ["Alice"],
      createdByUid: ADMIN_UID,
      createdByName: "Admin Lead",
      startDate: "2026-12-09",
      startTime: "09:00",
      dueDate: "2026-12-10",
      dueTime: "18:00",
      estimatedHours: 1,
      loggedHours: 0,
      progressPercent: 0,
      assignedAtMillis: now - 7_200_000,
      deadlineAtMillis: now + 86_400_000,
      accessWindowExpiresAtMillis: now - 60_000,
      maxPoints: 50,
      archived: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    owner.collection("teams").doc(TEAM_ID).collection("task_assignments").doc(`task_v109_locked_${MEMBER_A_UID}`).set({
      teamId: TEAM_ID,
      taskId: "task_v109_locked",
      taskTitle: "Expired Unopened Task",
      adminUid: ADMIN_UID,
      memberUid: MEMBER_A_UID,
      memberName: "Alice",
      assignmentStatus: "ASSIGNED",
      workStatus: "NOT_STARTED",
      progressPercent: 0,
      loggedHours: 0,
      submissionStatus: "NOT_SUBMITTED",
      submissionCount: 0,
      assignedAtMillis: now - 7_200_000,
      deadlineAtMillis: now + 86_400_000,
      maxPoints: 50,
      autoPoints: 0,
      finalPoints: 0,
      approvalStatus: "NOT_SUBMITTED",
      proofStatus: "NONE",
      proofCount: 0,
      seen: false,
      seenAtMillis: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("task_assignments").doc(`task_v109_locked_${MEMBER_A_UID}`).update({
      seen: true,
      seenAtMillis: now,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_v109_locked").update({
      status: "IN_PROGRESS",
      progressPercent: 10,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_v109_locked").collection("submissions").doc("sub_locked").set({
      teamId: TEAM_ID,
      taskId: "task_v109_locked",
      adminUid: ADMIN_UID,
      memberUid: MEMBER_A_UID,
      memberName: "Alice",
      assigneeUids: [MEMBER_A_UID],
      revisionNumber: 1,
      workCompleted: "Late attempt",
      progressPercent: 100,
      hoursSpent: 1,
      reviewStatus: "PENDING",
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Member cannot set manualPriority directly
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_v109_open").update({
      manualPriority: "URGENT",
      updatedAt: pastDate(1000),
    })
  );

  // If Alice already opened & saw the task before window expiry, she CAN continue updating it
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore()
      .collection("teams").doc(TEAM_ID)
      .collection("task_assignments").doc(`task_v109_locked_${MEMBER_A_UID}`)
      .update({ seen: true, seenAtMillis: now - 120_000 });
  });
  await assertSucceeds(
    alice.collection("teams").doc(TEAM_ID).collection("tasks").doc("task_v109_locked").update({
      status: "IN_PROGRESS",
      progressPercent: 25,
      updatedAt: pastDate(500),
    })
  );

  // 2. LEADERBOARD_MANUAL point adjustments (positive & negative delta by admin allowed; member blocked; immutable)
  const lbAdjRef = owner.collection("teams").doc(TEAM_ID).collection("point_adjustments").doc("adj_lb_1");
  await assertSucceeds(
    lbAdjRef.set({
      teamId: TEAM_ID,
      taskId: "LEADERBOARD_MANUAL",
      taskTitle: "Leaderboard Manual Adjustment",
      adjustmentType: "LEADERBOARD_MANUAL",
      deltaPoints: -5,
      memberUid: MEMBER_A_UID,
      memberName: "Alice",
      adminUid: ADMIN_UID,
      previousPoints: 20,
      originalAutoPoints: 0,
      adjustedPoints: 15,
      finalPoints: 15,
      reason: "Late daily update penalty deduction",
      adjustedByUid: ADMIN_UID,
      adjustedByName: "Admin Lead",
      createdAt: pastDate(1000),
    })
  );
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("point_adjustments").doc("adj_lb_forge").set({
      teamId: TEAM_ID,
      taskId: "LEADERBOARD_MANUAL",
      taskTitle: "Leaderboard Manual Adjustment",
      adjustmentType: "LEADERBOARD_MANUAL",
      deltaPoints: 100,
      memberUid: MEMBER_A_UID,
      memberName: "Alice",
      adminUid: ADMIN_UID,
      previousPoints: 15,
      originalAutoPoints: 0,
      adjustedPoints: 115,
      finalPoints: 115,
      reason: "Self bonus",
      adjustedByUid: MEMBER_A_UID,
      adjustedByName: "Alice",
      createdAt: pastDate(900),
    })
  );
  await assertFails(lbAdjRef.update({ deltaPoints: 50 }));

  // 3. Daily Update with timeliness, attachment metadata & Admin Approve/Reject workflow
  const duRefAlice = alice.collection("teams").doc(TEAM_ID).collection("daily_updates").doc("du_v109_1");
  const duRefOwner = owner.collection("teams").doc(TEAM_ID).collection("daily_updates").doc("du_v109_1");
  const duRefBob = bob.collection("teams").doc(TEAM_ID).collection("daily_updates").doc("du_v109_1");

  // Member cannot pre-approve on create
  await assertFails(
    alice.collection("teams").doc(TEAM_ID).collection("daily_updates").doc("du_v109_forged").set({
      teamId: TEAM_ID,
      adminUid: ADMIN_UID,
      memberUid: MEMBER_A_UID,
      memberName: "Alice",
      date: "2026-12-09",
      completedToday: "Done",
      hoursWorked: 4,
      revisionCount: 1,
      submittedAtMillis: now - 3000,
      approvalStatus: "APPROVED",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Member creates valid daily update with attachment metadata and PENDING status
  await assertSucceeds(
    duRefAlice.set({
      teamId: TEAM_ID,
      adminUid: ADMIN_UID,
      memberUid: MEMBER_A_UID,
      memberName: "Alice",
      date: "2026-12-09",
      completedToday: "Completed sprint verification and uploaded summary PDF",
      hoursWorked: 6.5,
      revisionCount: 1,
      submittedAtMillis: now - 3000,
      approvalStatus: "PENDING",
      attachmentName: "daily_summary.pdf",
      attachmentUrl: "https://firebasestorage.googleapis.com/v0/b/demo/o/daily_summary.pdf",
      attachmentStoragePath: `teams/${TEAM_ID}/daily_updates/du_v109_1_daily_summary.pdf`,
      attachmentMimeType: "application/pdf",
      attachmentSizeBytes: 120400,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Member cannot self-approve own daily update, and fellow member Bob cannot review it
  await assertFails(
    duRefAlice.update({
      approvalStatus: "APPROVED",
      reviewFeedback: "Self approved",
      reviewedByUid: MEMBER_A_UID,
      reviewedByName: "Alice",
      reviewedAtMillis: now,
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(
    duRefBob.update({
      approvalStatus: "APPROVED",
      reviewFeedback: "Peer approved",
      reviewedByUid: MEMBER_B_UID,
      reviewedByName: "Bob",
      reviewedAtMillis: now,
      updatedAt: pastDate(2000),
    })
  );

  // Admin approves Daily Update and dispatches DAILY_UPDATE_APPROVED notification
  await assertSucceeds(
    duRefOwner.update({
      approvalStatus: "APPROVED",
      reviewFeedback: "Solid work and clear proof attached.",
      reviewedByUid: ADMIN_UID,
      reviewedByName: "Admin Lead",
      reviewedAtMillis: now,
      updatedAt: pastDate(1500),
    })
  );
  await assertSucceeds(
    owner.collection("teams").doc(TEAM_ID).collection("notifications").doc("notif_du_approved").set({
      teamId: TEAM_ID,
      recipientUid: MEMBER_A_UID,
      adminUid: ADMIN_UID,
      type: "DAILY_UPDATE_APPROVED",
      title: "Daily Update Approved (2026-12-09)",
      message: "Solid work and clear proof attached.",
      targetType: "DAILY_UPDATE",
      targetId: "du_v109_1",
      read: false,
      actorName: "Admin Lead",
      createdAt: pastDate(1400),
      updatedAt: pastDate(1400),
    })
  );
});




