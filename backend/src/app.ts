import crypto from "node:crypto";
import cors from "cors";
import express, { Express, NextFunction, Response } from "express";
import helmet from "helmet";
import { ZodError } from "zod";
import { AppConfig } from "./config/env.js";
import { hashUid, logOperationalEvent } from "./logging/logger.js";
import {
  AuthenticatedRequest,
  createFirebaseAuthMiddleware,
  TokenVerifier
} from "./middleware/firebaseAuth.js";
import { UsageLimiter } from "./middleware/rateLimitAndQuota.js";
import {
  AIProvider,
  ProviderNotConfiguredError,
  ProviderTimeoutError,
  ProviderUpstreamError
} from "./providers/ai/AIProvider.js";
import { SearchProvider } from "./providers/search/SearchProvider.js";
import { createAiRouter } from "./routes/ai.js";
import { createHealthRouter } from "./routes/health.js";

export interface AppDependencies {
  config: AppConfig;
  tokenVerifier: TokenVerifier;
  aiProvider: AIProvider;
  searchProvider: SearchProvider;
}

export function createApp(deps: AppDependencies): Express {
  const { config, tokenVerifier, aiProvider, searchProvider } = deps;
  const app = express();

  if (config.TRUST_PROXY) {
    app.set("trust proxy", 1);
  }

  app.use(helmet());
  app.use(cors());
  app.use(express.json({ limit: "16kb" }));

  // Prompt-free operational request logging
  app.use((req: AuthenticatedRequest, res: Response, next: NextFunction) => {
    const start = Date.now();
    const requestId = crypto.randomUUID();
    req.requestId = requestId;
    res.setHeader("X-Request-Id", requestId);

    res.on("finish", () => {
      logOperationalEvent({
        requestId,
        route: req.path,
        method: req.method,
        uidHash: req.uid ? hashUid(req.uid) : undefined,
        statusCode: res.statusCode,
        latencyMs: Date.now() - start,
        errorCode: req.errorCode
      });
    });

    next();
  });

  app.use("/v1/health", createHealthRouter(tokenVerifier, aiProvider, searchProvider));

  const authMiddleware = createFirebaseAuthMiddleware(
    tokenVerifier,
    config.REQUIRE_AUTH,
    config.REQUIRE_APP_CHECK
  );
  const usageLimiter = new UsageLimiter(
    config.RATE_LIMIT_WINDOW_MS,
    config.RATE_LIMIT_MAX_REQUESTS,
    config.DAILY_USER_QUOTA
  );

  app.use(
    "/v1/ai",
    authMiddleware,
    usageLimiter.middleware(),
    createAiRouter(config, aiProvider, searchProvider)
  );

  app.use((req: AuthenticatedRequest, res: Response) => {
    req.errorCode = "NOT_FOUND";
    res.status(404).json({
      error: "NOT_FOUND",
      message: "Endpoint not found."
    });
  });

  // Central error handler (never leaks stack traces or user prompts)
  app.use((err: unknown, req: AuthenticatedRequest, res: Response, _next: NextFunction) => {
    if (err instanceof ZodError) {
      req.errorCode = "VALIDATION_ERROR";
      res.status(400).json({
        error: "VALIDATION_ERROR",
        message: err.errors.map((e) => e.message).join("; ")
      });
      return;
    }

    if (
      typeof err === "object" &&
      err !== null &&
      "type" in err &&
      (err as { type?: string }).type === "entity.too.large"
    ) {
      req.errorCode = "PAYLOAD_TOO_LARGE";
      res.status(413).json({
        error: "PAYLOAD_TOO_LARGE",
        message: "Request body exceeds 16KB limit."
      });
      return;
    }

    if (err instanceof ProviderNotConfiguredError) {
      req.errorCode = "PROVIDER_NOT_CONFIGURED";
      res.status(503).json({
        error: "PROVIDER_NOT_CONFIGURED",
        message: err.message
      });
      return;
    }

    if (err instanceof ProviderTimeoutError) {
      req.errorCode = "PROVIDER_TIMEOUT";
      res.status(504).json({
        error: "PROVIDER_TIMEOUT",
        message: err.message
      });
      return;
    }

    if (err instanceof ProviderUpstreamError) {
      req.errorCode = "PROVIDER_UPSTREAM_ERROR";
      res.status(err.statusCode).json({
        error: "PROVIDER_UPSTREAM_ERROR",
        message: err.message
      });
      return;
    }

    req.errorCode = "INTERNAL_ERROR";
    res.status(500).json({
      error: "INTERNAL_ERROR",
      message: "An unexpected server error occurred."
    });
  });

  return app;
}
