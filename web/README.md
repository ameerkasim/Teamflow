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

1. Extract `ISSAC_TTM_Web_v1.0.6_Source_Final.zip` (for example to `C:\Projects\ISSAC_TTM_Web`).
2. Open **Command Prompt (`cmd`)** and navigate to the extracted project root folder (containing `firebase.json`, `.firebaserc`, `firestore.rules`, `firestore.indexes.json`, `storage.rules`, and `web\`):
   ```cmd
   cd /d C:\Projects\ISSAC_TTM_Web
   ```
3. *(Optional)* Only if overriding the default Firebase Web client values in `web\src\firebase\config.ts` or enabling **FCM Web Push** token registration, copy `web\.env.example` to `web\.env` and fill in `VITE_FIREBASE_APP_ID` / `VITE_FIREBASE_VAPID_KEY` (from Firebase Console -> Project Settings -> Cloud Messaging -> Web Push certificates). Never place private admin credentials or service-account keys in `web\.env`.

---

## 3. Windows CMD Commands (Run from Extracted Project Root)

Because the Web app manifest (`package.json` and `package-lock.json`) lives in `web\` alongside the root Firebase configs, run the following commands directly from `C:\Projects\ISSAC_TTM_Web`:

1. **Install dependencies** (clean install from `web\package-lock.json`):
   ```cmd
   npm ci --prefix web
   ```

2. **Verify dependency audit & package graph**:
   ```cmd
   npm --prefix web audit
   npm --prefix web ls glob minimatch uuid archiver archiver-utils rimraf
   npm --prefix web explain @grpc/grpc-js
   ```

3. **Run automated test suite**:
   ```cmd
   npm --prefix web test
   ```

4. **Create production build** (TypeScript check + Vite bundle into `web\dist\`):
   ```cmd
   npm --prefix web run build
   ```

4. **Start local development server**:
   ```cmd
   npm --prefix web run dev
   ```
   Press `Ctrl+C` in CMD when done.

5. **Preview production build locally**:
   ```cmd
   npm --prefix web run preview
   ```

*(Alternatively, you can `cd web` first and run `npm ci`, `npm test`, `npm run build`, `npm run dev`, and `npm run preview`, then `cd ..` before running Firebase CLI commands.)*

---

## 4. Deploy to Firebase Hosting (`gen-lang-client-0654512471`)

From `C:\Projects\ISSAC_TTM_Web`:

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
- **Notifications & Spark vs Blaze Clarification:** Foreground/open-tab browser notifications and real-time in-app alerts work fully on the **Spark Free** plan. Server-dispatched closed-browser OS push (`sendTeamFlowPushNotification` in `functions/`) and `evaluateTaskSubmission` require **Blaze** Cloud Functions deployment plus `VITE_FIREBASE_VAPID_KEY` in `web\.env` and deploying the updated `firestore.rules` (`allow update/create` on `fcm_tokens` for `WEB` platform).
