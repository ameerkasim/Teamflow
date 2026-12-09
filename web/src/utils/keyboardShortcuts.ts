import type { NavSectionId } from '../components/Layout';

export interface KeyboardShortcutEntry {
  keys: string[];
  description: string;
  adminOnly?: boolean;
}

export const GO_TO_SECTION_MAP: Record<string, { section: NavSectionId; adminOnly?: boolean; label: string }> = {
  d: { section: 'dashboard', label: 'Dashboard' },
  t: { section: 'tasks', label: 'Tasks' },
  c: { section: 'task_category', adminOnly: true, label: 'Task Category' },
  a: { section: 'approvals', adminOnly: true, label: 'Approvals' },
  p: { section: 'work_preview', label: 'Work Preview' },
  l: { section: 'leaderboard', label: 'Leaderboard' },
  u: { section: 'daily_updates', label: 'Daily Updates' },
  m: { section: 'team', adminOnly: true, label: 'Team' },
  w: { section: 'workspace', label: 'Workspace' },
  r: { section: 'reports', label: 'Reports' },
  b: { section: 'announcements', label: 'Announcements' },
  n: { section: 'notifications', label: 'Notifications' },
  s: { section: 'settings', label: 'Settings' },
};

export const KEYBOARD_SHORTCUT_GROUPS: {
  title: string;
  items: KeyboardShortcutEntry[];
}[] = [
  {
    title: 'Quick Actions',
    items: [
      { keys: ['C'], description: 'Create a new task', adminOnly: true },
      { keys: ['/'], description: 'Focus search (or jump to Tasks search)' },
      { keys: ['U'], description: 'Log or revise daily standup update' },
      { keys: ['?'], description: 'Show or hide keyboard shortcuts' },
      { keys: ['Esc'], description: 'Close modal, blur search, or go back' },
    ],
  },
  {
    title: 'Navigation (Press G, then key)',
    items: [
      { keys: ['G', 'D'], description: 'Go to Dashboard' },
      { keys: ['G', 'T'], description: 'Go to Tasks' },
      { keys: ['G', 'C'], description: 'Go to Task Category', adminOnly: true },
      { keys: ['G', 'A'], description: 'Go to Approvals', adminOnly: true },
      { keys: ['G', 'P'], description: 'Go to Work Preview' },
      { keys: ['G', 'L'], description: 'Go to Leaderboard' },
      { keys: ['G', 'U'], description: 'Go to Daily Updates' },
      { keys: ['G', 'M'], description: 'Go to Team', adminOnly: true },
      { keys: ['G', 'W'], description: 'Go to Workspace' },
      { keys: ['G', 'R'], description: 'Go to Reports' },
      { keys: ['G', 'B'], description: 'Go to Announcements' },
      { keys: ['G', 'N'], description: 'Go to Notifications' },
      { keys: ['G', 'S'], description: 'Go to Settings' },
    ],
  },
];

export function isEditableTarget(target: EventTarget | null): boolean {
  if (!target || typeof target !== 'object') return false;
  const el = target as {
    tagName?: string;
    isContentEditable?: boolean;
    getAttribute?: (name: string) => string | null;
  };
  if (el.isContentEditable) return true;
  const tag = (el.tagName || '').toUpperCase();
  if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') return true;
  if (el.getAttribute?.('role') === 'textbox') return true;
  return false;
}

export function resolveGoToSectionShortcut(
  key: string,
  isPrivileged: boolean
): NavSectionId | null {
  const entry = GO_TO_SECTION_MAP[key.toLowerCase()];
  if (!entry) return null;
  if (entry.adminOnly && !isPrivileged) return null;
  return entry.section;
}
