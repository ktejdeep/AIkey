# AIKEY Privacy & Security Architecture

## Core Privacy Commitments

1. **Zero Keystroke Monitoring**: Ordinary typing is processed exclusively on-device via Android's `InputMethodService` and `InputConnection`. No keystrokes are buffered for telemetry, uploaded, or stored.
2. **100% Local Arithmetic (`/calc`)**: `/calc` runs a deterministic recursive-descent parser (`LocalCalculator`) on-device. It never uses `eval()` and never sends expressions over the network.
3. **Explicit Command Boundaries**:
   - `/ai <prompt>` transmits only the prompt text following `/ai `.
   - `/comment <question>` and `/ask <question>` transmit only the question text following the command.
   - Selective rewriting transmits only `selectedText`, bounded `precedingContext` (max 200 chars on Android, validated max 400 chars on backend), bounded `followingContext` (max 200 chars on Android, validated max 400 chars on backend), and the editing `instruction`.
4. **No Full Conversation Scraping**: AIKEY uses `InputConnection.getSurroundingText(200, 200, 0)` on Android 12+ (with bounded `getTextBeforeCursor(200, 0)` / `getTextAfterCursor(200, 0)` fallback on Android 8.0–11). It never uses `AccessibilityService` or `ClipboardManager` monitoring.
5. **Sensitive Field Protection**: `EditorInfoHelper` detects password variations (`TYPE_TEXT_VARIATION_PASSWORD`, `TYPE_TEXT_VARIATION_VISIBLE_PASSWORD`, `TYPE_TEXT_VARIATION_WEB_PASSWORD`, `TYPE_NUMBER_VARIATION_PASSWORD`) and `IME_FLAG_NO_PERSONALIZED_LEARNING`. In sensitive fields, all slash-command suggestions, `/calc` triggers, rewrite actions, and AI requests are disabled.
6. **Prompt-Free Logging**:
   - Android (`app/src/main`): Zero `Log.*` or `println` calls containing user text.
   - Backend (`backend/src/logging/logger.ts`): Logs only `ts`, `requestId`, `route`, `method`, `uidHash` (truncated SHA-256), `statusCode`, `latencyMs`, and `errorCode`. Raw prompts, questions, selected text, and AI responses are never logged and no chat history database exists.
7. **Transport & Credential Isolation**:
   - `AikeyApiClient` strictly enforces `https://` URLs.
   - LLM (`GEMINI_API_KEY`) and Search (`TAVILY_API_KEY`) credentials live exclusively on the backend and are never embedded in the APK.
   - Requests require Firebase Authentication (`Authorization: Bearer <idToken>`) and Firebase App Check (`X-Firebase-AppCheck`).
8. **No Fabricated Responses**: When Firebase or AI providers are unconfigured, the backend returns HTTP `503` (`FIREBASE_NOT_CONFIGURED` / `PROVIDER_NOT_CONFIGURED`) and the keyboard displays the real configuration error.

## Phase 6 Static & Automated Audit Summary

- **Android source scan**: Verified 0 occurrences of `ClipboardManager`, `AccessibilityService`, `eval(`, `GEMINI_API_KEY`, `TAVILY_API_KEY`, `http://` endpoints, or prompt logging in `android/app/src/main`.
- **Backend source scan**: Verified `console.log` is used only in `logger.ts` (prompt-free JSON) and `index.ts` (startup readiness flags).
- **Automated test verification**: Verified auth enforcement, App Check enforcement, `503` unconfigured behavior, rate limiting, quotas, timeouts, bounded selection verification, and local `/calc` parsing via automated unit and API tests.
