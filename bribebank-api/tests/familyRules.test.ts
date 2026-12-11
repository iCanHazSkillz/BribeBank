import { describe, expect, it, vi } from "vitest";
import { Role } from "@prisma/client";
import {
  MAX_KIDS,
  MAX_PARENTS,
  assertRoomFor,
  canManage,
  generateJoinCode,
  isOwner,
  parseCardStyle,
} from "../src/lib/familyRules.js";

const owner = { id: "owner", role: Role.PARENT, familyId: "f1" };
const parent = { id: "parent", role: Role.PARENT, familyId: "f1" };
const parent2 = { id: "parent2", role: Role.PARENT, familyId: "f1" };
const kid = { id: "kid", role: Role.CHILD, familyId: "f1" };
const kid2 = { id: "kid2", role: Role.CHILD, familyId: "f1" };
const stranger = { id: "stranger", role: Role.PARENT, familyId: "f2" };

describe("who manages whom", () => {
  it("the owner manages everyone in the family", () => {
    for (const t of [owner, parent, kid]) expect(canManage(owner, t, "owner")).toBe(true);
  });
  it("another parent manages kids and themselves, not other parents", () => {
    expect(canManage(parent, kid, "owner")).toBe(true);
    expect(canManage(parent, parent, "owner")).toBe(true);
    expect(canManage(parent, parent2, "owner")).toBe(false);
    expect(canManage(parent, owner, "owner")).toBe(false);
  });
  it("a kid manages only themselves", () => {
    expect(canManage(kid, kid, "owner")).toBe(true);
    expect(canManage(kid, kid2, "owner")).toBe(false);
    expect(canManage(kid, parent, "owner")).toBe(false);
  });
  it("nobody manages another family", () => {
    expect(canManage(stranger, kid, "stranger")).toBe(false);
  });
  it("a family with no owner recorded has no owner powers", () => {
    expect(isOwner(owner, null)).toBe(false);
    expect(canManage(owner, parent, null)).toBe(false);
  });
  it("a kid is never the owner", () => {
    expect(isOwner(kid, "kid")).toBe(false);
  });
});

describe("family limits", () => {
  function tx(count: number) {
    return { $queryRaw: vi.fn().mockResolvedValue([]), user: { count: vi.fn().mockResolvedValue(count) } } as any;
  }
  it("locks the family row and lets the tenth kid in", async () => {
    const t = tx(MAX_KIDS - 1);
    await expect(assertRoomFor(t, "f1", Role.CHILD)).resolves.toBeUndefined();
    expect(t.$queryRaw).toHaveBeenCalled();
    expect(t.user.count).toHaveBeenCalledWith({ where: { familyId: "f1", role: Role.CHILD } });
  });
  it("turns away the eleventh kid and the eleventh parent", async () => {
    await expect(assertRoomFor(tx(MAX_KIDS), "f1", Role.CHILD)).rejects.toEqual({ status: 409, error: "FAMILY_FULL_KIDS" });
    await expect(assertRoomFor(tx(MAX_PARENTS), "f1", Role.PARENT)).rejects.toEqual({ status: 409, error: "FAMILY_FULL_PARENTS" });
  });
});

describe("join codes", () => {
  it("are six capitals or digits, none that look alike", () => {
    for (let i = 0; i < 500; i++) {
      const code = generateJoinCode();
      expect(code).toMatch(/^[A-Z2-9]{6}$/);
      expect(code).not.toMatch(/[01OIL]/);
    }
  });
});

describe("kid card style", () => {
  it("a parent sets or clears a kid's style", () => {
    expect(parseCardStyle("stars_lilac", parent, kid)).toBe("stars_lilac");
    expect(parseCardStyle(null, parent, kid)).toBeNull();
    expect(parseCardStyle("", parent, kid)).toBeNull();
    expect(parseCardStyle(undefined, kid, kid)).toBeUndefined();
  });
  it("a kid can't pick their own card", () => {
    expect(() => parseCardStyle("stars_lilac", kid, kid)).toThrow();
    try { parseCardStyle("stars_lilac", kid, kid); } catch (e) { expect(e).toEqual({ status: 403, error: "PARENT_ONLY" }); }
  });
  it("parents have no card", () => {
    try { parseCardStyle("stars_lilac", owner, parent); } catch (e) { expect(e).toEqual({ status: 400, error: "CARD_STYLE_KIDS_ONLY" }); }
    expect(() => parseCardStyle("stars_lilac", owner, parent)).toThrow();
  });
  it("only preset-shaped ids are stored", () => {
    for (const bad of ["Stars", "1stars", "stars-lilac", "a".repeat(33), 42, "<b>"]) {
      expect(() => parseCardStyle(bad, parent, kid)).toThrow();
    }
  });
});
