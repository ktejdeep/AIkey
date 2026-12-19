import { SearchProvider, SearchSnippet } from "./SearchProvider.js";

export class TavilySearchProvider implements SearchProvider {
  readonly name = "tavily";

  constructor(private readonly apiKey: string) {}

  isConfigured(): boolean {
    return this.apiKey.trim().length > 0;
  }

  async search(query: string, timeoutMs: number): Promise<SearchSnippet[]> {
    if (!this.isConfigured()) {
      return [];
    }

    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeoutMs);

    try {
      const response = await fetch("https://api.tavily.com/search", {
        method: "POST",
        signal: controller.signal,
        headers: {
          "Content-Type": "application/json"
        },
        body: JSON.stringify({
          api_key: this.apiKey,
          query,
          search_depth: "basic",
          max_results: 3
        })
      });

      if (!response.ok) {
        return [];
      }

      const data = (await response.json()) as {
        results?: Array<{ title?: string; url?: string; content?: string }>;
      };

      return (data.results ?? [])
        .filter((r) => r.content && r.url)
        .map((r) => ({
          title: r.title ?? "Source",
          url: r.url ?? "",
          snippet: (r.content ?? "").slice(0, 400)
        }));
    } catch {
      return [];
    } finally {
      clearTimeout(timer);
    }
  }
}
