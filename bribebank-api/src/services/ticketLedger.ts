import type { Prisma, PrismaClient, TicketReason } from "@prisma/client";
import { prisma } from "../lib/prisma.js";
import { broadcastToFamily } from "../realtime/eventBus.js";
import type { SseEvent } from "../types/sseEvents.js";
import { sendPushToUser } from "./pushService.js";

type PrismaClientOrTx = PrismaClient | Prisma.TransactionClient;

export type TicketChange = {
  userId: string;
  familyId: string;
  balanceBefore: number;
  balanceAfter: number;
};

/**
 * The one way to change a ticket balance: updates the balance and records the change in the
 * ledger, which backs "+N today", the weekly recap and goal-reached detection.
 *
 * A negative [amount] is a spend. With `requireFunds` the spend only happens when the balance
 * covers it (atomically, so two quick purchases can't overdraw); otherwise it throws
 * `{ status: 400, error: "INSUFFICIENT_TICKETS" }`.
 */
export async function changeTickets(
  client: PrismaClientOrTx,
  params: {
    userId: string;
    familyId: string;
    amount: number;
    reason: TicketReason;
    refId?: string | null;
    requireFunds?: boolean;
  },
): Promise<TicketChange> {
  const { userId, familyId, amount, reason, refId, requireFunds } = params;
  if (!Number.isInteger(amount) || amount === 0) {
    throw new Error(`changeTickets: invalid amount ${amount}`);
  }

  if (requireFunds && amount < 0) {
    const updated = await client.user.updateMany({
      where: { id: userId, ticketBalance: { gte: -amount } },
      data: { ticketBalance: { increment: amount } },
    });
    if (updated.count === 0) {
      throw { status: 400, error: "INSUFFICIENT_TICKETS" as const };
    }
  } else {
    await client.user.update({
      where: { id: userId },
      data: { ticketBalance: { increment: amount } },
    });
  }

  const after = await client.user.findUniqueOrThrow({
    where: { id: userId },
    select: { ticketBalance: true },
  });

  await client.ticketTransaction.create({
    data: {
      familyId,
      userId,
      amount,
      balanceAfter: after.ticketBalance,
      reason,
      refId: refId ?? null,
    },
  });

  return {
    userId,
    familyId,
    balanceBefore: after.ticketBalance - amount,
    balanceAfter: after.ticketBalance,
  };
}

/**
 * What to refund when a store purchase is cancelled or rejected: exactly what the ledger says was
 * paid for this purchase, or, for purchases made before the ledger existed, the item's current
 * cost looked up by title (the 1.x behavior).
 */
export async function storePurchaseRefundAmount(
  client: PrismaClientOrTx,
  assignment: { id: string; familyId: string },
  itemTitle: string,
): Promise<number> {
  const paid = await client.ticketTransaction.findFirst({
    where: { reason: "STORE_PURCHASE", refId: assignment.id },
    select: { amount: true },
  });
  if (paid) return -paid.amount;
  const item = await client.storeItem.findFirst({
    where: { familyId: assignment.familyId, title: itemTitle },
    select: { cost: true },
  });
  return item?.cost ?? 0;
}

/** Several changes to one user's balance in one transaction, as a single before/after. */
export function combineTicketChanges(changes: TicketChange[]): TicketChange | null {
  if (!changes.length) return null;
  const first = changes[0];
  const last = changes[changes.length - 1];
  return { ...last, balanceBefore: first.balanceBefore };
}

/** True when a balance change moved the kid from below the goal's cost to at or above it. */
export function crossedGoal(balanceBefore: number, balanceAfter: number, cost: number): boolean {
  return balanceBefore < cost && balanceAfter >= cost;
}

/**
 * Call after the transaction that changed the balance has committed. When the change reached the
 * kid's savings goal, tells the family (SSE) and the kid (push). Never throws.
 */
export async function announceGoalIfReached(change: TicketChange | null | undefined): Promise<void> {
  if (!change || change.balanceAfter <= change.balanceBefore) return;
  try {
    const user = await prisma.user.findUnique({
      where: { id: change.userId },
      select: {
        id: true,
        displayName: true,
        goalStoreItem: { select: { id: true, title: true, cost: true } },
      },
    });
    const goal = user?.goalStoreItem;
    if (!user || !goal || !crossedGoal(change.balanceBefore, change.balanceAfter, goal.cost)) return;

    const event: SseEvent = {
      type: "GOAL_REACHED",
      familyId: change.familyId,
      userId: user.id,
      storeItemId: goal.id,
      timestamp: Date.now(),
    };
    broadcastToFamily(change.familyId, event);

    await sendPushToUser(user.id, {
      title: "Goal reached! 🎯",
      body: `You have enough for ${goal.title}.`,
      tag: `goal-${goal.id}`,
      type: "GOAL_REACHED",
      familyId: change.familyId,
      targetId: goal.id,
    });
  } catch (err) {
    console.warn("announceGoalIfReached failed:", err);
  }
}
