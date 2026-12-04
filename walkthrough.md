# ISSAC TTM — Audit, Fix & Verification Walkthrough

This document summarizes the A–Z audit, fixes, security hardening, and verification across the **ISSAC TTM (ISSAC TEAM TASK MANAGEMENT)** Android (Kotlin/Jetpack Compose), Web (React/Vite/TypeScript), and Firebase (Spark Free) codebase.

---

## Architecture & Configuration Preserved

- **Firebase Project ID:** `gen-lang-client-0654512471`
- **Firestore Named Database ID:** `ai-studio-android-teamflow-4c668978-1e7b-4016-9269-c916ec506d41`
- **Storage Bucket:** `gen-lang-client-0654512471.firebasestorage.app`
- **Android Package / App Name:** `com.aistudio.teamflow.kxmpzq` / `ISSAC TTM` (`metadata.json` synced)
- **Plan Compatibility:** Scheduled task creation, due-date IST evaluation, per-Admin idempotent reminders, manual Admin/Co-Admin publishing, task assignments, and member notifications run purely via authenticated client transactions and Firestore Security Rules on the **Firebase Spark Free** plan without Cloud Functions or Cloud Scheduler.

---

## Bugs Fixed Across Platforms

### 1. Scheduled Task Reminders & Manual Publication (Android + Web)
- **Android Transactional Publishing (`TaskRepository.kt`):** Replaced non-atomic write batch logic in `publishScheduledTaskNow` with `db.runTransaction`. Inside the transaction, `team` and `scheduled_tasks/{scheduleId}` are read before writes; any authorized Owner/Admin (`team.isPrivileged(uid)`) can publish using `createdByUid = uid` so Co-Admins are not blocked by `createdByUid == request.auth.uid` security checks; explicit IST `dueDate`/`dueTime` fallback is supported when `dueDurationHours` is unset; and strings are bounded (`title <= 120`, `category <= 50`, `createdByName <= 80`, notification message `<= 500`).
- **Android Per-Admin Idempotent Reminders & Dashboard Banner:** Added `checkAndSendAdminRemindersForDueScheduledTasks` in `TaskRepository.kt` and `checkDueScheduledTaskReminders` in `TeamFlowViewModel.kt`, backed by transactional `reminded_admins/{adminUid}` markers and `TASK_REMINDER` notifications (`targetType = "SCHEDULED_TASK"`). Added `ScheduledTaskReminderBanner` in `TeamFlowComponents.kt`, integrated into `AdminDashboardScreen` (`DashboardsScreen.kt`) with direct routing to the Scheduled tab in `TasksScreen` (`TasksAndDetailScreens.kt`, `TeamFlowApp.kt`), plus `SCHEDULED_TASK` notification tap routing.
- **Web Shared Schedule Helper & Deep Routing (`scheduledTaskUtils.ts`, `taskService.ts`, `App.tsx`, `NotificationsPage.tsx`, `TasksPage.tsx`):** Added `istDateString`/`istTimeString` in `istTime.ts` so start/due dates compute cleanly in IST (`Asia/Kolkata`) across midnight UTC boundaries; extracted `buildManualPublishScheduleMetadata`; copied `aiEvaluationConfig` onto published tasks; ensured Co-Admins can publish cleanly with bounded strings; and wired `"View Pending Tasks"` and `SCHEDULED_TASK` alerts directly to the Scheduled tab (resetting cleanly on normal sidebar navigation).

### 2. Web Task Editing, Attachment Upload & Async Error Handling
- **Task Editing (`taskService.ts`):** Updated `updateTaskByAdmin` to clear optional `description` and `instructions` using `deleteField()` instead of leaving stale values in Firestore.
- **Attachment Context & Size Guard (`taskService.ts`):** Updated `uploadTaskFileAttachment` to enforce the 10 MB file size cap and automatically resolve `adminUid`, `assigneeUids`, and `uploaderName` from `tasks/{taskId}` when optional `taskContext` is omitted, preventing rule rejections on empty context fields.
- **User-Facing Error Toasts & Spark Free AI Message:** Wrapped previously unhandled async button/icon callbacks across `TaskDetailPage.tsx`, `WorkspacePage.tsx`, `TeamPage.tsx`, `AnnouncementsPage.tsx`, `ReportsPage.tsx`, `NotificationsPage.tsx`, `DashboardPage.tsx`, and `App.tsx` with error handling and feedback toasts. Clarified `triggerAiEvaluation` messaging when optional Blaze-only `evaluateTaskSubmission` Cloud Functions are unavailable.

### 3. Cross-Platform Invite URL Interoperability
- **Android (`AndroidManifest.xml`, `InviteTokenHelper.kt`):** Added `gen-lang-client-0654512471.web.app` and `gen-lang-client-0654512471.firebaseapp.com` `/invite` HTTPS deep-link intent filters and added `ACCEPTED_WEB_LINK_HOSTS` allowlist validation while preserving `WEB_LINK_HOST = "teamflow.app"` and rejecting untrusted third-party hosts.

---

# Security Summary

- **Notification Anti-Forgery (`firestore.rules`):** Hardened `teams/{teamId}/notifications/{notificationId}` `allow create` so every created notification must match `adminUid == teamDoc(teamId).adminUid`, start with `read == false`, and satisfy strict role + relationship checks:
  - `TASK_REMINDER` can only be created by workspace Admins (`isTeamAdmin(teamId)`) for themselves (`recipientUid == request.auth.uid`) pointing to an existing `SCHEDULED_TASK`.
  - Admin-only notification types (`TASK_ASSIGNED`, `SUBMISSION_APPROVED`, `SUBMISSION_REJECTED`, `POINTS_ADJUSTED`, `JOIN_REQUEST_APPROVED`, `ROLE_UPDATED`, `OWNERSHIP_TRANSFERRED`, `ANNOUNCEMENT`, plus Admin `FEEDBACK_ADDED`) are strictly blocked for regular members and restricted to recipients in `memberUids`.
  - Member-originated task notifications (`SUBMISSION_RECEIVED`, `TASK_UPDATED`, `FEEDBACK_ADDED`) require the sender to be in `tasks/{targetId}.assigneeUids` and restrict the recipient to a valid team Admin/Owner (`isTeamAdminUid(...)`).
  - `JOIN_REQUEST_SUBMITTED` requires an existing `join_requests/{teamId}_{uid}` document and targets the workspace admin.
- **Per-Admin Reminder Isolation (`reminded_admins/{adminUid}`):** Enforced valid ID checks on `teamId`, `scheduleId`, and `adminUid`; restricted `get`, `list`, and `create` to the owning Admin (`request.auth.uid == adminUid` and `isTeamAdmin(teamId)`); required strict field whitelisting (`['teamId', 'scheduleId', 'adminUid', 'createdAt']`); disallowed client `update`/`delete`; and verified the parent scheduled task still has `status == 'PENDING'`.
- **Scheduled Task Whitelisting (`scheduled_tasks`):** Added a complete `keys().hasOnly(...)` schema whitelist on `create` matching `isValidScheduledTask` so arbitrary unvalidated fields cannot be injected.
- **Storage Rules Constraint (`storage.rules`):** Firebase Storage Rules' built-in `firestore.get()` helper only reads the `(default)` Firestore database and cannot query this project's named Firestore database (`ai-studio-android-teamflow-4c668978-1e7b-4016-9269-c916ec506d41`). Storage rules therefore enforce `request.auth != null` at the bucket layer while Firestore attachment metadata rules, client MIME/size checks (10 MB attachments, 5 MB photos), and team-scoped reads enforce tenant isolation.
- **Client Secrets Hygiene:** Web `.env.example` contains placeholder keys only, `.env` is excluded from build deliverables, and private service account credentials do not exist in Web or Android bundles.

---

## PoC Verification

All post-edit verification checks passed after the final code changes:

| Suite / Check | Scope | Result |
| :--- | :--- | :--- |
| Firestore Rules Emulator (`firebase emulators:exec --only firestore --project gen-lang-client-0654512471 "node --test firestore.test.js"`) | Auth isolation, RBAC, invite links, attachments, scheduled tasks, notification anti-forgery, `reminded_admins` isolation, `scheduled_tasks` create whitelist | **18 / 18 tests passed** |
| Web Unit Tests (`npm --prefix web test`) | Points calculation parity, leaderboard exclusion, invite token hashing/parsing, IST timezone rollover & `buildManualPublishScheduleMetadata`, CSV escaping, QR payload compatibility | **10 / 10 tests passed** |
| Web Production Build (`npm --prefix web run build`) | TypeScript check (`tsc -b`) + Vite production bundle | **Built cleanly (`0` errors)** |
| Android Unit & Robolectric Suite (`gradle :app:testDebugUnitTest`) | Repository/Room/attachment checks, analytics & points, FCM notifications, scheduled reminder filtering, IST schedule date rollover, invite URL allowlist & QR UI/CUJ tests | **BUILD SUCCESSFUL (0 failures)** |
| Android APK Build (`compile_applet`) | Full Android debug compilation | **Build succeeded** |

---

## Deliverables & Repository Status

- **Web Final Package:** `/ISSAC_TTM_Web_Final.zip` containing `firebase.json`, `.firebaserc`, `firestore.rules`, `firestore.indexes.json`, `storage.rules`, and `web/` (excluding `web/node_modules`, `web/dist`, `.env`, `.git`, APKs, and logs).
- **Web Setup Docs:** `/web/.env.example` and Windows CMD guide `/web/README.md`.
- **GitHub Repository (`https://github.com/ameerkasim/Teamflow`):** No `.git` metadata directory is present inside this container workspace, so commits cannot be pushed automatically from here; commit and push from your local Git checkout using the updated source files.
- **Deployment Policy:** No live Firebase deployment (`firebase deploy`) or live project mutation was performed.
