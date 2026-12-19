export interface SearchSnippet {
  title: string;
  url: string;
  snippet: string;
}

export interface SearchProvider {
  readonly name: string;
  isConfigured(): boolean;
  search(query: string, timeoutMs: number): Promise<SearchSnippet[]>;
}
