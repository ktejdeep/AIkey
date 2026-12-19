# AIKEY Backend

Node.js + TypeScript + Express API for AIKEY's `/ai` (`POST /v1/ai/generate`) and `/comment` (`POST /v1/ai/answer`) commands.

## Required Environment Variables

Copy `.env.example` to `.env` and configure:

| Variable | Required | Description |
|---|---|---|
| `PORT` | No (default `8080`) | HTTP listen port |
| `NODE_ENV` | No (default `development`) | `development`, `test`, or `production` |
| `TRUST_PROXY` | Recommended `true` | Set `true` behind Cloud Run / Nginx / Fly.io reverse proxies |
| `FIREBASE_PROJECT_ID` | Yes | Firebase project ID |
| `FIREBASE_SERVICE_ACCOUNT_JSON` | Yes (or `GOOGLE_APPLICATION_CREDENTIALS`) | Raw JSON string of Firebase Admin service account |
| `GOOGLE_APPLICATION_CREDENTIALS` | Alternative to inline JSON | Path to service account JSON file |
| `REQUIRE_APP_CHECK` | Recommended `true` | Enforce `X-Firebase-AppCheck` header verification |
| `GEMINI_API_KEY` | Yes | Google Gemini API key (stored exclusively on backend) |
| `GEMINI_MODEL` | No (default `gemini-2.5-flash`) | Gemini model identifier |
| `TAVILY_API_KEY` | Optional | Enables live search grounding for `/v1/ai/answer` |
| `PROVIDER_TIMEOUT_MS` | No (default `15000`) | Upstream AI/Search timeout in ms |
| `RATE_LIMIT_WINDOW_MS` | No (default `60000`) | Per-user sliding window duration |
| `RATE_LIMIT_MAX_REQUESTS` | No (default `20`) | Max requests per user per window |
| `DAILY_USER_QUOTA` | No (default `100`) | Max requests per user per UTC day |
| `MAX_PROMPT_CHARS` | No (default `2000`) | Max prompt/question character length |

## Local Development

```bash
npm install
npm run typecheck
npm test
npm run dev
```

## Production Deployment

1. Build TypeScript:
   ```bash
   npm ci
   npm run build
   ```
2. Deploy behind an HTTPS-terminating proxy (e.g., Google Cloud Run, Fly.io, Render, or Nginx + Let's Encrypt) with `NODE_ENV=production`, `TRUST_PROXY=true`, `REQUIRE_APP_CHECK=true`, and your `GEMINI_API_KEY` and Firebase service account configured as secrets.
3. Verify readiness:
   ```bash
   curl https://your-domain/v1/health
   ```
4. In the Android app (`AIKEY Settings`), set the HTTPS Backend URL to `https://your-domain` and add `google-services.json` to `android/app/` for Firebase Auth & App Check.
