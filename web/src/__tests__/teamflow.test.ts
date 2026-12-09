import { describe, expect, it } from 'vitest';
import {
  calculateAutoEarnedPoints,
  calculateMaxPoints,
  computeLeaderboard,
  computeTaskStatusBarData,
  effectiveAccessWindowExpiresAtMillis,
  effectiveObtainedMarks,
  effectiveTaskPriority,
  extractYearFromSkills,
  formatObtainedOverTotal,
  isTaskAccessWindowLockedForMember,
  mergeYearIntoSkills,
} from '../utils/analyticsAndPoints';
import { WEB_APP_VERSION } from '../firebase/config';
import QRCode from 'qrcode';
import { extractTokenFromInput, hashToken, maskEmail } from '../utils/inviteTokens';
import {
  decodeTeamFlowInviteFromRgba,
  extractInviteTokenFromQrPayload,
  validateQrImageFile,
} from '../utils/qrImageDecoder';
import {
  computeDailyUpdateTimeliness,
  dailyUpdateDeadlineMillis,
  formatDurationMillis,
  istDateString,
  istTimeString,
  parseIstDateTimeToMillis,
} from '../utils/istTime';
import { buildManualPublishScheduleMetadata } from '../utils/scheduledTaskUtils';
import { computeTaskProgressMetrics } from '../components/Charts';
import { filterAndPaginateProofs } from '../components/ViewAllProofsModal';
import { validateTaskOrWorkspaceFile } from '../utils/attachments';
import { buildReportDocxBytes, buildReportXlsxArrayBuffer } from '../utils/reportExport';
import { filterWorkPreviews, parseEstimatedHours } from '../services/taskService';
import { isEditableTarget, resolveGoToSectionShortcut } from '../utils/keyboardShortcuts';
import {
  buildPushDeepLinkParams,
  buildWebFcmTokenDoc,
  hashWebPushToken,
  hashWebPushTokenSync,
  markNotificationDisplayed,
  parsePushDeepLinkFromSearch,
  parsePushDeepLinkPayload,
  resolveWebNotificationSection,
  wasNotificationDisplayed,
} from '../services/pushNotificationService';
import {
  isTeamOwner,
  isTeamPrivileged,
  type PointAdjustment,
  type PointTransaction,
  type TaskAssignment,
  type TaskAttachment,
  type TaskItem,
  type Team,
  type TeamMember,
  type WorkPreviewItem,
} from '../types/models';

describe('TeamFlow Web Core Domain Logic', () => {
  it('computes max and auto-earned points identically to Android PointsCalculator', () => {
    const start = Date.UTC(2026, 0, 1, 0, 0, 0);
    const deadline = start + 10 * 3_600_000; // 10 hours -> maxPoints = 5.0

    expect(calculateMaxPoints(start, deadline)).toBe(5);
    expect(calculateAutoEarnedPoints(start, deadline, start + 2 * 3_600_000)).toBe(4);
    expect(calculateAutoEarnedPoints(start, deadline, deadline + 1000)).toBe(0);
  });

  it('excludes Owner/Admins and Deactivated members from Leaderboard', () => {
    const team: Team = {
      id: 't1',
      name: 'Core',
      timezone: 'Asia/Kolkata',
      adminUid: 'owner1',
      adminEmail: 'owner@test.com',
      ownerUid: 'owner1',
      ownerEmail: 'owner@test.com',
      adminUids: ['owner1', 'admin1'],
      pendingAdminEmails: [],
      memberUids: ['owner1', 'admin1', 'm1', 'm2', 'm3'],
      memberEmails: [],
      weeklyTargetHours: 40,
      allowSelfRevision: true,
    };
    const members: TeamMember[] = [
      {
        teamId: 't1',
        uid: 'owner1',
        adminUid: 'owner1',
        email: 'owner@test.com',
        displayName: 'Owner',
        role: 'OWNER',
        accountStatus: 'ACTIVE',
        skills: [],
        achievements: [],
        workSamples: [],
        totalFinalizedPoints: 50,
      },
      {
        teamId: 't1',
        uid: 'm1',
        adminUid: 'owner1',
        email: 'alice@test.com',
        displayName: 'Alice',
        role: 'MEMBER',
        accountStatus: 'ACTIVE',
        skills: [],
        achievements: [],
        workSamples: [],
        totalFinalizedPoints: 12,
      },
      {
        teamId: 't1',
        uid: 'm2',
        adminUid: 'owner1',
        email: 'bob@test.com',
        displayName: 'Bob',
        role: 'MEMBER',
        accountStatus: 'DEACTIVATED',
        skills: [],
        achievements: [],
        workSamples: [],
        totalFinalizedPoints: 99,
      },
    ];
    const txs: PointTransaction[] = [
      {
        id: 'tx1',
        teamId: 't1',
        taskId: 'task1',
        taskTitle: 'Design',
        adminUid: 'owner1',
        memberUid: 'm1',
        memberName: 'Alice',
        memberUids: ['m1'],
        autoPoints: 10,
        finalPoints: 12,
        assignedAtMillis: 0,
        deadlineAtMillis: 0,
        firstSubmittedAtMillis: 0,
        awardedAtMillis: Date.now(),
      },
    ];

    const lb = computeLeaderboard('LIFETIME', txs, members, team);
    expect(lb).toHaveLength(1);
    expect(lb[0].memberUid).toBe('m1');
    expect(lb[0].totalPoints).toBe(12);
    expect(lb[0].adjustmentDeltaTotal).toBe(2);
  });

  it('extracts invite tokens from https, deep links, and raw tokens & hashes via SHA-256', async () => {
    const token = 'AbCdEf1234567890_XyZ';
    expect(extractTokenFromInput(`https://gen-lang-client-0654512471.web.app/invite?token=${token}`)).toBe(token);
    expect(extractTokenFromInput(`teamflow://invite?token=${token}&dl=abc`)).toBe(token);
    expect(extractTokenFromInput(token)).toBe(token);
    expect(maskEmail('ameer.kasim@gmail.com')).toBe('a****m@gmail.com');

    const hashed = await hashToken(token);
    expect(hashed).toMatch(/^[0-9a-f]{64}$/);
  });

  it('parses IST dates & formats duration cleanly', () => {
    const ms = parseIstDateTimeToMillis('2026-10-15', '18:30');
    expect(ms).toBe(Date.UTC(2026, 9, 15, 13, 0, 0));
    expect(formatDurationMillis(5_400_000)).toBe('1h 30m');
  });

  it('computes horizontal progress metrics, validates multi-format files, exports OOXML DOCX/XLSX, and filters work previews', async () => {
    const sampleTasks: TaskItem[] = [
      {
        id: 't1',
        teamId: 'team1',
        adminUid: 'admin1',
        title: 'Task Assigned',
        descriptionImageUrls: [],
        category: 'General',
        tags: [],
        priority: 'MEDIUM',
        status: 'ASSIGNED',
        assigneeUids: ['u1'],
        assigneeNames: ['Alice'],
        createdByUid: 'admin1',
        createdByName: 'Admin',
        startDate: '2026-12-01',
        dueDate: '2026-12-05',
        dueTime: '18:00',
        estimatedHours: 2,
        loggedHours: 0,
        progressPercent: 0,
        assignedAtMillis: 0,
        deadlineAtMillis: 0,
        maxPoints: 10,
        archived: false,
      },
      {
        id: 't2',
        teamId: 'team1',
        adminUid: 'admin1',
        title: 'Task Approved',
        descriptionImageUrls: [],
        category: 'Engineering',
        tags: [],
        priority: 'MEDIUM',
        status: 'APPROVED',
        assigneeUids: ['u1'],
        assigneeNames: ['Alice'],
        createdByUid: 'admin1',
        createdByName: 'Admin',
        startDate: '2026-12-01',
        dueDate: '2026-12-05',
        dueTime: '18:00',
        estimatedHours: 2,
        loggedHours: 2,
        progressPercent: 100,
        assignedAtMillis: 0,
        deadlineAtMillis: 0,
        maxPoints: 10,
        archived: false,
      },
    ];
    const metrics = computeTaskProgressMetrics(sampleTasks);
    expect(metrics.pendingCount).toBe(1);
    expect(metrics.approvedCount).toBe(1);
    expect(metrics.overallCompletionPercent).toBe(50);

    expect(validateTaskOrWorkspaceFile({ name: 'report.docx', size: 2048 }).extension).toBe('docx');
    expect(validateTaskOrWorkspaceFile({ name: 'bundle.zip', size: 4096 }).extension).toBe('zip');
    expect(() => validateTaskOrWorkspaceFile({ name: 'bad.exe', size: 1024 })).toThrow();
    expect(() => validateTaskOrWorkspaceFile({ name: 'huge.pdf', size: 12 * 1024 * 1024 })).toThrow();

    const team: Team = {
      id: 'team1',
      name: 'CSE III Year',
      workspaceType: 'CLASS',
      timezone: 'Asia/Kolkata',
      adminUid: 'admin1',
      adminEmail: 'admin@test.com',
      adminUids: ['admin1'],
      pendingAdminEmails: [],
      memberUids: ['admin1', 'u1'],
      memberEmails: [],
      weeklyTargetHours: 40,
      allowSelfRevision: true,
    };
    const reportInput = {
      team,
      reportType: 'WEEKLY_TEAM' as const,
      title: 'Weekly Check',
      dateRangeLabel: 'Week 1',
      tasks: sampleTasks,
      dailyUpdates: [],
      members: [],
      generatedByName: 'Admin',
    };
    const docxBytes = await buildReportDocxBytes(reportInput);
    expect(docxBytes.length).toBeGreaterThan(200);
    expect(Array.from(docxBytes.slice(0, 4))).toEqual([0x50, 0x4b, 0x03, 0x04]);

    const xlsxBuf = new Uint8Array(await buildReportXlsxArrayBuffer(reportInput));
    expect(xlsxBuf.length).toBeGreaterThan(200);
    expect(Array.from(xlsxBuf.slice(0, 4))).toEqual([0x50, 0x4b, 0x03, 0x04]);

    const previews: WorkPreviewItem[] = [
      {
        id: 'p1',
        teamId: 'team1',
        teamName: 'CSE Class A',
        workspaceType: 'CLASS',
        task: sampleTasks[1],
        submission: {
          id: 'sub1',
          teamId: 'team1',
          taskId: 't2',
          adminUid: 'admin1',
          memberUid: 'u1',
          memberName: 'Priya Sharma',
          assigneeUids: ['u1'],
          revisionNumber: 1,
          workCompleted: 'Built API module',
          progressPercent: 100,
          hoursSpent: 2,
          submittedAtMillis: 1700000000000,
          autoCalculatedPoints: 10,
          reviewStatus: 'APPROVED',
        },
        attachments: [],
      },
    ];
    expect(filterWorkPreviews(previews, 'priya')).toHaveLength(1);
    expect(filterWorkPreviews(previews, 'cse class')).toHaveLength(1);
    expect(filterWorkPreviews(previews, 'nonexistent')).toHaveLength(0);
  });

  it('resolves G-chord navigation shortcuts respecting admin privileges and editable targets', () => {
    expect(resolveGoToSectionShortcut('d', false)).toBe('dashboard');
    expect(resolveGoToSectionShortcut('T', false)).toBe('tasks');
    expect(resolveGoToSectionShortcut('w', false)).toBe('workspace');
    expect(resolveGoToSectionShortcut('a', false)).toBeNull();
    expect(resolveGoToSectionShortcut('a', true)).toBe('approvals');
    expect(resolveGoToSectionShortcut('m', true)).toBe('team');

    expect(isEditableTarget({ tagName: 'INPUT' } as unknown as EventTarget)).toBe(true);
    expect(isEditableTarget({ tagName: 'TEXTAREA' } as unknown as EventTarget)).toBe(true);
    expect(isEditableTarget({ tagName: 'DIV', isContentEditable: true } as unknown as EventTarget)).toBe(true);
    expect(isEditableTarget({ tagName: 'BODY' } as unknown as EventTarget)).toBe(false);
  });

  it('computes IST manual publish metadata across UTC day boundaries and explicit deadlines', () => {
    // 2026-12-03 20:15 UTC == 2026-12-04 01:45 IST
    const nowUtc = Date.UTC(2026, 11, 3, 20, 15, 0);
    expect(istDateString(nowUtc)).toBe('2026-12-04');
    expect(istTimeString(nowUtc)).toBe('01:45');

    const withDuration = buildManualPublishScheduleMetadata(nowUtc, {
      dueDurationHours: 48,
    });
    expect(withDuration.startDate).toBe('2026-12-04');
    expect(withDuration.dueDate).toBe('2026-12-06');
    expect(withDuration.dueTime).toBe('01:45');
    expect(withDuration.deadlineMillis).toBe(nowUtc + 48 * 3_600_000);

    const withExplicitDeadline = buildManualPublishScheduleMetadata(nowUtc, {
      dueDate: '2026-12-10',
      dueTime: '17:30',
    });
    expect(withExplicitDeadline.startDate).toBe('2026-12-04');
    expect(withExplicitDeadline.dueDate).toBe('2026-12-10');
    expect(withExplicitDeadline.dueTime).toBe('17:30');
    expect(withExplicitDeadline.deadlineMillis).toBe(parseIstDateTimeToMillis('2026-12-10', '17:30'));
  });

  it('computes 4-category task status bar data, merges academic year cleanly, and filters/paginates proofs', () => {
    const start = Date.UTC(2026, 11, 1, 0, 0, 0);
    const deadline = start + 100 * 3_600_000;

    const statusBarTasks: TaskItem[] = [
      {
        id: 'b1',
        teamId: 'team1',
        adminUid: 'admin1',
        title: 'Task Assigned',
        descriptionImageUrls: [],
        category: 'General',
        tags: [],
        priority: 'MEDIUM',
        status: 'ASSIGNED',
        assigneeUids: ['u1'],
        assigneeNames: ['Alice'],
        createdByUid: 'admin1',
        createdByName: 'Admin',
        startDate: '2026-12-01',
        dueDate: '2026-12-05',
        dueTime: '18:00',
        estimatedHours: 2,
        loggedHours: 0,
        progressPercent: 0,
        assignedAtMillis: start,
        deadlineAtMillis: deadline,
        maxPoints: 10,
        archived: false,
      },
      {
        id: 'b2',
        teamId: 'team1',
        adminUid: 'admin1',
        title: 'Task In Progress',
        descriptionImageUrls: [],
        category: 'General',
        tags: [],
        priority: 'HIGH',
        status: 'IN_PROGRESS',
        assigneeUids: ['u1'],
        assigneeNames: ['Alice'],
        createdByUid: 'admin1',
        createdByName: 'Admin',
        startDate: '2026-12-01',
        dueDate: '2026-12-05',
        dueTime: '18:00',
        estimatedHours: 4,
        loggedHours: 3,
        progressPercent: 60,
        assignedAtMillis: start,
        deadlineAtMillis: deadline,
        maxPoints: 20,
        archived: false,
      },
      {
        id: 'b3',
        teamId: 'team1',
        adminUid: 'admin1',
        title: 'Task Approved',
        descriptionImageUrls: [],
        category: 'General',
        tags: [],
        priority: 'HIGH',
        status: 'APPROVED',
        assigneeUids: ['u2'],
        assigneeNames: ['Bob'],
        createdByUid: 'admin1',
        createdByName: 'Admin',
        startDate: '2026-12-01',
        dueDate: '2026-12-05',
        dueTime: '18:00',
        estimatedHours: 4,
        loggedHours: 4,
        progressPercent: 100,
        assignedAtMillis: start,
        deadlineAtMillis: deadline,
        maxPoints: 20,
        archived: false,
      },
      {
        id: 'b4',
        teamId: 'team1',
        adminUid: 'admin1',
        title: 'Cancelled Ignored',
        descriptionImageUrls: [],
        category: 'General',
        tags: [],
        priority: 'LOW',
        status: 'CANCELLED',
        assigneeUids: ['u1'],
        assigneeNames: ['Alice'],
        createdByUid: 'admin1',
        createdByName: 'Admin',
        startDate: '2026-12-01',
        dueDate: '2026-12-05',
        dueTime: '18:00',
        estimatedHours: 1,
        loggedHours: 0,
        progressPercent: 0,
        assignedAtMillis: start,
        deadlineAtMillis: deadline,
        maxPoints: 5,
        archived: false,
      },
    ];

    const summary = computeTaskStatusBarData(statusBarTasks, null);
    expect(summary.totalActiveTasks).toBe(3);
    expect(summary.bars.map((b) => b.label)).toEqual([
      'Assigned',
      'In Progress',
      'Submitted',
      'Approved',
    ]);
    expect(summary.bars.find((b) => b.stageKey === 'ASSIGNED')?.count).toBe(1);
    expect(summary.bars.find((b) => b.stageKey === 'IN_PROGRESS')?.count).toBe(1);
    expect(summary.bars.find((b) => b.stageKey === 'SUBMITTED')?.count).toBe(0);
    expect(summary.bars.find((b) => b.stageKey === 'APPROVED')?.count).toBe(1);
    expect(summary.maxCount).toBe(1);

    const memberOnly = computeTaskStatusBarData(statusBarTasks, 'u1');
    expect(memberOnly.totalActiveTasks).toBe(2);
    expect(memberOnly.bars.find((b) => b.stageKey === 'APPROVED')?.count).toBe(0);

    // Year extraction & merge
    expect(extractYearFromSkills(['Kotlin', '3rd Year'])).toBe('3rd Year');
    expect(mergeYearIntoSkills('4th Year', ['Kotlin', '2nd Year'])).toEqual(['4th Year', 'Kotlin']);
    expect(mergeYearIntoSkills('', ['3rd Year', 'React'])).toEqual(['React']);

    // Proof grid filter & pagination (dedupes by id, excludes reference docs, searches by uploaderName)
    const proofs: TaskAttachment[] = [
      {
        id: 'ref1',
        teamId: 't1',
        taskId: 'task1',
        adminUid: 'admin1',
        assigneeUids: ['u1'],
        uploaderUid: 'admin1',
        uploaderName: 'Admin',
        fileName: 'brief.pdf',
        mimeType: 'application/pdf',
        sizeBytes: 1000,
        isReferenceDoc: true,
      },
      ...Array.from({ length: 30 }, (_, idx): TaskAttachment => ({
        id: idx === 1 ? 'proof_0' : `proof_${idx}`, // duplicate id to test dedupe
        teamId: 't1',
        taskId: 'task1',
        adminUid: 'admin1',
        assigneeUids: ['u1', 'u2'],
        uploaderUid: idx % 2 === 0 ? 'u1' : 'u2',
        uploaderName: idx % 2 === 0 ? 'Karthik Kumar' : 'Divya Sri',
        fileName: `shot_${idx}.png`,
        mimeType: 'image/png',
        sizeBytes: 2048,
        isReferenceDoc: false,
      })),
    ];

    expect(filterAndPaginateProofs(proofs, '', 24)).toHaveLength(24);
    const allFiltered = filterAndPaginateProofs(proofs, '', 100);
    expect(allFiltered).toHaveLength(29); // ref1 excluded + 1 duplicate removed
    expect(filterAndPaginateProofs(proofs, 'divya', 100).every((a) => a.uploaderName === 'Divya Sri')).toBe(true);
    expect(filterAndPaginateProofs(proofs, 'missing', 100)).toHaveLength(0);
  });

  it('builds Web FCM token docs, parses push deep links, and deduplicates shown notifications', async () => {
    const rawToken = 'fcm_web_registration_token_sample_abcdefghijklmnopqrstuvwxyz';
    const syncHash = hashWebPushTokenSync(rawToken);
    const asyncHash = await hashWebPushToken(rawToken);
    expect(syncHash).toMatch(/^web_[0-9a-f]+$/);
    expect(asyncHash).toMatch(/^web_[0-9a-f]{16,48}$/);
    expect(asyncHash).toBe(await hashWebPushToken(rawToken));

    expect(WEB_APP_VERSION).toBe('1.0.9');
    const tokenDoc = buildWebFcmTokenDoc({
      uid: 'uid_web_1',
      token: rawToken,
      notificationsEnabled: true,
      appVersion: WEB_APP_VERSION,
    });
    expect(tokenDoc).toEqual({
      userId: 'uid_web_1',
      token: rawToken,
      platform: 'WEB',
      notificationsEnabled: true,
      appVersion: '1.0.9',
    });

    const queryString = buildPushDeepLinkParams({
      teamId: 'team_123',
      taskId: 'task_456',
      type: 'TASK_ASSIGNED',
      targetType: 'TASK',
      notificationId: 'notif_789',
    });
    const parsedFromUrl = parsePushDeepLinkFromSearch(`?${queryString}`);
    expect(parsedFromUrl).toEqual({
      teamId: 'team_123',
      taskId: 'task_456',
      type: 'TASK_ASSIGNED',
      targetType: 'TASK',
      notificationId: 'notif_789',
    });
    expect(parsePushDeepLinkFromSearch('?token=invite123')).toBeNull();

    const parsedFromSw = parsePushDeepLinkPayload({
      workspaceId: 'team_ws',
      targetId: 'sched_1',
      notificationType: 'TASK_REMINDER',
      targetType: 'SCHEDULED_TASK',
      notificationId: 'notif_rem_1',
    });
    expect(parsedFromSw).toEqual({
      teamId: 'team_ws',
      taskId: 'sched_1',
      type: 'TASK_REMINDER',
      targetType: 'SCHEDULED_TASK',
      notificationId: 'notif_rem_1',
    });

    const memStore = new Map<string, string>();
    const storageMock = {
      getItem: (k: string) => memStore.get(k) ?? null,
      setItem: (k: string, v: string) => {
        memStore.set(k, v);
      },
      removeItem: (k: string) => {
        memStore.delete(k);
      },
    };
    expect(wasNotificationDisplayed('notif_dedupe_1', storageMock)).toBe(false);
    markNotificationDisplayed('notif_dedupe_1', storageMock);
    expect(wasNotificationDisplayed('notif_dedupe_1', storageMock)).toBe(true);
  });

  it('validates and decodes QR screenshot matrices including transparent backgrounds, inverted dark mode, and rejects invalid QRs', () => {
    expect(() => validateQrImageFile({ name: 'invite.png', type: 'image/png', size: 2048 })).not.toThrow();
    expect(() => validateQrImageFile({ name: 'shot.jpg', type: 'image/jpeg', size: 2048 })).not.toThrow();
    expect(() => validateQrImageFile({ name: 'shot.webp', type: 'image/webp', size: 2048 })).not.toThrow();
    expect(() => validateQrImageFile({ name: 'doc.pdf', type: 'application/pdf', size: 2048 })).toThrow();
    expect(() => validateQrImageFile({ name: 'empty.png', type: 'image/png', size: 0 })).toThrow();

    const token = '0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef';
    const url = `https://gen-lang-client-0654512471.web.app/invite?token=${token}`;
    expect(extractInviteTokenFromQrPayload(url)).toBe(token);
    expect(extractInviteTokenFromQrPayload(`teamflow://invite?token=${token}`)).toBe(token);
    expect(extractInviteTokenFromQrPayload(`https://evil.example.com/invite?token=${token}`)).toBeNull();

    // Paint real QR matrix into an RGBA buffer with transparent (alpha=0) light pixels
    const qr = QRCode.create(url, { errorCorrectionLevel: 'M' });
    const modules = qr.modules;
    const scale = 6;
    const size = modules.size * scale;
    const transparentRgba = new Uint8ClampedArray(size * size * 4);
    for (let my = 0; my < modules.size; my++) {
      for (let mx = 0; mx < modules.size; mx++) {
        const isDark = modules.get(my, mx) === 1;
        for (let sy = 0; sy < scale; sy++) {
          for (let sx = 0; sx < scale; sx++) {
            const idx = ((my * scale + sy) * size + (mx * scale + sx)) * 4;
            if (isDark) {
              transparentRgba[idx] = 0;
              transparentRgba[idx + 1] = 0;
              transparentRgba[idx + 2] = 0;
              transparentRgba[idx + 3] = 255;
            } else {
              transparentRgba[idx] = 0;
              transparentRgba[idx + 1] = 0;
              transparentRgba[idx + 2] = 0;
              transparentRgba[idx + 3] = 0; // transparent background
            }
          }
        }
      }
    }
    expect(decodeTeamFlowInviteFromRgba(transparentRgba, size, size)).toBe(token);

    // Inverted dark-mode QR (white modules on black background)
    const invertedRgba = new Uint8ClampedArray(size * size * 4);
    for (let my = 0; my < modules.size; my++) {
      for (let mx = 0; mx < modules.size; mx++) {
        const isDark = modules.get(my, mx) === 1;
        const lum = isDark ? 255 : 15;
        for (let sy = 0; sy < scale; sy++) {
          for (let sx = 0; sx < scale; sx++) {
            const idx = ((my * scale + sy) * size + (mx * scale + sx)) * 4;
            invertedRgba[idx] = lum;
            invertedRgba[idx + 1] = lum;
            invertedRgba[idx + 2] = lum;
            invertedRgba[idx + 3] = 255;
          }
        }
      }
    }
    expect(decodeTeamFlowInviteFromRgba(invertedRgba, size, size)).toBe(token);

    // Foreign phishing QR URL rejected cleanly
    const badQr = QRCode.create(`https://phishing.example.com/invite?token=${token}`, {
      errorCorrectionLevel: 'M',
    });
    const badSize = badQr.modules.size * scale;
    const badRgba = new Uint8ClampedArray(badSize * badSize * 4);
    badRgba.fill(255);
    for (let my = 0; my < badQr.modules.size; my++) {
      for (let mx = 0; mx < badQr.modules.size; mx++) {
        if (badQr.modules.get(my, mx) === 1) {
          for (let sy = 0; sy < scale; sy++) {
            for (let sx = 0; sx < scale; sx++) {
              const idx = ((my * scale + sy) * badSize + (mx * scale + sx)) * 4;
              badRgba[idx] = 0;
              badRgba[idx + 1] = 0;
              badRgba[idx + 2] = 0;
              badRgba[idx + 3] = 255;
            }
          }
        }
      }
    }
    expect(() => decodeTeamFlowInviteFromRgba(badRgba, badSize, badSize)).toThrow(
      /not a valid ISSAC TEAM TASK MANAGEMENT/i
    );
  });

  it('restricts workspace deletion authorization strictly to the effective workspace owner', () => {
    const team: Team = {
      id: 'ws_del_1',
      name: 'Product Ops',
      timezone: 'Asia/Kolkata',
      adminUid: 'owner_orig',
      adminEmail: 'owner@test.com',
      ownerUid: 'owner_curr',
      ownerEmail: 'current-owner@test.com',
      adminUids: ['owner_curr', 'coadmin_1'],
      pendingAdminEmails: [],
      memberUids: ['owner_curr', 'coadmin_1', 'member_1'],
      memberEmails: ['current-owner@test.com', 'coadmin@test.com', 'member@test.com'],
      weeklyTargetHours: 40,
      allowSelfRevision: true,
    };

    expect(isTeamOwner(team, 'owner_curr')).toBe(true);
    expect(isTeamOwner(team, 'coadmin_1')).toBe(false);
    expect(isTeamPrivileged(team, 'coadmin_1')).toBe(true);
    expect(isTeamOwner(team, 'member_1')).toBe(false);
    expect(isTeamOwner(team, 'owner_orig')).toBe(false);
  });

  it('routes web notification targets accurately by targetType, type, and role', () => {
    expect(
      resolveWebNotificationSection({
        targetType: 'TASK',
        type: 'TASK_ASSIGNED',
        taskId: 'task_99',
        isPrivileged: false,
      })
    ).toEqual({ section: 'tasks', taskId: 'task_99' });

    expect(
      resolveWebNotificationSection({
        targetType: 'ANNOUNCEMENT',
        type: 'ANNOUNCEMENT',
        taskId: 'ann_1',
        isPrivileged: false,
      })
    ).toEqual({ section: 'announcements' });

    expect(
      resolveWebNotificationSection({
        targetType: 'SCHEDULED_TASK',
        type: 'TASK_REMINDER',
        taskId: 'sched_1',
        isPrivileged: true,
      })
    ).toEqual({ section: 'tasks', openScheduledTab: true });

    expect(
      resolveWebNotificationSection({
        targetType: 'SCHEDULED_TASK',
        type: 'TASK_REMINDER',
        taskId: 'sched_1',
        isPrivileged: false,
      })
    ).toEqual({ section: 'notifications' });

    expect(
      resolveWebNotificationSection({
        targetType: 'JOIN_REQUEST',
        type: 'JOIN_REQUEST_SUBMITTED',
        taskId: 'req_1',
        isPrivileged: true,
      })
    ).toEqual({ section: 'team' });

    expect(
      resolveWebNotificationSection({
        targetType: 'JOIN_REQUEST',
        type: 'JOIN_REQUEST_SUBMITTED',
        taskId: 'req_1',
        isPrivileged: false,
      })
    ).toEqual({ section: 'workspace' });

    expect(
      resolveWebNotificationSection({
        targetType: 'TEAM',
        type: 'ROLE_UPDATED',
        taskId: 'team_1',
        isPrivileged: false,
      })
    ).toEqual({ section: 'workspace' });

    expect(
      resolveWebNotificationSection({
        targetType: 'TEAM',
        type: 'OWNERSHIP_TRANSFERRED',
        taskId: 'team_1',
        isPrivileged: false,
      })
    ).toEqual({ section: 'workspace' });

    expect(
      resolveWebNotificationSection({
        targetType: 'DAILY_UPDATE',
        type: 'DAILY_UPDATE',
        taskId: 'upd_1',
        isPrivileged: true,
      })
    ).toEqual({ section: 'daily_updates' });

    expect(
      resolveWebNotificationSection({
        targetType: 'UNKNOWN',
        type: 'UNKNOWN',
        taskId: '',
        isPrivileged: false,
      })
    ).toEqual({ section: 'notifications' });
  });

  it('formats obtained marks over total and resolves fallback order accurately', () => {
    expect(formatObtainedOverTotal(null, 50)).toBe('Pending / 50 pts');
    expect(formatObtainedOverTotal(42.5, 50)).toBe('42.5 / 50 pts');

    const baseAssignment: TaskAssignment = {
      id: 'a1',
      teamId: 't1',
      taskId: 'task1',
      taskTitle: 'Task 1',
      adminUid: 'admin1',
      memberUid: 'm1',
      memberName: 'Alice',
      memberEmail: 'alice@test.com',
      assignmentStatus: 'ACTIVE',
      workStatus: 'SUBMITTED',
      progressPercent: 100,
      loggedHours: 2,
      submissionStatus: 'SUBMITTED',
      submissionCount: 1,
      assignedAtMillis: 0,
      deadlineAtMillis: 10000,
      firstSubmittedAtMillis: 1000,
      lastSubmittedAtMillis: 1000,
      timeTakenMillis: 1000,
      maxPoints: 50,
      proofStatus: 'UPLOADED',
      proofCount: 1,
      autoPoints: 40,
      manualAdjustedPoints: null,
      obtainedMarks: 42.5,
      finalPoints: 0,
      approvalStatus: 'PENDING',
      seen: true,
      seenAtMillis: 500,
    };

    expect(effectiveObtainedMarks(baseAssignment)).toBe(42.5);
    expect(
      effectiveObtainedMarks({
        ...baseAssignment,
        obtainedMarks: null,
        manualAdjustedPoints: 38,
      })
    ).toBe(38);
    expect(
      effectiveObtainedMarks({
        ...baseAssignment,
        obtainedMarks: null,
        manualAdjustedPoints: null,
        approvalStatus: 'APPROVED',
        finalPoints: 40,
      })
    ).toBe(40);
    expect(
      effectiveObtainedMarks({
        ...baseAssignment,
        obtainedMarks: null,
        manualAdjustedPoints: null,
        approvalStatus: 'PENDING',
        finalPoints: 0,
      })
    ).toBeNull();
  });

  it('preserves 0 estimatedHours, enforces access-window locks, escalates priorities, adjusts leaderboard, and tracks 4 PM IST updates', () => {
    expect(parseEstimatedHours(0, 2)).toBe(0);
    expect(parseEstimatedHours('0', 2)).toBe(0);
    expect(parseEstimatedHours('', 2)).toBe(2);
    expect(parseEstimatedHours(2.5, 2)).toBe(2.5);

    const startMs = parseIstDateTimeToMillis('2026-04-10', '09:00')!;
    const dueFarMs = parseIstDateTimeToMillis('2026-04-20', '18:00')!;
    const taskBase: TaskItem = {
      id: 't_win_1',
      teamId: 'team_1',
      adminUid: 'owner_1',
      title: 'Window & Priority Task',
      description: '',
      instructions: '',
      category: 'Engineering',
      tags: [],
      priority: 'LOW',
      manualPriority: 'LOW',
      status: 'ASSIGNED',
      assigneeUids: ['u1', 'u2'],
      assigneeNames: ['Alice', 'Bob'],
      startDate: '2026-04-10',
      startTime: '09:00',
      dueDate: '2026-04-20',
      dueTime: '18:00',
      assignedAtMillis: startMs,
      deadlineAtMillis: dueFarMs,
      maxPoints: 100,
      estimatedHours: 2,
      accessWindowExpiresAtMillis: startMs + 2 * 3_600_000,
      loggedHours: 0,
      progressPercent: 0,
      descriptionImageUrls: [],
      archived: false,
      createdByUid: 'owner_1',
      createdByName: 'Owner',
    };

    // 0 estimatedHours disables access window expiry
    expect(effectiveAccessWindowExpiresAtMillis({ ...taskBase, estimatedHours: 0, accessWindowExpiresAtMillis: 0 })).toBe(0);
    expect(
      isTaskAccessWindowLockedForMember(
        { ...taskBase, estimatedHours: 0, accessWindowExpiresAtMillis: 0 },
        undefined,
        false,
        startMs + 10 * 3_600_000
      )
    ).toBe(false);

    // Non-privileged unopened assignee locked after Start + Est. Hours (2h)
    expect(isTaskAccessWindowLockedForMember(taskBase, undefined, false, startMs + 1.5 * 3_600_000)).toBe(false);
    expect(isTaskAccessWindowLockedForMember(taskBase, undefined, false, startMs + 3 * 3_600_000)).toBe(true);
    // Seen before expiry remains unlocked
    expect(
      isTaskAccessWindowLockedForMember(
        taskBase,
        { approvalStatus: 'PENDING', submissionCount: 0, workStatus: 'ASSIGNED', seen: true, seenAtMillis: startMs + 1800_000 },
        false,
        startMs + 5 * 3_600_000
      )
    ).toBe(false);
    // Admins/Owners never locked
    expect(isTaskAccessWindowLockedForMember(taskBase, undefined, true, startMs + 10 * 3_600_000)).toBe(false);

    // Priority escalation: initial low -> aging medium -> due today urgent -> approved stays unescalated
    expect(effectiveTaskPriority(taskBase, startMs + 10 * 60_000).effectivePriority).toBe('LOW');
    const nextDayPriority = effectiveTaskPriority(taskBase, startMs + 25 * 3_600_000);
    expect(nextDayPriority.effectivePriority).toBe('MEDIUM');
    expect(nextDayPriority.escalated).toBe(true);
    const dueTodayPriority = effectiveTaskPriority(taskBase, dueFarMs - 2 * 3_600_000);
    expect(dueTodayPriority.effectivePriority).toBe('URGENT');
    expect(dueTodayPriority.escalated).toBe(true);
    expect(effectiveTaskPriority({ ...taskBase, status: 'APPROVED' }, dueFarMs + 5 * 3_600_000).escalated).toBe(false);

    // Leaderboard manual adjustments (bonus & clamped deduction)
    const team: Team = {
      id: 'team_1',
      name: 'Core',
      timezone: 'Asia/Kolkata',
      adminUid: 'owner_1',
      adminEmail: 'owner@test.com',
      adminUids: ['owner_1'],
      pendingAdminEmails: [],
      memberUids: ['owner_1', 'u1', 'u2'],
      memberEmails: ['owner@test.com', 'u1@test.com', 'u2@test.com'],
      weeklyTargetHours: 40,
      allowSelfRevision: true,
    };
    const members: TeamMember[] = [
      {
        teamId: 'team_1',
        uid: 'u1',
        adminUid: 'owner_1',
        email: 'u1@test.com',
        displayName: 'Alice',
        role: 'MEMBER',
        accountStatus: 'ACTIVE',
        skills: [],
        achievements: [],
        workSamples: [],
        totalFinalizedPoints: 0,
      },
      {
        teamId: 'team_1',
        uid: 'u2',
        adminUid: 'owner_1',
        email: 'u2@test.com',
        displayName: 'Bob',
        role: 'MEMBER',
        accountStatus: 'ACTIVE',
        skills: [],
        achievements: [],
        workSamples: [],
        totalFinalizedPoints: 0,
      },
    ];
    const txs: PointTransaction[] = [
      {
        id: 'tx_1',
        teamId: 'team_1',
        taskId: 'task_a',
        taskTitle: 'A',
        adminUid: 'owner_1',
        memberUid: 'u1',
        memberName: 'Alice',
        memberUids: ['u1'],
        autoPoints: 20,
        finalPoints: 20,
        assignedAtMillis: startMs,
        deadlineAtMillis: dueFarMs,
        firstSubmittedAtMillis: startMs + 3600_000,
        awardedAtMillis: Date.now() - 1000,
      },
    ];
    const manualAdjs: PointAdjustment[] = [
      {
        id: 'adj_1',
        teamId: 'team_1',
        taskId: '__LEADERBOARD__',
        taskTitle: 'Manual Leaderboard Adjustment',
        adminUid: 'owner_1',
        memberUid: 'u1',
        memberName: 'Alice',
        previousPoints: 20,
        originalAutoPoints: 20,
        adjustedPoints: 35,
        finalPoints: 35,
        deltaPoints: 15,
        adjustmentType: 'LEADERBOARD_MANUAL',
        reason: 'Mentoring bonus',
        adjustedByUid: 'owner_1',
        adjustedByName: 'Owner',
      },
      {
        id: 'adj_2',
        teamId: 'team_1',
        taskId: '__LEADERBOARD__',
        taskTitle: 'Manual Leaderboard Adjustment',
        adminUid: 'owner_1',
        memberUid: 'u2',
        memberName: 'Bob',
        previousPoints: 0,
        originalAutoPoints: 0,
        adjustedPoints: 0,
        finalPoints: 0,
        deltaPoints: -10,
        adjustmentType: 'LEADERBOARD_MANUAL',
        reason: 'Penalty clamped at 0',
        adjustedByUid: 'owner_1',
        adjustedByName: 'Owner',
      },
    ];
    const lb = computeLeaderboard('LIFETIME', txs, members, team, Date.now(), manualAdjs);
    expect(lb[0].memberUid).toBe('u1');
    expect(lb[0].totalPoints).toBe(35);
    expect(lb[0].adjustmentDeltaTotal).toBe(15);
    expect(lb[1].memberUid).toBe('u2');
    expect(lb[1].totalPoints).toBe(0);

    // Daily Update 4:00 PM IST timeliness
    const deadlineMs = dailyUpdateDeadlineMillis('2026-04-10')!;
    expect(computeDailyUpdateTimeliness('2026-04-10', deadlineMs)).toBe('SUBMITTED_ON_TIME');
    expect(computeDailyUpdateTimeliness('2026-04-10', deadlineMs + 60_000)).toBe('SUBMITTED_LATE');
    expect(computeDailyUpdateTimeliness('2026-04-10', 0)).toBe('NOT_SUBMITTED');
  });
});
