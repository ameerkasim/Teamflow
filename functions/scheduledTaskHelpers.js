const { FieldValue } = require("firebase-admin/firestore");

/**
 * Parses target member matching criteria based on workspace member profiles.
 * In ISSAC Team Task Management, member records contain role, displayName, email, jobTitle, bio, skills.
 * Department, academic year, and section can be specified in jobTitle (e.g. "CSE - 3rd Year - Sec A")
 * or matched directly from targetMemberUids.
 */
function resolveTargetMembers(scheduleData, membersList) {
  const targetMode = String(scheduleData.targetMode || "ALL").toUpperCase();
  const activeMembers = membersList.filter((m) => {
    if (!m || !m.uid || m.accountStatus === "DEACTIVATED") return false;
    const role = String(m.role || "MEMBER").toUpperCase();
    return role === "MEMBER";
  });

  if (targetMode === "ALL") {
    return activeMembers.map((m) => ({
      uid: m.uid,
      displayName: m.displayName || m.email || "Member",
      email: m.email || "",
    }));
  }

  if (targetMode === "INDIVIDUAL") {
    const targetUids = new Set(
      Array.isArray(scheduleData.targetMemberUids) ? scheduleData.targetMemberUids : []
    );
    return activeMembers
      .filter((m) => targetUids.has(m.uid))
      .map((m) => ({
        uid: m.uid,
        displayName: m.displayName || m.email || "Member",
        email: m.email || "",
      }));
  }

  const depts = new Set(
    (Array.isArray(scheduleData.targetDepartments) ? scheduleData.targetDepartments : [])
      .map((d) => String(d).trim().toUpperCase())
      .filter(Boolean)
  );

  const years = new Set(
    (Array.isArray(scheduleData.targetAcademicYears) ? scheduleData.targetAcademicYears : [])
      .map((y) => String(y).trim().toUpperCase())
      .filter(Boolean)
  );

  const sections = new Set(
    (Array.isArray(scheduleData.targetSections) ? scheduleData.targetSections : [])
      .map((s) => String(s).trim().toUpperCase())
      .filter(Boolean)
  );

  return activeMembers
    .filter((m) => {
      const bioText = `${m.jobTitle || ""} ${m.bio || ""} ${(m.skills || []).join(" ")}`.toUpperCase();

      let matchDept = depts.size === 0;
      if (depts.size > 0) {
        for (const dept of depts) {
          if (bioText.includes(dept)) {
            matchDept = true;
            break;
          }
        }
      }

      let matchYear = years.size === 0;
      if (years.size > 0) {
        for (const year of years) {
          if (bioText.includes(year)) {
            matchYear = true;
            break;
          }
        }
      }

      let matchSection = sections.size === 0;
      if (sections.size > 0) {
        for (const sec of sections) {
          if (bioText.includes(sec)) {
            matchSection = true;
            break;
          }
        }
      }

      if (targetMode === "DEPARTMENT") return matchDept;
      if (targetMode === "ACADEMIC_YEAR") return matchYear;
      if (targetMode === "SECTION") return matchSection;

      // Combined or custom filter
      return matchDept && matchYear && matchSection;
    })
    .map((m) => ({
      uid: m.uid,
      displayName: m.displayName || m.email || "Member",
      email: m.email || "",
    }));
}

/**
 * Calculates deadlineAtMillis, dueDate, and dueTime based on publication timestamp and schedule configuration.
 */
function calculateTaskDeadline(scheduleData, publishDateMillis) {
  const publishDate = new Date(publishDateMillis);
  const dueDurationHours = Number(scheduleData.dueDurationHours);

  if (dueDurationHours > 0) {
    const deadlineMillis = publishDateMillis + dueDurationHours * 3600 * 1000;
    const deadlineDate = new Date(deadlineMillis);
    // Format in Asia/Kolkata (IST - UTC+5:30)
    const istOffset = 5.5 * 60 * 60 * 1000;
    const istDate = new Date(deadlineMillis + istOffset);
    const yyyy = istDate.getUTCFullYear();
    const mm = String(istDate.getUTCMonth() + 1).padStart(2, "0");
    const dd = String(istDate.getUTCDate()).padStart(2, "0");
    const hh = String(istDate.getUTCHours()).padStart(2, "0");
    const min = String(istDate.getUTCMinutes()).padStart(2, "0");

    return {
      deadlineAtMillis: deadlineMillis,
      dueDate: `${yyyy}-${mm}-${dd}`,
      dueTime: `${hh}:${min}`,
    };
  }

  if (scheduleData.dueDate) {
    const dueTime = scheduleData.dueTime || "23:59";
    const [hh, min] = dueTime.split(":").map(Number);
    const [yyyy, mm, dd] = scheduleData.dueDate.split("-").map(Number);
    // Parse considering IST offset
    const utcMillis = Date.UTC(yyyy, mm - 1, dd, hh || 23, min || 59) - 5.5 * 3600 * 1000;
    return {
      deadlineAtMillis: Math.max(utcMillis, publishDateMillis + 3600 * 1000),
      dueDate: scheduleData.dueDate,
      dueTime,
    };
  }

  // Default: 24 hours from publish
  const defaultDeadline = publishDateMillis + 24 * 3600 * 1000;
  const istOffset = 5.5 * 60 * 60 * 1000;
  const istDate = new Date(defaultDeadline + istOffset);
  const yyyy = istDate.getUTCFullYear();
  const mm = String(istDate.getUTCMonth() + 1).padStart(2, "0");
  const dd = String(istDate.getUTCDate()).padStart(2, "0");

  return {
    deadlineAtMillis: defaultDeadline,
    dueDate: `${yyyy}-${mm}-${dd}`,
    dueTime: "17:00",
  };
}

/**
 * Core atomic publication logic for a single scheduled task.
 * Thread-safe with idempotent lock doc in `_schedule_locks`.
 */
async function publishSingleScheduledTask(db, teamId, scheduleId, nowMillis = Date.now()) {
  const lockRef = db.collection("_schedule_locks").doc(`${teamId}_${scheduleId}`);
  const teamRef = db.collection("teams").doc(teamId);
  const scheduleRef = teamRef.collection("scheduled_tasks").doc(scheduleId);

  // 1. Acquire execution lock in transaction
  const lockAcquired = await db.runTransaction(async (tx) => {
    const lockSnap = await tx.get(lockRef);
    if (lockSnap.exists) {
      const data = lockSnap.data();
      if (data.status === "COMPLETED" || data.status === "PROCESSING") {
        return false;
      }
    }

    const schedSnap = await tx.get(scheduleRef);
    if (!schedSnap.exists) {
      throw new Error(`Scheduled task ${scheduleId} not found.`);
    }

    const scheduleData = schedSnap.data();
    if (scheduleData.status !== "PENDING") {
      return false;
    }

    tx.set(lockRef, {
      teamId,
      scheduleId,
      status: "PROCESSING",
      acquiredAt: FieldValue.serverTimestamp(),
    });

    tx.update(scheduleRef, {
      status: "PUBLISHING",
      updatedAt: FieldValue.serverTimestamp(),
    });

    return true;
  });

  if (!lockAcquired) {
    return { success: false, reason: "Task already published or locked by another worker." };
  }

  try {
    // 2. Fetch full schedule record and team members
    const [schedSnap, teamSnap, membersSnap] = await Promise.all([
      scheduleRef.get(),
      teamRef.get(),
      teamRef.collection("members").get(),
    ]);

    const scheduleData = schedSnap.data() || {};
    const teamData = teamSnap.data() || {};
    const membersList = membersSnap.docs.map((d) => d.data());

    // 3. Resolve target students / assignees
    const targets = resolveTargetMembers(scheduleData, membersList);
    if (targets.length === 0) {
      const failureReason = "No eligible active members found matching targeting criteria.";
      await Promise.all([
        scheduleRef.update({
          status: "FAILED",
          failureReason,
          updatedAt: FieldValue.serverTimestamp(),
        }),
        lockRef.set(
          { status: "FAILED", failureReason, updatedAt: FieldValue.serverTimestamp() },
          { merge: true }
        ),
      ]);
      return { success: false, reason: failureReason };
    }

    // 4. Calculate deadline
    const { deadlineAtMillis, dueDate, dueTime } = calculateTaskDeadline(scheduleData, nowMillis);

    const istOffset = 5.5 * 60 * 60 * 1000;
    const istNow = new Date(nowMillis + istOffset);
    const startDate = `${istNow.getUTCFullYear()}-${String(istNow.getUTCMonth() + 1).padStart(2, "0")}-${String(istNow.getUTCDate()).padStart(2, "0")}`;
    const startTime = scheduleData.startTime
      ? String(scheduleData.startTime).slice(0, 12)
      : `${String(istNow.getUTCHours()).padStart(2, "0")}:${String(istNow.getUTCMinutes()).padStart(2, "0")}`;
    const rawEst = Number(scheduleData.estimatedHours);
    const parsedEstHours =
      Number.isFinite(rawEst) && rawEst >= 0
        ? Math.min(500, Math.round(rawEst * 100) / 100)
        : 1;
    const accessWindowExpiresAtMillis =
      parsedEstHours > 0 ? Math.round(nowMillis + parsedEstHours * 3600 * 1000) : 0;

    const assigneeUids = targets.map((t) => t.uid);
    const assigneeNames = targets.map((t) => t.displayName);

    // 5. Generate new task document in `teams/{teamId}/tasks`
    const taskRef = teamRef.collection("tasks").doc();
    const taskId = taskRef.id;

    const taskPayload = {
      teamId,
      adminUid: scheduleData.adminUid || teamData.adminUid,
      title: scheduleData.title,
      description: scheduleData.description || "",
      descriptionImageUrls: [],
      instructions: scheduleData.instructions || "",
      category: scheduleData.category || "General",
      tags: Array.isArray(scheduleData.tags) ? scheduleData.tags : [],
      priority: scheduleData.priority || "MEDIUM",
      manualPriority: scheduleData.priority || "MEDIUM",
      status: "ASSIGNED",
      assigneeUids,
      assigneeNames,
      createdByUid: scheduleData.createdByUid,
      createdByName: scheduleData.createdByName,
      startDate,
      startTime,
      dueDate,
      dueTime,
      estimatedHours: parsedEstHours,
      loggedHours: 0,
      progressPercent: 0,
      assignedAtMillis: nowMillis,
      deadlineAtMillis,
      accessWindowExpiresAtMillis,
      maxPoints: Number(scheduleData.maxPoints) || 100,
      archived: false,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    };

    if (scheduleData.aiEvaluationConfig && scheduleData.aiEvaluationConfig.enabled === true) {
      taskPayload.aiEvaluationConfig = scheduleData.aiEvaluationConfig;
    }

    // 6. Write Task, Task Assignments, and Notifications in batch
    const batch = db.batch();
    batch.set(taskRef, taskPayload);

    for (const target of targets) {
      const assignmentRef = teamRef.collection("task_assignments").doc(`${taskId}_${target.uid}`);
      batch.set(assignmentRef, {
        teamId,
        taskId,
        taskTitle: scheduleData.title,
        adminUid: scheduleData.adminUid || teamData.adminUid,
        memberUid: target.uid,
        memberName: target.displayName,
        memberEmail: target.email,
        assignmentStatus: "ASSIGNED",
        workStatus: "NOT_STARTED",
        progressPercent: 0,
        loggedHours: 0,
        submissionStatus: "NOT_SUBMITTED",
        submissionCount: 0,
        assignedAtMillis: nowMillis,
        deadlineAtMillis,
        maxPoints: Number(scheduleData.maxPoints) || 100,
        autoPoints: 0,
        finalPoints: 0,
        approvalStatus: "NOT_SUBMITTED",
        proofStatus: "NONE",
        proofCount: 0,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });

      const notifRef = teamRef.collection("notifications").doc();
      batch.set(notifRef, {
        teamId,
        recipientUid: target.uid,
        adminUid: scheduleData.adminUid || teamData.adminUid,
        type: "TASK_ASSIGNED",
        title: `New Task Assigned: ${scheduleData.title}`,
        message: `You have been assigned to "${scheduleData.title}". Deadline: ${dueDate} ${dueTime}.`,
        targetType: "TASK",
        targetId: taskId,
        read: false,
        actorName: scheduleData.createdByName || "Faculty Admin",
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });
    }

    // 7. Mark schedule as PUBLISHED
    batch.update(scheduleRef, {
      status: "PUBLISHED",
      publishedTaskId: taskId,
      publishedAtMillis: nowMillis,
      updatedAt: FieldValue.serverTimestamp(),
    });

    batch.set(
      lockRef,
      {
        status: "COMPLETED",
        publishedTaskId: taskId,
        assigneeCount: targets.length,
        completedAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    await batch.commit();

    return {
      success: true,
      taskId,
      assigneeCount: targets.length,
      title: scheduleData.title,
    };
  } catch (err) {
    const errMsg = err instanceof Error ? err.message : String(err);
    await Promise.all([
      scheduleRef.update({
        status: "FAILED",
        failureReason: errMsg.slice(0, 500),
        updatedAt: FieldValue.serverTimestamp(),
      }),
      lockRef.set(
        { status: "FAILED", failureReason: errMsg.slice(0, 500), updatedAt: FieldValue.serverTimestamp() },
        { merge: true }
      ),
    ]).catch(() => {});
    throw err;
  }
}

module.exports = {
  resolveTargetMembers,
  calculateTaskDeadline,
  publishSingleScheduledTask,
};
