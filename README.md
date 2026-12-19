# AIKEY — AI-Powered Android Keyboard

AIKEY is a native, installable Android Input Method Editor (`com.aikey.keyboard`) built with Kotlin, `InputMethodService`, and Jetpack Compose Companion Settings, paired with a separate Node.js + TypeScript + Express backend.

## Features

- **Native Android Keyboard**: Custom View-based QWERTY, Shift & double-tap Caps Lock, Backspace repeat, Numbers/Symbols (`?123`, `=\<`), Email/URL/Number/Phone `InputType` adaptations, multiline Enter handling, Light/Dark themes, and configurable Compact/Normal/Tall height.
- **Local Calculator (`/calc`)**: 100% on-device recursive-descent arithmetic (`+`, `-`, `*`, `/`, decimals, `%`, `(...)`, `^`), executing on Space after a valid completed expression or via toolbar **Run**, with **Undo**. Never uses `eval()` and never touches the network.
- **Slash Commands (`/ai`, `/comment`, `/ask`)**: Cursor-local parser (`CommandParser`) with toolbar autocomplete, loading/cancel states, verified in-place replacement for `/ai`, and Preview/Insert for `/comment` & `/ask`.
- **Context-Aware Selective Rewriting**: Uses `InputConnection.getSurroundingText(200, 200, 0)` (with API 26–30 fallback) for **Formal**, **Casual**, **Grammar**, **Shorten**, **Expand**, **Clarity**, **Translate**, and **Custom…** instructions — with **Preview**, verified **Apply**, **Cancel**, **Undo**, and **Manual Insert** fallback.
- **Privacy-First Architecture**: Zero keystroke logging, sensitive/password field AI lockouts, HTTPS-only backend requests, Firebase Auth + App Check, rate limits, and daily user quotas.

## Documentation

- [ARCHITECTURE.md](ARCHITECTURE.md) — System architecture, data flows, and risk register
- [INSTALL.md](INSTALL.md) — APK installation and backend deployment guide
- [PRIVACY.md](PRIVACY.md) — Privacy guarantees and Phase 6 security audit
- [RELEASE_CHECKLIST.md](RELEASE_CHECKLIST.md) — GitHub release & live-verification checklist
- [backend/README.md](backend/README.md) — Backend environment variables and API reference
