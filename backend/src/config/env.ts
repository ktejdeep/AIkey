import { z } from "zod";

const envSchema = z.object({
  PORT: z.coerce.number().int().min(1).max(65535).default(8080),
  NODE_ENV: z.enum(["development", "test", "production"]).default("development"),
  TRUST_PROXY: z
    .string()
    .optional()
    .transform((v) => v),
  FIREBASE_PROJECT_ID: z.string().trim().optional().default(""),
  FIREBASE_SERVICE_ACCOUNT_JSON: z.string().trim().optional().default(""),
  GOOGLE_APPLICATION_CREDENTIALS: z.string().trim().optional().default(""),
  REQUIRE_AUTH: z
    .string()
    .optional()
    .transform((v) => v === "true"),
  REQUIRE_APP_CHECK: z
    .string()
    .optional()
    .transform((v) => v === "true"),
  GEMINI_API_KEY: z.string().trim().optional().default(""),
  GEMINI_MODEL: z.string().trim().min(1).default("gemini-3.5-flash-lite"),
  TAVILY_API_KEY: z.string().trim().optional().default(""),
  PROVIDER_TIMEOUT_MS: z.coerce.number().int().min(1000).max(60000).default(15000),
  RATE_LIMIT_WINDOW_MS: z.coerce.number().int().min(1000).max(3600000).default(60000),
  RATE_LIMIT_MAX_REQUESTS: z.coerce.number().int().min(1).max(1000).default(20),
  DAILY_USER_QUOTA: z.coerce.number().int().min(1).max(100000).default(100),
  MAX_PROMPT_CHARS: z.coerce.number().int().min(100).max(10000).default(2000)
});

export type AppConfig = Omit<z.infer<typeof envSchema>, "TRUST_PROXY"> & {
  TRUST_PROXY: boolean;
};

export function loadConfig(rawEnv: NodeJS.ProcessEnv = process.env): AppConfig {
  const parsed = envSchema.parse(rawEnv);
  const trustProxy =
    parsed.TRUST_PROXY !== undefined
      ? parsed.TRUST_PROXY === "true"
      : parsed.NODE_ENV === "production" || rawEnv.RENDER === "true";

  return {
    ...parsed,
    TRUST_PROXY: trustProxy
  };
}
