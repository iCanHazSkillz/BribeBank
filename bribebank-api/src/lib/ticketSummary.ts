import { addDaysToYmd, getZonedDateParts, weekdayFromYmd, zonedTimeToUtc } from "./timezone.js";

/** Calendar day "YYYY-MM-DD" of [date] in [timezone]. */
export function dayKey(date: Date, timezone: string): string {
  const p = getZonedDateParts(date, timezone);
  return ymdString(p.year, p.month, p.day);
}

function ymdString(year: number, month: number, day: number): string {
  return `${year}-${String(month).padStart(2, "0")}-${String(day).padStart(2, "0")}`;
}

export function parseYmd(value: string): { year: number; month: number; day: number } | null {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value);
  if (!m) return null;
  const [year, month, day] = [Number(m[1]), Number(m[2]), Number(m[3])];
  const check = new Date(Date.UTC(year, month - 1, day));
  if (check.getUTCFullYear() !== year || check.getUTCMonth() !== month - 1 || check.getUTCDate() !== day) return null;
  return { year, month, day };
}

/** Start (inclusive) and end (exclusive) instants of a local day. */
export function dayBounds(ymd: string, timezone: string): { from: Date; to: Date } {
  const d = parseYmd(ymd)!;
  const next = addDaysToYmd(d.year, d.month, d.day, 1);
  return {
    from: zonedTimeToUtc(timezone, d.year, d.month, d.day),
    to: zonedTimeToUtc(timezone, next.year, next.month, next.day),
  };
}

/** Monday of the week containing [ymd] (weeks run Monday–Sunday, like the app's recap). */
export function mondayOf(ymd: string): string {
  const d = parseYmd(ymd)!;
  const weekday = weekdayFromYmd(d.year, d.month, d.day); // 0 = Sunday
  const back = (weekday + 6) % 7;
  const monday = addDaysToYmd(d.year, d.month, d.day, -back);
  return ymdString(monday.year, monday.month, monday.day);
}

/** The seven day keys of the week starting [monday]. */
export function weekDays(monday: string): string[] {
  const d = parseYmd(monday)!;
  return Array.from({ length: 7 }, (_, i) => {
    const day = addDaysToYmd(d.year, d.month, d.day, i);
    return ymdString(day.year, day.month, day.day);
  });
}

export type DayTotals = { date: string; earned: number; spent: number; tasksDone: number };

/**
 * Buckets ledger rows and task approvals into local days. Earned is the sum of positive
 * changes except refunds; spent is what left the balance, minus what came back as a refund
 * on the same day (never below zero).
 */
export function summarizeDays(
  days: string[],
  timezone: string,
  transactions: Array<{ amount: number; reason: string; createdAt: Date }>,
  tasksDoneAt: Date[],
): DayTotals[] {
  const byDay = new Map<string, DayTotals & { refunded: number }>(
    days.map((date) => [date, { date, earned: 0, spent: 0, tasksDone: 0, refunded: 0 }]),
  );
  for (const t of transactions) {
    const bucket = byDay.get(dayKey(t.createdAt, timezone));
    if (!bucket) continue;
    if (t.reason === "STORE_REFUND") bucket.refunded += t.amount;
    else if (t.amount > 0) bucket.earned += t.amount;
    else bucket.spent += -t.amount;
  }
  for (const at of tasksDoneAt) {
    const bucket = byDay.get(dayKey(at, timezone));
    if (bucket) bucket.tasksDone += 1;
  }
  return days.map((date) => {
    const { refunded, ...totals } = byDay.get(date)!;
    return { ...totals, spent: Math.max(0, totals.spent - refunded) };
  });
}
