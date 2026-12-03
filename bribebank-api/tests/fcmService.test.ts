import { afterAll, beforeEach, describe, expect, it, vi } from "vitest";
import { generateKeyPairSync } from "crypto";
import { mkdtempSync, rmSync, writeFileSync } from "fs";
import { tmpdir } from "os";
import path from "path";
import jwt from "jsonwebtoken";

const { prismaMock, configMock } = vi.hoisted(() => ({
  prismaMock: { fcmToken: { findMany: vi.fn(), delete: vi.fn() } },
  configMock: { fcmServiceAccountFile: "" },
}));

vi.mock("../src/lib/prisma.js", () => ({ prisma: prismaMock }));
vi.mock("../src/config.js", () => ({ config: configMock }));

import { isDeadTokenError, resetFcmForTests, sendFcmToUser, toFcmData } from "../src/services/fcmService.js";

// A throwaway service account, generated per run (nothing secret is committed).
const dir = mkdtempSync(path.join(tmpdir(), "fcm-test-"));
const { privateKey, publicKey } = generateKeyPairSync("rsa", { modulusLength: 2048 });
const accountFile = path.join(dir, "sa.json");
writeFileSync(
  accountFile,
  JSON.stringify({
    project_id: "demo-project",
    client_email: "push@demo-project.iam.gserviceaccount.com",
    private_key: privateKey.export({ type: "pkcs8", format: "pem" }).toString(),
  }),
);
afterAll(() => rmSync(dir, { recursive: true, force: true }));

function jsonResponse(status: number, body: unknown) {
  return { ok: status >= 200 && status < 300, status, json: async () => body } as Response;
}

describe("fcm helpers", () => {
  it("stringifies data and drops empty values", () => {
    expect(toFcmData({ type: "X", n: 3, empty: "", none: null, missing: undefined })).toEqual({ type: "X", n: "3" });
  });

  it("forgets a token only when FCM says it is unregistered", () => {
    expect(isDeadTokenError(404, null)).toBe(true);
    expect(isDeadTokenError(400, { error: { details: [{ errorCode: "UNREGISTERED" }] } })).toBe(true);
    expect(isDeadTokenError(400, { error: { status: "INVALID_ARGUMENT", details: [{ errorCode: "INVALID_ARGUMENT" }] } })).toBe(false);
    expect(isDeadTokenError(503, null)).toBe(false);
  });
});

describe("sendFcmToUser", () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    vi.clearAllMocks();
    resetFcmForTests();
    vi.stubGlobal("fetch", fetchMock);
  });

  it("does nothing when FCM isn't configured", async () => {
    configMock.fcmServiceAccountFile = "";
    await sendFcmToUser("u1", { type: "X" });
    expect(prismaMock.fcmToken.findMany).not.toHaveBeenCalled();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("signs a token request, sends a data message to each device and drops dead tokens", async () => {
    configMock.fcmServiceAccountFile = accountFile;
    prismaMock.fcmToken.findMany.mockResolvedValue([
      { id: "t1", token: "device-token-one" },
      { id: "t2", token: "device-token-two" },
    ]);
    fetchMock.mockImplementation(async (url: string, init: any) => {
      if (url.includes("oauth2")) return jsonResponse(200, { access_token: "access-1", expires_in: 3600 });
      const { message } = JSON.parse(init.body);
      return message.token === "device-token-two"
        ? jsonResponse(404, { error: { status: "NOT_FOUND", details: [{ errorCode: "UNREGISTERED" }] } })
        : jsonResponse(200, { name: "ok" });
    });

    await sendFcmToUser("u1", { type: "TASK_COMPLETED", targetId: "a1", actions: "APPROVE,SEND_BACK" });

    const [tokenUrl, tokenInit] = fetchMock.mock.calls[0];
    expect(tokenUrl).toBe("https://oauth2.googleapis.com/token");
    const assertion = new URLSearchParams(tokenInit.body).get("assertion")!;
    const claims = jwt.verify(assertion, publicKey.export({ type: "spki", format: "pem" }).toString()) as any;
    expect(claims).toMatchObject({ iss: "push@demo-project.iam.gserviceaccount.com", scope: expect.stringContaining("firebase.messaging") });

    const sends = fetchMock.mock.calls.filter(([url]) => String(url).includes("fcm.googleapis.com"));
    expect(sends).toHaveLength(2);
    expect(sends[0][0]).toBe("https://fcm.googleapis.com/v1/projects/demo-project/messages:send");
    expect(sends[0][1].headers.Authorization).toBe("Bearer access-1");
    expect(JSON.parse(sends[0][1].body).message).toMatchObject({
      data: { type: "TASK_COMPLETED", targetId: "a1", actions: "APPROVE,SEND_BACK" },
      android: { priority: "HIGH" },
    });
    expect(prismaMock.fcmToken.delete).toHaveBeenCalledWith({ where: { id: "t2" } });
    expect(prismaMock.fcmToken.delete).toHaveBeenCalledTimes(1);
  });

  it("reuses the access token until it is about to expire", async () => {
    configMock.fcmServiceAccountFile = accountFile;
    prismaMock.fcmToken.findMany.mockResolvedValue([{ id: "t1", token: "device-token-one" }]);
    fetchMock.mockImplementation(async (url: string) =>
      url.includes("oauth2") ? jsonResponse(200, { access_token: "a", expires_in: 3600 }) : jsonResponse(200, {}),
    );
    await sendFcmToUser("u1", { type: "X" });
    await sendFcmToUser("u1", { type: "X" });
    expect(fetchMock.mock.calls.filter(([url]) => String(url).includes("oauth2"))).toHaveLength(1);
  });
});
