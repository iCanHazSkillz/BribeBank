import type { AddressInfo } from "node:net";
import type { Server } from "node:http";
import express from "express";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const { prismaMock, compareMock } = vi.hoisted(() => ({
  prismaMock: { user: { findUnique: vi.fn() } },
  compareMock: vi.fn(),
}));

vi.mock("../src/lib/prisma.js", () => ({ prisma: prismaMock }));
vi.mock("jsonwebtoken", () => ({ default: { sign: vi.fn(() => "signed-token") } }));
vi.mock("bcryptjs", () => ({ default: { compare: compareMock, hash: vi.fn() } }));

import { AttemptLimiter } from "../src/lib/attemptLimiter.js";
import { clientAddress, trustNearestProxy } from "../src/lib/clientAddress.js";

const RIGHT = "right";
const WRONG = "wrong";
const HOME = "203.0.113.5";

let server: Server;
let url: string;

/** A login through the reverse proxy (the test's loopback address), as nginx forwards it. */
function login(username: string, password: string, forwardedFor = HOME) {
  return fetch(`${url}/login`, {
    method: "POST",
    headers: { "Content-Type": "application/json", "X-Forwarded-For": forwardedFor },
    body: JSON.stringify({ username, password }),
  });
}

async function statuses(count: number, attempt: (i: number) => Promise<Response>) {
  const out: number[] = [];
  for (let i = 0; i < count; i++) out.push((await attempt(i)).status);
  return out;
}

beforeEach(async () => {
  vi.resetModules(); // fresh counts for every test
  vi.spyOn(console, "error").mockImplementation(() => {});
  prismaMock.user.findUnique.mockReset().mockResolvedValue({ id: "u1", password: "hash", sessionVersion: 1 });
  compareMock.mockReset().mockImplementation(async (password: string) => password === RIGHT);

  const { login: controller } = await import("../src/controllers/authController.js");
  const app = express();
  app.set("trust proxy", trustNearestProxy);
  app.use(express.json());
  app.post("/login", controller);
  await new Promise<void>((done) => { server = app.listen(0, "127.0.0.1", done); });
  url = `http://127.0.0.1:${(server.address() as AddressInfo).port}`;
});

afterEach(async () => {
  vi.restoreAllMocks();
  await new Promise((done) => server.close(done));
});

describe("login attempt limit", () => {
  it("refuses the ninth try, even with the right password", async () => {
    expect(await statuses(8, () => login("mom", WRONG))).toEqual(Array(8).fill(400));

    const refused = await login("mom", RIGHT);
    expect(refused.status).toBe(429);
    expect(await refused.json()).toEqual({ error: "TOO_MANY_ATTEMPTS" });
    expect(Number(refused.headers.get("Retry-After"))).toBeGreaterThan(0);
  });

  it("counts a username the same however it's typed", async () => {
    await statuses(8, () => login("mom", WRONG));
    expect((await login("  MOM ", WRONG)).status).toBe(429);
  });

  it("lets only eight through when many arrive at once", async () => {
    const all = await Promise.all(Array.from({ length: 25 }, () => login("mom", WRONG)));
    expect(all.filter((r) => r.status === 400)).toHaveLength(8);
    expect(compareMock).toHaveBeenCalledTimes(8);
  });

  it("starts over after a successful login", async () => {
    await statuses(7, () => login("mom", WRONG));
    expect((await login("mom", RIGHT)).status).toBe(200);
    expect(await statuses(8, () => login("mom", WRONG))).toEqual(Array(8).fill(400));
  });

  it("doesn't lock out the same username elsewhere, or others at home", async () => {
    await statuses(9, () => login("mom", WRONG));
    expect((await login("mom", RIGHT, "198.51.100.7")).status).toBe(200);
    expect((await login("kid", RIGHT)).status).toBe(200);
  });

  it("limits one address trying many usernames", async () => {
    const tries = await statuses(31, (i) => login(`user${i}`, WRONG));
    expect(tries.slice(0, 30)).toEqual(Array(30).fill(400));
    expect(tries[30]).toBe(429);
  });

  it("isn't fooled by a made-up X-Forwarded-For", async () => {
    // nginx adds the real address after whatever the caller sent.
    const tries = await statuses(9, (i) => login("mom", WRONG, `192.0.2.${i}, ${HOME}`));
    expect(tries[8]).toBe(429);
  });

  it("isn't fooled by one from the home network either", async () => {
    const tries = await statuses(9, (i) => login("mom", WRONG, `192.0.2.${i}, 192.168.1.50`));
    expect(tries[8]).toBe(429);
    expect((await login("mom", RIGHT, "192.168.1.51")).status).toBe(200);
  });

  it("never limits successful logins", async () => {
    expect(await statuses(40, () => login("mom", RIGHT))).toEqual(Array(40).fill(200));
  });

  it("doesn't count tries that failed because of the server", async () => {
    prismaMock.user.findUnique.mockRejectedValue(new Error("database down"));
    await statuses(40, () => login("mom", RIGHT));
    prismaMock.user.findUnique.mockResolvedValue({ id: "u1", password: "hash", sessionVersion: 1 });
    expect((await login("mom", RIGHT)).status).toBe(200);
  });
});

describe("AttemptLimiter", () => {
  it("allows attempts again once the window ends", () => {
    vi.useFakeTimers();
    try {
      const limiter = new AttemptLimiter(1, 60_000);
      expect(limiter.take("a")).toBe(0);
      vi.advanceTimersByTime(20_000);
      expect(limiter.take("a")).toBe(40);
      vi.advanceTimersByTime(40_000);
      expect(limiter.take("a")).toBe(0);
    } finally {
      vi.useRealTimers();
    }
  });
});

describe("trustNearestProxy", () => {
  it.each([
    ["127.0.0.1", 0, true],
    ["::1", 0, true],
    ["::ffff:172.18.0.4", 0, true],
    ["10.98.0.2", 0, true],
    ["fd00::4", 0, true],
    ["172.18.0.4", 1, false],
    ["203.0.113.5", 0, false],
    ["::ffff:203.0.113.5", 0, false],
    ["2001:db8::1", 0, false],
  ])("%s at hop %i: %s", (address, hop, trusted) => {
    expect(trustNearestProxy(address, hop)).toBe(trusted);
  });
});

describe("clientAddress", () => {
  it.each([
    ["203.0.113.5", "203.0.113.5"],
    ["::ffff:203.0.113.5", "203.0.113.5"],
    ["2001:db8:1:2:aaaa:bbbb:cccc:dddd", "2001:db8:1:2::/64"],
    ["2001:db8:1:2::1", "2001:db8:1:2::/64"],
    ["2001:db8::1", "2001:db8:0:0::/64"],
    ["::1", "0:0:0:0::/64"],
  ])("reads %s as %s", (ip, expected) => {
    expect(clientAddress({ ip } as any)).toBe(expected);
  });
});
