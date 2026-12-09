import { parseTaskStatus, timestampToMillis, type TaskItem } from '../types/models';
import type { Timestamp } from 'firebase/firestore';

export const TEAMFLOW_TIMEZONE = 'Asia/Kolkata';
const IST_OFFSET_MS = (5 * 60 + 30) * 60 * 1000; // UTC+05:30 fixed offset (no DST)

const MONTHS_SHORT = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
const DAYS_SHORT = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];

function pad2(n: number): string {
  return String(n).padStart(2, '0');
}

function toIstShiftedDate(utcMillis: number): Date {
  return new Date(utcMillis + IST_OFFSET_MS);
}

export function istDateString(millis = Date.now()): string {
  const d = toIstShiftedDate(millis);
  return `${d.getUTCFullYear()}-${pad2(d.getUTCMonth() + 1)}-${pad2(d.getUTCDate())}`;
}

export function istTimeString(millis = Date.now()): string {
  const d = toIstShiftedDate(millis);
  return `${pad2(d.getUTCHours())}:${pad2(d.getUTCMinutes())}`;
}

export function todayDate(nowMillis = Date.now()): string {
  return istDateString(nowMillis);
}

export function daysAgoDate(days: number, nowMillis = Date.now()): string {
  const d = toIstShiftedDate(nowMillis - days * 86_400_000);
  return `${d.getUTCFullYear()}-${pad2(d.getUTCMonth() + 1)}-${pad2(d.getUTCDate())}`;
}

export function todayReadable(nowMillis = Date.now()): string {
  const d = toIstShiftedDate(nowMillis);
  const dow = DAYS_SHORT[d.getUTCDay()];
  const mon = MONTHS_SHORT[d.getUTCMonth()];
  return `${dow}, ${pad2(d.getUTCDate())} ${mon} ${d.getUTCFullYear()}`;
}

export function nowReadableIst(nowMillis = Date.now()): string {
  const d = toIstShiftedDate(nowMillis);
  const mon = MONTHS_SHORT[d.getUTCMonth()];
  return `${pad2(d.getUTCDate())} ${mon} ${d.getUTCFullYear()}, ${pad2(d.getUTCHours())}:${pad2(d.getUTCMinutes())} IST`;
}

export function defaultDueTime(): string {
  return '18:00';
}

export function isoToIstDayStartMillis(isoDate: string): number | null {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(isoDate.trim());
  if (!match) return null;
  const year = Number(match[1]);
  const month = Number(match[2]) - 1;
  const day = Number(match[3]);
  return Date.UTC(year, month, day, 0, 0, 0, 0) - IST_OFFSET_MS;
}

export function parseIstDateTimeToMillis(dateStr: string, timeStr: string): number | null {
  const dMatch = /^(\d{4})-(\d{2})-(\d{2})$/.exec(dateStr.trim());
  if (!dMatch) return null;
  const tMatch = /^(\d{1,2}):(\d{2})$/.exec((timeStr || '18:00').trim());
  const hour = tMatch ? Math.min(23, Math.max(0, Number(tMatch[1]))) : 18;
  const minute = tMatch ? Math.min(59, Math.max(0, Number(tMatch[2]))) : 0;
  return (
    Date.UTC(Number(dMatch[1]), Number(dMatch[2]) - 1, Number(dMatch[3]), hour, minute, 0, 0) -
    IST_OFFSET_MS
  );
}

export function monthStartMillis(nowMillis = Date.now()): number {
  const d = toIstShiftedDate(nowMillis);
  return Date.UTC(d.getUTCFullYear(), d.getUTCMonth(), 1, 0, 0, 0, 0) - IST_OFFSET_MS;
}

export function currentWeekStartMillis(nowMillis = Date.now()): number {
  const dates = weekDatesMondayToSunday(0, nowMillis);
  return isoToIstDayStartMillis(dates[0]) ?? 0;
}

export function weekDatesMondayToSunday(weekOffset = 0, nowMillis = Date.now()): string[] {
  const d = toIstShiftedDate(nowMillis);
  const dow = d.getUTCDay(); // 0=Sun, 1=Mon...
  const diffFromMon = dow === 0 ? 6 : dow - 1;
  const mondayShiftedMs =
    Date.UTC(d.getUTCFullYear(), d.getUTCMonth(), d.getUTCDate() - diffFromMon + weekOffset * 7, 12, 0, 0);
  const result: string[] = [];
  for (let i = 0; i < 7; i++) {
    const dayDate = new Date(mondayShiftedMs + i * 86_400_000);
    result.push(
      `${dayDate.getUTCFullYear()}-${pad2(dayDate.getUTCMonth() + 1)}-${pad2(dayDate.getUTCDate())}`
    );
  }
  return result;
}

export function lastNDaysDates(days = 30, nowMillis = Date.now()): string[] {
  const safeDays = Math.max(1, days);
  const list: string[] = [];
  for (let offset = safeDays - 1; offset >= 0; offset--) {
    list.push(daysAgoDate(offset, nowMillis));
  }
  return list;
}

export function shortDayLabel(isoDate: string): string {
  const start = isoToIstDayStartMillis(isoDate);
  if (start === null) return isoDate;
  const d = toIstShiftedDate(start + 12 * 3_600_000);
  return DAYS_SHORT[d.getUTCDay()];
}

export function shortDateLabel(isoDate: string): string {
  const start = isoToIstDayStartMillis(isoDate);
  if (start === null) return isoDate;
  const d = toIstShiftedDate(start + 12 * 3_600_000);
  return `${pad2(d.getUTCDate())} ${MONTHS_SHORT[d.getUTCMonth()]}`;
}

export function isTaskOverdue(task: TaskItem, nowMillis = Date.now()): boolean {
  const status = parseTaskStatus(task.status);
  if (task.archived || status === 'APPROVED' || status === 'CANCELLED') return false;
  const deadline = parseIstDateTimeToMillis(task.dueDate, task.dueTime || '18:00');
  if (deadline === null) return false;
  return nowMillis > deadline;
}

export function isDueToday(task: TaskItem, nowMillis = Date.now()): boolean {
  const status = parseTaskStatus(task.status);
  if (task.archived || status === 'APPROVED' || status === 'CANCELLED') return false;
  return task.dueDate === todayDate(nowMillis);
}

export function isDeadlineApproaching(task: TaskItem, nowMillis = Date.now()): boolean {
  const status = parseTaskStatus(task.status);
  if (task.archived || status === 'APPROVED' || status === 'CANCELLED') return false;
  const deadline = parseIstDateTimeToMillis(task.dueDate, task.dueTime || '18:00');
  if (deadline === null) return false;
  const diff = deadline - nowMillis;
  return diff > 0 && diff <= 24 * 3_600_000;
}

export function formatMillisIst(millis: number): string {
  if (!millis || millis <= 0) return '—';
  const d = toIstShiftedDate(millis);
  return `${pad2(d.getUTCDate())} ${MONTHS_SHORT[d.getUTCMonth()]}, ${pad2(d.getUTCHours())}:${pad2(d.getUTCMinutes())} IST`;
}

export function formatTimestamp(ts?: Timestamp | Date | number | null): string {
  const ms = timestampToMillis(ts);
  if (ms <= 0) return 'Just now';
  return formatMillisIst(ms);
}

export function formatDurationMillis(durationMillis: number): string {
  if (!durationMillis || durationMillis <= 0) return '0m';
  const totalMinutes = Math.floor(durationMillis / 60_000);
  const days = Math.floor(totalMinutes / (24 * 60));
  const hours = Math.floor((totalMinutes % (24 * 60)) / 60);
  const mins = totalMinutes % 60;
  if (days > 0) return `${days}d ${hours}h`;
  if (hours > 0) return `${hours}h ${mins}m`;
  return `${mins}m`;
}

export const DAILY_UPDATE_DEADLINE_IST = '16:00';

export type DailyUpdateTimeliness = 'SUBMITTED_ON_TIME' | 'SUBMITTED_LATE' | 'NOT_SUBMITTED';

export function dailyUpdateDeadlineMillis(isoDate: string): number | null {
  return parseIstDateTimeToMillis(isoDate, DAILY_UPDATE_DEADLINE_IST);
}

export function dailyUpdateSubmissionMillis(update: {
  submittedAtMillis?: number;
  createdAt?: Timestamp | Date | number | null;
}): number {
  if (update.submittedAtMillis && update.submittedAtMillis > 0) {
    return update.submittedAtMillis;
  }
  return timestampToMillis(update.createdAt);
}

export function computeDailyUpdateTimeliness(
  isoDate: string,
  submittedMillis: number
): DailyUpdateTimeliness {
  if (!submittedMillis || submittedMillis <= 0) return 'NOT_SUBMITTED';
  const deadline = dailyUpdateDeadlineMillis(isoDate);
  if (deadline !== null && submittedMillis > deadline) return 'SUBMITTED_LATE';
  return 'SUBMITTED_ON_TIME';
}

