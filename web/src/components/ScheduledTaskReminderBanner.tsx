import React from 'react';
import { CalendarClock, ArrowRight } from 'lucide-react';

interface ScheduledTaskReminderBannerProps {
  pendingCount: number;
  onViewScheduled: () => void;
}

export const ScheduledTaskReminderBanner: React.FC<ScheduledTaskReminderBannerProps> = ({
  pendingCount,
  onViewScheduled,
}) => {
  if (pendingCount <= 0) return null;

  return (
    <div className="rounded-3xl bg-gradient-to-r from-[#FEF3C7] to-[#FDE68A] border border-[#F59E0B]/30 p-4 sm:p-5 flex flex-wrap items-center justify-between gap-4 shadow-sm">
      <div className="flex items-center gap-3">
        <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-2xl bg-[#D97706] text-white shadow-xs">
          <CalendarClock className="h-5 w-5" />
        </div>
        <div>
          <h4 className="text-sm font-extrabold text-[#78350F]">
            Scheduled Tasks Ready for Publication ({pendingCount})
          </h4>
          <p className="text-xs text-[#92400E] mt-0.5">
            {pendingCount === 1
              ? 'One scheduled task is due for publication. Review and publish it to assign members.'
              : `${pendingCount} scheduled tasks are due for publication. Review and publish them to assign members.`}
          </p>
        </div>
      </div>

      <button
        type="button"
        onClick={onViewScheduled}
        className="inline-flex items-center gap-1.5 rounded-2xl bg-[#78350F] hover:bg-[#451A03] text-white px-4 py-2.5 text-xs sm:text-sm font-semibold shadow-xs transition ml-auto sm:ml-0"
      >
        View Pending Tasks <ArrowRight className="h-4 w-4" />
      </button>
    </div>
  );
};
