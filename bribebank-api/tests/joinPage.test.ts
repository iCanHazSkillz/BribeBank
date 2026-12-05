import { describe, expect, it } from "vitest";
import { JOIN_LINK_CODE, renderJoinPage } from "../src/routes/join.js";

describe("join link page", () => {
  it("accepts join codes and nothing that could break out of the page", () => {
    expect(JOIN_LINK_CODE.test("K7MX2Q")).toBe(true);
    expect(JOIN_LINK_CODE.test("k7mx2q")).toBe(true);
    expect(JOIN_LINK_CODE.test("<script>")).toBe(false);
    expect(JOIN_LINK_CODE.test("AB\"CD")).toBe(false);
    expect(JOIN_LINK_CODE.test("ABC")).toBe(false);
    expect(JOIN_LINK_CODE.test("ABCDEFGHJKMNP")).toBe(false);
  });

  it("shows the code and an intent link into the app", () => {
    const html = renderJoinPage("k7mx2q", "n0nce");
    expect(html).toContain(">K7MX2Q<");
    expect(html).toContain("intent://join?code=K7MX2Q#Intent;scheme=bribebank;package=com.homeflixlab.bribebank;end");
    // Only nonce'd script and style: the CSP header allows nothing else.
    expect(html.match(/<script(?![^>]*nonce="n0nce")/g)).toBeNull();
    expect(html.match(/<style(?![^>]*nonce="n0nce")/g)).toBeNull();
  });
});
