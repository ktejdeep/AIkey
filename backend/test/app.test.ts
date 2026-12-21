import assert from "node:assert/strict";
import { once } from "node:events";
import { describe, it } from "node:test";
import request from "supertest";
import { createApp } from "../src/app.js";
import { loadConfig } from "../src/config/env.js";
import { TokenVerifier, FirebaseAdminTokenVerifier } from "../src/middleware/firebaseAuth.js";
import {
  AIGenerateInput,
  AIGenerateOutput,
  AIProvider,
  ProviderNotConfiguredError,
  ProviderTimeoutError,
  ProviderUpstreamError
} from "../src/providers/ai/AIProvider.js";
import { GeminiAIProvider } from "../src/providers/ai/GeminiAIProvider.js";
import { SearchProvider, SearchSnippet } from "../src/providers/search/SearchProvider.js";

class MockTokenVerifier implements TokenVerifier {
  constructor(private readonly configured = true) {}
  isConfigured(): boolean {
    return this.configured;
  }
  async verifyIdToken(token: string): Promise<{ uid: string }> {
    if (token === "valid-id-token") return { uid: "user-123" };
    throw new Error("Invalid token");
  }
  async verifyAppCheckToken(token: string): Promise<void> {
    if (token !== "valid-appcheck-token") throw new Error("Invalid appcheck");
  }
}

class StubAIProvider implements AIProvider {
  readonly name = "stub";
  constructor(
    private readonly handler: (input: AIGenerateInput) => Promise<AIGenerateOutput>
  ) {}
  isConfigured(): boolean {
    return true;
  }
  generate(input: AIGenerateInput): Promise<AIGenerateOutput> {
    return this.handler(input);
  }
}

class StubSearchProvider implements SearchProvider {
  readonly name = "stub-search";
  constructor(private readonly snippets: SearchSnippet[] = []) {}
  isConfigured(): boolean {
    return this.snippets.length > 0;
  }
  async search(): Promise<SearchSnippet[]> {
    return this.snippets;
  }
}

describe("AIKEY Backend API", () => {
  const baseConfig = loadConfig({
    NODE_ENV: "test",
    REQUIRE_AUTH: "true",
    REQUIRE_APP_CHECK: "true",
    RATE_LIMIT_MAX_REQUESTS: "5",
    DAILY_USER_QUOTA: "10",
    MAX_PROMPT_CHARS: "500"
  });

  it("streams only requested drafts and preserves the final response for all three commands", async () => {
    const app = createApp({
      config: baseConfig,
      tokenVerifier: new MockTokenVerifier(),
      aiProvider: new StubAIProvider(async ({ onDelta }) => {
        assert.ok(onDelta);
        onDelta("Hello");
        onDelta(" there");
        return { text: "Hello there", provider: "stub" };
      }),
      searchProvider: new StubSearchProvider()
    });
    for (const [route, body] of Object.entries({
      generate: { prompt: "Hello" },
      answer: { question: "Hello?" },
      rewrite: { selectedText: "Hi", instruction: "Formal" }
    })) {
      const res = await request(app).post("/v1/ai/" + route)
        .set("Accept", "application/x-ndjson")
        .set("X-Firebase-AppCheck", "valid-appcheck-token")
        .set("Authorization", "Bearer valid-id-token")
        .buffer().send(body);
      assert.equal(res.status, 200);
      assert.match(res.type, /x-ndjson/);
      const records = res.text.trim().split("\n").map((line) => JSON.parse(line));
      assert.deepEqual(records[0], { delta: "Hello" });
      assert.deepEqual(records[1], { delta: " there" });
      assert.equal(records[2].text, "Hello there");
      assert.equal(records[2].usedLiveSearch, route === "answer" ? false : undefined);
    }
  });

  it("delivers a preview over HTTP while the provider is still generating", async () => {
    let finish!: () => void;
    const waiting = new Promise<void>((resolve) => { finish = resolve; });
    const app = createApp({
      config: baseConfig,
      tokenVerifier: new MockTokenVerifier(),
      aiProvider: new StubAIProvider(async ({ onDelta }) => {
        onDelta?.("First");
        await waiting;
        return { text: "First reply", provider: "stub" };
      }),
      searchProvider: new StubSearchProvider()
    });
    const server = app.listen(0, "127.0.0.1");
    try {
      await once(server, "listening");
      const address = server.address();
      assert.ok(address && typeof address === "object");
      const res = await fetch("http://127.0.0.1:" + address.port + "/v1/ai/generate", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Accept: "application/x-ndjson",
          Authorization: "Bearer valid-id-token",
          "X-Firebase-AppCheck": "valid-appcheck-token"
        },
        body: JSON.stringify({ prompt: "Hello" }),
        signal: AbortSignal.timeout(5000)
      });
      const reader = res.body!.getReader();
      const first = await reader.read();
      assert.equal(new TextDecoder().decode(first.value), '{"delta":"First"}\n');
      finish();
      let result = "";
      while (true) {
        const chunk = await reader.read();
        if (chunk.done) break;
        result += new TextDecoder().decode(chunk.value);
      }
      assert.equal(JSON.parse(result).text, "First reply");
    } finally {
      finish();
      server.close();
    }
  });

  it("never supplies final text after a mid-stream provider failure", async () => {
    const app = createApp({
      config: baseConfig,
      tokenVerifier: new MockTokenVerifier(),
      aiProvider: new StubAIProvider(async ({ onDelta }) => {
        onDelta?.("unfinished");
        throw new ProviderTimeoutError();
      }),
      searchProvider: new StubSearchProvider()
    });
    const res = await request(app).post("/v1/ai/generate")
      .set("Accept", "application/x-ndjson")
      .set("X-Firebase-AppCheck", "valid-appcheck-token")
      .set("Authorization", "Bearer valid-id-token")
      .buffer().send({ prompt: "Hello" });
    assert.match(res.text, /STREAM_INTERRUPTED/);
    assert.doesNotMatch(res.text, /"text":/);
  });

  it("decodes split UTF-8 Gemini events, omits thought parts and rejects incomplete output", async () => {
    const original = globalThis.fetch;
    const provider = new GeminiAIProvider("test", "test");
    const deltas: string[] = [];
    const input = { systemInstruction: "Test", userContent: "Hi", onDelta: (d: string) => deltas.push(d) };
    const start = 'data: {"candidates":[{"content":{"parts":[{"text":"hidden","thought":true},{"text":"Hi 😊"}]}}]}\r\n\r\n';
    const end = 'data: {"candidates":[{"content":{"parts":[{"text":"!"}]},"finishReason":"STOP"}]}\n\n';
    try {
      for (const complete of [true, false]) {
        globalThis.fetch = async (url) => {
          assert.match(String(url), /:streamGenerateContent\?alt=sse$/);
          return new Response(new ReadableStream({
            start(controller) {
              for (const byte of Buffer.from(start + (complete ? end : ""))) {
                controller.enqueue(Uint8Array.of(byte));
              }
              controller.close();
            }
          }));
        };
        if (complete) {
          assert.equal((await provider.generate(input, 5000)).text, "Hi 😊!");
          assert.deepEqual(deltas, ["Hi 😊", "!"]);
        } else {
          await assert.rejects(provider.generate(input, 5000), ProviderUpstreamError);
        }
      }
    } finally {
      globalThis.fetch = original;
    }
  });

  it("GET /v1/health reports configuration status", async () => {
    const app = createApp({
      config: baseConfig,
      tokenVerifier: new MockTokenVerifier(false),
      aiProvider: new GeminiAIProvider("", "gemini-2.5-flash"),
      searchProvider: new StubSearchProvider()
    });

    const res = await request(app).get("/v1/health");
    assert.equal(res.status, 200);
    assert.equal(res.body.status, "ok");
    assert.equal(res.body.firebaseConfigured, false);
    assert.equal(res.body.aiProviderConfigured, false);
  });

  it("returns 503 when Firebase is not configured", async () => {
    const app = createApp({
      config: baseConfig,
      tokenVerifier: new MockTokenVerifier(false),
      aiProvider: new StubAIProvider(async () => ({ text: "hi", provider: "stub" })),
      searchProvider: new StubSearchProvider()
    });

    const res = await request(app).post("/v1/ai/generate").send({ prompt: "Hello" });
    assert.equal(res.status, 503);
    assert.equal(res.body.error, "FIREBASE_NOT_CONFIGURED");
  });

  it("enforces Firebase App Check and ID Token", async () => {
    const app = createApp({
      config: baseConfig,
      tokenVerifier: new MockTokenVerifier(true),
      aiProvider: new StubAIProvider(async () => ({ text: "hi", provider: "stub" })),
      searchProvider: new StubSearchProvider()
    });

    const noAppCheck = await request(app).post("/v1/ai/generate").send({ prompt: "Hello" });
    assert.equal(noAppCheck.status, 401);
    assert.equal(noAppCheck.body.error, "APP_CHECK_REQUIRED");

    const noAuth = await request(app)
      .post("/v1/ai/generate")
      .set("X-Firebase-AppCheck", "valid-appcheck-token")
      .send({ prompt: "Hello" });
    assert.equal(noAuth.status, 401);
    assert.equal(noAuth.body.error, "AUTH_REQUIRED");

    const badAuth = await request(app)
      .post("/v1/ai/generate")
      .set("X-Firebase-AppCheck", "valid-appcheck-token")
      .set("Authorization", "Bearer bad-token")
      .send({ prompt: "Hello" });
    assert.equal(badAuth.status, 401);
    assert.equal(badAuth.body.error, "INVALID_AUTH_TOKEN");
  });

  it("returns 503 PROVIDER_NOT_CONFIGURED instead of fake AI responses when GEMINI_API_KEY is missing", async () => {
    const app = createApp({
      config: baseConfig,
      tokenVerifier: new MockTokenVerifier(true),
      aiProvider: new GeminiAIProvider("", "gemini-2.5-flash"),
      searchProvider: new StubSearchProvider()
    });

    const res = await request(app)
      .post("/v1/ai/generate")
      .set("X-Firebase-AppCheck", "valid-appcheck-token")
      .set("Authorization", "Bearer valid-id-token")
      .send({ prompt: "Write a short bio" });

    assert.equal(res.status, 503);
    assert.equal(res.body.error, "PROVIDER_NOT_CONFIGURED");
  });

  it("validates request body and handles /generate and /answer with search context", async () => {
    const app = createApp({
      config: baseConfig,
      tokenVerifier: new MockTokenVerifier(true),
      aiProvider: new StubAIProvider(async (input) => ({
        text: `Echo: ${input.userContent}`,
        provider: "stub"
      })),
      searchProvider: new StubSearchProvider([
        { title: "Example", url: "https://example.com", snippet: "Tokyo is the capital." }
      ])
    });

    const emptyRes = await request(app)
      .post("/v1/ai/generate")
      .set("X-Firebase-AppCheck", "valid-appcheck-token")
      .set("Authorization", "Bearer valid-id-token")
      .send({ prompt: "   " });
    assert.equal(emptyRes.status, 400);
    assert.equal(emptyRes.body.error, "VALIDATION_ERROR");

    const genRes = await request(app)
      .post("/v1/ai/generate")
      .set("X-Firebase-AppCheck", "valid-appcheck-token")
      .set("Authorization", "Bearer valid-id-token")
      .send({ prompt: "Draft a thank you note" });
    assert.equal(genRes.status, 200);
    assert.match(genRes.body.text, /^Echo:/);
    assert.equal(genRes.body.quotaRemaining, 8);

    const ansRes = await request(app)
      .post("/v1/ai/answer")
      .set("X-Firebase-AppCheck", "valid-appcheck-token")
      .set("Authorization", "Bearer valid-id-token")
      .send({ question: "Capital of Japan?" });
    assert.equal(ansRes.status, 200);
    assert.equal(ansRes.body.usedLiveSearch, true);
    assert.equal(ansRes.body.quotaRemaining, 7);

    const rewriteRes = await request(app)
      .post("/v1/ai/rewrite")
      .set("X-Firebase-AppCheck", "valid-appcheck-token")
      .set("Authorization", "Bearer valid-id-token")
      .send({
        selectedText: "i am gonna go",
        precedingContext: "Hey team, ",
        followingContext: " to the meeting.",
        instruction: "Make formal"
      });
    assert.equal(rewriteRes.status, 200);
    assert.match(rewriteRes.body.text, /^Echo:/);
    const edit = JSON.parse(rewriteRes.body.text.slice("Echo:".length));
    assert.deepEqual(edit, {
      instruction: "Make formal",
      before: "Hey team, ",
      selected: "i am gonna go",
      after: " to the meeting."
    });
    assert.equal(rewriteRes.body.quotaRemaining, 6);
  });

  it("enforces rate limits and provider timeouts", async () => {
    const strictConfig = loadConfig({
      NODE_ENV: "test",
      REQUIRE_AUTH: "true",
      REQUIRE_APP_CHECK: "false",
      RATE_LIMIT_MAX_REQUESTS: "2",
      DAILY_USER_QUOTA: "10"
    });

    const timeoutApp = createApp({
      config: strictConfig,
      tokenVerifier: new MockTokenVerifier(true),
      aiProvider: new StubAIProvider(async () => {
        throw new ProviderTimeoutError();
      }),
      searchProvider: new StubSearchProvider()
    });

    const first = await request(timeoutApp)
      .post("/v1/ai/generate")
      .set("Authorization", "Bearer valid-id-token")
      .send({ prompt: "1" });
    assert.equal(first.status, 504);
    assert.equal(first.body.error, "PROVIDER_TIMEOUT");

    const second = await request(timeoutApp)
      .post("/v1/ai/generate")
      .set("Authorization", "Bearer valid-id-token")
      .send({ prompt: "2" });
    assert.equal(second.status, 504);

    const third = await request(timeoutApp)
      .post("/v1/ai/generate")
      .set("Authorization", "Bearer valid-id-token")
      .send({ prompt: "3" });
    assert.equal(third.status, 429);
    assert.equal(third.body.error, "RATE_LIMITED");
  });

  it("returns JSON 404 for unknown routes and handles malformed Firebase JSON safely", async () => {
    const prodConfig = loadConfig({
      NODE_ENV: "production",
      FIREBASE_SERVICE_ACCOUNT_JSON: "{not-valid-json"
    });
    assert.equal(prodConfig.TRUST_PROXY, true);

    const verifier = new FirebaseAdminTokenVerifier(prodConfig);
    assert.equal(verifier.isConfigured(), false);

    const app = createApp({
      config: prodConfig,
      tokenVerifier: verifier,
      aiProvider: new GeminiAIProvider("", "gemini-2.5-flash"),
      searchProvider: new StubSearchProvider()
    });

    const notFound = await request(app).get("/v1/does-not-exist");
    assert.equal(notFound.status, 404);
    assert.equal(notFound.body.error, "NOT_FOUND");
  });

  it("allows unauthenticated requests when REQUIRE_AUTH and REQUIRE_APP_CHECK are false", async () => {
    const openConfig = loadConfig({
      NODE_ENV: "test",
      REQUIRE_AUTH: "false",
      REQUIRE_APP_CHECK: "false"
    });

    const app = createApp({
      config: openConfig,
      tokenVerifier: new MockTokenVerifier(false),
      aiProvider: new StubAIProvider(async () => ({ text: "Open response", provider: "stub" })),
      searchProvider: new StubSearchProvider()
    });

    const res = await request(app).post("/v1/ai/generate").send({ prompt: "Hello" });
    assert.equal(res.status, 200);
    assert.equal(res.body.text, "Open response");
  });

  it("normalizes Gemini model URLs and avoids duplicate /models/ segments", () => {
    assert.equal(
      GeminiAIProvider.buildGenerateContentUrl("gemini-3.5-flash-lite"),
      "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent"
    );
    assert.equal(
      GeminiAIProvider.buildGenerateContentUrl('  "models/models/gemini-3.5-flash-lite"  '),
      "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent"
    );
    assert.throws(
      () => GeminiAIProvider.buildGenerateContentUrl("models/"),
      ProviderNotConfiguredError
    );
  });

  it("sends Reply with OK to Gemini with x-goog-api-key and preserves sanitized upstream 404 details", async () => {
    const originalFetch = globalThis.fetch;
    try {
      let capturedUrl = "";
      let capturedApiKeyHeader = "";

      globalThis.fetch = (async (input: RequestInfo | URL, init?: RequestInit) => {
        capturedUrl = String(input);
        const headers = new Headers(init?.headers);
        capturedApiKeyHeader = headers.get("x-goog-api-key") ?? "";
        return new Response(
          JSON.stringify({
            candidates: [{ content: { parts: [{ text: "OK" }] } }]
          }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }) as typeof fetch;

      const provider = new GeminiAIProvider("AIzaTestSecretKeyValue1234567890", "gemini-3.5-flash-lite");
      const okResult = await provider.generate(
        {
          systemInstruction: "Be concise.",
          userContent: "Reply with OK"
        },
        5000
      );

      assert.equal(okResult.text, "OK");
      assert.equal(
        capturedUrl,
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent"
      );
      assert.equal(capturedApiKeyHeader, "AIzaTestSecretKeyValue1234567890");
      assert.equal(capturedUrl.includes("AIza"), false);

      globalThis.fetch = (async () =>
        new Response(
          JSON.stringify({
            error: {
              code: 404,
              message: "models/bad-model is not found for API version v1beta (key AIzaTestSecretKeyValue1234567890)"
            }
          }),
          { status: 404, headers: { "Content-Type": "application/json" } }
        )) as typeof fetch;

      const failingProvider = new GeminiAIProvider("AIzaTestSecretKeyValue1234567890", "bad-model");
      await assert.rejects(
        () =>
          failingProvider.generate(
            {
              systemInstruction: "Be concise.",
              userContent: "Reply with OK"
            },
            5000
          ),
        (err: unknown) => {
          assert.ok(err instanceof ProviderUpstreamError);
          assert.equal(err.statusCode, 502);
          assert.match(err.message, /bad-model/);
          assert.match(err.message, /HTTP 404/);
          assert.equal(err.message.includes("AIzaTestSecretKeyValue"), false);
          assert.match(err.message, /\[REDACTED\]/);
          return true;
        }
      );
    } finally {
      globalThis.fetch = originalFetch;
    }
  });
});
