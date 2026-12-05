import { beforeEach, describe, expect, it, vi } from "vitest";
import { BountyStatus, DenialReason, Role } from "@prisma/client";

const { prismaMock, txMock, assertFamilyMemberMock, deleteMediaMock, broadcastMock } = vi.hoisted(() => {
  const txMock = {
    bountyAssignment: { updateMany: vi.fn(), findUnique: vi.fn() },
    historyEvent: { findFirst: vi.fn(), delete: vi.fn() },
  };
  return {
    txMock,
    prismaMock: {
      bountyAssignment: { findUnique: vi.fn() },
      historyEvent: { findFirst: vi.fn() },
      $transaction: vi.fn(async (cb: any) => cb(txMock)),
    },
    assertFamilyMemberMock: vi.fn(),
    deleteMediaMock: vi.fn(),
    broadcastMock: vi.fn(),
  };
});

vi.mock("../src/lib/prisma.js", () => ({ prisma: prismaMock }));
vi.mock("../src/lib/authHelpers.js", () => ({
  assertFamilyMember: assertFamilyMemberMock,
  assertParent: vi.fn(),
  getRequestUser: vi.fn(),
}));
vi.mock("../src/services/mediaService.js", () => ({ deleteMediaByUrl: deleteMediaMock, resolveImageInput: vi.fn() }));
vi.mock("../src/realtime/eventBus.js", () => ({ broadcastToFamily: broadcastMock }));
vi.mock("../src/services/pushService.js", () => ({ sendPushToUser: vi.fn() }));
vi.mock("../src/services/historyService.js", () => ({ addHistoryEvent: vi.fn() }));
vi.mock("../src/services/notificationService.js", () => ({ addNotification: vi.fn() }));

import { unsubmitAssignedBounty, unsubmitData } from "../src/controllers/bountyController.js";

function mockRes() {
  const res: any = {};
  res.status = vi.fn().mockReturnValue(res);
  res.json = vi.fn().mockReturnValue(res);
  return res;
}

const kid = { id: "kid-1", familyId: "fam-1", role: Role.CHILD };
const sent = {
  id: "a-1",
  familyId: "fam-1",
  userId: "kid-1",
  status: BountyStatus.COMPLETED,
  photoUrl: "/media/new",
  previousPhotoUrl: null,
  bounty: { id: "b-1", title: "Dishes" },
  user: { id: "kid-1" },
};

beforeEach(() => {
  vi.clearAllMocks();
  assertFamilyMemberMock.mockResolvedValue(kid);
  prismaMock.bountyAssignment.findUnique.mockResolvedValue(sent);
  prismaMock.historyEvent.findFirst.mockResolvedValue(null);
  txMock.historyEvent.findFirst.mockResolvedValue({ id: "h-sent" });
});

describe("taking back a sent task", () => {
  it("goes back to the list, drops the 'sent' entry and the photo, and tells the parents", async () => {
    txMock.bountyAssignment.updateMany.mockResolvedValue({ count: 1 });
    txMock.bountyAssignment.findUnique.mockResolvedValue({ ...sent, status: BountyStatus.IN_PROGRESS, photoUrl: null });
    const res = mockRes();

    await unsubmitAssignedBounty({ params: { id: "a-1" }, userId: "kid-1" } as any, res);

    expect(txMock.bountyAssignment.updateMany).toHaveBeenCalledWith({
      where: { id: "a-1", status: BountyStatus.COMPLETED },
      data: { status: BountyStatus.IN_PROGRESS, completedAt: null, photoUrl: null, previousPhotoUrl: null },
    });
    expect(txMock.historyEvent.delete).toHaveBeenCalledWith({ where: { id: "h-sent" } });
    expect(deleteMediaMock).toHaveBeenCalledWith("/media/new");
    expect(broadcastMock).toHaveBeenCalledWith("fam-1", expect.objectContaining({ subtype: "TASK_UNSUBMITTED" }));
    expect(res.json).toHaveBeenCalledWith(expect.objectContaining({ status: BountyStatus.IN_PROGRESS }));
  });

  it("is too late once a parent got there first, with nothing changed", async () => {
    // The parent's approval lands between the read and the flip.
    txMock.bountyAssignment.updateMany.mockResolvedValue({ count: 0 });
    prismaMock.bountyAssignment.findUnique
      .mockResolvedValueOnce(sent)
      .mockResolvedValueOnce({ status: BountyStatus.VERIFIED });
    const res = mockRes();

    await unsubmitAssignedBounty({ params: { id: "a-1" }, userId: "kid-1" } as any, res);

    expect(res.status).toHaveBeenCalledWith(409);
    expect(res.json).toHaveBeenCalledWith({ error: "ALREADY_CHECKED", status: BountyStatus.VERIFIED });
    expect(txMock.historyEvent.delete).not.toHaveBeenCalled();
    expect(deleteMediaMock).not.toHaveBeenCalled();
    expect(broadcastMock).not.toHaveBeenCalled();
  });

  it("is too late when it was already checked before the kid asked", async () => {
    prismaMock.bountyAssignment.findUnique.mockResolvedValue({ ...sent, status: BountyStatus.DENIED });
    const res = mockRes();
    await unsubmitAssignedBounty({ params: { id: "a-1" }, userId: "kid-1" } as any, res);
    expect(res.status).toHaveBeenCalledWith(409);
    expect(txMock.bountyAssignment.updateMany).not.toHaveBeenCalled();
  });

  it("only the kid who sent it can take it back", async () => {
    assertFamilyMemberMock.mockResolvedValue({ id: "kid-2", familyId: "fam-1", role: Role.CHILD });
    const res = mockRes();
    await unsubmitAssignedBounty({ params: { id: "a-1" }, userId: "kid-2" } as any, res);
    expect(res.status).toHaveBeenCalledWith(403);
    expect(txMock.bountyAssignment.updateMany).not.toHaveBeenCalled();
  });
});

describe("what a taken-back redo returns to", () => {
  it("the parent's reason and note and the photo they sent back", () => {
    const at = new Date("2026-12-04T10:00:00Z");
    const data = unsubmitData(
      { previousPhotoUrl: "/media/old" },
      { createdAt: at, metadata: JSON.stringify({ bountyAssignmentId: "a-1", denialReason: "LOW_EFFORT", denialNotes: "Rinse them" }) },
    );
    expect(data).toEqual({
      status: BountyStatus.DENIED,
      completedAt: null,
      denialReason: DenialReason.LOW_EFFORT,
      denialNotes: "Rinse them",
      deniedAt: at,
      photoUrl: "/media/old",
      previousPhotoUrl: null,
    });
  });
  it("an older send-back with no stored reason still comes back as a redo", () => {
    const data = unsubmitData({ previousPhotoUrl: null }, { createdAt: new Date(), metadata: "not json" });
    expect(data.status).toBe(BountyStatus.DENIED);
    expect(data.denialReason).toBe(DenialReason.NOT_COMPLETED_ADEQUATELY);
  });
});
