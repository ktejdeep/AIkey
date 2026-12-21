import {
  AIGenerateInput,
  AIGenerateOutput,
  AIProvider,
  ProviderNotConfiguredError,
  ProviderTimeoutError,
  ProviderUpstreamError
} from "./AIProvider.js";

interface GeminiFrame {
  candidates?: Array<{
    content?: { parts?: Array<{ text?: string; thought?: boolean }> };
    finishReason?: string;
  }>;
}

function visibleText(frame: GeminiFrame): string {
  return frame.candidates?.[0]?.content?.parts
    ?.map((part) => part.thought ? "" : part.text ?? "").join("") ?? "";
}

// Transport chunks can split a UTF-8 character, a line, or an entire SSE event.
async function readEvents(response: Response, onDelta: (text: string) => void): Promise<string> {
  if (!response.body) throw new ProviderUpstreamError("Missing response stream.");
  const reader = response.body.pipeThrough(new TextDecoderStream()).getReader();
  let pending = "";
  let answer = "";
  let finished = false;
  let lines: string[] = [];
  function dispatch() {
    if (!lines.length) return;
    const frame: GeminiFrame = JSON.parse(lines.join("\n"));
    lines = [];
    const reason = frame.candidates?.[0]?.finishReason;
    if (reason && reason !== "STOP") {
      throw new ProviderUpstreamError("AI response could not be completed.");
    }
    if (reason === "STOP") finished = true;
    const delta = visibleText(frame);
    if (delta) {
      answer += delta;
      onDelta(delta);
    }
  }
  try {
    while (true) {
      const { value, done } = await reader.read();
      pending += done ? "\n\n" : value;
      const rows = pending.split(/\r?\n/);
      pending = rows.pop()!;
      for (const line of rows) {
        if (line === "") dispatch();
        else if (line.startsWith("data:")) lines.push(line.slice(5).trimStart());
      }
      if (done) break;
    }
    if (!finished) throw new ProviderUpstreamError("AI response was interrupted.");
    return answer.trim();
  } finally {
    await reader.cancel().catch(() => {});
  }
}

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

    const endpoint = GeminiAIProvider.buildGenerateContentUrl(this.normalizedModel);
    const url = input.onDelta ? endpoint.replace(/:generateContent$/, ":streamGenerateContent?alt=sse") : endpoint;
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeoutMs);

    try {
      const response = await fetch(url, {
        method: "POST",
        signal: input.signal ? AbortSignal.any([controller.signal, input.signal]) : controller.signal,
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

      const text = input.onDelta
        ? await readEvents(response, input.onDelta)
        : visibleText(await response.json() as GeminiFrame).trim();

      if (!text) {
        throw new ProviderUpstreamError("AI provider returned an empty response.", 502);
      }

      return { text, provider: this.name };
    } catch (err) {
      if (err instanceof Error && err.name === "AbortError") {
        throw new ProviderTimeoutError();
      }
      if (err instanceof ProviderUpstreamError) throw err;
      throw new ProviderUpstreamError("Unable to read the AI response.");
    } finally {
      clearTimeout(timer);
    }
  }
}
