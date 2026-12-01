# TeamFlow Web Portal — Windows Local Build & Firebase Hosting Guide

TeamFlow Web is the responsive desktop/tablet/laptop web companion for the **TeamFlow Android Application**. Both Android and Web share the exact same Firebase project (`gen-lang-client-0654512471`), Firebase Authentication, Cloud Firestore database (`ai-studio-android-teamflow-4c668978-1e7b-4016-9269-c916ec506d41`), and Firebase Storage bucket (`gen-lang-client-0654512471.firebasestorage.app`).

---

## 1. Prerequisites on Windows

1. **Install Node.js (LTS v20 or v22)**  
   Download and install from: https://nodejs.org/  
   Verify in **Windows Command Prompt (`cmd.exe`)**:
   ```cmd
   node -v
   npm -v
   ```

2. **Install Firebase CLI globally** (via npm in CMD):
   ```cmd
   npm install -g firebase-tools
   firebase --version
   ```

---

## 2. Extract & Open Command Prompt

1. Extract `teamflow-web-windows.zip` (for example to `C:\Projects\teamflow-web`).
2. Open **Command Prompt (`cmd`)** and navigate to the extracted project root folder (the folder containing `firebase.json`, `.firebaserc`, and `web\`):
   ```cmd
   cd /d C:\Projects\teamflow-web
   ```

---

## 3. Install Dependencies, Test & Build

Install the exact pinned npm packages inside `web\`, run unit tests, and compile the production bundle into `web\dist\`:

```cmd
cd web
npm ci
npm test
npm run build
cd ..
```

*(If you ever modify dependencies later, use `npm install` instead of `npm ci`.)*

To preview the production build locally before deploying:
```cmd
cd web
npm run preview
```

---

## 4. Deploy to Firebase Hosting (Existing Project: `gen-lang-client-0654512471`)

From the project root folder (`C:\Projects\teamflow-web`):

1. **Sign in to Google / Firebase**:
   ```cmd
   firebase login
   ```

2. **Verify the active Firebase project** (configured in `.firebaserc`):
   ```cmd
   firebase use
   ```
   Expected active project: `gen-lang-client-0654512471`.

3. *(Optional)* **Preview on a temporary Hosting channel first**:
   ```cmd
   firebase hosting:channel:deploy preview --project gen-lang-client-0654512471
   ```

4. **Deploy to live Firebase Hosting** (deploys Hosting only; does NOT overwrite Firestore rules, Storage rules, or Cloud Functions):
   ```cmd
   firebase deploy --only hosting --project gen-lang-client-0654512471
   ```

After deployment finishes, the CLI outputs your live public URL:
- **Primary URL:** `https://gen-lang-client-0654512471.web.app`
- **Alternate URL:** `https://gen-lang-client-0654512471.firebaseapp.com`

---

## 5. Post-Deploy Checklist

- **Google Sign-In Authorized Domains**: In **Firebase Console → Authentication → Settings → Authorized domains**, ensure `gen-lang-client-0654512471.web.app` and `gen-lang-client-0654512471.firebaseapp.com` are listed (Firebase adds them automatically for Hosting projects, but confirm if Google Sign-In shows `auth/unauthorized-domain`).
- **Android App Links**: `firebase.json` preserves `/.well-known/assetlinks.json` so `https://gen-lang-client-0654512471.web.app/invite?token=...` continues working seamlessly with the TeamFlow Android APK (`com.aistudio.teamflow.kxmpzq`).
- **Security**: No private service-account keys or server secrets are bundled in `web/`; only public Firebase Web client configuration (`web/src/firebase/config.ts`) is included, protected by `firestore.rules` and `storage.rules`.
