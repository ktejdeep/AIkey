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

app.listen(config.PORT, () => {
  console.log(
    JSON.stringify({
      ts: new Date().toISOString(),
      event: "server_started",
      port: config.PORT,
      firebaseConfigured: tokenVerifier.isConfigured(),
      aiProviderConfigured: aiProvider.isConfigured(),
      searchProviderConfigured: searchProvider.isConfigured()
    })
  );
});
