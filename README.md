# AIKEY — AI-Powered Android Keyboard

AIKEY is a native, installable Android Input Method Editor (`com.aikey.keyboard`) built with Kotlin, `InputMethodService`, and Jetpack Compose Companion Settings, paired with a separate Node.js + TypeScript + Express backend.

---

## How to Use AIKEY (User Guide)

### 1. Normal Typing
- Full QWERTY, Shift & double-tap Caps Lock (`⇪`), Backspace repeat, Numbers & Symbols (`?123`, `=\<`), Email/URL/Number/Phone layouts, Light/Dark themes, and configurable Compact/Normal/Tall height.
- Tap a word above the keys to complete your current word or insert the next one. After `I am going`, try `to`, `home`, or `there`. You can also keep typing to ignore the suggestions. After accepting a word, type a letter to start the next word or add punctuation directly.
- Tap `😊` on the letter or symbol keyboard to browse eight emoji categories. Choose **Search** and type a keyword such as `pizza`. Only the emoji you pick goes into the app. Use the back arrow to return to your previous layout.
- Tap `🌐` (or long-press Space) to switch keyboards anytime.

### 2. Local Calculator (`/calc`)
Type `/calc ` followed by any math expression and press **Space** (or tap **Run** in the toolbar):
- **Example**: `Total: /calc (120 + 30) * 1.15 ` → `Total: 172.5 `
- Supports `+`, `-`, `*`, `/`, decimals, percentages (`%`), parentheses `(...)`, and powers (`^`).
- Runs **100% on-device** with **Undo** — never sent to any server.

### 3. AI Text & Checklist Generation (`/ai`)
Type `/ai ` followed by your prompt and tap **Run** in the toolbar:
- **Drafting**: `/ai write a polite leave email for tomorrow due to fever`
- **Checkboxes / To-Do Lists**: `/ai create checkboxes for a 2-day Goa trip packing list`
  - Outputs clean, ready-to-paste `☐` checklist lines that work in Notepad, Google Keep, WhatsApp, and Gmail (or ask for Markdown `[ ]` checkboxes explicitly).
- Replaces your `/ai ...` command directly in the text box (with **Undo** in the toolbar, or a **Preview + Insert** fallback if the cursor moved).

### 4. Quick Q&A (`/comment` or `/ask`)
Type `/comment ` or `/ask ` followed by your question and tap **Run**:
- **Example**: `/ask what is the capital of Japan?`
- Replaces your `/ask ...` or `/comment ...` command directly in the text box with the answer (with **Undo**, or **Preview + Insert** if the cursor moved).
- Uses live web search grounding when `TAVILY_API_KEY` is configured on the backend.

### 5. Context-Aware Selective Rewriting
Select any text inside an app to open AIKEY's rewrite toolbar:
- **Presets**: **Formal**, **Casual**, **Grammar**, **Shorten**, **Expand**, **Clarity**, **Translate**, and **Custom…** (type any custom instruction directly in the toolbar).
- Captures only the selected text + up to 200 characters of surrounding context for grammatical continuity.
- Provides **Preview**, verified **Apply** (never overwrites surrounding text), **Cancel**, **Undo**, and **Manual Insert** fallback.

---

## Privacy & Security

- Ordinary typing makes **zero** network/AI requests.
- English word suggestions and emoji search use a fixed on-device vocabulary with no typing history. Word suggestions are disabled for sensitive fields and editors that opt out of suggestions.
- `/calc` runs **100% locally** without `eval()`.
- Sensitive fields (passwords, `IME_FLAG_NO_PERSONALIZED_LEARNING`) automatically disable all AI, command, and rewrite features.
- No keystroke logging, no Accessibility Service, no clipboard scraping, and prompt-free backend operational logs.

---

## Documentation

- [INSTALL.md](INSTALL.md) — APK installation and backend setup guide
- [ARCHITECTURE.md](ARCHITECTURE.md) — System architecture, data flows, and risk register
- [PRIVACY.md](PRIVACY.md) — Privacy commitments and Phase 6 security audit
- [RELEASE_CHECKLIST.md](RELEASE_CHECKLIST.md) — GitHub release & verification checklist
- [backend/README.md](backend/README.md) — Backend environment variables and Render deployment settings
