import { beforeEach, describe, expect, it, vi } from "vitest";

const { prismaMock, broadcastMock, pushMock } = vi.hoisted(() => ({
  prismaMock: {
    user: { findUnique: vi.fn() },
  },
  broadcastMock: vi.fn(),
  pushMock: vi.fn(),
}));

vi.mock("../src/lib/prisma.js", () => ({ prisma: prismaMock }));
vi.mock("../src/realtime/eventBus.js", () => ({ broadcastToFamily: broadcastMock }));
vi.mock("../src/services/pushService.js", () => ({ sendPushToUser: pushMock }));

import {
  announceGoalIfReached,
  changeTickets,
  combineTicketChanges,
  crossedGoal,
  storePurchaseRefundAmount,
} from "../src/services/ticketLedger.js";

/** A tiny in-memory stand-in for the Prisma calls changeTickets makes. */
function fakeClient(balance: number) {
  const state = { balance, ledger: [] as any[] };
  const client: any = {
    user: {
      update: vi.fn(async ({ data }: any) => {
        state.balance += data.ticketBalance.increment;
      }),
      updateMany: vi.fn(async ({ where, data }: any) => {
        if (state.balance < where.ticketBalance.gte) return { count: 0 };
        state.balance += data.ticketBalance.increment;
        return { count: 1 };
      }),
      findUniqueOrThrow: vi.fn(async () => ({ ticketBalance: state.balance })),
    },
    ticketTransaction: {
      create: vi.fn(async ({ data }: any) => state.ledger.push(data)),
      findFirst: vi.fn(),
    },
    storeItem: { findFirst: vi.fn() },
  };
  return { client, state };
}

describe("changeTickets", () => {
  it("updates the balance and records the change with the balance after it", async () => {
    const { client, state } = fakeClient(10);
    const change = await changeTickets(client, {
      userId: "kid", familyId: "fam", amount: 5, reason: "TASK_REWARD", refId: "a1",
    });
    expect(change).toEqual({ userId: "kid", familyId: "fam", balanceBefore: 10, balanceAfter: 15 });
    expect(state.ledger).toEqual([
      { familyId: "fam", userId: "kid", amount: 5, balanceAfter: 15, reason: "TASK_REWARD", refId: "a1" },
    ]);
  });

  it("refuses a spend the balance can't cover, without touching anything", async () => {
    const { client, state } = fakeClient(3);
    await expect(
      changeTickets(client, { userId: "kid", familyId: "fam", amount: -5, reason: "STORE_PURCHASE", requireFunds: true }),
    ).rejects.toEqual({ status: 400, error: "INSUFFICIENT_TICKETS" });
    expect(state.balance).toBe(3);
    expect(state.ledger).toHaveLength(0);
  });

  it("rejects zero and fractional amounts", async () => {
    const { client } = fakeClient(3);
    await expect(changeTickets(client, { userId: "k", familyId: "f", amount: 0, reason: "GIFT" })).rejects.toThrow();
    await expect(changeTickets(client, { userId: "k", familyId: "f", amount: 1.5, reason: "GIFT" })).rejects.toThrow();
  });
});

describe("goals", () => {
  beforeEach(() => vi.clearAllMocks());

  it("detects crossing the goal cost upward only", () => {
    expect(crossedGoal(90, 100, 100)).toBe(true);
    expect(crossedGoal(100, 110, 100)).toBe(false); // already there
    expect(crossedGoal(80, 95, 100)).toBe(false);
  });

  it("combines several changes into one before/after", () => {
    const combined = combineTicketChanges([
      { userId: "k", familyId: "f", balanceBefore: 90, balanceAfter: 95 },
      { userId: "k", familyId: "f", balanceBefore: 95, balanceAfter: 105 },
    ]);
    expect(combined).toMatchObject({ balanceBefore: 90, balanceAfter: 105 });
    expect(combineTicketChanges([])).toBeNull();
  });

  it("announces a reached goal to the family and the kid", async () => {
    prismaMock.user.findUnique.mockResolvedValue({
      id: "k", displayName: "Kid", goalStoreItem: { id: "item", title: "Headphones", cost: 100 },
    });
    await announceGoalIfReached({ userId: "k", familyId: "f", balanceBefore: 95, balanceAfter: 105 });
    expect(broadcastMock).toHaveBeenCalledWith("f", expect.objectContaining({ type: "GOAL_REACHED", userId: "k", storeItemId: "item" }));
    expect(pushMock).toHaveBeenCalledWith("k", expect.objectContaining({ type: "GOAL_REACHED", targetId: "item" }));
  });

  it("stays quiet when there is no goal, no crossing, or the balance went down", async () => {
    prismaMock.user.findUnique.mockResolvedValue({ id: "k", displayName: "Kid", goalStoreItem: null });
    await announceGoalIfReached({ userId: "k", familyId: "f", balanceBefore: 95, balanceAfter: 105 });
    await announceGoalIfReached({ userId: "k", familyId: "f", balanceBefore: 105, balanceAfter: 95 });
    await announceGoalIfReached(null);
    expect(broadcastMock).not.toHaveBeenCalled();
    expect(pushMock).not.toHaveBeenCalled();
  });
});

describe("storePurchaseRefundAmount", () => {
  it("refunds exactly what the ledger says was paid", async () => {
    const { client } = fakeClient(0);
    client.ticketTransaction.findFirst.mockResolvedValue({ amount: -40 });
    expect(await storePurchaseRefundAmount(client, { id: "p1", familyId: "f" }, "Headphones")).toBe(40);
    expect(client.storeItem.findFirst).not.toHaveBeenCalled();
  });

  it("falls back to the item's current cost for purchases made before the ledger", async () => {
    const { client } = fakeClient(0);
    client.ticketTransaction.findFirst.mockResolvedValue(null);
    client.storeItem.findFirst.mockResolvedValue({ cost: 25 });
    expect(await storePurchaseRefundAmount(client, { id: "p1", familyId: "f" }, "Headphones")).toBe(25);
  });
});
