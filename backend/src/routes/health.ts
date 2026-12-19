import { Request, Response, Router } from "express";
import { TokenVerifier } from "../middleware/firebaseAuth.js";
import { AIProvider } from "../providers/ai/AIProvider.js";
import { SearchProvider } from "../providers/search/SearchProvider.js";

export function createHealthRouter(
  verifier: TokenVerifier,
  aiProvider: AIProvider,
  searchProvider: SearchProvider
): Router {
  const router = Router();

  router.get("/", (_req: Request, res: Response) => {
    res.json({
      status: "ok",
      firebaseConfigured: verifier.isConfigured(),
      aiProviderConfigured: aiProvider.isConfigured(),
      searchProviderConfigured: searchProvider.isConfigured()
    });
  });

  return router;
}
