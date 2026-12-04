import { beforeEach, describe, expect, it, vi } from "vitest";
import { BountyStatus, PrizeStatus, Role } from "@prisma/client";

const { prismaMock, txMock, assertFamilyMemberMock, changeTicketsMock, deleteMediaMock } = vi.hoisted(() => {
  const txMock = {
    user: { findMany: vi.fn(async () => []) },
    $queryRaw: vi.fn(),
    bountyAssignment: { update: vi.fn(async (a: any) => ({ id: "a1", ...a.data })), updateMany: vi.fn(), findUniqueOrThrow: vi.fn(), findUnique: vi.fn(), findMany: vi.fn(), deleteMany: vi.fn() },
    assignedPrize: { create: vi.fn() },
  };
  return {
    txMock,
    prismaMock: {
      bountyAssignment: { findUnique: vi.fn(), update: vi.fn(), updateMany: vi.fn(), deleteMany: vi.fn() },
      assignedPrize: { findUnique: vi.fn(), updateMany: vi.fn() },
      storeItem: { findUnique: vi.fn() },
      user: { findUnique: vi.fn() },
      family: { findUnique: vi.fn() },
      $transaction: vi.fn(async (cb: any) => cb(txMock)),
    },
    assertFamilyMemberMock: vi.fn(),
    changeTicketsMock: vi.fn(),
    deleteMediaMock: vi.fn(),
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
vi.mock("../src/services/mediaService.js", () => ({
  deleteMediaByUrl: deleteMediaMock,
  resolveImageInput: vi.fn(async (v: unknown) => v ?? null),
}));
vi.mock("../src/realtime/eventBus.js", () => ({ broadcastToFamily: vi.fn() }));
vi.mock("../src/services/ticketLedger.js", () => ({
  changeTickets: changeTicketsMock,
  announceGoalIfReached: vi.fn(),
  combineTicketChanges: vi.fn(() => null),
  storePurchaseRefundAmount: vi.fn(async () => 0),
}));

import { acceptAssignedBounty, completeAssignedBounty, denyAssignedBounty, verifyAssignedBounty } from "../src/controllers/bountyController.js";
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

describe("grabbing a first-come task", () => {
  function offered() {
    const a = assignment(BountyStatus.OFFERED);
    return { ...a, bounty: { ...a.bounty, isFCFS: true, deadlineHours: null, recurrenceEnabled: false }, recurrenceSeries: null };
  }

  it("locks the task template so simultaneous grabs queue up", async () => {
    prismaMock.bountyAssignment.findUnique.mockResolvedValue(offered());
    assertFamilyMemberMock.mockResolvedValue(kid);
    txMock.bountyAssignment.updateMany.mockResolvedValue({ count: 0 });
    txMock.bountyAssignment.findUnique.mockResolvedValue(null);
    await acceptAssignedBounty({ params: { id: "a1" }, userId: "kid" } as any, mockRes());
    expect(txMock.$queryRaw).toHaveBeenCalledTimes(1);
  });

  it("tells the slower kid someone else got it (409), not a server error", async () => {
    prismaMock.bountyAssignment.findUnique.mockResolvedValue(offered());
    assertFamilyMemberMock.mockResolvedValue(kid);
    // The winner's transaction already removed this offer.
    txMock.bountyAssignment.updateMany.mockResolvedValue({ count: 0 });
    txMock.bountyAssignment.findUnique.mockResolvedValue(null);
    const res = mockRes();
    await acceptAssignedBounty({ params: { id: "a1" }, userId: "kid" } as any, res);
    expect(res.status).toHaveBeenCalledWith(409);
    expect(res.json).toHaveBeenCalledWith({ error: "TASK_TAKEN" });
    expect(txMock.bountyAssignment.deleteMany).not.toHaveBeenCalled();
  });

  it("only removes the other kids' offers that are still on offer", async () => {
    prismaMock.bountyAssignment.findUnique.mockResolvedValue(offered());
    assertFamilyMemberMock.mockResolvedValue(kid);
    txMock.bountyAssignment.updateMany.mockResolvedValue({ count: 1 });
    txMock.bountyAssignment.findMany.mockResolvedValue([{ id: "a2", userId: "sib" }]);
    txMock.bountyAssignment.findUniqueOrThrow.mockResolvedValue({ id: "a1", status: BountyStatus.IN_PROGRESS });
    (prismaMock as any).user.findMany = vi.fn().mockResolvedValue([]);
    (txMock as any).user = { findMany: vi.fn().mockResolvedValue([]) };
    await acceptAssignedBounty({ params: { id: "a1" }, userId: "kid" } as any, mockRes());
    expect(txMock.bountyAssignment.deleteMany).toHaveBeenCalledWith({
      where: { id: { in: ["a2"] }, status: BountyStatus.OFFERED },
    });
  });
});

describe("photo of a sent-back attempt", () => {
  const redo = (photoUrl: string | null, previousPhotoUrl: string | null) => ({
    ...assignment(BountyStatus.DENIED), photoUrl, previousPhotoUrl,
    bounty: { ...assignment(BountyStatus.DENIED).bounty, requiresPhoto: true },
  });

  it("keeps the sent-back photo on a redo and drops an older one", async () => {
    assertFamilyMemberMock.mockResolvedValue(kid);
    prismaMock.bountyAssignment.findUnique.mockResolvedValue(redo("/media/second", "/media/first"));
    const res = mockRes();
    await completeAssignedBounty({ params: { id: "a1" }, body: { photoUrl: "/media/third" }, userId: "kid" } as any, res);
    expect(txMock.bountyAssignment.update.mock.calls[0][0].data).toMatchObject({ photoUrl: "/media/third", previousPhotoUrl: "/media/second" });
    expect(deleteMediaMock.mock.calls).toEqual([["/media/first"]]);
  });

  it("replaces the photo outright when nobody sent it back", async () => {
    assertFamilyMemberMock.mockResolvedValue(kid);
    prismaMock.bountyAssignment.findUnique.mockResolvedValue({ ...redo("/media/first", null), status: BountyStatus.IN_PROGRESS });
    await completeAssignedBounty({ params: { id: "a1" }, body: { photoUrl: "/media/second" }, userId: "kid" } as any, mockRes());
    expect(txMock.bountyAssignment.update.mock.calls[0][0].data).not.toHaveProperty("previousPhotoUrl");
    expect(deleteMediaMock.mock.calls).toEqual([["/media/first"]]);
  });
});
