import { beforeEach, describe, expect, it, vi } from "vitest";

const { prismaMock, configMock } = vi.hoisted(() => {
  const prismaMock: any = {
    user: { findUnique: vi.fn(), create: vi.fn() },
    family: { findFirst: vi.fn(), create: vi.fn(), update: vi.fn() },
    reward: { createMany: vi.fn() },
    bounty: { createMany: vi.fn() },
    wheelSegment: { create: vi.fn() },
    serverInvite: { findFirst: vi.fn(), create: vi.fn(), deleteMany: vi.fn(), updateMany: vi.fn() },
  };
  prismaMock.$transaction = vi.fn(async (work: any) => work(prismaMock));
  return { prismaMock, configMock: { serverOwnerUsername: "", inviteOnly: false, jwtSecret: "test" } };
});

vi.mock("../src/lib/prisma.js", () => ({ prisma: prismaMock }));
vi.mock("../src/config.js", () => ({ config: configMock }));

import { registerParent } from "../src/controllers/authController.js";
import { assertServerOwner, renewInvite, serverOwnerId, useInvite } from "../src/services/serverInvites.js";

const mockRes = () => {
  const res: any = {};
  res.status = vi.fn().mockReturnValue(res);
  res.json = vi.fn().mockReturnValue(res);
  return res;
};

beforeEach(() => {
  vi.clearAllMocks();
  configMock.serverOwnerUsername = "";
  configMock.inviteOnly = false;
});

describe("who runs the server", () => {
  it("is the oldest family's owner by default", async () => {
    prismaMock.family.findFirst.mockResolvedValue({ ownerId: "u1" });
    expect(await serverOwnerId()).toBe("u1");
    expect(prismaMock.family.findFirst.mock.calls[0][0].orderBy).toEqual({ createdAt: "asc" });
    await expect(assertServerOwner("u1")).resolves.toBeUndefined();
    await expect(assertServerOwner("u2")).rejects.toEqual({ status: 403, error: "SERVER_OWNER_ONLY" });
    await expect(assertServerOwner(undefined)).rejects.toMatchObject({ status: 401 });
  });

  it("is the named parent when one is set, and never falls back to someone else", async () => {
    configMock.serverOwnerUsername = "michel";
    prismaMock.user.findUnique.mockResolvedValueOnce({ id: "m", role: "PARENT" });
    expect(await serverOwnerId()).toBe("m");
    prismaMock.user.findUnique.mockResolvedValueOnce({ id: "kid", role: "CHILD" });
    expect(await serverOwnerId()).toBeNull();
    prismaMock.user.findUnique.mockResolvedValueOnce(null);
    expect(await serverOwnerId()).toBeNull();
    expect(prismaMock.family.findFirst).not.toHaveBeenCalled();
  });

  it("is nobody on an empty server", async () => {
    prismaMock.family.findFirst.mockResolvedValue(null);
    await expect(assertServerOwner("u1")).rejects.toMatchObject({ status: 403 });
  });
});

describe("invites", () => {
  it("replaces the old invite with an eight-character one for 30 days", async () => {
    prismaMock.serverInvite.create.mockImplementation(async ({ data }: any) => data);
    const invite: any = await renewInvite();
    expect(invite.code).toMatch(/^[A-HJKMNP-Z2-9]{8}$/);
    expect(Math.round((invite.expiresAt.getTime() - Date.now()) / 86_400_000)).toBe(30);
    expect(prismaMock.serverInvite.deleteMany).toHaveBeenCalledOnce();
  });

  it("counts a working invite, however it's typed", async () => {
    prismaMock.serverInvite.updateMany.mockResolvedValue({ count: 1 });
    await useInvite(prismaMock, " k7mx2qab ");
    const call = prismaMock.serverInvite.updateMany.mock.calls[0][0];
    expect(call.where.code).toBe("K7MX2QAB");
    expect(call.where.expiresAt.gt).toBeInstanceOf(Date);
    expect(call.data).toEqual({ uses: { increment: 1 } });
  });

  it("turns away a wrong or expired one, and anything that isn't text", async () => {
    prismaMock.serverInvite.updateMany.mockResolvedValue({ count: 0 });
    await expect(useInvite(prismaMock, "NOPENOPE")).rejects.toEqual({ status: 400, error: "INVALID_INVITE" });
    await expect(useInvite(prismaMock, { gt: "" })).rejects.toEqual({ status: 400, error: "INVALID_INVITE" });
  });

  it("is only required on an invite-only server", async () => {
    await expect(useInvite(prismaMock, undefined)).resolves.toBeUndefined();
    configMock.inviteOnly = true;
    await expect(useInvite(prismaMock, undefined)).rejects.toEqual({ status: 403, error: "INVITE_REQUIRED" });
    await expect(useInvite(prismaMock, "")).rejects.toEqual({ status: 403, error: "INVITE_REQUIRED" });
  });
});

describe("signing up", () => {
  const body = { username: "Mom", password: "long-enough", displayName: "Mom", familyName: "Smiths" };

  it("makes nothing when the invite is bad", async () => {
    prismaMock.serverInvite.updateMany.mockResolvedValue({ count: 0 });
    const res = mockRes();
    await registerParent({ body: { ...body, inviteCode: "NOPENOPE" } } as any, res);
    expect(res.status).toHaveBeenCalledWith(400);
    expect(res.json).toHaveBeenCalledWith({ error: "INVALID_INVITE" });
    expect(prismaMock.family.create).not.toHaveBeenCalled();
  });

  it("never writes the password to the log", async () => {
    const log = vi.spyOn(console, "log").mockImplementation(() => {});
    prismaMock.family.create.mockResolvedValue({ id: "f" });
    prismaMock.user.create.mockResolvedValue({ id: "u", sessionVersion: 0 });
    const res = mockRes();
    await registerParent({ body } as any, res);
    expect(res.json.mock.calls[0][0].token).toBeTruthy();
    expect(JSON.stringify(log.mock.calls)).not.toContain("long-enough");
    log.mockRestore();
  });
});
