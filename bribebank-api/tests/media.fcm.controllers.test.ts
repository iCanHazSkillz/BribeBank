import { beforeEach, describe, expect, it, vi } from "vitest";
import { Role } from "@prisma/client";

const { prismaMock, getRequestUserMock, assertFamilyMemberMock, storeImageMock } = vi.hoisted(() => ({
  prismaMock: {
    mediaFile: { findUnique: vi.fn() },
    fcmToken: { upsert: vi.fn(), deleteMany: vi.fn() },
  },
  getRequestUserMock: vi.fn(),
  assertFamilyMemberMock: vi.fn(),
  storeImageMock: vi.fn(),
}));

vi.mock("../src/lib/prisma.js", () => ({ prisma: prismaMock }));
vi.mock("../src/lib/authHelpers.js", () => ({
  getRequestUser: getRequestUserMock,
  assertFamilyMember: assertFamilyMemberMock,
}));
vi.mock("../src/services/mediaService.js", async (importOriginal) => ({
  ...(await importOriginal<any>()),
  storeImage: storeImageMock,
}));

import { getMedia, uploadMedia } from "../src/controllers/mediaController.js";
import { registerFcmToken, unregisterFcmToken } from "../src/controllers/pushController.js";

function mockRes() {
  const res: any = {};
  res.status = vi.fn().mockReturnValue(res);
  res.json = vi.fn().mockReturnValue(res);
  res.send = vi.fn().mockReturnValue(res);
  res.setHeader = vi.fn();
  res.sendFile = vi.fn();
  return res;
}

const kid = { id: "kid", familyId: "fam", role: Role.CHILD };
const ID = "0123456789abcdef0123456789abcdef";

beforeEach(() => vi.clearAllMocks());

describe("POST /media", () => {
  it("stores the upload and returns where to find it", async () => {
    getRequestUserMock.mockResolvedValue(kid);
    storeImageMock.mockResolvedValue({ id: ID, width: 10, height: 20, bytes: 300 });
    const res = mockRes();
    await uploadMedia({ query: { kind: "TASK_PHOTO" }, body: Buffer.from([1, 2, 3]), userId: "kid" } as any, res);
    expect(storeImageMock).toHaveBeenCalledWith(expect.objectContaining({ familyId: "fam", uploaderId: "kid", kind: "TASK_PHOTO" }));
    expect(res.status).toHaveBeenCalledWith(201);
    expect(res.json.mock.calls[0][0]).toMatchObject({ url: `/media/${ID}`, thumbUrl: `/media/${ID}?size=thumb` });
  });

  it("validates kind and body, and keeps store images to parents", async () => {
    getRequestUserMock.mockResolvedValue(kid);
    for (const req of [
      { query: { kind: "SELFIE" }, body: Buffer.from([1]) },
      { query: { kind: "AVATAR" }, body: {} },
    ]) {
      const res = mockRes();
      await uploadMedia(req as any, res);
      expect(res.status).toHaveBeenCalledWith(400);
    }
    const res = mockRes();
    await uploadMedia({ query: { kind: "STORE_ITEM" }, body: Buffer.from([1]) } as any, res);
    expect(res.status).toHaveBeenCalledWith(403);
    expect(storeImageMock).not.toHaveBeenCalled();
  });
});

describe("GET /media/:id", () => {
  it("serves the thumbnail to family members with a private, immutable cache", async () => {
    prismaMock.mediaFile.findUnique.mockResolvedValue({ familyId: "fam", mimeType: "image/jpeg" });
    assertFamilyMemberMock.mockResolvedValue(kid);
    const res = mockRes();
    await getMedia({ params: { id: ID }, query: { size: "thumb" } } as any, res);
    expect(res.setHeader).toHaveBeenCalledWith("Cache-Control", "private, max-age=31536000, immutable");
    expect(res.sendFile.mock.calls[0][0]).toMatch(new RegExp(`fam[\\\\/]${ID}_thumb\\.jpg$`));
  });

  it("refuses other families and malformed ids", async () => {
    prismaMock.mediaFile.findUnique.mockResolvedValue({ familyId: "fam", mimeType: "image/jpeg" });
    assertFamilyMemberMock.mockRejectedValue({ status: 403, error: "FORBIDDEN" });
    const res = mockRes();
    await getMedia({ params: { id: ID }, query: {} } as any, res);
    expect(res.status).toHaveBeenCalledWith(403);
    expect(res.sendFile).not.toHaveBeenCalled();

    const bad = mockRes();
    await getMedia({ params: { id: "../../secrets" }, query: {} } as any, bad);
    expect(bad.status).toHaveBeenCalledWith(404);
  });
});

describe("FCM token registration", () => {
  const token = "fcm-registration-token-abcdefghijklmnop";

  it("registers (or moves) a token to the signed-in user", async () => {
    prismaMock.fcmToken.upsert.mockResolvedValue({ id: "t1" });
    const res = mockRes();
    await registerFcmToken({ userId: "kid", body: { token, deviceName: "Galaxy S25" } } as any, res);
    expect(prismaMock.fcmToken.upsert).toHaveBeenCalledWith(expect.objectContaining({
      where: { token },
      update: expect.objectContaining({ userId: "kid", deviceName: "Galaxy S25" }),
    }));
    expect(res.json.mock.calls[0][0]).toEqual({ id: "t1" });
  });

  it("rejects junk tokens", async () => {
    const res = mockRes();
    await registerFcmToken({ userId: "kid", body: { token: "short" } } as any, res);
    expect(res.status).toHaveBeenCalledWith(400);
  });

  it("unregisters only the caller's own token", async () => {
    const res = mockRes();
    await unregisterFcmToken({ userId: "kid", body: { token } } as any, res);
    expect(prismaMock.fcmToken.deleteMany).toHaveBeenCalledWith({ where: { userId: "kid", token } });
    expect(res.status).toHaveBeenCalledWith(204);
  });
});
