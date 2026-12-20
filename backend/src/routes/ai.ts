import { NextFunction, Router } from "express";
import { z } from "zod";
import { AppConfig } from "../config/env.js";
import { AuthenticatedRequest } from "../middleware/firebaseAuth.js";
import { QuotaResponse } from "../middleware/rateLimitAndQuota.js";
import { AIProvider } from "../providers/ai/AIProvider.js";
import { SearchProvider } from "../providers/search/SearchProvider.js";

export function createAiRouter(
  config: AppConfig,
  aiProvider: AIProvider,
  searchProvider: SearchProvider
): Router {
  const router = Router();

  const generateBodySchema = z.object({
    prompt: z.string().trim().min(1, "Prompt must not be empty").max(config.MAX_PROMPT_CHARS)
  });

  const answerBodySchema = z.object({
    question: z.string().trim().min(1, "Question must not be empty").max(config.MAX_PROMPT_CHARS)
  });

  const rewriteBodySchema = z.object({
    selectedText: z
      .string()
      .trim()
      .min(1, "Selected text must not be empty")
      .max(config.MAX_PROMPT_CHARS),
    precedingContext: z.string().max(400).optional().default(""),
    followingContext: z.string().max(400).optional().default(""),
    instruction: z.string().trim().min(1, "Instruction must not be empty").max(300)
  });

  router.post(
    "/generate",
    async (req: AuthenticatedRequest, res: QuotaResponse, next: NextFunction) => {
      try {
        const { prompt } = generateBodySchema.parse(req.body);

        const result = await aiProvider.generate(
          {
            systemInstruction:
              "You are an inline Android keyboard assistant. Return only the requested text cleanly without conversational filler or markdown wrappers unless explicitly asked. If the user asks for checkboxes, a checklist, or a to-do list, format each item on its own line prefixed with '☐ ' (unless they explicitly ask for Markdown '[ ]' checkboxes).",
            userContent: prompt,
            temperature: 0.5,
            maxOutputTokens: 512
          },
          config.PROVIDER_TIMEOUT_MS
        );

        res.json({
          text: result.text,
          quotaRemaining: res.locals.quotaRemaining
        });
      } catch (err) {
        next(err);
      }
    }
  );

  router.post(
    "/answer",
    async (req: AuthenticatedRequest, res: QuotaResponse, next: NextFunction) => {
      try {
        const { question } = answerBodySchema.parse(req.body);

        let snippetsText = "";
        let usedLiveSearch = false;

        if (searchProvider.isConfigured()) {
          const snippets = await searchProvider.search(
            question,
            Math.min(5000, config.PROVIDER_TIMEOUT_MS)
          );
          if (snippets.length > 0) {
            usedLiveSearch = true;
            snippetsText =
              "\n\nVerified search context:\n" +
              snippets.map((s, idx) => `[${idx + 1}] ${s.title}: ${s.snippet}`).join("\n");
          }
        }

        const systemInstruction = usedLiveSearch
          ? "You are a concise keyboard Q&A assistant. Answer clearly in 1-4 sentences using the verified search context when relevant. Never fabricate facts."
          : "You are a concise keyboard Q&A assistant. Answer clearly in 1-4 sentences. You do NOT have live web search access for this request; if the question depends on real-time/current events or unverified live data, state clearly that live search is not available and do not fabricate current facts.";

        const result = await aiProvider.generate(
          {
            systemInstruction,
            userContent: `${question}${snippetsText}`,
            temperature: 0.2,
            maxOutputTokens: 384
          },
          config.PROVIDER_TIMEOUT_MS
        );

        res.json({
          text: result.text,
          usedLiveSearch,
          quotaRemaining: res.locals.quotaRemaining
        });
      } catch (err) {
        next(err);
      }
    }
  );

  router.post(
    "/rewrite",
    async (req: AuthenticatedRequest, res: QuotaResponse, next: NextFunction) => {
      try {
        const { selectedText, precedingContext, followingContext, instruction } =
          rewriteBodySchema.parse(req.body);

        const userContent = [
          `Instruction: ${instruction}`,
          precedingContext ? `Preceding context (do not include in output): ${precedingContext}` : "",
          `Selected text to rewrite:\n${selectedText}`,
          followingContext ? `Following context (do not include in output): ${followingContext}` : ""
        ]
          .filter(Boolean)
          .join("\n\n");

        const result = await aiProvider.generate(
          {
            systemInstruction:
              "You are a precision inline text editor inside a mobile keyboard. Rewrite ONLY the selected text according to the instruction while preserving grammatical continuity with any preceding and following context. Return ONLY the replacement text itself — no quotes, no commentary, no surrounding context.",
            userContent,
            temperature: 0.3,
            maxOutputTokens: 512
          },
          config.PROVIDER_TIMEOUT_MS
        );

        res.json({
          text: result.text,
          quotaRemaining: res.locals.quotaRemaining
        });
      } catch (err) {
        next(err);
      }
    }
  );

  return router;
}
