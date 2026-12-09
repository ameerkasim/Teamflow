import React, { useEffect, useState } from 'react';
import {
  LayoutDashboard,
  CheckSquare,
  FolderKanban,
  ClipboardCheck,
  Trophy,
  CalendarClock,
  Users,
  Building2,
  FileBarChart2,
  Megaphone,
  Bell,
  Settings,
  Menu,
  X,
  ChevronDown,
  Wifi,
  WifiOff,
  LogOut,
  Plus,
  KeyRound,
  Smartphone,
  Keyboard,
  Eye,
} from 'lucide-react';
import { type MemberRole, type Team } from '../types/models';
import { MemberAvatarBadge, RoleBadge } from './Badges';
import { nowReadableIst } from '../utils/istTime';

export type NavSectionId =
  | 'dashboard'
  | 'tasks'
  | 'task_category'
  | 'approvals'
  | 'leaderboard'
  | 'daily_updates'
  | 'team'
  | 'workspace'
  | 'reports'
  | 'announcements'
  | 'notifications'
  | 'settings'
  | 'portfolio'
  | 'work_preview';

interface NavItemConfig {
  id: NavSectionId;
  label: string;
  icon: React.ComponentType<{ className?: string }>;
  adminOnly?: boolean;
  badgeCount?: number;
}

interface LayoutProps {
  activeSection: NavSectionId;
  onSelectSection: (section: NavSectionId) => void;
  activeTeam: Team | null;
  teams: Team[];
  onSwitchWorkspace: (teamId: string) => void;
  onOpenCreateWorkspace: () => void;
  onOpenJoinByToken: () => void;
  currentUserName: string;
  currentUserEmail: string;
  currentUserPhoto?: string | null;
  currentRole: MemberRole;
  isPrivileged: boolean;
  isOnline: boolean;
  pendingApprovalCount: number;
  unreadNotificationsCount: number;
  unreadAnnouncementsCount: number;
  pendingJoinRequestsCount: number;
  onSignOut: () => void;
  onOpenShortcuts?: () => void;
  children: React.ReactNode;
}

export const Layout: React.FC<LayoutProps> = ({
  activeSection,
  onSelectSection,
  activeTeam,
  teams,
  onSwitchWorkspace,
  onOpenCreateWorkspace,
  onOpenJoinByToken,
  currentUserName,
  currentUserEmail,
  currentUserPhoto,
  currentRole,
  isPrivileged,
  isOnline,
  pendingApprovalCount,
  unreadNotificationsCount,
  unreadAnnouncementsCount,
  pendingJoinRequestsCount,
  onSignOut,
  onOpenShortcuts,
  children,
}) => {
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [wsDropdownOpen, setWsDropdownOpen] = useState(false);
  const [clockIst, setClockIst] = useState(nowReadableIst());

  useEffect(() => {
    const id = window.setInterval(() => setClockIst(nowReadableIst()), 30_000);
    return () => window.clearInterval(id);
  }, []);

  const allNavItems: NavItemConfig[] = [
    { id: 'dashboard', label: 'Dashboard', icon: LayoutDashboard },
    { id: 'tasks', label: 'Tasks', icon: CheckSquare },
    { id: 'task_category', label: 'Task Category', icon: FolderKanban, adminOnly: true },
    {
      id: 'approvals',
      label: 'Approvals',
      icon: ClipboardCheck,
      adminOnly: true,
      badgeCount: pendingApprovalCount,
    },
    { id: 'work_preview', label: 'Work Preview', icon: Eye },
    { id: 'leaderboard', label: 'Leaderboard', icon: Trophy },
    { id: 'daily_updates', label: 'Daily Updates', icon: CalendarClock },
    {
      id: 'team',
      label: 'Team',
      icon: Users,
      adminOnly: true,
      badgeCount: pendingJoinRequestsCount,
    },
    { id: 'workspace', label: 'Workspace', icon: Building2 },
    { id: 'reports', label: 'Reports', icon: FileBarChart2 },
    {
      id: 'announcements',
      label: 'Announcements',
      icon: Megaphone,
      badgeCount: unreadAnnouncementsCount,
    },
    {
      id: 'notifications',
      label: 'Notifications',
      icon: Bell,
      badgeCount: unreadNotificationsCount,
    },
    { id: 'settings', label: 'Settings', icon: Settings },
  ];
  const navItems: NavItemConfig[] = allNavItems.filter((item) => !item.adminOnly || isPrivileged);

  const handleNavClick = (id: NavSectionId) => {
    onSelectSection(id);
    setDrawerOpen(false);
  };

  const renderNavList = () => (
    <div className="flex flex-col h-full bg-white border-r border-[#EBE7E5]">
      {/* Brand Header */}
      <div className="p-5 border-b border-[#EBE7E5] flex items-center justify-between gap-2">
        <div className="flex items-center gap-3 min-w-0">
          <img
            src="/assets/issac-ttm-logo.png"
            alt="ISSAC TEAM TASK MANAGEMENT logo"
            className="h-10 w-10 shrink-0 rounded-2xl object-cover border border-[#EBE7E5] shadow-xs"
          />
          <div className="min-w-0">
            <h1 className="text-[13px] leading-snug font-extrabold tracking-tight text-[#171717]">
              ISSAC TEAM TASK MANAGEMENT
            </h1>
            <p className="text-[11px] font-medium text-[#777777]">Workspace Sync Web</p>
          </div>
        </div>
        <button
          type="button"
          onClick={() => setDrawerOpen(false)}
          className="lg:hidden h-8 w-8 rounded-full bg-[#F7F4F3] flex items-center justify-center"
          aria-label="Close navigation menu"
        >
          <X className="h-4 w-4" />
        </button>
      </div>

      {/* Workspace Selector Card inside Drawer */}
      {activeTeam && (
        <div className="px-4 pt-4 pb-2 relative">
          <button
            type="button"
            onClick={() => setWsDropdownOpen((v) => !v)}
            className="w-full rounded-2xl bg-[#F7F4F3] hover:bg-[#EBE7E5]/70 border border-[#EBE7E5] px-3.5 py-2.5 flex items-center justify-between gap-2 text-left transition"
          >
            <div className="min-w-0">
              <p className="text-[10px] font-bold uppercase tracking-wider text-[#777777]">
                Active Workspace
              </p>
              <p className="text-xs font-bold text-[#171717] truncate mt-0.5">{activeTeam.name}</p>
            </div>
            <ChevronDown className="h-4 w-4 text-[#777777] shrink-0" />
          </button>

          {wsDropdownOpen && (
            <div className="absolute left-4 right-4 top-full mt-1 z-30 rounded-2xl bg-white border border-[#EBE7E5] shadow-lg p-2 space-y-1 max-h-64 overflow-y-auto">
              {teams.map((t) => (
                <button
                  key={t.id}
                  type="button"
                  onClick={() => {
                    onSwitchWorkspace(t.id);
                    setWsDropdownOpen(false);
                  }}
                  className={`w-full rounded-xl px-3 py-2 text-left text-xs font-semibold flex items-center justify-between ${
                    t.id === activeTeam.id
                      ? 'bg-[#171717] text-white'
                      : 'hover:bg-[#F7F4F3] text-[#171717]'
                  }`}
                >
                  <span className="truncate">{t.name}</span>
                  {t.id === activeTeam.id && <span className="text-[10px] opacity-80">Active</span>}
                </button>
              ))}
              <div className="border-t border-[#EBE7E5] pt-1 mt-1 space-y-1">
                <button
                  type="button"
                  onClick={() => {
                    setWsDropdownOpen(false);
                    onOpenCreateWorkspace();
                  }}
                  className="w-full rounded-xl px-3 py-2 text-left text-xs font-semibold text-[#3478E8] hover:bg-[#E8F1FD] flex items-center gap-2"
                >
                  <Plus className="h-3.5 w-3.5" /> Create New Workspace
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setWsDropdownOpen(false);
                    onOpenJoinByToken();
                  }}
                  className="w-full rounded-xl px-3 py-2 text-left text-xs font-semibold text-[#5B21B6] hover:bg-[#E6D9F5] flex items-center gap-2"
                >
                  <KeyRound className="h-3.5 w-3.5" /> Join via Invite Link
                </button>
              </div>
            </div>
          )}
        </div>
      )}

      {/* Navigation Links */}
      <nav className="flex-1 overflow-y-auto px-3 py-2 space-y-1">
        {navItems.map((item) => {
          const Icon = item.icon;
          const active = activeSection === item.id;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => handleNavClick(item.id)}
              className={`w-full flex items-center justify-between rounded-2xl px-3.5 py-2.5 text-sm font-semibold transition ${
                active
                  ? 'bg-[#171717] text-white shadow-xs'
                  : 'text-[#525252] hover:bg-[#F7F4F3] hover:text-[#171717]'
              }`}
            >
              <span className="flex items-center gap-3 min-w-0">
                <Icon className={`h-4 w-4 shrink-0 ${active ? 'text-[#C8DE75]' : 'text-[#777777]'}`} />
                <span className="truncate">{item.label}</span>
              </span>
              {item.badgeCount !== undefined && item.badgeCount > 0 && (
                <span
                  className={`rounded-full px-2 py-0.5 text-[11px] font-bold ${
                    active ? 'bg-[#C8DE75] text-[#171717]' : 'bg-[#FEE2E2] text-[#B91C1C]'
                  }`}
                >
                  {item.badgeCount}
                </span>
              )}
            </button>
          );
        })}
      </nav>

      {/* Footer User & Android APK Card */}
      <div className="p-3.5 border-t border-[#EBE7E5] space-y-2.5">
        <a
          href="https://github.com/ameerkasim/Teamflow/releases/latest"
          target="_blank"
          rel="noreferrer"
          className="flex items-center gap-2.5 rounded-2xl bg-[#F7F4F3] hover:bg-[#EBE7E5] px-3 py-2 text-xs font-semibold text-[#525252] transition"
        >
          <Smartphone className="h-4 w-4 text-[#3478E8] shrink-0" />
          <span className="truncate">Get ISSAC TEAM TASK MANAGEMENT Android APK</span>
        </a>

        <div className="flex items-center justify-between gap-2 rounded-2xl bg-[#F7F4F3] p-2.5">
          <button
            type="button"
            onClick={() => handleNavClick('settings')}
            className="flex items-center gap-2.5 min-w-0 text-left"
          >
            <MemberAvatarBadge name={currentUserName} photoUrl={currentUserPhoto} size="sm" />
            <div className="min-w-0">
              <p className="text-xs font-bold text-[#171717] truncate">{currentUserName}</p>
              <div className="flex items-center gap-1.5 mt-0.5">
                <RoleBadge role={currentRole} />
              </div>
            </div>
          </button>
          <button
            type="button"
            onClick={onSignOut}
            title="Sign out"
            className="h-8 w-8 rounded-xl hover:bg-white flex items-center justify-center text-[#777777] hover:text-[#DC2626] shrink-0"
          >
            <LogOut className="h-4 w-4" />
          </button>
        </div>
      </div>
    </div>
  );

  const activeTitle =
    navItems.find((i) => i.id === activeSection)?.label ||
    (activeSection === 'portfolio' ? 'Member Portfolio' : 'ISSAC TEAM TASK MANAGEMENT');

  return (
    <div className="min-h-screen bg-[#F7F4F3] text-[#171717] flex overflow-x-hidden">
      {/* Desktop / Laptop Permanent Sidebar */}
      <aside className="hidden lg:block w-68 shrink-0 sticky top-0 h-screen">
        {renderNavList()}
      </aside>

      {/* Mobile / Tablet Slide-Over Drawer */}
      {drawerOpen && (
        <div className="fixed inset-0 z-50 lg:hidden flex">
          <div className="fixed inset-0 bg-black/40" onClick={() => setDrawerOpen(false)} />
          <div className="relative w-72 max-w-[85vw] h-full z-10">{renderNavList()}</div>
        </div>
      )}

      {/* Main Content Area */}
      <div className="flex-1 min-w-0 flex flex-col overflow-x-hidden">
        {/* Sticky Top Header */}
        <header className="sticky top-0 z-20 bg-[#F7F4F3]/90 backdrop-blur-md border-b border-[#EBE7E5] px-4 sm:px-6 lg:px-8 py-3.5 flex items-center justify-between gap-4">
          <div className="flex items-center gap-3 min-w-0">
            <button
              type="button"
              onClick={() => setDrawerOpen(true)}
              className="lg:hidden h-10 w-10 rounded-2xl bg-white border border-[#EBE7E5] flex items-center justify-center text-[#171717]"
              aria-label="Open navigation menu"
            >
              <Menu className="h-5 w-5" />
            </button>
            <img
              src="/assets/issac-ttm-logo.png"
              alt="ISSAC TEAM TASK MANAGEMENT"
              className="h-9 w-9 shrink-0 rounded-xl object-cover border border-[#EBE7E5] shadow-2xs"
            />
            <div className="min-w-0">
              <h2 className="text-lg sm:text-xl font-extrabold tracking-tight text-[#171717] truncate">
                {activeTitle}
              </h2>
              <p className="text-xs text-[#777777] truncate">
                {activeTeam ? activeTeam.name : 'ISSAC TEAM TASK MANAGEMENT'} • {currentUserEmail}
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2.5 shrink-0">
            {onOpenShortcuts && (
              <button
                type="button"
                onClick={onOpenShortcuts}
                className="hidden lg:inline-flex items-center gap-1.5 rounded-full bg-white border border-[#EBE7E5] hover:bg-[#EBE7E5]/40 px-3 py-1.5 text-xs font-semibold text-[#525252] transition"
                title="Keyboard shortcuts (?)"
              >
                <Keyboard className="h-3.5 w-3.5 text-[#777777]" />
                <span>Shortcuts</span>
                <kbd className="rounded border border-[#EBE7E5] bg-[#F7F4F3] px-1.5 py-0.2 text-[10px] font-bold text-[#171717]">
                  ?
                </kbd>
              </button>
            )}
            <span className="hidden md:inline-flex items-center rounded-full bg-white border border-[#EBE7E5] px-3 py-1.5 text-xs font-semibold text-[#525252]">
              {clockIst}
            </span>
            <span
              className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1.5 text-xs font-semibold border ${
                isOnline
                  ? 'bg-[#ECF7D4] border-[#C8DE75] text-[#3F6212]'
                  : 'bg-[#FEE2E2] border-red-300 text-[#B91C1C]'
              }`}
            >
              {isOnline ? <Wifi className="h-3.5 w-3.5" /> : <WifiOff className="h-3.5 w-3.5" />}
              <span className="hidden sm:inline">{isOnline ? 'Live Sync' : 'Offline'}</span>
            </span>

            <button
              type="button"
              onClick={() => onSelectSection('notifications')}
              className="relative h-10 w-10 rounded-2xl bg-white border border-[#EBE7E5] hover:bg-[#EBE7E5]/40 flex items-center justify-center text-[#171717]"
              title="Notifications"
            >
              <Bell className="h-4 w-4" />
              {unreadNotificationsCount > 0 && (
                <span className="absolute -top-1 -right-1 h-5 min-w-5 px-1 rounded-full bg-[#DC2626] text-white text-[10px] font-bold flex items-center justify-center">
                  {unreadNotificationsCount}
                </span>
              )}
            </button>
          </div>
        </header>

        {/* Page Content */}
        <main className="flex-1 px-4 sm:px-6 lg:px-8 py-6 max-w-7xl w-full mx-auto">
          {children}
        </main>
      </div>
    </div>
  );
};
