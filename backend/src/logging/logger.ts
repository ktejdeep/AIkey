import crypto from "node:crypto";

export interface OperationalLogEvent {
  requestId: string;
  route: string;
  method: string;
  uidHash?: string;
  statusCode: number;
  latencyMs: number;
  errorCode?: string;
}

export function hashUid(uid: string): string {
  return crypto.createHash("sha256").update(uid).digest("hex").slice(0, 16);
}

/**
 * Prompt-free operational logger.
 * Never logs raw prompts, questions, selected text, or generated outputs.
 */
export function logOperationalEvent(event: OperationalLogEvent): void {
  const payload = {
    ts: new Date().toISOString(),
    ...event
  };
  console.log(JSON.stringify(payload));
}
