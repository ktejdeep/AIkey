# AIKEY Backend

Node.js + TypeScript + Express API for AIKEY's `/ai` (`POST /v1/ai/generate`), `/comment` & `/ask` (`POST /v1/ai/answer`), and selective rewriting (`POST /v1/ai/rewrite`).

## Render Deployment Settings

- **Root Directory**: `backend`
- **Build Command**: `npm ci && npm run build`
- **Start Command**: `npm run start`
- **Health Check Path**: `/v1/health`

## Environment Variables

| Variable | Required | Format / Default | Description |
|---|---|---|---|
| `NODE_ENV` | Recommended (`production`) | `development` \| `test` \| `production` (default `development`) | Controls production behavior |
| `PORT` | Auto-set by Render | Integer `1..65535` (default `8080`) | HTTP listen port (`0.0.0.0`) |
| `TRUST_PROXY` | Optional | `"true"` \| `"false"` (defaults to `true` when `NODE_ENV=production` or `RENDER=true`) | Enables Express `trust proxy` |
| `FIREBASE_PROJECT_ID` | Recommended | Firebase project ID string (default `""`, falls back to service account `project_id`) | Firebase project ID |
| `FIREBASE_SERVICE_ACCOUNT_JSON` | Yes (or `GOOGLE_APPLICATION_CREDENTIALS`) | Single-line JSON string of Firebase service account | Firebase Admin credentials |
| `GOOGLE_APPLICATION_CREDENTIALS` | Alternative | File path to service account JSON (default `""`) | Alternative to inline JSON |
| `REQUIRE_AUTH` | Optional | `"true"` \| `"false"` (default `false`) | Enforces Firebase ID token verification when `"true"` |
| `REQUIRE_APP_CHECK` | Optional | `"true"` \| `"false"` (default `false`) | Enforces `X-Firebase-AppCheck` header when `"true"` |
| `GEMINI_API_KEY` | Yes | Gemini API key string (default `""`) | Stored exclusively on backend |
| `GEMINI_MODEL` | Optional | Model ID string (default `gemini-3.5-flash-lite`) | Gemini model identifier |
| `TAVILY_API_KEY` | Optional | Tavily API key string (default `""`) | Enables live search grounding for `/v1/ai/answer` |
| `PROVIDER_TIMEOUT_MS` | Optional | Integer `1000..60000` (default `15000`) | Upstream AI/Search timeout in ms |
| `RATE_LIMIT_WINDOW_MS` | Optional | Integer `1000..3600000` (default `60000`) | Per-user sliding window duration |
| `RATE_LIMIT_MAX_REQUESTS` | Optional | Integer `1..1000` (default `20`) | Max requests per user per window |
| `DAILY_USER_QUOTA` | Optional | Integer `1..100000` (default `100`) | Max requests per user per UTC day |
| `MAX_PROMPT_CHARS` | Optional | Integer `100..10000` (default `2000`) | Max prompt/question/selection length |

## Streaming replies

The three AI endpoints accept `Accept: application/x-ndjson` for incremental replies. Use Node 22 and disable response buffering at the HTTPS proxy for these routes. The server requests [Gemini streaming generation](https://ai.google.dev/api/generate-content) and forwards one JSON record per line. A `delta` is a temporary preview. Only the final `text` record can be applied. A stream that ends with an `error` or closes without `text` must be discarded. Clients must also handle a single JSON reply for older servers and errors before the first chunk.

Search has a two-second budget, capped by `PROVIDER_TIMEOUT_MS`. If no results arrive, the question goes to the model with live search marked unavailable. The configured generation timeout applies separately.

## Local Development & Verification

```bash
npm ci
npm run typecheck
npm run build
npm test
npm run start
```
