import { beforeEach, describe, expect, it, vi } from "vitest";

const { prismaMock } = vi.hoisted(() => ({
  prismaMock: {
    user: {
      findUnique: vi.fn(),
      update: vi.fn(),
    },
    authDeviceToken: {
      count: vi.fn(),
      updateMany: vi.fn(),
      create: vi.fn(),
      findFirst: vi.fn(),
      update: vi.fn(),
    },
    $transaction: vi.fn(),
  },
}));

vi.mock("../src/lib/prisma.js", () => ({
  prisma: prismaMock,
}));

vi.mock("jsonwebtoken", () => ({
  default: {
    sign: vi.fn(() => "signed-token"),
  },
}));

import {
  createDeviceToken,
  getCurrentDeviceTokenStatus,
  getQuickLoginStatus,
  loginWithDeviceToken,
  markQuickLoginPromptSeen,
  revokeCurrentDeviceToken,
} from "../src/controllers/quickLoginController.js";

function req(params: Record<string, string> = {}, body: any = {}, userId?: string, headers: Record<string, string> = {}) {
  return {
    params,
    body,
    userId,
    headers,
  } as any;
}

function res() {
  const out: any = {};
  out.status = vi.fn().mockReturnValue(out);
  out.json = vi.fn().mockReturnValue(out);
  out.send = vi.fn().mockReturnValue(out);
  return out;
}

beforeEach(() => {
  vi.clearAllMocks();
  prismaMock.$transaction.mockImplementation(async (cb: any) => cb(prismaMock));
  prismaMock.user.findUnique.mockResolvedValue({
    id: "user-1",
    sessionVersion: 3,
    username: "kid",
    displayName: "Kid",
    quickLoginPromptSeenAt: null,
  });
});

describe("quickLoginController", () => {
  it("returns quick-login status with derived prompt field", async () => {
    prismaMock.authDeviceToken.count.mockResolvedValue(0);
    const response = res();

    await getQuickLoginStatus(req({}, {}, "user-1"), response);

    expect(response.json).toHaveBeenCalledWith({
      hasDeviceTokenMethod: false,
      setupPromptSeen: false,
      needsInitialSetupPrompt: true,
    });
  });

  it("marks quick-login prompt as seen", async () => {
    const response = res();
    await markQuickLoginPromptSeen(req({}, {}, "user-1"), response);
    expect(prismaMock.user.update).toHaveBeenCalled();
    expect(response.status).toHaveBeenCalledWith(204);
  });

  it("creates a device token for current device", async () => {
    const response = res();
    await createDeviceToken(req({}, { deviceKeyId: "dev-1" }, "user-1"), response);
    expect(prismaMock.authDeviceToken.updateMany).toHaveBeenCalled();
    expect(prismaMock.authDeviceToken.create).toHaveBeenCalled();
    expect(response.status).toHaveBeenCalledWith(201);
    expect(response.json).toHaveBeenCalledWith(
      expect.objectContaining({
        deviceKeyId: "dev-1",
        token: expect.any(String),
      })
    );
  });

  it("logs in with valid device token", async () => {
    prismaMock.authDeviceToken.findFirst.mockResolvedValue({
      id: "dt-1",
      user: { id: "user-1", sessionVersion: 3 },
    });
    const response = res();
    await loginWithDeviceToken(req({}, { token: "raw-token" }), response);
    expect(prismaMock.authDeviceToken.update).toHaveBeenCalled();
    expect(response.json).toHaveBeenCalledWith({ token: "signed-token" });
  });

  it("reports current-device token status", async () => {
    prismaMock.authDeviceToken.findFirst.mockResolvedValue({ id: "dt-1" });
    const response = res();
    await getCurrentDeviceTokenStatus(
      req({}, {}, "user-1", { "x-device-key-id": "dev-1" }),
      response
    );
    expect(response.json).toHaveBeenCalledWith({ hasActiveToken: true });
  });

  it("revokes current-device tokens", async () => {
    const response = res();
    await revokeCurrentDeviceToken(
      req({}, {}, "user-1", { "x-device-key-id": "dev-1" }),
      response
    );
    expect(prismaMock.authDeviceToken.updateMany).toHaveBeenCalled();
    expect(response.status).toHaveBeenCalledWith(204);
  });
});
