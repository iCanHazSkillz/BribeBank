import { describe, expect, it, vi } from "vitest";

vi.mock("../src/config.js", () => ({
  config: {
    webauthnOrigin: "https://bank.example.com",
    androidPackages: "com.homeflixlab.bribebank, com.homeflixlab.bribebank.debug",
    androidCertSha256: "",
  },
}));

import { androidOrigins, assetLinks, expectedOrigins, parseFingerprint } from "../src/lib/androidApp.js";

// A made-up certificate fingerprint (32 bytes 0x00..0x1F).
const FP = Array.from({ length: 32 }, (_, i) => i.toString(16).padStart(2, "0").toUpperCase()).join(":");

describe("android app identity", () => {
  it("reads keytool-style fingerprints and refuses anything else", () => {
    expect(parseFingerprint(FP)?.length).toBe(32);
    expect(parseFingerprint(FP.replace(/:/g, "").toLowerCase())?.length).toBe(32);
    expect(parseFingerprint("AB:CD")).toBeNull();
    expect(parseFingerprint("not a fingerprint")).toBeNull();
  });

  it("turns a fingerprint into the origin the app signs passkeys with", () => {
    expect(androidOrigins(FP)).toEqual([`android:apk-key-hash:${Buffer.from(FP.replace(/:/g, ""), "hex").toString("base64url")}`]);
    expect(androidOrigins("junk, ")).toEqual([]);
  });

  it("accepts the web origin, plus the app once its certificate is configured", () => {
    expect(expectedOrigins()).toEqual(["https://bank.example.com"]);
  });

  it("publishes asset links for every package, or nothing without a certificate", () => {
    expect(assetLinks("com.homeflixlab.bribebank", "")).toEqual([]);
    const links = assetLinks("com.homeflixlab.bribebank, com.homeflixlab.bribebank.debug", `${FP.toLowerCase()}`);
    expect(links.map((l) => l.target.package_name)).toEqual(["com.homeflixlab.bribebank", "com.homeflixlab.bribebank.debug"]);
    expect(links[0].target.sha256_cert_fingerprints).toEqual([FP]);
    expect(links[0].relation).toContain("delegate_permission/common.get_login_creds");
  });
});
