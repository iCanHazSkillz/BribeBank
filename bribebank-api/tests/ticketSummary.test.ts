import { describe, expect, it } from "vitest";
import { dayBounds, dayKey, mondayOf, parseYmd, summarizeDays, weekDays } from "../src/lib/ticketSummary.js";

const TZ = "America/New_York";

describe("ticketSummary", () => {
  it("keys instants by the family's local day", () => {
    // 01:30 UTC on Dec 4 is still Dec 3 in New York (UTC-5).
    expect(dayKey(new Date("2026-12-04T01:30:00Z"), TZ)).toBe("2026-12-03");
    expect(dayKey(new Date("2026-12-04T01:30:00Z"), "UTC")).toBe("2026-12-04");
  });

  it("finds the Monday of a week, Sunday included", () => {
    expect(mondayOf("2026-12-03")).toBe("2026-11-30"); // Thursday
    expect(mondayOf("2026-11-30")).toBe("2026-11-30"); // Monday
    expect(mondayOf("2026-12-06")).toBe("2026-11-30"); // Sunday
    expect(mondayOf("2027-01-01")).toBe("2026-12-28"); // across a year
  });

  it("lists seven days", () => {
    expect(weekDays("2026-12-28")).toEqual([
      "2026-12-28", "2026-12-29", "2026-12-30", "2026-12-31", "2027-01-01", "2027-01-02", "2027-01-03",
    ]);
  });

  it("rejects malformed and impossible dates", () => {
    expect(parseYmd("2026-02-30")).toBeNull();
    expect(parseYmd("2026-2-3")).toBeNull();
    expect(parseYmd("2026-12-03")).toEqual({ year: 2026, month: 12, day: 3 });
  });

  it("gives local day bounds, including a 23-hour DST day", () => {
    const normal = dayBounds("2026-12-03", TZ);
    expect(normal.from.toISOString()).toBe("2026-12-03T05:00:00.000Z");
    expect(normal.to.getTime() - normal.from.getTime()).toBe(24 * 3600_000);
    const springForward = dayBounds("2026-03-08", TZ);
    expect(springForward.to.getTime() - springForward.from.getTime()).toBe(23 * 3600_000);
  });

  it("totals earned, spent and tasks per day, netting same-day refunds", () => {
    const days = weekDays("2026-11-30");
    const at = (iso: string) => new Date(iso);
    const totals = summarizeDays(
      days,
      TZ,
      [
        { amount: 10, reason: "TASK_REWARD", createdAt: at("2026-12-01T18:00:00Z") },
        { amount: 5, reason: "GIFT", createdAt: at("2026-12-01T19:00:00Z") },
        { amount: -25, reason: "STORE_PURCHASE", createdAt: at("2026-12-02T18:00:00Z") },
        { amount: 25, reason: "STORE_REFUND", createdAt: at("2026-12-02T20:00:00Z") },
        { amount: -1, reason: "WHEEL_SPIN", createdAt: at("2026-12-02T21:00:00Z") },
        { amount: 7, reason: "TASK_REWARD", createdAt: at("2026-12-07T08:00:00Z") }, // next Monday local
      ],
      [at("2026-12-01T18:00:00Z")],
    );
    expect(totals[1]).toEqual({ date: "2026-12-01", earned: 15, spent: 0, tasksDone: 1 });
    expect(totals[2]).toEqual({ date: "2026-12-02", earned: 0, spent: 1, tasksDone: 0 });
    expect(totals.reduce((s, d) => s + d.earned, 0)).toBe(15);
  });

  it("never reports negative spending when a refund lands on another day", () => {
    const [day] = summarizeDays(["2026-12-03"], "UTC", [
      { amount: 40, reason: "STORE_REFUND", createdAt: new Date("2026-12-03T10:00:00Z") },
    ], []);
    expect(day.spent).toBe(0);
    expect(day.earned).toBe(0);
  });
});
