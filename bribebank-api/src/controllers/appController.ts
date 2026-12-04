import type { Request, Response } from "express";
import { AppTheme, BountyStatus, PrizeStatus, Role } from "@prisma/client";
import { prisma } from "../lib/prisma.js";
import { assertFamilyMember, assertParent } from "../lib/authHelpers.js";
import { ASSIGNMENT_INCLUDE, enrichAssignments } from "../lib/assignmentView.js";
import { getEffectiveTimezone } from "../lib/timezone.js";
import { dayBounds, dayKey, mondayOf, parseYmd, summarizeDays, weekDays } from "../lib/ticketSummary.js";
import { broadcastToFamily } from "../realtime/eventBus.js";
import type { SseEvent } from "../types/sseEvents.js";
import { mediaIdFromUrl } from "../services/mediaService.js";
import { PUBLIC_USER_SELECT } from "../lib/userView.js";

/**
 * Mobile-shaped endpoints for the 2.0 Android app: one request per screen instead of
 * stitching the family together from a dozen lists.
 */

function sendError(res: Response, err: any, label: string) {
  if (err && typeof err === "object" && "status" in err) {
    return res.status(err.status).json({ error: err.error });
  }
  console.error(`${label} error:`, err);
  return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
}

/** `/media/<id>` → `/media/<id>?size=thumb`; anything else (external URL, null) is returned as is. */
export function thumbUrl(url: string | null | undefined): string | null {
  if (!url) return null;
  return mediaIdFromUrl(url) ? `${url.split("?")[0]}?size=thumb` : url;
}

async function ledgerTotals(userIds: string[], from: Date, to: Date) {
  const rows = await prisma.ticketTransaction.findMany({
    where: { userId: { in: userIds }, createdAt: { gte: from, lt: to } },
    select: { userId: true, amount: true, reason: true, createdAt: true },
  });
  const totals = new Map<string, { earned: number; spent: number }>();
  for (const id of userIds) totals.set(id, { earned: 0, spent: 0 });
  for (const r of rows) {
    const t = totals.get(r.userId)!;
    if (r.reason === "STORE_REFUND") t.spent -= r.amount;
    else if (r.amount > 0) t.earned += r.amount;
    else t.spent += -r.amount;
  }
  for (const t of totals.values()) t.spent = Math.max(0, t.spent);
  return totals;
}

/** "50 Tickets", "Refunded 25 tickets" → 50 / 25; null when the title carries no amount. */
export function ticketsInTitle(title: string): number | null {
  const m = /(\d+)\s+tickets?/i.exec(title);
  return m ? Number(m[1]) : null;
}

const LEGACY_EARNING_ACTIONS = ["EARNED_TICKETS", "RECEIVED_TICKETS", "EARNED_STREAK_TICKETS"];

/**
 * All-time totals for the Me screen: tasks approved, and tickets earned. The ledger only starts
 * with 2.0, so earnings before the user's first ledger row come from the 1.x history titles
 * (refunds are not earnings).
 */
export async function allTimeStats(userId: string) {
  const [tasksDone, firstLedger, ledgerEarned] = await Promise.all([
    prisma.bountyAssignment.count({ where: { userId, status: BountyStatus.VERIFIED } }),
    prisma.ticketTransaction.findFirst({ where: { userId }, orderBy: { createdAt: "asc" }, select: { createdAt: true } }),
    prisma.ticketTransaction.aggregate({
      where: { userId, amount: { gt: 0 }, reason: { not: "STORE_REFUND" } },
      _sum: { amount: true },
    }),
  ]);
  const legacy = await prisma.historyEvent.findMany({
    where: {
      userId,
      action: { in: LEGACY_EARNING_ACTIONS },
      ...(firstLedger ? { createdAt: { lt: firstLedger.createdAt } } : {}),
    },
    select: { title: true },
  });
  // Without any ledger rows yet, every earning is still in history only.
  const legacyEarned = legacy
    .filter((e) => !/^refunded/i.test(e.title))
    .reduce((sum, e) => sum + (ticketsInTitle(e.title) ?? 0), 0);
  return { tasksDone, allTimeEarned: (ledgerEarned._sum.amount ?? 0) + legacyEarned };
}

function goalView(
  balance: number,
  item: { id: string; title: string; cost: number; imageUrl: string | null } | null,
) {
  if (!item) return null;
  return {
    storeItem: { ...item, thumbUrl: thumbUrl(item.imageUrl) },
    cost: item.cost,
    remaining: Math.max(0, item.cost - balance),
    reached: balance >= item.cost,
  };
}

// ---- GET /me/home -------------------------------------------------

export const getHome = async (req: Request, res: Response) => {
  try {
    const me = await prisma.user.findUnique({
      where: { id: req.userId! },
      select: {
        ...PUBLIC_USER_SELECT,
        family: { select: { id: true, name: true, timezone: true } },
        goalStoreItem: { select: { id: true, title: true, cost: true, imageUrl: true } },
      },
    });
    if (!me) return res.status(401).json({ error: "UNAUTHENTICATED" });

    const timezone = getEffectiveTimezone(me.family.timezone);
    const today = dayKey(new Date(), timezone);
    const { from, to } = dayBounds(today, timezone);
    const unreadCount = await prisma.notification.count({ where: { userId: me.id, isRead: false } });
    const { family, goalStoreItem, ...user } = me;
    const base = { user, family: { ...family, timezone }, unreadCount };

    if (me.role === Role.PARENT) {
      const kids = await prisma.user.findMany({
        where: { familyId: me.familyId, role: Role.CHILD },
        orderBy: { createdAt: "asc" },
        select: { id: true, displayName: true, avatarUrl: true, ticketBalance: true, createdAt: true },
      });
      const kidIds = kids.map((k) => k.id);
      const [totals, openTasks, waitingTasks, waitingRewards] = await Promise.all([
        ledgerTotals(kidIds, from, to),
        prisma.bountyAssignment.groupBy({
          by: ["userId"],
          where: { familyId: me.familyId, status: { in: [BountyStatus.OFFERED, BountyStatus.IN_PROGRESS, BountyStatus.DENIED] } },
          _count: { _all: true },
        }),
        prisma.bountyAssignment.groupBy({
          by: ["userId"],
          where: { familyId: me.familyId, status: BountyStatus.COMPLETED },
          _count: { _all: true },
        }),
        prisma.assignedPrize.groupBy({
          by: ["userId"],
          where: { familyId: me.familyId, status: PrizeStatus.PENDING_APPROVAL },
          _count: { _all: true },
        }),
      ]);
      const count = (rows: Array<{ userId: string; _count: { _all: number } }>, id: string) =>
        rows.find((r) => r.userId === id)?._count._all ?? 0;

      const kidViews = kids.map((k) => ({
        ...k,
        today: { date: today, ...totals.get(k.id)! },
        openTasks: count(openTasks, k.id),
        waitingCount: count(waitingTasks, k.id) + count(waitingRewards, k.id),
      }));
      return res.json({
        ...base,
        today: { date: today, earned: 0, spent: 0 },
        goal: null,
        tasks: [],
        rewards: [],
        streaks: [],
        inboxCount: kidViews.reduce((sum, k) => sum + k.waitingCount, 0),
        kids: kidViews,
      });
    }

    const [totals, assignments, rewards, series, stats] = await Promise.all([
      ledgerTotals([me.id], from, to),
      prisma.bountyAssignment.findMany({
        where: { userId: me.id, status: { not: BountyStatus.VERIFIED } },
        include: ASSIGNMENT_INCLUDE,
      }),
      prisma.assignedPrize.findMany({
        where: { userId: me.id, status: { not: PrizeStatus.REDEEMED } },
        orderBy: { assignedAt: "desc" },
      }),
      prisma.bountyRecurrenceSeries.findMany({
        where: { userId: me.id, active: true, bounty: { streakEnabled: true } },
        select: {
          id: true,
          currentStreak: true,
          pausedAt: true,
          bounty: { select: { id: true, title: true, emoji: true, recurrenceCadence: true } },
        },
      }),
      allTimeStats(me.id),
    ]);

    // Redos first, then by deadline (no deadline last), then newest.
    const rank = (a: (typeof assignments)[number]) => (a.status === BountyStatus.DENIED ? 0 : 1);
    assignments.sort(
      (a, b) =>
        rank(a) - rank(b) ||
        (a.deadlineExpiresAt?.getTime() ?? Infinity) - (b.deadlineExpiresAt?.getTime() ?? Infinity) ||
        b.assignedAt.getTime() - a.assignedAt.getTime(),
    );

    return res.json({
      ...base,
      today: { date: today, ...totals.get(me.id)! },
      goal: goalView(me.ticketBalance, goalStoreItem),
      tasks: await enrichAssignments(assignments),
      rewards,
      streaks: series
        .map((s) => ({
          seriesId: s.id,
          bountyId: s.bounty.id,
          title: s.bounty.title,
          emoji: s.bounty.emoji,
          cadence: s.bounty.recurrenceCadence,
          currentStreak: s.currentStreak,
          paused: !!s.pausedAt,
        }))
        .sort((a, b) => b.currentStreak - a.currentStreak),
      inboxCount: 0,
      kids: [],
      stats,
    });
  } catch (err) {
    return sendError(res, err, "getHome");
  }
};

// ---- PATCH /me/preferences ---------------------------------------

export const updatePreferences = async (req: Request, res: Response) => {
  const { theme, celebrations } = req.body ?? {};
  const data: { theme?: AppTheme | null; celebrations?: boolean } = {};

  if (theme !== undefined) {
    if (theme !== null && !Object.values(AppTheme).includes(theme)) {
      return res.status(400).json({ error: "INVALID_THEME" });
    }
    data.theme = theme;
  }
  if (celebrations !== undefined) {
    if (typeof celebrations !== "boolean") return res.status(400).json({ error: "INVALID_CELEBRATIONS" });
    data.celebrations = celebrations;
  }

  try {
    const updated = await prisma.user.update({
      where: { id: req.userId! },
      data,
      select: { theme: true, celebrations: true },
    });
    return res.json(updated);
  } catch (err) {
    return sendError(res, err, "updatePreferences");
  }
};

// ---- GET /families/:familyId/inbox ---------------------------------

export const getInbox = async (req: Request, res: Response) => {
  const { familyId } = req.params;
  try {
    const parent = await assertFamilyMember(req, familyId);
    assertParent(parent);

    const [tasks, rewards] = await Promise.all([
      prisma.bountyAssignment.findMany({
        where: { familyId, status: BountyStatus.COMPLETED },
        orderBy: [{ completedAt: "asc" }, { assignedAt: "asc" }],
        include: ASSIGNMENT_INCLUDE,
      }),
      prisma.assignedPrize.findMany({
        where: { familyId, status: PrizeStatus.PENDING_APPROVAL },
        orderBy: [{ claimedAt: "asc" }, { assignedAt: "asc" }],
        include: { user: { select: { id: true, displayName: true } } },
      }),
    ]);

    const paid = await prisma.ticketTransaction.findMany({
      where: { reason: "STORE_PURCHASE", refId: { in: rewards.map((r) => r.id) } },
      select: { refId: true, amount: true },
    });
    const cost = new Map(paid.map((p) => [p.refId, -p.amount]));

    const taskViews = (await enrichAssignments(tasks)).map((t) => ({ ...t, photoThumbUrl: thumbUrl(t.photoUrl) }));
    const rewardViews = rewards.map((r) => ({
      ...r,
      isStorePurchase: r.title.startsWith("STORE:"),
      ticketCost: cost.get(r.id) ?? null,
    }));
    return res.json({ count: taskViews.length + rewardViews.length, tasks: taskViews, rewards: rewardViews });
  } catch (err) {
    return sendError(res, err, "getInbox");
  }
};

// ---- GET /users/:userId/week?start=YYYY-MM-DD ----------------------

export const getWeek = async (req: Request, res: Response) => {
  const { userId } = req.params;
  const start = req.query.start;
  if (start !== undefined && (typeof start !== "string" || !parseYmd(start))) {
    return res.status(400).json({ error: "INVALID_START" });
  }

  try {
    const target = await prisma.user.findUnique({
      where: { id: userId },
      select: { id: true, familyId: true, family: { select: { timezone: true } } },
    });
    if (!target) return res.status(404).json({ error: "USER_NOT_FOUND" });
    const requester = await assertFamilyMember(req, target.familyId);
    if (requester.role !== Role.PARENT && requester.id !== target.id) {
      return res.status(403).json({ error: "FORBIDDEN" });
    }

    const timezone = getEffectiveTimezone(target.family.timezone);
    const monday = mondayOf(typeof start === "string" ? start : dayKey(new Date(), timezone));
    const days = weekDays(monday);
    const from = dayBounds(days[0], timezone).from;
    const to = dayBounds(days[6], timezone).to;

    const [transactions, approvals] = await Promise.all([
      prisma.ticketTransaction.findMany({
        where: { userId, createdAt: { gte: from, lt: to } },
        select: { amount: true, reason: true, createdAt: true },
      }),
      prisma.historyEvent.findMany({
        where: { userId, action: "VERIFIED_TASK", createdAt: { gte: from, lt: to } },
        select: { createdAt: true },
      }),
    ]);

    const dayTotals = summarizeDays(days, timezone, transactions, approvals.map((a) => a.createdAt));
    return res.json({
      userId,
      timezone,
      start: days[0],
      end: days[6],
      earned: dayTotals.reduce((s, d) => s + d.earned, 0),
      spent: dayTotals.reduce((s, d) => s + d.spent, 0),
      tasksDone: dayTotals.reduce((s, d) => s + d.tasksDone, 0),
      days: dayTotals,
    });
  } catch (err) {
    return sendError(res, err, "getWeek");
  }
};

// ---- PUT /users/:userId/goal ---------------------------------------

export const setGoal = async (req: Request, res: Response) => {
  const { userId } = req.params;
  const { storeItemId } = req.body ?? {};
  if (storeItemId !== null && typeof storeItemId !== "string") {
    return res.status(400).json({ error: "INVALID_STORE_ITEM" });
  }

  try {
    const target = await prisma.user.findUnique({
      where: { id: userId },
      select: { id: true, familyId: true, role: true, ticketBalance: true },
    });
    if (!target) return res.status(404).json({ error: "USER_NOT_FOUND" });
    const requester = await assertFamilyMember(req, target.familyId);
    if (requester.role !== Role.PARENT && requester.id !== target.id) {
      return res.status(403).json({ error: "FORBIDDEN" });
    }
    if (target.role !== Role.CHILD) return res.status(400).json({ error: "GOALS_ARE_FOR_KIDS" });

    let item = null;
    if (storeItemId) {
      item = await prisma.storeItem.findUnique({
        where: { id: storeItemId },
        select: { id: true, familyId: true, title: true, cost: true, imageUrl: true },
      });
      if (!item || item.familyId !== target.familyId) {
        return res.status(404).json({ error: "STORE_ITEM_NOT_FOUND" });
      }
    }

    await prisma.user.update({ where: { id: userId }, data: { goalStoreItemId: item?.id ?? null } });

    const event: SseEvent = {
      type: "WALLET_UPDATE",
      familyId: target.familyId,
      reason: "GOAL_UPDATED",
      timestamp: Date.now(),
    };
    broadcastToFamily(target.familyId, event);

    const goal = item
      ? goalView(target.ticketBalance, { id: item.id, title: item.title, cost: item.cost, imageUrl: item.imageUrl })
      : null;
    return res.json({ goalStoreItemId: item?.id ?? null, goal });
  } catch (err) {
    return sendError(res, err, "setGoal");
  }
};
