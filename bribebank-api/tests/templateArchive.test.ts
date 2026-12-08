import { beforeEach, describe, expect, it, vi } from "vitest";
import { Role } from "@prisma/client";

const { prismaMock, assertFamilyMemberMock, broadcastMock } = vi.hoisted(() => ({
  prismaMock: {
    reward: { findUnique: vi.fn(), update: vi.fn(), findMany: vi.fn() },
    bounty: { findUnique: vi.fn(), update: vi.fn(), findMany: vi.fn() },
  },
  assertFamilyMemberMock: vi.fn(),
  broadcastMock: vi.fn(),
}));

vi.mock("../src/lib/prisma.js", () => ({ prisma: prismaMock }));
vi.mock("../src/lib/authHelpers.js", () => ({
  assertFamilyMember: assertFamilyMemberMock,
  assertParent: (user: { role: Role }) => {
    if (user.role !== Role.PARENT) throw { status: 403, error: "PARENT_ONLY" };
  },
  getRequestUser: vi.fn(),
}));
vi.mock("../src/realtime/eventBus.js", () => ({ broadcastToFamily: broadcastMock }));

import { archiveBounty, archiveFilter, archiveReward, restoreReward } from "../src/controllers/templateArchiveController.js";

const res = () => {
  const r: any = {};
  r.status = vi.fn(() => r);
  r.json = vi.fn(() => r);
  r.send = vi.fn(() => r);
  return r;
};

describe("template archive", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    assertFamilyMemberMock.mockResolvedValue({ id: "p1", role: Role.PARENT });
    prismaMock.reward.findUnique.mockResolvedValue({ id: "r1", familyId: "f1" });
    prismaMock.bounty.findUnique.mockResolvedValue({ id: "b1", familyId: "f1" });
    prismaMock.reward.update.mockImplementation(async ({ data }: any) => ({ id: "r1", ...data }));
    prismaMock.bounty.update.mockImplementation(async ({ data }: any) => ({ id: "b1", ...data }));
  });

  it("archives a reward and tells the family", async () => {
    const r = res();
    await archiveReward({ params: { id: "r1" } } as any, r);
    const data = prismaMock.reward.update.mock.calls[0][0].data;
    expect(data.archivedAt).toBeInstanceOf(Date);
    expect(broadcastMock).toHaveBeenCalledWith("f1", expect.objectContaining({ target: "REWARD_TEMPLATE", action: "UPDATED" }));
    expect(r.status).not.toHaveBeenCalled();
  });

  it("restores by clearing archivedAt", async () => {
    await restoreReward({ params: { id: "r1" } } as any, res());
    expect(prismaMock.reward.update.mock.calls[0][0].data).toEqual({ archivedAt: null });
  });

  it("archives a task without touching its assignments", async () => {
    await archiveBounty({ params: { id: "b1" } } as any, res());
    expect(prismaMock.bounty.update).toHaveBeenCalledTimes(1);
    expect(prismaMock.bounty.update.mock.calls[0][0].where).toEqual({ id: "b1" });
  });

  it("is for parents only", async () => {
    assertFamilyMemberMock.mockResolvedValue({ id: "k1", role: Role.CHILD });
    const r = res();
    await archiveReward({ params: { id: "r1" } } as any, r);
    expect(r.status).toHaveBeenCalledWith(403);
    expect(prismaMock.reward.update).not.toHaveBeenCalled();
  });

  it("404s for an unknown template", async () => {
    prismaMock.reward.findUnique.mockResolvedValue(null);
    const r = res();
    await archiveReward({ params: { id: "nope" } } as any, r);
    expect(r.status).toHaveBeenCalledWith(404);
  });

  it("lists hide archived ones unless asked for them", () => {
    expect(archiveFilter({ query: {} } as any)).toEqual({ archivedAt: null });
    expect(archiveFilter({ query: { archived: "true" } } as any)).toEqual({ archivedAt: { not: null } });
  });
});
