# AIKEY — System Architecture & Phase 0 Blueprint

## 1. Product Overview

AIKEY is a native, installable, AI-powered Android Input Method Editor (IME) with an accompanying Compose-based Settings application and a separate TypeScript/Express backend. It operates inside any Android app that accepts third-party keyboard input without requiring host apps to integrate an SDK.

## 2. Verified Development Environment (Phase 0)

| Component | Status / Version | Location |
|---|---|---|
| OS | Windows | — |
| Android Studio | Installed | `C:\Program Files\Android\Android Studio\bin\studio64.exe` |
| Bundled JDK (JBR) | OpenJDK 21.0.6 | `C:\Program Files\Android\Android Studio\jbr` |
| System JDK | Java 23.0.1 | On `PATH` (use JBR 21 for Gradle builds) |
| Android SDK | `android-36`, Build Tools `36.1.0` | `%LOCALAPPDATA%\Android\Sdk` |
| ADB | Installed | `%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe` |
| Android Emulator | Binary installed, **0 AVDs configured** | `%LOCALAPPDATA%\Android\Sdk\emulator\emulator.exe` |
| Global Gradle | Not on `PATH` | Will use Gradle Wrapper (`gradlew.bat`) in `android/` |
| Node.js / npm | `v22.19.0` / `10.9.3` | On `PATH` |

> **Note on JDK**: System `java` is JDK 23.0.1, which can cause compatibility issues with some Gradle/AGP versions. All Gradle commands in `android/` should set `JAVA_HOME=C:\Program Files\Android\Android Studio\jbr` (or configure `org.gradle.java.home` in `gradle.properties`).

---

## 3. Repository & Project Structure

```text
D:\aikeyboard\
├── ARCHITECTURE.md                 # System architecture, contracts, risks, Phase 1 plan
├── README.md                       # Project overview, setup, and milestone status
├── android\                        # Single Android application package (com.aikey.keyboard)
│   ├── app\
│   │   └── src\
│   │       ├── main\
│   │       │   ├── AndroidManifest.xml
│   │       │   ├── res\
│   │       │   │   ├── xml\method.xml          # InputMethodService metadata
│   │       │   │   └── values\                 # Themes, colors, strings
│   │       │   └── java\com\aikey\keyboard\
│   │       │       ├── ime\                    # InputMethodService, InputConnection, EditorInfo
│   │       │       ├── ui\keyboard\            # Native Views (custom ViewGroup, KeyButton, themes)
│   │       │       ├── ui\toolbar\             # AI toolbar, command autocomplete, rewrite bar
│   │       │       ├── command\                # Modular command parser (/calc, /ai, /comment, /ask)
│   │       │       ├── calc\                   # Local recursive-descent math engine (no eval)
│   │       │       ├── rewrite\                # Contextual selection capture & verified replacement
│   │       │       ├── ai\                     # AI request manager & cancellation/timeout
│   │       │       ├── network\                # OkHttp/Retrofit client, HTTPS, Firebase Auth/AppCheck
│   │       │       ├── data\                   # DataStore preferences shared between IME & Settings
│   │       │       └── settings\               # Jetpack Compose Companion Settings Activity
│   │       ├── test\                           # JUnit unit tests (parser, calc, rewrite verifier)
│   │       └── androidTest\                    # Android instrumentation tests
│   ├── build.gradle.kts
│   ├── settings.gradle.kts
│   └── gradle.properties
└── backend\                        # Separate Node.js + TypeScript + Express API
    ├── package.json
    ├── tsconfig.json
    ├── .env.example
    └── src\
        ├── index.ts                # Server entry point
        ├── app.ts                  # Express app wiring & middleware
        ├── config\                 # Env validation (Zod), timeouts, limits
        ├── middleware\             # Firebase ID token, App Check, rate limit, quota, error handler
        ├── routes\                 # /v1/health, /v1/ai/generate, /v1/ai/answer, /v1/ai/rewrite
        ├── providers\
        │   ├── ai\                 # AIProvider interface + GeminiAdapter
        │   └── search\             # SearchProvider interface + Tavily/CustomSearchAdapter
        └── logging\                # Prompt-free operational logger
```

---

## 4. Android SDK & Toolchain Decisions

| Setting | Value | Rationale |
|---|---|---|
| Application ID / Namespace | `com.aikey.keyboard` | Clean single-package IME + Companion Settings |
| `compileSdk` | `36` | Matches installed `android-36` SDK platform |
| `targetSdk` | `35` | Stable target behavior with modern IME & edge-to-edge rules |
| `minSdk` | `26` (Android 8.0) | Covers modern APIs while still exercising pre-API-31 `getSurroundingText()` fallback |
| Kotlin | `2.1.x` | Modern coroutines + Compose compiler plugin |
| AGP / Gradle | `8.9.x` / `8.11.x` | Compatible with JBR 21 and SDK 36 |
| IME View Layer | Native Android Views (`ViewGroup`, custom `KeyButton`) | Lowest cold-start latency & memory footprint in `InputMethodService`; avoids deprecated `KeyboardView`/`Keyboard` |
| Companion Settings UI | Jetpack Compose (Material 3) | Modern settings, onboarding, Firebase sign-in, and privacy disclosure |
| Persistence | Jetpack DataStore (Preferences) | Shared configuration between `InputMethodService` and Companion Settings |
| Networking | OkHttp + Retrofit + Kotlinx Serialization (or Moshi) | Strict HTTPS, request timeouts, Auth/App Check header interceptors |
| Auth & Integrity | Firebase Auth + Firebase App Check | Shared user identity and app attestation |

---

## 5. Core Subsystem Designs

### 5.1 Native IME & Keyboard (`ime/`, `ui/keyboard/`)
- **`AikeyInputMethodService : InputMethodService`**:
  - Manages `onCreateInputView()`, `onStartInput(attribute, restarting)`, `onStartInputView(attribute, restarting)`, `onUpdateSelection(...)`, and `onFinishInputView(finishingInput)`.
  - Inspects `EditorInfo.inputType` to:
    - Switch layout hints (text, email, URI, number, phone).
    - Detect **sensitive fields** (`TYPE_TEXT_VARIATION_PASSWORD`, `TYPE_TEXT_VARIATION_VISIBLE_PASSWORD`, `TYPE_TEXT_VARIATION_WEB_PASSWORD`, `TYPE_NUMBER_VARIATION_PASSWORD`, and OTP/no-personalized-learning flags `IME_FLAG_NO_PERSONALIZED_LEARNING` / `autofillHints`) and **disable all AI features** in those fields.
- **Custom Native Keyboard Views**:
  - Built with `LinearLayout`/`ConstraintLayout` + custom `KeyButton` views (no `KeyboardView` or `Keyboard`).
  - Supports QWERTY, Shift/Caps Lock, Backspace (with repeat-delete), Space, Enter (respecting `EditorInfo.imeOptions` action labels/actions), Numbers/Symbols (`123` / `=\\<`), and Light/Dark themes.

### 5.2 Command System (`command/`)
- **Bounded Cursor-Local Parsing**:
  - Reads only a small bounded window immediately before the cursor (e.g., up to 512 chars via `getTextBeforeCursor(512, 0)`), never the entire editor.
  - Recognizes `/calc`, `/ai`, `/comment`, and `/ask` (alias for `/comment`) only when `/` starts at the beginning of the text or after whitespace/newline, distinguishing commands from URLs (`https://...`) or paths (`a/b`).
  - Triggers command autocomplete chip bar when the active token starts with `/`.

### 5.3 Local Calculation Engine (`calc/`)
- **100% Local, Zero `eval()`, Never Sent to Backend**:
  - Tokenizes and evaluates arithmetic via a deterministic **recursive-descent parser** supporting `+`, `-`, `*`, `/`, decimals, unary `+/-`, percentages (`%`), parentheses `(...)`, and powers (`^`).
  - Triggered when the user presses **Enter** (or taps **Run** in the toolbar) while an active `/calc <expr>` command is present, allowing natural spaces inside expressions (e.g., `/calc (12 + 8) * 3.5`).
  - If valid: replaces the `/calc <expr>` range with the formatted result and offers a toolbar **Undo** action.
  - If invalid: shows a concise non-intrusive syntax hint in the toolbar without altering the text or calling any network API.

### 5.4 AI Request Manager & `/ai`, `/comment` (`ai/`)
- **`/ai <prompt>`**: Captures only `<prompt>` after `/ai `. Triggered via toolbar **Run** (or Enter when in command mode). Sends to `POST /v1/ai/generate`. On response, verifies that the target editor/input connection and original command range are still valid before replacing; otherwise displays the result in the keyboard preview card with an explicit **Insert** button.
- **`/comment <question>` / `/ask <question>`**: Captures only `<question>`. Sends to `POST /v1/ai/answer`. Displays the answer in a keyboard preview card with **Insert** / **Dismiss** actions (and source attribution if search was used).

### 5.5 Contextual Rewriting (`rewrite/`)
- Invoked from the AI toolbar when text is selected in the host app.
- **Bounded Context Capture**:
  - On Android 12+ (API 31+): uses `InputConnection.getSurroundingText(beforeMax, afterMax, 0)` with strict bounds (e.g., max 200 chars before, 200 chars after).
  - On Android 8.0–11 (API 26–30): falls back to `getSelectedText(0)`, `getTextBeforeCursor(200, 0)`, and `getTextAfterCursor(200, 0)`.
  - Never retrieves full conversation history; never uses Accessibility Services or clipboard monitoring.
- **Verified Replacement**:
  - Stores a snapshot of `(selectedText, selectionStart, selectionEnd)` before sending `POST /v1/ai/rewrite`.
  - Shows a **Preview** with **Apply**, **Cancel**, and **Undo** (after apply).
  - Before applying, re-verifies that the selection still matches the captured snapshot; if the host app's `InputConnection` doesn't support verification or selection shifted, falls back to manual **Copy/Insert** preview.

---

## 6. Backend Architecture (`backend/`)

- **Stack**: Node.js 22, TypeScript, Express.js, Zod, `firebase-admin`.
- **Endpoints**:
  - `GET /v1/health` — Readiness & provider configuration status (no secrets leaked).
  - `POST /v1/ai/generate` — `/ai` prompt completion.
  - `POST /v1/ai/answer` — `/comment` / `/ask` Q&A (may invoke `SearchProvider` when current info is needed).
  - `POST /v1/ai/rewrite` — Contextual selection rewriting.
- **Security & Privacy Pipeline**:
  1. HTTPS-only in production.
  2. `RequestSizeLimit` (e.g., 16 KB JSON body limit).
  3. `FirebaseAppCheck` verification middleware.
  4. `FirebaseAuth` ID token verification (`Authorization: Bearer <token>`).
  5. Per-user rate limiting & daily/monthly quota enforcement (storing only non-content usage counters).
  6. Zod schema validation (rejecting oversized prompts/context).
  7. Provider execution with strict timeouts (`AbortController`).
  8. **Prompt-free logging**: Logs request ID, endpoint, UID hash, latency, status code, and token/quota metadata — **never** prompts, questions, selected text, or AI outputs.
  9. **Explicit configuration errors**: If `GEMINI_API_KEY` or `SEARCH_API_KEY` is missing, returns HTTP `503` with a clear configuration error — never fabricates or mocks AI responses in production.

---

## 7. Identified Implementation Risks & Mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| **Host app `InputConnection` quirks** (WhatsApp, Instagram, Gmail, browsers) | Some apps batch updates, ignore `setComposingText`, or return stale `ExtractedText` / `onUpdateSelection` | Always verify `getSelectedText()` / `getTextBeforeCursor()` immediately before replacement; provide toolbar **Preview + Manual Insert** fallback whenever verification fails. |
| **No AVD configured on dev machine** | Cannot run emulator tests until an AVD is created or a physical device is connected via ADB | Create a standard Pixel API 35 AVD or connect a physical Android device via USB debugging before Phase 1/2 IME testing. |
| **JDK 23 on `PATH` vs AGP/Gradle** | Gradle may fail if launched with JDK 23 | Pin `org.gradle.java.home` to Android Studio's JBR 21 (`C:\Program Files\Android\Android Studio\jbr`) in `gradle.properties`. |
| **Firebase config not yet provisioned** | Auth & App Check calls cannot succeed against production Firebase without `google-services.json` & service account | Surface explicit "Firebase not configured" UI/API state and provide a clear setup guide; keep unit tests decoupled from live Firebase. |
| **Latency & memory in `InputMethodService`** | Heavy UI or blocking I/O freezes typing | Use lightweight Native Views for keyboard, keep `/calc` synchronous/local on background-safe small inputs, and run all network calls off the main thread via Coroutines. |

---

## 8. Phase 1 Implementation Plan (Next Milestone)

Phase 1 will establish a **compilable, installable Android skeleton + minimal Express backend** without jumping ahead to AI/rewriting:

1. **Android Project Bootstrap (`D:\aikeyboard\android`)**:
   - Initialize Gradle Kotlin DSL (`build.gradle.kts`, `settings.gradle.kts`, `gradle.properties` with JBR 21, `gradlew.bat`).
   - Configure `com.aikey.keyboard` (`compileSdk = 36`, `targetSdk = 35`, `minSdk = 26`).
   - Add `AndroidManifest.xml` declaring `AikeyInputMethodService` (`BIND_INPUT_METHOD`) and `MainActivity` (Compose Companion Settings).
   - Implement a working **Phase 1 Native Keyboard** (QWERTY, Shift/Caps, Backspace, Space, Enter, Numbers/Symbols, Light/Dark theme, `EditorInfo` input-type handling).
   - Verify compilation (`assembleDebug`) and unit test execution (`testDebugUnitTest`).
2. **Backend Bootstrap (`D:\aikeyboard\backend`)**:
   - Initialize `package.json`, `tsconfig.json`, Express app, Zod config loader, prompt-free logger, and `GET /v1/health`.
   - Define `AIProvider` and `SearchProvider` TypeScript interfaces.
   - Add backend unit/API tests (`vitest` or `node:test` + `supertest`) for `/v1/health` and config validation.
3. **Verification**:
   - Build debug APK (`app-debug.apk`), run Android unit tests, run `tsc` + backend tests, and report exact results.
