import { NextFunction, Response } from "express";
import { AuthenticatedRequest } from "./firebaseAuth.js";

export type QuotaResponse = Response<unknown, { quotaRemaining?: number }>;

export class UsageLimiter {
  private nextPruneAt = 0;
  private readonly rateBuckets = new Map<string, number[]>();
  private readonly dailyQuotas = new Map<string, { date: string; count: number }>();

  constructor(
    private readonly windowMs: number,
    private readonly maxRequestsPerWindow: number,
    private readonly dailyQuota: number
  ) {}

  middleware() {
    return (req: AuthenticatedRequest, res: QuotaResponse, next: NextFunction): void => {
      const uid = req.uid;
      if (!uid) {
        res.status(401).json({ error: "AUTH_REQUIRED", message: "Authenticated user required." });
        return;
      }

      const now = Date.now();
      const windowStart = now - this.windowMs;
      const timestamps = (this.rateBuckets.get(uid) ?? []).filter((ts) => ts > windowStart);

      if (timestamps.length >= this.maxRequestsPerWindow) {
        req.errorCode = "RATE_LIMITED";
        const retryAfterSec = Math.max(1, Math.ceil((timestamps[0] + this.windowMs - now) / 1000));
        res.setHeader("Retry-After", String(retryAfterSec));
        res.status(429).json({
          error: "RATE_LIMITED",
          message: `Rate limit exceeded. Try again in ${retryAfterSec}s.`
        });
        return;
      }

      const today = new Date(now).toISOString().slice(0, 10);
      const currentQuota = this.dailyQuotas.get(uid);
      const usedToday = currentQuota && currentQuota.date === today ? currentQuota.count : 0;

      if (usedToday >= this.dailyQuota) {
        req.errorCode = "QUOTA_EXCEEDED";
        res.status(429).json({
          error: "QUOTA_EXCEEDED",
          message: "Daily AI usage quota exceeded."
        });
        return;
      }

      timestamps.push(now);
      this.rateBuckets.set(uid, timestamps);
      this.dailyQuotas.set(uid, { date: today, count: usedToday + 1 });
      res.locals.quotaRemaining = Math.max(0, this.dailyQuota - (usedToday + 1));

      // Per-user checks above stay exact. Amortize global cleanup across requests.
      if (now >= this.nextPruneAt) {
        this.nextPruneAt = now + this.windowMs;
        this.pruneStaleEntries(windowStart, today);
      }

      next();
    };
  }

  private pruneStaleEntries(windowStart: number, today: string): void {
    for (const [key, list] of this.rateBuckets.entries()) {
      const active = list.filter((ts) => ts > windowStart);
      if (active.length === 0) {
        this.rateBuckets.delete(key);
      } else {
        this.rateBuckets.set(key, active);
      }
    }
    for (const [key, entry] of this.dailyQuotas.entries()) {
      if (entry.date !== today) {
        this.dailyQuotas.delete(key);
      }
    }
  }
}
