import { NextFunction, Request, Response } from "express";
import admin from "firebase-admin";
import { AppConfig } from "../config/env.js";

export interface TokenVerifier {
  isConfigured(): boolean;
  verifyIdToken(token: string): Promise<{ uid: string }>;
  verifyAppCheckToken(token: string): Promise<void>;
}

export class FirebaseAdminTokenVerifier implements TokenVerifier {
  private readonly configured: boolean;

  constructor(config: AppConfig) {
    if (admin.apps.length > 0) {
      this.configured = true;
      return;
    }

    try {
      if (config.FIREBASE_SERVICE_ACCOUNT_JSON) {
        const parsed = JSON.parse(config.FIREBASE_SERVICE_ACCOUNT_JSON) as admin.ServiceAccount;
        admin.initializeApp({
          credential: admin.credential.cert(parsed),
          projectId: config.FIREBASE_PROJECT_ID || parsed.projectId
        });
        this.configured = true;
      } else if (config.GOOGLE_APPLICATION_CREDENTIALS) {
        admin.initializeApp({
          credential: admin.credential.applicationDefault(),
          projectId: config.FIREBASE_PROJECT_ID || undefined
        });
        this.configured = true;
      } else {
        this.configured = false;
      }
    } catch {
      console.error(
        JSON.stringify({
          ts: new Date().toISOString(),
          event: "firebase_init_failed",
          message: "Failed to initialize Firebase Admin SDK from environment credentials."
        })
      );
      this.configured = false;
    }
  }

  isConfigured(): boolean {
    return this.configured;
  }

  async verifyIdToken(token: string): Promise<{ uid: string }> {
    const decoded = await admin.auth().verifyIdToken(token, true);
    return { uid: decoded.uid };
  }

  async verifyAppCheckToken(token: string): Promise<void> {
    await admin.appCheck().verifyToken(token);
  }
}

export interface AuthenticatedRequest extends Request {
  uid?: string;
  requestId?: string;
  errorCode?: string;
}

export function createFirebaseAuthMiddleware(
  verifier: TokenVerifier,
  requireAuth: boolean,
  requireAppCheck: boolean
) {
  return async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    if (!requireAuth && !requireAppCheck) {
      req.uid = `anon:${req.ip || "unknown"}`;
      next();
      return;
    }

    if (!verifier.isConfigured()) {
      req.errorCode = "FIREBASE_NOT_CONFIGURED";
      res.status(503).json({
        error: "FIREBASE_NOT_CONFIGURED",
        message: "Firebase Authentication/App Check is not configured on the server."
      });
      return;
    }

    if (requireAppCheck) {
      const appCheckToken = req.header("X-Firebase-AppCheck")?.trim();
      if (!appCheckToken) {
        req.errorCode = "APP_CHECK_REQUIRED";
        res.status(401).json({
          error: "APP_CHECK_REQUIRED",
          message: "Missing X-Firebase-AppCheck token."
        });
        return;
      }
      try {
        await verifier.verifyAppCheckToken(appCheckToken);
      } catch {
        req.errorCode = "INVALID_APP_CHECK_TOKEN";
        res.status(401).json({
          error: "INVALID_APP_CHECK_TOKEN",
          message: "Invalid or expired Firebase App Check token."
        });
        return;
      }
    }

    if (!requireAuth) {
      req.uid = `anon:${req.ip || "unknown"}`;
      next();
      return;
    }

    const authHeader = req.header("Authorization") ?? "";
    if (!authHeader.startsWith("Bearer ")) {
      req.errorCode = "AUTH_REQUIRED";
      res.status(401).json({
        error: "AUTH_REQUIRED",
        message: "Missing Bearer Firebase ID token."
      });
      return;
    }

    const idToken = authHeader.slice("Bearer ".length).trim();
    if (!idToken) {
      req.errorCode = "AUTH_REQUIRED";
      res.status(401).json({
        error: "AUTH_REQUIRED",
        message: "Empty Bearer Firebase ID token."
      });
      return;
    }

    try {
      const { uid } = await verifier.verifyIdToken(idToken);
      req.uid = uid;
      next();
    } catch {
      req.errorCode = "INVALID_AUTH_TOKEN";
      res.status(401).json({
        error: "INVALID_AUTH_TOKEN",
        message: "Invalid or expired Firebase ID token."
      });
    }
  };
}
