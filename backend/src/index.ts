import "dotenv/config";
import { createApp } from "./app.js";
import { loadConfig } from "./config/env.js";
import { FirebaseAdminTokenVerifier } from "./middleware/firebaseAuth.js";
import { GeminiAIProvider } from "./providers/ai/GeminiAIProvider.js";
import { TavilySearchProvider } from "./providers/search/TavilySearchProvider.js";

const config = loadConfig();
const tokenVerifier = new FirebaseAdminTokenVerifier(config);
const aiProvider = new GeminiAIProvider(config.GEMINI_API_KEY, config.GEMINI_MODEL);
const searchProvider = new TavilySearchProvider(config.TAVILY_API_KEY);

const app = createApp({
  config,
  tokenVerifier,
  aiProvider,
  searchProvider
});

const server = app.listen(config.PORT, "0.0.0.0", () => {
  console.log(
    JSON.stringify({
      ts: new Date().toISOString(),
      event: "server_started",
      host: "0.0.0.0",
      port: config.PORT,
      nodeEnv: config.NODE_ENV,
      trustProxy: config.TRUST_PROXY,
      firebaseConfigured: tokenVerifier.isConfigured(),
      aiProviderConfigured: aiProvider.isConfigured(),
      geminiModel: aiProvider.normalizedModel,
      searchProviderConfigured: searchProvider.isConfigured()
    })
  );
});

let shuttingDown = false;
function shutdown(signal: string): void {
  if (shuttingDown) return;
  shuttingDown = true;

  console.log(
    JSON.stringify({
      ts: new Date().toISOString(),
      event: "server_shutting_down",
      signal
    })
  );

  const forceTimer = setTimeout(() => {
    process.exit(1);
  }, 10000);
  forceTimer.unref();

  server.close(() => {
    clearTimeout(forceTimer);
    process.exit(0);
  });
}

process.on("SIGTERM", () => shutdown("SIGTERM"));
process.on("SIGINT", () => shutdown("SIGINT"));
