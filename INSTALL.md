# AIKEY Installation & Setup Guide

## 1. Install the Android Keyboard

### Option A: Install Prebuilt Signed Release APK
1. Transfer `android/app/build/outputs/apk/release/app-release.apk` to your Android device (Android 8.0 / API 26 or newer), or install via ADB:
   ```powershell
   adb install -r D:\aikeyboard\android\app\build\outputs\apk\release\app-release.apk
   ```
2. Open the **AIKEY** app from your launcher.
3. Follow the on-screen onboarding steps:
   - Tap **Open Keyboard Settings** and toggle **AIKEY Keyboard** ON.
   - Tap **Choose Keyboard** and select **AIKEY Keyboard** in the system picker.
   - Test typing, `/calc 2+2 ` (Space), Shift/Caps Lock, and `🌐` keyboard switching in the built-in **Field-Type Test Arena**.

### Option B: Build from Source
1. Copy `android/keystore.properties.example` to `android/keystore.properties` and point it to your release keystore.
2. *(Optional for AI commands)* Place your Firebase `google-services.json` in `android/app/google-services.json`.
3. Build:
   ```powershell
   cd D:\aikeyboard\android
   .\gradlew.bat assembleRelease
   ```

## 2. Deploy the Backend (Required for `/ai`, `/comment`, `/ask`, and Rewriting)

1. Navigate to `backend/` and install dependencies:
   ```bash
   cd backend
   npm ci
   npm run build
   ```
2. Copy `.env.example` to `.env` and set `FIREBASE_PROJECT_ID`, `FIREBASE_SERVICE_ACCOUNT_JSON` (or `GOOGLE_APPLICATION_CREDENTIALS`), `GEMINI_API_KEY`, and optionally `TAVILY_API_KEY`. See [backend/README.md](backend/README.md) for all variables.
3. Host behind an HTTPS reverse proxy (Cloud Run, Fly.io, Render, or Nginx + TLS).
4. Verify `GET https://your-domain/v1/health` returns `"status": "ok"`.
5. Paste `https://your-domain` into **AI Backend & Account -> HTTPS Backend URL** in the AIKEY Android app.
