import React, { useEffect, useMemo } from 'react';
import {
  AlertTriangle,
  ArrowRight,
  CalendarClock,
  CheckCircle2,
  ClipboardCheck,
  Clock,
  Megaphone,
  Plus,
  Trophy,
  UserPlus,
  Users,
} from 'lucide-react';
import {
  parseAccountStatus,
  parseTaskStatus,
  type Announcement,
  type ApprovalHistory,
  type DailyUpdate,
  type PointTransaction,
  type ScheduledTask,
  type TaskItem,
  type Team,
  type TeamMember,
  type WorkspaceJoinRequest,
} from '../types/models';
import {
  computeLast30DaysProductivity,
  computeLeaderboard,
  computeTeamAnalytics,
  formatPoints,
} from '../utils/analyticsAndPoints';
import { isTaskOverdue, todayDate } from '../utils/istTime';
import {
  AnnouncementPriorityBadge,
  MemberAvatarBadge,
  TaskPriorityBadge,
  TaskStatusBadge,
} from '../components/Badges';
import { TaskStatusDistributionChart, ThirtyDayProductivityBarChart } from '../components/Charts';
import { type NavSectionId } from '../components/Layout';
import { ScheduledTaskReminderBanner } from '../components/ScheduledTaskReminderBanner';
import { checkAndSendAdminRemindersForDueScheduledTasks } from '../services/taskService';

interface DashboardPageProps {
  activeTeam: Team;
  uid: string;
  currentUserName: string;
  isPrivileged: boolean;
  members: TeamMember[];
  tasks: TaskItem[];
  scheduledTasks?: ScheduledTask[];
  dailyUpdates: DailyUpdate[];
  myTodayUpdate: DailyUpdate | null;
  announcements: Announcement[];
  approvalHistory: ApprovalHistory[];
  pointTransactions: PointTransaction[];
  joinRequests: WorkspaceJoinRequest[];
  onNavigate: (section: NavSectionId) => void;
  onOpenScheduledTasks?: () => void;
  onSelectTask: (taskId: string) => void;
  onOpenCreateTask: () => void;
  onOpenDailyUpdate: () => void;
  onOpenInviteMember: () => void;
}

export const DashboardPage: React.FC<DashboardPageProps> = ({
  activeTeam,
  uid,
  currentUserName,
  isPrivileged,
  members,
  tasks,
  scheduledTasks = [],
  dailyUpdates,
  myTodayUpdate,
  announcements,
  pointTransactions,
  joinRequests,
  onNavigate,
  onOpenScheduledTasks,
  onSelectTask,
  onOpenCreateTask,
  onOpenDailyUpdate,
  onOpenInviteMember,
}) => {
  useEffect(() => {
    if (isPrivileged && activeTeam?.id && uid && scheduledTasks.length > 0) {
      checkAndSendAdminRemindersForDueScheduledTasks(activeTeam.id, uid, scheduledTasks).catch(
        (err) => console.warn('Reminder check warning:', err)
      );
    }
  }, [isPrivileged, activeTeam?.id, uid, scheduledTasks]);

  const duePendingCount = useMemo(() => {
    const now = Date.now();
    return scheduledTasks.filter(
      (t) => t.status === 'PENDING' && t.scheduledPublishAtMillis <= now
    ).length;
  }, [scheduledTasks]);

  const analytics = useMemo(() => computeTeamAnalytics(members, tasks), [members, tasks]);
  const summary30 = useMemo(() => computeLast30DaysProductivity(tasks, 30), [tasks]);
  const leaderboard = useMemo(
    () => computeLeaderboard('LIFETIME', pointTransactions, members, activeTeam),
    [pointTransactions, members, activeTeam]
  );

  const visibleTasks = useMemo(() => {
    const active = tasks.filter((t) => !t.archived);
    return isPrivileged ? active : active.filter((t) => t.assigneeUids.includes(uid));
  }, [tasks, isPrivileged, uid]);

  const urgentOrOverdueTasks = useMemo(
    () =>
      visibleTasks
        .filter(
          (t) =>
            isTaskOverdue(t) ||
            t.priority === 'URGENT' ||
            parseTaskStatus(t.status) === 'BLOCKED' ||
            parseTaskStatus(t.status) === 'REJECTED'
        )
        .slice(0, 5),
    [visibleTasks]
  );

  const myTasksStats = useMemo(() => {
    const my = tasks.filter((t) => !t.archived && t.assigneeUids.includes(uid));
    const approved = my.filter((t) => parseTaskStatus(t.status) === 'APPROVED').length;
    const active = my.filter((t) => {
      const s = parseTaskStatus(t.status);
      return s === 'ASSIGNED' || s === 'IN_PROGRESS' || s === 'REJECTED' || s === 'BLOCKED';
    }).length;
    const submitted = my.filter((t) => parseTaskStatus(t.status) === 'SUBMITTED').length;
    const myEntry = leaderboard.find((l) => l.memberUid === uid);
    return {
      total: my.length,
      approved,
      active,
      submitted,
      points: myEntry?.totalPoints ?? 0,
      rank: myEntry?.rank ?? null,
    };
  }, [tasks, uid, leaderboard]);

  const todayUpdatesCount = useMemo(() => {
    const t = todayDate();
    return dailyUpdates.filter((u) => u.date === t).length;
  }, [dailyUpdates]);

  const pendingJoinReqs = joinRequests.filter((r) => r.status === 'PENDING').length;

  return (
    <div className="space-y-6">
      {isPrivileged && duePendingCount > 0 && (
        <ScheduledTaskReminderBanner
          pendingCount={duePendingCount}
          onViewScheduled={() =>
            onOpenScheduledTasks ? onOpenScheduledTasks() : onNavigate('tasks')
          }
        />
      )}

      {/* Top Action Header */}
      <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 sm:p-6 flex flex-wrap items-center justify-between gap-4 shadow-xs">
        <div>
          <p className="text-xs font-bold uppercase tracking-wider text-[#3478E8]">
            {isPrivileged ? 'Admin Command Center' : 'Member Workspace Overview'}
          </p>
          <h2 className="text-xl sm:text-2xl font-extrabold text-[#171717] mt-0.5">
            Hello, {currentUserName}
          </h2>
          <p className="text-xs sm:text-sm text-[#777777] mt-0.5">
            {activeTeam.name} • Target {activeTeam.weeklyTargetHours}h/week • {analytics.activeMembers}{' '}
            active members
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          {isPrivileged ? (
            <>
              <button
                type="button"
                onClick={onOpenCreateTask}
                className="inline-flex items-center gap-1.5 rounded-2xl bg-[#171717] hover:bg-black text-white px-4 py-2.5 text-xs sm:text-sm font-semibold shadow-xs transition"
              >
                <Plus className="h-4 w-4 text-[#C8DE75]" /> Assign Task
              </button>
              <button
                type="button"
                onClick={onOpenInviteMember}
                className="inline-flex items-center gap-1.5 rounded-2xl bg-[#E8F1FD] hover:bg-blue-100 text-[#1D4ED8] px-4 py-2.5 text-xs sm:text-sm font-semibold transition"
              >
                <UserPlus className="h-4 w-4" /> Invite Member
              </button>
            </>
          ) : (
            <>
              <button
                type="button"
                onClick={onOpenDailyUpdate}
                className="inline-flex items-center gap-1.5 rounded-2xl bg-[#171717] hover:bg-black text-white px-4 py-2.5 text-xs sm:text-sm font-semibold transition"
              >
                <CalendarClock className="h-4 w-4 text-[#C8DE75]" />
                {myTodayUpdate ? "Revise Today's Standup" : "Log Today's Standup"}
              </button>
              <button
                type="button"
                onClick={() => onNavigate('tasks')}
                className="inline-flex items-center gap-1.5 rounded-2xl bg-[#E8F1FD] text-[#1D4ED8] px-4 py-2.5 text-xs sm:text-sm font-semibold"
              >
                My Tasks ({myTasksStats.active})
              </button>
            </>
          )}
        </div>
      </div>

      {/* Pastel KPI Grid matching Android TeamFlow aesthetic */}
      {isPrivileged ? (
        <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
          <button
            type="button"
            onClick={() => onNavigate('tasks')}
            className="rounded-3xl bg-[#F3D9D2] border border-[#C9C0BA] hover:border-[#A89E97] p-5 text-left hover:brightness-97 transition"
          >
            <div className="flex items-center justify-between">
              <span className="text-xs font-bold uppercase tracking-wider text-[#7C2D12]">
                Active Tasks
              </span>
              <Clock className="h-4 w-4 text-[#9A3412]" />
            </div>
            <p className="text-3xl font-extrabold text-[#171717] mt-2">{analytics.totalTasks}</p>
            <p className="text-xs text-[#7C2D12] mt-1">
              {analytics.overdueCount} overdue • {analytics.blockedCount} blocked
            </p>
          </button>

          <button
            type="button"
            onClick={() => onNavigate('approvals')}
            className="rounded-3xl bg-[#F1DCE8] border border-[#C9C0BA] hover:border-[#A89E97] p-5 text-left hover:brightness-97 transition"
          >
            <div className="flex items-center justify-between">
              <span className="text-xs font-bold uppercase tracking-wider text-[#701A75]">
                Pending Review
              </span>
              <ClipboardCheck className="h-4 w-4 text-[#86198F]" />
            </div>
            <p className="text-3xl font-extrabold text-[#171717] mt-2">
              {analytics.pendingApprovalCount}
            </p>
            <p className="text-xs text-[#701A75] mt-1">Awaiting Admin approval</p>
          </button>

          <button
            type="button"
            onClick={() => onNavigate('daily_updates')}
            className="rounded-3xl bg-[#E6D9F5] border border-[#C9C0BA] hover:border-[#A89E97] p-5 text-left hover:brightness-97 transition"
          >
            <div className="flex items-center justify-between">
              <span className="text-xs font-bold uppercase tracking-wider text-[#4C1D95]">
                Completion Rate
              </span>
              <CheckCircle2 className="h-4 w-4 text-[#5B21B6]" />
            </div>
            <p className="text-3xl font-extrabold text-[#171717] mt-2">
              {analytics.completionRatePercent}%
            </p>
            <p className="text-xs text-[#4C1D95] mt-1">
              {analytics.approvedCount} approved • {todayUpdatesCount} standups today
            </p>
          </button>

          <button
            type="button"
            onClick={() => onNavigate('team')}
            className="rounded-3xl bg-[#ECF7D4] border border-[#C9C0BA] hover:border-[#A89E97] p-5 text-left hover:brightness-97 transition"
          >
            <div className="flex items-center justify-between">
              <span className="text-xs font-bold uppercase tracking-wider text-[#3F6212]">
                Team Roster
              </span>
              <Users className="h-4 w-4 text-[#4D7C0F]" />
            </div>
            <p className="text-3xl font-extrabold text-[#171717] mt-2">{analytics.activeMembers}</p>
            <p className="text-xs text-[#3F6212] mt-1">
              {pendingJoinReqs} join requests •{' '}
              {members.filter((m) => parseAccountStatus(m.accountStatus) === 'DEACTIVATED').length}{' '}
              paused
            </p>
          </button>
        </div>
      ) : (
        <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
          <button
            type="button"
            onClick={() => onNavigate('tasks')}
            className="rounded-3xl bg-[#F3D9D2] border border-[#C9C0BA] hover:border-[#A89E97] p-5 text-left hover:brightness-97 transition"
          >
            <span className="text-xs font-bold uppercase tracking-wider text-[#7C2D12]">
              Active Tasks
            </span>
            <p className="text-3xl font-extrabold text-[#171717] mt-2">{myTasksStats.active}</p>
            <p className="text-xs text-[#7C2D12] mt-1">{myTasksStats.submitted} awaiting review</p>
          </button>

          <button
            type="button"
            onClick={() => onNavigate('tasks')}
            className="rounded-3xl bg-[#ECF7D4] border border-[#C9C0BA] hover:border-[#A89E97] p-5 text-left hover:brightness-97 transition"
          >
            <span className="text-xs font-bold uppercase tracking-wider text-[#3F6212]">
              Approved
            </span>
            <p className="text-3xl font-extrabold text-[#171717] mt-2">{myTasksStats.approved}</p>
            <p className="text-xs text-[#3F6212] mt-1">Out of {myTasksStats.total} assigned</p>
          </button>

          <button
            type="button"
            onClick={() => onNavigate('leaderboard')}
            className="rounded-3xl bg-[#E6D9F5] border border-[#C9C0BA] hover:border-[#A89E97] p-5 text-left hover:brightness-97 transition"
          >
            <span className="text-xs font-bold uppercase tracking-wider text-[#4C1D95]">
              My Points
            </span>
            <p className="text-2xl sm:text-3xl font-extrabold text-[#171717] mt-2">
              {formatPoints(myTasksStats.points)}
            </p>
            <p className="text-xs text-[#4C1D95] mt-1">
              {myTasksStats.rank ? `Rank #${myTasksStats.rank}` : 'Complete tasks to earn points'}
            </p>
          </button>

          <button
            type="button"
            onClick={onOpenDailyUpdate}
            className="rounded-3xl bg-[#F1DCE8] border border-[#C9C0BA] hover:border-[#A89E97] p-5 text-left hover:brightness-97 transition"
          >
            <span className="text-xs font-bold uppercase tracking-wider text-[#701A75]">
              Today&apos;s Standup
            </span>
            <p className="text-xl sm:text-2xl font-extrabold text-[#171717] mt-2">
              {myTodayUpdate ? 'Logged' : 'Pending'}
            </p>
            <p className="text-xs text-[#701A75] mt-1">
              {myTodayUpdate
                ? `${myTodayUpdate.hoursWorked.toFixed(1)}h (Rev #${myTodayUpdate.revisionCount})`
                : 'Tap to log progress'}
            </p>
          </button>
        </div>
      )}

      {/* Charts Row */}
      <div className="grid grid-cols-1 xl:grid-cols-12 gap-5">
        <div className="xl:col-span-7">
          <ThirtyDayProductivityBarChart summary={summary30} />
        </div>
        <div className="xl:col-span-5">
          <TaskStatusDistributionChart analytics={analytics} />
        </div>
      </div>

      {/* Attention / Announcements / Top Leaderboard Grid */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-5">
        {/* Attention Tasks */}
        <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 space-y-3 shadow-xs">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-bold text-[#171717] flex items-center gap-2">
              <AlertTriangle className="h-4 w-4 text-[#D97706]" />
              Focus &amp; Attention
            </h3>
            <button
              type="button"
              onClick={() => onNavigate('tasks')}
              className="text-xs font-semibold text-[#3478E8] hover:underline flex items-center gap-1"
            >
              All Tasks <ArrowRight className="h-3 w-3" />
            </button>
          </div>
          {urgentOrOverdueTasks.length === 0 ? (
            <p className="rounded-2xl bg-[#F7F4F3] p-4 text-xs text-[#777777] text-center">
              All caught up! No overdue or blocked tasks.
            </p>
          ) : (
            <div className="space-y-2">
              {urgentOrOverdueTasks.map((task) => (
                <button
                  key={task.id}
                  type="button"
                  onClick={() => onSelectTask(task.id)}
                  className="w-full rounded-2xl bg-[#F7F4F3] hover:bg-[#EBE7E5]/80 p-3 text-left transition space-y-1.5"
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-xs font-bold text-[#171717] truncate">{task.title}</span>
                    <TaskPriorityBadge priority={task.priority} />
                  </div>
                  <div className="flex items-center justify-between text-[11px] text-[#777777]">
                    <span>
                      Due {task.dueDate} {task.dueTime}
                    </span>
                    <TaskStatusBadge status={task.status} />
                  </div>
                </button>
              ))}
            </div>
          )}
        </div>

        {/* Announcements */}
        <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 space-y-3 shadow-xs">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-bold text-[#171717] flex items-center gap-2">
              <Megaphone className="h-4 w-4 text-[#A66BE8]" />
              Recent Announcements
            </h3>
            <button
              type="button"
              onClick={() => onNavigate('announcements')}
              className="text-xs font-semibold text-[#3478E8] hover:underline flex items-center gap-1"
            >
              View All <ArrowRight className="h-3 w-3" />
            </button>
          </div>
          {announcements.length === 0 ? (
            <p className="rounded-2xl bg-[#F7F4F3] p-4 text-xs text-[#777777] text-center">
              No announcements posted yet.
            </p>
          ) : (
            <div className="space-y-2.5">
              {announcements.slice(0, 3).map((a) => (
                <div key={a.id} className="rounded-2xl bg-[#F7F4F3] p-3.5 space-y-1">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-xs font-bold text-[#171717] truncate">
                      {a.pinned ? '📌 ' : ''}
                      {a.title}
                    </span>
                    <AnnouncementPriorityBadge priority={a.priority} />
                  </div>
                  <p className="text-xs text-[#525252] line-clamp-2">{a.content}</p>
                </div>
              ))}
            </div>
          )}
        </div>

        {/* Top Contributors Leaderboard */}
        <div className="rounded-3xl bg-white border border-[#EBE7E5] p-5 space-y-3 shadow-xs">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-bold text-[#171717] flex items-center gap-2">
              <Trophy className="h-4 w-4 text-[#D97706]" />
              Top Performers
            </h3>
            <button
              type="button"
              onClick={() => onNavigate('leaderboard')}
              className="text-xs font-semibold text-[#3478E8] hover:underline flex items-center gap-1"
            >
              Leaderboard <ArrowRight className="h-3 w-3" />
            </button>
          </div>
          {leaderboard.length === 0 ? (
            <p className="rounded-2xl bg-[#F7F4F3] p-4 text-xs text-[#777777] text-center">
              Active team members earn leaderboard points upon task approval.
            </p>
          ) : (
            <div className="space-y-2">
              {leaderboard.slice(0, 5).map((entry) => (
                <div
                  key={entry.memberUid}
                  className="flex items-center justify-between gap-2 rounded-2xl bg-[#F7F4F3] px-3 py-2.5"
                >
                  <div className="flex items-center gap-2.5 min-w-0">
                    <span className="text-xs font-extrabold text-[#777777] w-5">
                      #{entry.rank}
                    </span>
                    <MemberAvatarBadge name={entry.displayName} photoUrl={entry.photoUrl} size="xs" />
                    <span className="text-xs font-bold text-[#171717] truncate">
                      {entry.displayName}
                    </span>
                  </div>
                  <span className="text-xs font-extrabold text-[#3F6212] whitespace-nowrap">
                    {formatPoints(entry.totalPoints)}
                  </span>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
