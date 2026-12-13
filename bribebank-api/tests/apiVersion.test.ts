import { describe, expect, it } from "vitest";
import { API_VERSION, rootStatus } from "../src/lib/apiVersion.js";

describe("GET / status", () => {
  it("still says it's a BribeBank API, so older apps keep connecting", () => {
    expect(rootStatus().message).toContain("BribeBank");
  });

  it("sends the feature level the app checks against", () => {
    expect(rootStatus().apiVersion).toBe(API_VERSION);
    expect(Number.isInteger(API_VERSION)).toBe(true);
    expect(API_VERSION).toBeGreaterThanOrEqual(1);
  });
});
