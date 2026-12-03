import { readFileSync } from "fs";
import jwt from "jsonwebtoken";
import { prisma } from "../lib/prisma.js";
import { config } from "../config.js";

/**
 * Firebase Cloud Messaging (HTTP v1) sender for the Android app, without firebase-admin:
 * a service-account JWT is exchanged for an OAuth token, which is cached until shortly
 * before it expires.
 *
 * Configure with FCM_SERVICE_ACCOUNT_FILE (path to the service account JSON from the
 * Firebase console). Without it, FCM is disabled and sends are no-ops.
 */

type ServiceAccount = { project_id: string; client_email: string; private_key: string; token_uri?: string };

const FCM_SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
const DEFAULT_TOKEN_URI = "https://oauth2.googleapis.com/token";

let account: ServiceAccount | null | undefined;
let cachedToken: { value: string; expiresAt: number } | null = null;

function loadAccount(): ServiceAccount | null {
  if (account !== undefined) return account;
  const file = config.fcmServiceAccountFile;
  if (!file) {
    console.warn("[fcm] FCM_SERVICE_ACCOUNT_FILE not set – Android push disabled");
    account = null;
    return account;
  }
  try {
    const parsed = JSON.parse(readFileSync(file, "utf8"));
    if (!parsed.project_id || !parsed.client_email || !parsed.private_key) {
      throw new Error("missing project_id, client_email or private_key");
    }
    account = parsed as ServiceAccount;
  } catch (err) {
    console.error("[fcm] could not read service account file – Android push disabled:", err);
    account = null;
  }
  return account;
}

export function isFcmEnabled(): boolean {
  return loadAccount() !== null;
}

async function accessToken(sa: ServiceAccount): Promise<string> {
  const now = Date.now();
  if (cachedToken && cachedToken.expiresAt - 60_000 > now) return cachedToken.value;

  const tokenUri = sa.token_uri || DEFAULT_TOKEN_URI;
  const assertion = jwt.sign({ scope: FCM_SCOPE }, sa.private_key, {
    algorithm: "RS256",
    issuer: sa.client_email,
    audience: tokenUri,
    expiresIn: 3600,
  });
  const res = await fetch(tokenUri, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion }),
  });
  if (!res.ok) throw new Error(`[fcm] token exchange failed: ${res.status}`);
  const body = (await res.json()) as { access_token: string; expires_in: number };
  cachedToken = { value: body.access_token, expiresAt: now + body.expires_in * 1000 };
  return body.access_token;
}

/** FCM data values must be strings; drops empty values. */
export function toFcmData(data: Record<string, unknown>): Record<string, string> {
  const out: Record<string, string> = {};
  for (const [key, value] of Object.entries(data)) {
    if (value === undefined || value === null || value === "") continue;
    out[key] = typeof value === "string" ? value : JSON.stringify(value);
  }
  return out;
}

/**
 * True when FCM says the token will never work again, so it should be forgotten. Only
 * UNREGISTERED counts: INVALID_ARGUMENT can also mean a bad payload, and dropping every
 * token over our own bug would silently end push for the family.
 */
export function isDeadTokenError(status: number, body: any): boolean {
  if (status === 404) return true;
  const details: any[] = body?.error?.details ?? [];
  return details.some((d) => d?.errorCode === "UNREGISTERED");
}

/**
 * Sends a data-only, high-priority message to every FCM token of [userId]. The app builds the
 * notification itself (channel, action buttons), so nothing is shown by the system on its own.
 */
export async function sendFcmToUser(userId: string, data: Record<string, unknown>): Promise<void> {
  const sa = loadAccount();
  if (!sa) return;

  const tokens = await prisma.fcmToken.findMany({ where: { userId }, select: { id: true, token: true } });
  if (!tokens.length) return;

  const bearer = await accessToken(sa);
  const url = `https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`;
  const payload = toFcmData(data);

  await Promise.all(
    tokens.map(async ({ id, token }) => {
      try {
        const res = await fetch(url, {
          method: "POST",
          headers: { Authorization: `Bearer ${bearer}`, "Content-Type": "application/json" },
          body: JSON.stringify({
            message: { token, data: payload, android: { priority: "HIGH", ttl: "86400s" } },
          }),
        });
        if (res.ok) return;
        const body = await res.json().catch(() => null);
        if (isDeadTokenError(res.status, body)) {
          await prisma.fcmToken.delete({ where: { id } }).catch(() => undefined);
        } else {
          console.error("[fcm] send failed", res.status, body?.error?.message);
        }
      } catch (err) {
        console.error("[fcm] send error", err);
      }
    }),
  );
}

/** For tests. */
export function resetFcmForTests() {
  account = undefined;
  cachedToken = null;
}
