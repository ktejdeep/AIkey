import {
  AIGenerateInput,
  AIGenerateOutput,
  AIProvider,
  ProviderNotConfiguredError,
  ProviderTimeoutError,
  ProviderUpstreamError
} from "./AIProvider.js";

export class GeminiAIProvider implements AIProvider {
  readonly name = "gemini";
  readonly normalizedModel: string;

  constructor(
    private readonly apiKey: string,
    model: string
  ) {
    this.normalizedModel = GeminiAIProvider.normalizeModel(model);
  }

  static normalizeModel(rawModel: string): string {
    return rawModel
      .trim()
      .replace(/^["']|["']$/g, "")
      .replace(/^(models\/)+/i, "")
      .trim();
  }

  static buildGenerateContentUrl(rawModel: string): string {
    const modelId = GeminiAIProvider.normalizeModel(rawModel);
    if (!modelId) {
      throw new ProviderNotConfiguredError(
        "GEMINI_MODEL is empty or invalid."
      );
    }
    return `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(
      modelId
    )}:generateContent`;
  }

  isConfigured(): boolean {
    return this.apiKey.trim().length > 0 && this.normalizedModel.length > 0;
  }

  async generate(input: AIGenerateInput, timeoutMs: number): Promise<AIGenerateOutput> {
    if (!this.apiKey.trim()) {
      throw new ProviderNotConfiguredError(
        "AI provider is not configured (missing GEMINI_API_KEY)."
      );
    }

    const url = GeminiAIProvider.buildGenerateContentUrl(this.normalizedModel);
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeoutMs);

    try {
      const response = await fetch(url, {
        method: "POST",
        signal: controller.signal,
        headers: {
          "Content-Type": "application/json",
          "x-goog-api-key": this.apiKey.trim()
        },
        body: JSON.stringify({
          systemInstruction: {
            parts: [{ text: input.systemInstruction }]
          },
          contents: [
            {
              role: "user",
              parts: [{ text: input.userContent }]
            }
          ],
          generationConfig: {
            temperature: input.temperature ?? 0.4,
            maxOutputTokens: input.maxOutputTokens ?? 512
          }
        })
      });

      if (!response.ok) {
        const rawBody = await response.text().catch(() => "");
        let upstreamMessage = "";
        try {
          const parsed = JSON.parse(rawBody) as { error?: { message?: string } };
          upstreamMessage = parsed.error?.message ?? "";
        } catch {
          upstreamMessage = rawBody;
        }

        const sanitizedDetail = upstreamMessage
          .replace(/AIza[0-9A-Za-z_-]{20,}/g, "[REDACTED]")
          .replace(/\s+/g, " ")
          .trim()
          .slice(0, 180);

        console.error(
          JSON.stringify({
            ts: new Date().toISOString(),
            event: "gemini_upstream_error",
            model: this.normalizedModel,
            status: response.status,
            detail: sanitizedDetail || undefined
          })
        );

        const suffix = sanitizedDetail ? `: ${sanitizedDetail}` : "";
        throw new ProviderUpstreamError(
          `Upstream AI provider (${this.normalizedModel}) returned HTTP ${response.status}${suffix}`,
          response.status === 429 ? 429 : 502
        );
      }

      const data = (await response.json()) as {
        candidates?: Array<{
          content?: { parts?: Array<{ text?: string }> };
        }>;
      };

      const text =
        data.candidates?.[0]?.content?.parts
          ?.map((p) => p.text ?? "")
          .join("")
          .trim() ?? "";

      if (!text) {
        throw new ProviderUpstreamError("AI provider returned an empty response.", 502);
      }

      return { text, provider: this.name };
    } catch (err) {
      if (err instanceof Error && err.name === "AbortError") {
        throw new ProviderTimeoutError();
      }
      throw err;
    } finally {
      clearTimeout(timer);
    }
  }
}
