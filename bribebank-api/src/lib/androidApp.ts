import { config } from "../config.js";

/**
 * The Android app's identity for passkeys: package names and signing-certificate SHA-256
 * fingerprints (`AB:CD:…`, as `keytool` / the Play Console show them). From these come the
 * Digital Asset Links statement (`/.well-known/assetlinks.json`) and the WebAuthn origins the
 * app signs with (`android:apk-key-hash:<base64url of the same bytes>`).
 */
export function parseFingerprint(raw: string): Buffer | null {
  const hex = raw.trim().replace(/:/g, "");
  if (!/^[0-9a-fA-F]{64}$/.test(hex)) return null;
  return Buffer.from(hex, "hex");
}

function list(raw: string): string[] {
  return raw.split(",").map((s) => s.trim()).filter(Boolean);
}

export function androidFingerprints(raw = config.androidCertSha256): string[] {
  return list(raw)
    .map(parseFingerprint)
    .filter((b): b is Buffer => b !== null)
    .map((b) => b.toString("hex").toUpperCase().match(/../g)!.join(":"));
}

export function androidOrigins(raw = config.androidCertSha256): string[] {
  return list(raw)
    .map(parseFingerprint)
    .filter((b): b is Buffer => b !== null)
    .map((b) => `android:apk-key-hash:${b.toString("base64url")}`);
}

/** Every origin a passkey ceremony may come from: the web origin(s) plus the app's. */
export function expectedOrigins(): string[] {
  return [...list(config.webauthnOrigin), ...androidOrigins()];
}

export function assetLinks(packagesRaw = config.androidPackages, certsRaw = config.androidCertSha256) {
  const fingerprints = androidFingerprints(certsRaw);
  if (!fingerprints.length) return [];
  return list(packagesRaw).map((pkg) => ({
    relation: ["delegate_permission/common.handle_all_urls", "delegate_permission/common.get_login_creds"],
    target: { namespace: "android_app", package_name: pkg, sha256_cert_fingerprints: fingerprints },
  }));
}
