# ISSAC TTM Web Portal — Windows Local Build & Firebase Hosting Guide

The **ISSAC TTM (ISSAC TEAM TASK MANAGEMENT)** Web application is the desktop and mobile-responsive companion for the ISSAC TTM Android application (`com.aistudio.teamflow.kxmpzq`). Both clients share the same **Firebase Spark Free Plan** backend:

- **Firebase Project ID:** `gen-lang-client-0654512471`
- **Firestore Database ID:** `ai-studio-android-teamflow-4c668978-1e7b-4016-9269-c916ec506d41`
- **Firebase Storage Bucket:** `gen-lang-client-0654512471.firebasestorage.app`
- **Scheduled Task Workflow:** 100% Spark-Free client-side manual publication & per-Admin idempotent `reminded_admins/{adminUid}` dashboard reminders (no Cloud Scheduler or Cloud Functions runtime required).

---

## 1. Prerequisites on Windows

1. **Install Node.js (LTS v20 or v22)**  
   Download and install from https://nodejs.org/ and verify in **Windows Command Prompt (`cmd.exe`)**:
   ```cmd
   node -v
   npm -v
   ```

2. **Install Firebase CLI globally**:
   ```cmd
   npm install -g firebase-tools
   firebase --version
   ```

---

## 2. Extract the Web Package

1. Extract `ISSAC_TTM_Web_Final.zip` (for example to `C:\Projects\issac-ttm-web`).
2. Open **Command Prompt (`cmd`)** and change into the extracted root directory (containing `firebase.json`, `.firebaserc`, `firestore.rules`, `firestore.indexes.json`, `storage.rules`, and `web\`):
   ```cmd
   cd /d C:\Projects\issac-ttm-web
   ```
3. *(Optional)* Only if overriding the default Firebase Web client values in `web\src\firebase\config.ts`, copy `web\.env.example` to `web\.env` and fill in your values. Never place private admin credentials or API keys in `web\.env`.

---

## 3. Install Dependencies, Run Tests & Build in CMD

```cmd
cd web
npm ci
npm test
npm run build
cd ..
```

To preview the production build locally before deploying:
```cmd
cd web
npm run preview
```

---

## 4. Deploy to Firebase Hosting (`gen-lang-client-0654512471`)

From `C:\Projects\issac-ttm-web`:

1. **Sign in to Firebase**:
   ```cmd
   firebase login
   ```

2. **Verify the active Firebase project** (from `.firebaserc`):
   ```cmd
   firebase use
   ```
   Expected active project: `gen-lang-client-0654512471`.

3. **Deploy updated Firestore rules and indexes (recommended when deploying the audited bundle)**:
   ```cmd
   firebase deploy --only firestore:rules,firestore:indexes --project gen-lang-client-0654512471
   ```

4. **Deploy to live Firebase Hosting** (Spark Free compatible):
   ```cmd
   firebase deploy --only hosting --project gen-lang-client-0654512471
   ```

Live Hosting URLs:
- **Primary URL:** `https://gen-lang-client-0654512471.web.app`
- **Alternate URL:** `https://gen-lang-client-0654512471.firebaseapp.com`

---

## 5. Notes & Post-Deploy Checklist

- **Google Sign-In Authorized Domains:** Confirm `gen-lang-client-0654512471.web.app` and `gen-lang-client-0654512471.firebaseapp.com` are enabled in **Firebase Console -> Authentication -> Settings -> Authorized domains**.
- **Android App Links & Cross-Platform Invites:** `firebase.json` serves `/.well-known/assetlinks.json` and both Android and Web accept `/invite?token=...` links for `teamflow.app`, `gen-lang-client-0654512471.web.app`, and `gen-lang-client-0654512471.firebaseapp.com`.
- **Optional Blaze-Only Feature:** Standard task scheduling, reminders, manual publication, submissions, approvals, points, leaderboards, reports, and file attachments work fully on the **Spark Free** plan. The optional `evaluateTaskSubmission` callable Cloud Function in `AiEvaluationSection` requires Cloud Functions (Blaze) if enabled; on Spark Free it displays a clear status message without blocking manual grading.
