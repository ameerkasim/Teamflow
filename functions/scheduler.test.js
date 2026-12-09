const { test, describe } = require("node:test");
const assert = require("node:assert");
const {
  resolveTargetMembers,
  calculateTaskDeadline,
} = require("./scheduledTaskHelpers");

describe("Scheduled Task Targeting & Resolution", () => {
  const mockMembers = [
    {
      uid: "user_cse_1",
      displayName: "Arun Kumar",
      email: "arun@issac.edu",
      jobTitle: "CSE - 3rd Year - Sec A",
      bio: "B.Tech Computer Science and Engineering",
      skills: ["React", "Python"],
      accountStatus: "ACTIVE",
    },
    {
      uid: "user_ece_1",
      displayName: "Priya Sharma",
      email: "priya@issac.edu",
      jobTitle: "ECE - 2nd Year - Sec B",
      bio: "Electronics and Communication Engineering",
      skills: ["VLSI", "Embedded"],
      accountStatus: "ACTIVE",
    },
    {
      uid: "user_cse_2",
      displayName: "Karthik Raja",
      email: "karthik@issac.edu",
      jobTitle: "CSE - 3rd Year - Sec B",
      bio: "Computer Science",
      skills: ["Kotlin", "Android"],
      accountStatus: "ACTIVE",
    },
    {
      uid: "user_deactivated",
      displayName: "Former Student",
      email: "old@issac.edu",
      jobTitle: "CSE - 3rd Year",
      accountStatus: "DEACTIVATED",
    },
  ];

  test("TargetMode ALL selects all active members excluding deactivated", () => {
    const targets = resolveTargetMembers({ targetMode: "ALL" }, mockMembers);
    assert.strictEqual(targets.length, 3);
    assert.deepStrictEqual(
      targets.map((t) => t.uid),
      ["user_cse_1", "user_ece_1", "user_cse_2"]
    );
  });

  test("TargetMode INDIVIDUAL selects only specified UIDs", () => {
    const targets = resolveTargetMembers(
      { targetMode: "INDIVIDUAL", targetMemberUids: ["user_ece_1"] },
      mockMembers
    );
    assert.strictEqual(targets.length, 1);
    assert.strictEqual(targets[0].uid, "user_ece_1");
  });

  test("TargetMode DEPARTMENT filters by department keyword", () => {
    const targets = resolveTargetMembers(
      { targetMode: "DEPARTMENT", targetDepartments: ["ECE"] },
      mockMembers
    );
    assert.strictEqual(targets.length, 1);
    assert.strictEqual(targets[0].displayName, "Priya Sharma");
  });

  test("TargetMode ACADEMIC_YEAR filters by year", () => {
    const targets = resolveTargetMembers(
      { targetMode: "ACADEMIC_YEAR", targetAcademicYears: ["3rd Year"] },
      mockMembers
    );
    assert.strictEqual(targets.length, 2);
    assert.deepStrictEqual(
      targets.map((t) => t.uid),
      ["user_cse_1", "user_cse_2"]
    );
  });

  test("TargetMode SECTION filters by section identifier", () => {
    const targets = resolveTargetMembers(
      { targetMode: "SECTION", targetSections: ["Sec A"] },
      mockMembers
    );
    assert.strictEqual(targets.length, 1);
    assert.strictEqual(targets[0].uid, "user_cse_1");
  });

  test("Excludes OWNER and ADMIN accounts from scheduled task targeting", () => {
    const withAdmins = [
      ...mockMembers,
      {
        uid: "owner_1",
        displayName: "Dr. Issac (Owner)",
        email: "owner@issac.edu",
        role: "OWNER",
        jobTitle: "CSE - 3rd Year - Sec A",
        accountStatus: "ACTIVE",
      },
      {
        uid: "admin_1",
        displayName: "Faculty Admin",
        email: "faculty@issac.edu",
        role: "ADMIN",
        jobTitle: "CSE - 3rd Year - Sec A",
        accountStatus: "ACTIVE",
      },
    ];
    const allTargets = resolveTargetMembers({ targetMode: "ALL" }, withAdmins);
    assert.deepStrictEqual(
      allTargets.map((t) => t.uid),
      ["user_cse_1", "user_ece_1", "user_cse_2"]
    );
    const deptTargets = resolveTargetMembers(
      { targetMode: "DEPARTMENT", targetDepartments: ["CSE"] },
      withAdmins
    );
    assert.deepStrictEqual(
      deptTargets.map((t) => t.uid),
      ["user_cse_1", "user_cse_2"]
    );
  });
});

describe("Scheduled Task Deadline Calculation", () => {
  test("Calculates deadline from dueDurationHours in IST across day boundary", () => {
    // 2026-04-10 22:00:00 IST == 2026-04-10 16:30:00 UTC
    const publishMillis = Date.UTC(2026, 3, 10, 16, 30, 0);
    const res = calculateTaskDeadline({ dueDurationHours: 6 }, publishMillis);
    assert.strictEqual(res.deadlineAtMillis, publishMillis + 6 * 3600 * 1000);
    assert.strictEqual(res.dueDate, "2026-04-11");
    assert.strictEqual(res.dueTime, "04:00");
  });

  test("Parses explicit dueDate and dueTime in IST", () => {
    const baseMillis = 1773000000000;
    const res = calculateTaskDeadline(
      { dueDate: "2026-04-15", dueTime: "18:00" },
      baseMillis
    );
    assert.strictEqual(res.dueDate, "2026-04-15");
    assert.strictEqual(res.dueTime, "18:00");
    assert.ok(res.deadlineAtMillis > baseMillis);
  });
});

describe("Atomic Scheduled Task Publication & Idempotency", () => {
  const { publishSingleScheduledTask } = require("./scheduledTaskHelpers");

  function createInMemoryFirestore(initialDocs) {
    const store = new Map(Object.entries(initialDocs));
    let autoIdCounter = 1;

    function makeDocRef(path) {
      return {
        id: path.split("/").pop(),
        path,
        collection(sub) {
          return makeColRef(`${path}/${sub}`);
        },
        async get() {
          const data = store.get(path);
          return {
            id: path.split("/").pop(),
            exists: data !== undefined,
            data: () => (data ? { ...data } : undefined),
          };
        },
        async update(fields) {
          const prev = store.get(path) || {};
          store.set(path, { ...prev, ...fields });
        },
        async set(fields, opts) {
          if (opts && opts.merge) {
            const prev = store.get(path) || {};
            store.set(path, { ...prev, ...fields });
          } else {
            store.set(path, { ...fields });
          }
        },
      };
    }

    function makeColRef(colPath) {
      return {
        doc(id) {
          const docId = id || `auto_${autoIdCounter++}`;
          return makeDocRef(`${colPath}/${docId}`);
        },
        async get() {
          const prefix = `${colPath}/`;
          const docs = [];
          for (const [k, v] of store.entries()) {
            if (k.startsWith(prefix) && !k.slice(prefix.length).includes("/")) {
              docs.push({ id: k.slice(prefix.length), data: () => ({ ...v }) });
            }
          }
          return { docs, empty: docs.length === 0, size: docs.length };
        },
      };
    }

    return {
      store,
      collection(name) {
        return makeColRef(name);
      },
      async runTransaction(fn) {
        const ops = [];
        const tx = {
          get: (ref) => ref.get(),
          set: (ref, data, opts) => ops.push(() => ref.set(data, opts)),
          update: (ref, data) => ops.push(() => ref.update(data)),
        };
        const result = await fn(tx);
        for (const op of ops) await op();
        return result;
      },
      batch() {
        const ops = [];
        return {
          set: (ref, data, opts) => ops.push(() => ref.set(data, opts)),
          update: (ref, data) => ops.push(() => ref.update(data)),
          async commit() {
            for (const op of ops) await op();
          },
        };
      },
    };
  }

  test("Publishes once, creates task + assignments + notifications, and blocks duplicate publish via lock", async () => {
    const db = createInMemoryFirestore({
      "teams/team_1": { name: "ISSAC Lab", adminUid: "admin_1" },
      "teams/team_1/members/admin_1": {
        uid: "admin_1",
        displayName: "Prof. Issac",
        role: "OWNER",
        accountStatus: "ACTIVE",
      },
      "teams/team_1/members/stu_1": {
        uid: "stu_1",
        displayName: "Alice",
        email: "alice@issac.edu",
        role: "MEMBER",
        jobTitle: "CSE - 3rd Year - Sec A",
        accountStatus: "ACTIVE",
      },
      "teams/team_1/scheduled_tasks/sched_1": {
        teamId: "team_1",
        adminUid: "admin_1",
        title: "Automated Lab Assignment",
        description: "Build microservice",
        category: "Lab",
        priority: "HIGH",
        status: "PENDING",
        createdByUid: "admin_1",
        createdByName: "Prof. Issac",
        targetMode: "DEPARTMENT",
        targetDepartments: ["CSE"],
        dueDurationHours: 24,
        estimatedHours: 3,
        maxPoints: 100,
      },
    });

    const publishMillis = Date.UTC(2026, 4, 1, 3, 30, 0); // 09:00 IST
    const first = await publishSingleScheduledTask(db, "team_1", "sched_1", publishMillis);
    assert.strictEqual(first.success, true);
    assert.strictEqual(first.assigneeCount, 1);

    const schedAfter = db.store.get("teams/team_1/scheduled_tasks/sched_1");
    assert.strictEqual(schedAfter.status, "PUBLISHED");
    assert.strictEqual(schedAfter.publishedTaskId, first.taskId);

    const lockAfter = db.store.get("_schedule_locks/team_1_sched_1");
    assert.strictEqual(lockAfter.status, "COMPLETED");

    const taskCreated = db.store.get(`teams/team_1/tasks/${first.taskId}`);
    assert.strictEqual(taskCreated.title, "Automated Lab Assignment");
    assert.deepStrictEqual(taskCreated.assigneeUids, ["stu_1"]);

    const assignmentCreated = db.store.get(`teams/team_1/task_assignments/${first.taskId}_stu_1`);
    assert.strictEqual(assignmentCreated.memberUid, "stu_1");

    // Second invocation must be blocked idempotently
    const second = await publishSingleScheduledTask(db, "team_1", "sched_1", publishMillis + 60000);
    assert.strictEqual(second.success, false);
  });

  test("Preserves estimatedHours=0 with accessWindowExpiresAtMillis=0 and populates startTime & manualPriority", async () => {
    const db = createInMemoryFirestore({
      "teams/team_1": { name: "ISSAC Lab", adminUid: "admin_1" },
      "teams/team_1/members/stu_1": {
        uid: "stu_1",
        displayName: "Alice",
        email: "alice@issac.edu",
        role: "MEMBER",
        accountStatus: "ACTIVE",
      },
      "teams/team_1/scheduled_tasks/sched_zero": {
        teamId: "team_1",
        adminUid: "admin_1",
        title: "Open Window Reading",
        category: "Reading",
        priority: "LOW",
        status: "PENDING",
        createdByUid: "admin_1",
        createdByName: "Prof. Issac",
        targetMode: "ALL",
        dueDurationHours: 24,
        estimatedHours: 0,
        maxPoints: 20,
      },
    });
    const publishMillis = Date.UTC(2026, 4, 1, 3, 30, 0);
    const res = await publishSingleScheduledTask(db, "team_1", "sched_zero", publishMillis);
    assert.strictEqual(res.success, true);
    const created = db.store.get(`teams/team_1/tasks/${res.taskId}`);
    assert.strictEqual(created.estimatedHours, 0);
    assert.strictEqual(created.accessWindowExpiresAtMillis, 0);
    assert.strictEqual(created.manualPriority, "LOW");
    assert.strictEqual(created.startTime, "09:00");
  });
});

