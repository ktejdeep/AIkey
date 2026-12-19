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

  constructor(
    private readonly apiKey: string,
    private readonly model: string
  ) {}

  isConfigured(): boolean {
    return this.apiKey.trim().length > 0;
  }

  async generate(input: AIGenerateInput, timeoutMs: number): Promise<AIGenerateOutput> {
    if (!this.isConfigured()) {
      throw new ProviderNotConfiguredError(
        "AI provider is not configured (missing GEMINI_API_KEY)."
      );
    }

    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeoutMs);

    const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(
      this.model
    )}:generateContent`;

    try {
      const response = await fetch(url, {
        method: "POST",
        signal: controller.signal,
        headers: {
          "Content-Type": "application/json",
          "x-goog-api-key": this.apiKey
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
        throw new ProviderUpstreamError(
          `Upstream AI provider returned HTTP ${response.status}`,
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
