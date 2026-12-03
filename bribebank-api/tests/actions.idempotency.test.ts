import { beforeEach, describe, expect, it, vi } from "vitest";
import { BountyStatus, PrizeStatus, Role } from "@prisma/client";

const { prismaMock, txMock, assertFamilyMemberMock, changeTicketsMock } = vi.hoisted(() => {
  const txMock = {
    bountyAssignment: { updateMany: vi.fn(), findUniqueOrThrow: vi.fn() },
    assignedPrize: { create: vi.fn() },
  };
  return {
    txMock,
    prismaMock: {
      bountyAssignment: { findUnique: vi.fn(), updateMany: vi.fn(), deleteMany: vi.fn() },
      assignedPrize: { findUnique: vi.fn(), updateMany: vi.fn() },
      storeItem: { findUnique: vi.fn() },
      user: { findUnique: vi.fn() },
      family: { findUnique: vi.fn() },
      $transaction: vi.fn(async (cb: any) => cb(txMock)),
    },
    assertFamilyMemberMock: vi.fn(),
    changeTicketsMock: vi.fn(),
  };
});

vi.mock("../src/lib/prisma.js", () => ({ prisma: prismaMock }));
vi.mock("../src/lib/authHelpers.js", () => ({
  assertFamilyMember: assertFamilyMemberMock,
  assertParent: (user: { role: Role }) => {
    if (user.role !== Role.PARENT) throw { status: 403, error: "PARENT_ONLY" };
  },
  getRequestUser: vi.fn(),
}));
vi.mock("../src/services/historyService.js", () => ({ addHistoryEvent: vi.fn() }));
vi.mock("../src/services/notificationService.js", () => ({ addNotification: vi.fn() }));
vi.mock("../src/services/pushService.js", () => ({ sendPushToUser: vi.fn() }));
vi.mock("../src/realtime/eventBus.js", () => ({ broadcastToFamily: vi.fn() }));
vi.mock("../src/services/ticketLedger.js", () => ({
  changeTickets: changeTicketsMock,
  announceGoalIfReached: vi.fn(),
  combineTicketChanges: vi.fn(() => null),
  storePurchaseRefundAmount: vi.fn(async () => 0),
}));

import { denyAssignedBounty, verifyAssignedBounty } from "../src/controllers/bountyController.js";
import { approveAssignedPrize } from "../src/controllers/rewardController.js";
import { purchaseStoreItem } from "../src/controllers/storeController.js";
import { spinWheel } from "../src/controllers/wheelController.js";

function mockRes() {
  const res: any = {};
  res.status = vi.fn().mockReturnValue(res);
  res.json = vi.fn().mockReturnValue(res);
  return res;
}

const parent = { id: "dad", familyId: "fam", role: Role.PARENT, displayName: "Dad" };
const kid = { id: "kid", familyId: "fam", role: Role.CHILD, displayName: "Kiddo" };

function assignment(status: BountyStatus) {
  return {
    id: "a1", familyId: "fam", userId: "kid", bountyId: "b1", status, completedAt: new Date(),
    recurrenceSeriesId: null, streakCountAtClose: null, streakGenerationAtClose: null,
    bounty: { id: "b1", title: "Dishes", emoji: "🍽️", rewardType: "TICKETS", rewardValue: "10", streakEnabled: false, streakMilestones: [] },
    user: kid,
    recurrenceSeries: null,
  };
}

beforeEach(() => {
  vi.clearAllMocks();
  assertFamilyMemberMock.mockResolvedValue(parent);
});

describe("approving a task", () => {
  it("pays once; a second approval is a no-op that says so", async () => {
    prismaMock.bountyAssignment.findUnique.mockResolvedValue(assignment(BountyStatus.VERIFIED));
    const res = mockRes();
    await verifyAssignedBounty({ params: { id: "a1" }, userId: "dad" } as any, res);
    expect(res.status).not.toHaveBeenCalled();
    expect(res.json.mock.calls[0][0]).toMatchObject({ alreadyVerified: true, assignment: { id: "a1" } });
    expect(res.json.mock.calls[0][0].assignment).not.toHaveProperty("bounty");
    expect(changeTicketsMock).not.toHaveBeenCalled();
  });

  it("loses a race cleanly: no tickets when another request verified first", async () => {
    prismaMock.bountyAssignment.findUnique
      .mockResolvedValueOnce(assignment(BountyStatus.COMPLETED))
      .mockResolvedValueOnce({ id: "a1", status: BountyStatus.VERIFIED });
    txMock.bountyAssignment.updateMany.mockResolvedValue({ count: 0 });
    const res = mockRes();
    await verifyAssignedBounty({ params: { id: "a1" }, userId: "dad" } as any, res);
    expect(changeTicketsMock).not.toHaveBeenCalled();
    expect(res.json.mock.calls[0][0]).toMatchObject({ alreadyVerified: true });
  });

  it("pays through the ledger when it wins", async () => {
    prismaMock.bountyAssignment.findUnique.mockResolvedValue(assignment(BountyStatus.COMPLETED));
    txMock.bountyAssignment.updateMany.mockResolvedValue({ count: 1 });
    txMock.bountyAssignment.findUniqueOrThrow.mockResolvedValue({ id: "a1", status: BountyStatus.VERIFIED });
    changeTicketsMock.mockResolvedValue({ userId: "kid", familyId: "fam", balanceBefore: 0, balanceAfter: 10 });
    const res = mockRes();
    await verifyAssignedBounty({ params: { id: "a1" }, userId: "dad" } as any, res);
    expect(changeTicketsMock).toHaveBeenCalledWith(txMock, expect.objectContaining({ amount: 10, reason: "TASK_REWARD", refId: "a1" }));
    expect(res.json.mock.calls[0][0]).toMatchObject({ ticketsAwarded: 10, assignment: { status: "VERIFIED" } });
  });

  it("reports PARENT_ONLY instead of a 500 when a kid tries", async () => {
    prismaMock.bountyAssignment.findUnique.mockResolvedValue(assignment(BountyStatus.COMPLETED));
    assertFamilyMemberMock.mockResolvedValue(kid);
    const res = mockRes();
    await verifyAssignedBounty({ params: { id: "a1" }, userId: "kid" } as any, res);
    expect(res.status).toHaveBeenCalledWith(403);
  });
});

describe("sending a task back", () => {
  it("is a no-op the second time", async () => {
    prismaMock.bountyAssignment.findUnique.mockResolvedValue(assignment(BountyStatus.DENIED));
    const res = mockRes();
    await denyAssignedBounty({ params: { id: "a1" }, userId: "dad", body: { denialReason: "LOW_EFFORT" } } as any, res);
    expect(res.json.mock.calls[0][0]).toMatchObject({ alreadyDenied: true });
    expect(prismaMock.bountyAssignment.updateMany).not.toHaveBeenCalled();
  });
});

describe("approving a reward", () => {
  it("is a no-op the second time", async () => {
    prismaMock.assignedPrize.findUnique.mockResolvedValue({ id: "p1", familyId: "fam", userId: "kid", status: PrizeStatus.REDEEMED });
    const res = mockRes();
    await approveAssignedPrize({ params: { id: "p1" }, userId: "dad" } as any, res);
    expect(res.json.mock.calls[0][0]).toMatchObject({ id: "p1", alreadyApproved: true });
    expect(prismaMock.assignedPrize.updateMany).not.toHaveBeenCalled();
  });
});

describe("spending someone else's tickets", () => {
  it("a kid can't buy from the store on a sibling's balance", async () => {
    assertFamilyMemberMock.mockResolvedValue(kid);
    prismaMock.storeItem.findUnique.mockResolvedValue({ id: "i1", familyId: "fam", cost: 5, title: "Gum" });
    prismaMock.user.findUnique.mockResolvedValue({ id: "sib", familyId: "fam", displayName: "Sib", ticketBalance: 50 });
    const res = mockRes();
    await purchaseStoreItem({ params: { id: "i1" }, body: { userId: "sib" }, userId: "kid" } as any, res);
    expect(res.status).toHaveBeenCalledWith(403);
    expect(prismaMock.$transaction).not.toHaveBeenCalled();
  });

  it("a kid can't spin the wheel on a sibling's balance", async () => {
    assertFamilyMemberMock.mockResolvedValue(kid);
    const res = mockRes();
    await spinWheel({ params: { familyId: "fam" }, body: { userId: "sib" }, userId: "kid" } as any, res);
    expect(res.status).toHaveBeenCalledWith(403);
    expect(changeTicketsMock).not.toHaveBeenCalled();
  });
});
