WORKFLOW DESKTOP VIEW APP
## 🌐 Live Website

🔗 [DEKTOP LIVE APP VIEW](https://gen-lang-client-0654512471.web.app/) 
# TeamFlow — Android Team Management & Task Approval App

TeamFlow is a private workspace, task assignment, daily progress tracking, approval workflow, announcement, and reporting Android application built with **Kotlin**, **Jetpack Compose (Material 3)**, and **Firebase**.

---

## Core Architecture

- **UI Framework:** Jetpack Compose + Material Design 3 (`Forest Green #123D2B`, `Dark Navy #0F172A`, `Premium Gold #D4A64A`, `Soft Ivory #F7F8F4`, `Plus Jakarta Sans` typography).
- **Authentication:** Google Sign-In via Jetpack **Credential Manager** (`GetSignInWithGoogleOption` & auto sign-in via `GetGoogleIdOption`) paired with **Firebase Authentication**.
- **Cloud Database & Security:** **Cloud Firestore (Enterprise Edition)** with zero-trust `firestore.rules` enforcing strict Admin vs Member boundaries, schema validation, and immutable audit trails (`approval_history`, `activity_logs`, `daily_updates/*/revisions`).
- **Timezone:** Standardized to `Asia/Kolkata` (IST) across deadlines, overdue detection, daily updates, and weekly Monday–Sunday charts.
- **Reports & Media:**
  - Native Android `PdfDocument` generator producing A4 PDFs (`DAILY_TEAM`, `WEEKLY_TEAM`, `INDIVIDUAL_MEMBER`, `MONTHLY_TEAM`, `CUSTOM_RANGE`, `TASK_SUMMARY`, `TEAM_PERFORMANCE`) shared cleanly via `FileProvider`.
  - Zero-permission Android Photo Picker (`PickVisualMedia`) and `OpenDocument` attachment support with compressed image previews synced in Firestore.

---

## Roles & Capabilities

### Admin / Team Leader
- Create and manage workspaces, invite team members by Google email, activate/deactivate accounts, and configure workspace target hours and revision policies.
- Create, edit, archive, cancel, and delete tasks with multi-member assignment, priorities, IST due dates, and estimated hours.
- Review pending task submissions, approve or reject with required feedback, and inspect immutable approval history and workspace audit logs.
- Publish/pin/delete announcements and export team-wide or per-member A4 PDF reports.

### Team Member
- View personal dashboard, overdue/urgent focus queue, and weekly activity chart.
- Start assigned tasks, update progress percentage, report blockers, attach files/screenshots, and submit or revise work for review.
- Log IST daily updates with full revision history, manage personal portfolio & achievements, view notifications & announcements, and export personal A4 PDF reports.

---

## Firebase & Security Rules Setup

- Database ID is configured in `app/src/main/res/values/firebase_applet_config.xml` (`firestore_database_id`).
- Firebase client registration lives in `app/google-services.json`.
- Firestore security rules (`firestore.rules`) and schema (`firebase-blueprint.json`) are validated locally with `@firebase/rules-unit-testing`:

```bash
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

---

## Building & Testing

```bash
# Compile Android Kotlin sources
gradle :app:compileDebugKotlin

# Run local JVM & Robolectric unit tests
gradle :app:testDebugUnitTest
```
