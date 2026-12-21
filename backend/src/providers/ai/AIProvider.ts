export class ProviderNotConfiguredError extends Error {
  constructor(message: string) {
    super(message);
    this.name = "ProviderNotConfiguredError";
  }
}

export class ProviderTimeoutError extends Error {
  constructor(message = "AI provider request timed out") {
    super(message);
    this.name = "ProviderTimeoutError";
  }
}

export class ProviderUpstreamError extends Error {
  constructor(
    message: string,
    public readonly statusCode: number = 502
  ) {
    super(message);
    this.name = "ProviderUpstreamError";
  }
}

export interface AIGenerateInput {
  systemInstruction: string;
  userContent: string;
  temperature?: number;
  maxOutputTokens?: number;
  onDelta?: (text: string) => void;
  signal?: AbortSignal;
}

export interface AIGenerateOutput {
  text: string;
  provider: string;
}

export interface AIProvider {
  readonly name: string;
  isConfigured(): boolean;
  generate(input: AIGenerateInput, timeoutMs: number): Promise<AIGenerateOutput>;
}
