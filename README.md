# ISSAC TEAM TASK MANAGEMENT (ISSAC TTM) — Android Application

**Institution:** Sir Issac Newton College of Engineering and Technology (SINCET) — Skill Development Cell  
## 🌐 Live Website

🔗 [View Live web app](https://gen-lang-client-0654512471.web.app/)

**Live Web Portal:** https://gen-lang-client-0654512471.web.app/  
**Application ID:** `com.aistudio.teamflow.kxmpzq`  
**Namespace:** `com.example`  
**Version:** `1.0.6` (`versionCode = 8`)

---

## Architecture & Core Features

- **UI Framework:** Kotlin + Jetpack Compose (Material 3) with responsive layouts for phones and tablets.
- **Authentication:** Google Sign-In via Jetpack **Credential Manager** (`GetSignInWithGoogleOption` & `GetGoogleIdOption`) paired with **Firebase Authentication**.
- **Cloud Database & Storage:** **Cloud Firestore (Enterprise Edition)** using named database `ai-studio-android-teamflow-4c668978-1e7b-4016-9269-c916ec506d41` in project `gen-lang-client-0654512471`, plus **Firebase Storage** for multi-format attachments and shared workspace files.
- **Workspaces & Shared Files:** Dedicated **College Workspaces** and **Class Workspaces** with grouped switcher, workspace type badges, and a built-in **Shared Files** repository inside every workspace.
- **Task Workflows & Work Preview:** Multi-member assignment, scheduled tasks, submissions, approval reviews, points & leaderboards, IST (`Asia/Kolkata`) scheduling, horizontal progress bars, and a dedicated **Work Preview** section with search (by User Name, Workspace Name, or Task Title) and inline previewing (Zoomable Images, PDF Renderer, TXT/CSV/RTF viewer, plus Open & Share).
- **Multi-Format Document Support:** Supports `PNG, JPG, WEBP, GIF, PDF, DOC, DOCX, PPT, PPTX, XLS, XLSX, TXT, CSV, ZIP, RTF` (up to 10 MB) for task reference docs, submission proofs, and workspace shared files.
- **Selectable Report Exports:** Generate and share workspace or task-category reports directly in **PDF (.pdf)**, **Word (.docx)**, or **Excel (.xlsx)** format.

---

## Firebase Configuration Files

- `app/google-services.json` — Firebase Android client configuration (`gen-lang-client-0654512471`)
- `app/src/main/res/values/firebase_applet_config.xml` — Named Firestore Database ID (`ai-studio-android-teamflow-4c668978-1e7b-4016-9269-c916ec506d41`)
- `firestore.rules`, `firestore.indexes.json`, `storage.rules` — Firebase security rules and collection-group index definitions

> Note: Never commit private `.env` files, `debug.keystore`, or upload keystore credentials. Use `.env.example` as reference when needed.

---

## Opening & Building in Android Studio

1. Extract `ISSAC_TTM_Android_Source_v1.0.5.zip` to a local folder (e.g., `C:\Projects\ISSAC_TTM_Android`).
2. Open **Android Studio** -> **File -> Open...** and select the extracted folder.
3. Wait for **Gradle Sync** to finish automatically.
4. Click **Build -> Make Project** or **Run -> Run 'app'** to install on a device/emulator.

---

## Windows CMD Build & Test Commands

Run from the extracted project root (`C:\Projects\ISSAC_TTM_Android`):

> If building locally via `assembleDebug` outside Android Studio, ensure `ANDROID_SDK_ROOT` is set and a local `debug.keystore` exists in the project root (if missing, generate one once with `keytool -genkey -v -keystore debug.keystore -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"`).

```cmd
cd /d C:\Projects\ISSAC_TTM_Android

:: Using Gradle installed on PATH (or Android Studio's Gradle):
gradle :app:testDebugUnitTest
gradle :app:compileDebugKotlin
gradle :app:assembleDebug

:: Or using the bundled Gradle Wrapper JAR directly on Windows without gradlew.bat:
java -classpath gradle\wrapper\gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain :app:testDebugUnitTest
java -classpath gradle\wrapper\gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain :app:assembleDebug
```

Debug APK output location:
`app\build\outputs\apk\debug\app-debug.apk` (a pre-built copy `ISSAC_TTM_Android_v1.0.5.apk` is also included).
