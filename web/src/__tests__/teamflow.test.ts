import { describe, expect, it } from 'vitest';
import {
  calculateAutoEarnedPoints,
  calculateMaxPoints,
  computeLeaderboard,
} from '../utils/analyticsAndPoints';
import { extractTokenFromInput, hashToken, maskEmail } from '../utils/inviteTokens';
import {
  formatDurationMillis,
  istDateString,
  istTimeString,
  parseIstDateTimeToMillis,
} from '../utils/istTime';
import { buildManualPublishScheduleMetadata } from '../utils/scheduledTaskUtils';
import { buildJoinRequestsCsv } from '../utils/joinRequestActivity';
import { isEditableTarget, resolveGoToSectionShortcut } from '../utils/keyboardShortcuts';
import type { PointTransaction, Team, TeamMember, WorkspaceJoinRequest } from '../types/models';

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

  it('escapes CSV join request fields accurately', () => {
    const reqs: WorkspaceJoinRequest[] = [
      {
        id: 't1_u1',
        teamId: 't1',
        teamName: 'Design, Inc.',
        applicantUid: 'u1',
        applicantName: 'Sam "QA" Lee',
        applicantEmail: 'sam@test.com',
        tokenHash: 'abc',
        status: 'PENDING',
        requestDate: '2026-10-15',
        adminReviewNote: '',
        requestedAtMillis: 1_760_000_000_000,
      },
    ];
    const csv = buildJoinRequestsCsv(reqs, 'Default');
    expect(csv).toContain('"Design, Inc."');
    expect(csv).toContain('"Sam ""QA"" Lee"');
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
});
