import { istDateString, istTimeString, parseIstDateTimeToMillis } from './istTime';

export interface ManualPublishScheduleMetadata {
  deadlineMillis: number;
  startDate: string;
  dueDate: string;
  dueTime: string;
}

export function buildManualPublishScheduleMetadata(
  nowMillis: number,
  sched: { dueDurationHours?: number; dueDate?: string; dueTime?: string }
): ManualPublishScheduleMetadata {
  const hasDuration = typeof sched.dueDurationHours === 'number' && sched.dueDurationHours > 0;
  const dueTimeClean = (sched.dueTime || '').trim();
  const explicitMillis =
    !hasDuration && sched.dueDate
      ? parseIstDateTimeToMillis(sched.dueDate, dueTimeClean || '18:00')
      : null;
  const dueDurationHours = hasDuration ? Number(sched.dueDurationHours) : 24;
  const deadlineMillis = explicitMillis ?? nowMillis + dueDurationHours * 3_600_000;

  return {
    deadlineMillis,
    startDate: istDateString(nowMillis),
    dueDate: (sched.dueDate || '').trim() || istDateString(deadlineMillis),
    dueTime: dueTimeClean || istTimeString(deadlineMillis),
  };
}
