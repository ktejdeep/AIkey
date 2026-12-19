# AIKEY GitHub Release Checklist

## Pre-Release Code & Security Checks
- [x] `PRIVACY.md`, `INSTALL.md`, `ARCHITECTURE.md`, and `README.md` up to date
- [x] `.gitignore` excludes `*.jks`, `keystore.properties`, `.env`, `google-services.json`, `node_modules/`, and `build/`
- [x] Static audit confirms zero hardcoded API keys or prompt logging in `android/` and `backend/`
- [x] Android unit tests pass (`.\gradlew.bat testDebugUnitTest`)
- [x] Backend TypeScript check, build, and API tests pass (`tsc`, `node --test`)
- [x] Signed release APK built and verified with `apksigner verify`

## Pre-Production Live Verification (Requires Target Credentials & Device)
- [ ] Drop `google-services.json` into `android/app/` and verify Firebase Auth sign-in + Play Integrity App Check token retrieval
- [ ] Deploy `backend/` with live `GEMINI_API_KEY` and Firebase service account; verify `GET /v1/health` shows `true` for Firebase and AI provider
- [ ] Test `/ai`, `/comment`, `/ask`, and all 8 rewrite actions end-to-end against the live backend
- [ ] Verify IME enable/select/type/switch-back on physical Android device across third-party apps (WhatsApp, Gmail, Chrome, Notes)

## GitHub Release Steps
1. Tag release (`git tag -a v1.0.0 -m "AIKEY v1.0.0"`).
2. Attach `app-release.apk` (do **not** commit `keystore/` or `keystore.properties`).
3. Include SHA-256 checksum of `app-release.apk` in release notes.
