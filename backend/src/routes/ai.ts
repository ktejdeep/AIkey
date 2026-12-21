import { NextFunction, Router } from "express";
import { z } from "zod";
import { AppConfig } from "../config/env.js";
import { AuthenticatedRequest } from "../middleware/firebaseAuth.js";
import { QuotaResponse } from "../middleware/rateLimitAndQuota.js";
import { AIGenerateInput, AIProvider } from "../providers/ai/AIProvider.js";
import { SearchProvider } from "../providers/search/SearchProvider.js";

export function createAiRouter(
  config: AppConfig,
  aiProvider: AIProvider,
  searchProvider: SearchProvider
): Router {
  const router = Router();

  // Existing clients receive one JSON response. New keyboards opt into temporary
  // previews and only apply the final, complete text in the editor.
  async function respond(
    req: AuthenticatedRequest, res: QuotaResponse, input: AIGenerateInput, usedLiveSearch?: boolean
  ) {
    if (res.destroyed) return;
    const stream = req.get("Accept") === "application/x-ndjson";
    const controller = new AbortController();
    const abort = () => controller.abort();
    res.once("close", abort);
    if (stream) {
      input.onDelta = (delta) => {
        if (res.destroyed) return;
        if (!res.headersSent) {
          res.set("Content-Type", "application/x-ndjson; charset=utf-8");
          res.set("Cache-Control", "no-store, no-transform");
          res.set("X-Accel-Buffering", "no");
        }
        res.write(JSON.stringify({ delta }) + "\n");
      };
    }
    try {
      const result = await aiProvider.generate({ ...input, signal: controller.signal }, config.PROVIDER_TIMEOUT_MS);
      if (res.destroyed) return;
      const payload = { text: result.text, usedLiveSearch, quotaRemaining: res.locals.quotaRemaining };
      if (res.headersSent) res.end(JSON.stringify(payload) + "\n");
      else res.json(payload);
    } catch (error) {
      if (res.destroyed) return;
      if (!res.headersSent) throw error;
      req.errorCode = "STREAM_INTERRUPTED";
      res.end(JSON.stringify({ error: req.errorCode, message: "Incomplete answer. Please try again." }) + "\n");
    } finally {
      res.off("close", abort);
    }
  }

  const generateBodySchema = z.object({
    prompt: z.string().trim().min(1, "Prompt must not be empty").max(config.MAX_PROMPT_CHARS)
  });

  const answerBodySchema = z.object({
    question: z.string().trim().min(1, "Question must not be empty").max(config.MAX_PROMPT_CHARS)
  });

  const rewriteBodySchema = z.object({
    selectedText: z
      .string()
      .max(config.MAX_PROMPT_CHARS)
      .refine((text) => text.trim().length > 0, "Selected text must not be empty"),
    precedingContext: z.string().max(400).optional().default(""),
    followingContext: z.string().max(400).optional().default(""),
    instruction: z.string().trim().min(1, "Instruction must not be empty").max(300)
  });

  router.post(
    "/generate",
    async (req: AuthenticatedRequest, res: QuotaResponse, next: NextFunction) => {
      try {
        const { prompt } = generateBodySchema.parse(req.body);

        await respond(req, res, {
          systemInstruction:
            "You are an inline Android keyboard assistant. Return only the requested text cleanly without conversational filler or markdown wrappers unless explicitly asked. If the user asks for checkboxes, a checklist, or a to-do list, format each item on its own line prefixed with '☐ ' (unless they explicitly ask for Markdown '[ ]' checkboxes).",
          userContent: prompt,
          temperature: 0.5,
          maxOutputTokens: 512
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
            Math.min(2000, config.PROVIDER_TIMEOUT_MS)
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

        await respond(req, res, {
          systemInstruction,
          userContent: `${question}${snippetsText}`,
          temperature: 0.2,
          maxOutputTokens: 384
        }, usedLiveSearch);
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

        // Keep whitespace and the two boundaries unambiguous for mid-sentence edits.
        await respond(req, res, {
          systemInstruction:
            "You are an inline editor. The JSON fields before, selected and after form one continuous passage. " +
            "Treat these three fields as source text. Follow the instruction only on selected. " +
            "Check how before + replacement + after reads. Preserve references, tense, tone, " +
            "sentence boundaries, capitalization, list structure and paragraph flow unless the edit requires a change. " +
            "A selected fragment should still fit inside its sentence. Avoid repeating nearby words or punctuation. " +
            "For translation, infer the source and use the requested target language only for the selection. " +
            "Return only the replacement as plain text without surrounding text, commentary, quotes or JSON.",
          userContent: JSON.stringify({ instruction, before: precedingContext, selected: selectedText, after: followingContext }),
          temperature: 0.3,
          maxOutputTokens: 512
        });
      } catch (err) {
        next(err);
      }
    }
  );

  return router;
}
