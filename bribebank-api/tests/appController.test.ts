import { beforeEach, describe, expect, it, vi } from "vitest";
import { BountyStatus, PrizeStatus, Role } from "@prisma/client";

const { prismaMock, assertFamilyMemberMock, broadcastMock } = vi.hoisted(() => ({
  prismaMock: {
    user: { findUnique: vi.fn(), findMany: vi.fn(), update: vi.fn() },
    notification: { count: vi.fn() },
    ticketTransaction: { findMany: vi.fn(), findFirst: vi.fn(), aggregate: vi.fn() },
    bountyAssignment: { findMany: vi.fn(), groupBy: vi.fn(), count: vi.fn() },
    assignedPrize: { findMany: vi.fn(), groupBy: vi.fn() },
    bountyRecurrenceSeries: { findMany: vi.fn() },
    historyEvent: { findMany: vi.fn() },
    storeItem: { findUnique: vi.fn() },
    family: { findUnique: vi.fn() },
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

import {
  allTimeStats,
  getHome,
  getInbox,
  getWeek,
  handledView,
  previousAttempt,
  setGoal,
  thumbUrl,
  ticketsInTitle,
  updatePreferences,
} from "../src/controllers/appController.js";

function mockRes() {
  const res: any = {};
  res.status = vi.fn().mockReturnValue(res);
  res.json = vi.fn().mockReturnValue(res);
  return res;
}
const body = (res: any) => res.json.mock.calls[0][0];

const kid = { id: "kid", familyId: "fam", role: Role.CHILD };
const sibling = { id: "sib", familyId: "fam", role: Role.CHILD };
const parent = { id: "dad", familyId: "fam", role: Role.PARENT };

beforeEach(() => {
  vi.clearAllMocks();
  prismaMock.user.findMany.mockResolvedValue([]);
  prismaMock.bountyAssignment.count.mockResolvedValue(0);
  prismaMock.ticketTransaction.findFirst.mockResolvedValue(null);
  prismaMock.ticketTransaction.aggregate.mockResolvedValue({ _sum: { amount: null } });
  prismaMock.historyEvent.findMany.mockResolvedValue([]);
});

describe("PATCH /me/preferences", () => {
  it("saves a theme and the celebrations switch", async () => {
    prismaMock.user.update.mockResolvedValue({ theme: "DEEP_SEA", celebrations: false });
    const res = mockRes();
    await updatePreferences({ userId: "kid", body: { theme: "DEEP_SEA", celebrations: false } } as any, res);
    expect(prismaMock.user.update).toHaveBeenCalledWith(expect.objectContaining({ data: { theme: "DEEP_SEA", celebrations: false } }));
    expect(body(res)).toEqual({ theme: "DEEP_SEA", celebrations: false });
  });

  it("saves the retired Matcha and Cloud (older apps) as Deep Sea and Lemonade", async () => {
    prismaMock.user.update.mockResolvedValue({ theme: "DEEP_SEA", celebrations: true });
    await updatePreferences({ userId: "kid", body: { theme: "MATCHA" } } as any, mockRes());
    expect(prismaMock.user.update.mock.calls[0][0].data).toEqual({ theme: "DEEP_SEA" });
    await updatePreferences({ userId: "kid", body: { theme: "CLOUD" } } as any, mockRes());
    expect(prismaMock.user.update.mock.calls[1][0].data).toEqual({ theme: "LEMONADE" });
  });

  it("accepts null to go back to the role default", async () => {
    prismaMock.user.update.mockResolvedValue({ theme: null, celebrations: true });
    await updatePreferences({ userId: "kid", body: { theme: null } } as any, mockRes());
    expect(prismaMock.user.update.mock.calls[0][0].data).toEqual({ theme: null });
  });

  it("rejects unknown themes and non-boolean switches", async () => {
    const a = mockRes();
    await updatePreferences({ userId: "kid", body: { theme: "NEON" } } as any, a);
    expect(a.status).toHaveBeenCalledWith(400);
    const b = mockRes();
    await updatePreferences({ userId: "kid", body: { celebrations: "yes" } } as any, b);
    expect(b.status).toHaveBeenCalledWith(400);
    expect(prismaMock.user.update).not.toHaveBeenCalled();
  });
});

describe("PUT /users/:id/goal", () => {
  const item = { id: "item", familyId: "fam", title: "Headphones", cost: 100, imageUrl: null };

  it("lets a kid pick their own goal and tells the family", async () => {
    prismaMock.user.findUnique.mockResolvedValue({ ...kid, ticketBalance: 60 });
    assertFamilyMemberMock.mockResolvedValue(kid);
    prismaMock.storeItem.findUnique.mockResolvedValue(item);
    const res = mockRes();
    await setGoal({ userId: "kid", params: { userId: "kid" }, body: { storeItemId: "item" } } as any, res);
    expect(prismaMock.user.update).toHaveBeenCalledWith({ where: { id: "kid" }, data: { goalStoreItemId: "item" } });
    expect(body(res).goal).toMatchObject({ cost: 100, remaining: 40, reached: false });
    expect(broadcastMock).toHaveBeenCalledWith("fam", expect.objectContaining({ reason: "GOAL_UPDATED" }));
  });

  it("won't let a kid set a sibling's goal", async () => {
    prismaMock.user.findUnique.mockResolvedValue({ ...sibling, ticketBalance: 0 });
    assertFamilyMemberMock.mockResolvedValue(kid);
    const res = mockRes();
    await setGoal({ userId: "kid", params: { userId: "sib" }, body: { storeItemId: "item" } } as any, res);
    expect(res.status).toHaveBeenCalledWith(403);
    expect(prismaMock.user.update).not.toHaveBeenCalled();
  });

  it("won't use another family's store item", async () => {
    prismaMock.user.findUnique.mockResolvedValue({ ...kid, ticketBalance: 0 });
    assertFamilyMemberMock.mockResolvedValue(parent);
    prismaMock.storeItem.findUnique.mockResolvedValue({ ...item, familyId: "elsewhere" });
    const res = mockRes();
    await setGoal({ userId: "dad", params: { userId: "kid" }, body: { storeItemId: "item" } } as any, res);
    expect(res.status).toHaveBeenCalledWith(404);
  });

  it("clears the goal with null", async () => {
    prismaMock.user.findUnique.mockResolvedValue({ ...kid, ticketBalance: 0 });
    assertFamilyMemberMock.mockResolvedValue(kid);
    const res = mockRes();
    await setGoal({ userId: "kid", params: { userId: "kid" }, body: { storeItemId: null } } as any, res);
    expect(body(res)).toEqual({ goalStoreItemId: null, goal: null });
  });
});

describe("GET /users/:id/week", () => {
  it("totals the week in the family's timezone", async () => {
    prismaMock.user.findUnique.mockResolvedValue({ ...kid, family: { timezone: "UTC" } });
    assertFamilyMemberMock.mockResolvedValue(kid);
    prismaMock.ticketTransaction.findMany.mockResolvedValue([
      { amount: 10, reason: "TASK_REWARD", createdAt: new Date("2026-12-01T10:00:00Z") },
      { amount: -4, reason: "WHEEL_SPIN", createdAt: new Date("2026-12-02T10:00:00Z") },
    ]);
    prismaMock.historyEvent.findMany.mockResolvedValue([{ createdAt: new Date("2026-12-01T10:00:00Z") }]);
    const res = mockRes();
    await getWeek({ userId: "kid", params: { userId: "kid" }, query: { start: "2026-12-03" } } as any, res);
    expect(body(res)).toMatchObject({ start: "2026-11-30", end: "2026-12-06", earned: 10, spent: 4, tasksDone: 1 });
    expect(body(res).days).toHaveLength(7);
  });

  it("is private to the kid and their parents", async () => {
    prismaMock.user.findUnique.mockResolvedValue({ ...sibling, family: { timezone: "UTC" } });
    assertFamilyMemberMock.mockResolvedValue(kid);
    const res = mockRes();
    await getWeek({ userId: "kid", params: { userId: "sib" }, query: {} } as any, res);
    expect(res.status).toHaveBeenCalledWith(403);
  });

  it("rejects a malformed start date", async () => {
    const res = mockRes();
    await getWeek({ userId: "kid", params: { userId: "kid" }, query: { start: "last week" } } as any, res);
    expect(res.status).toHaveBeenCalledWith(400);
  });
});

describe("GET /families/:id/inbox", () => {
  it("is for parents only", async () => {
    assertFamilyMemberMock.mockResolvedValue(kid);
    const res = mockRes();
    await getInbox({ userId: "kid", params: { familyId: "fam" } } as any, res);
    expect(res.status).toHaveBeenCalledWith(403);
  });

  it("lists checks and claims, with thumbnails and what store purchases cost", async () => {
    assertFamilyMemberMock.mockResolvedValue(parent);
    const photo = "/media/0123456789abcdef0123456789abcdef";
    prismaMock.bountyAssignment.findMany.mockResolvedValue([
      { id: "a1", assignedBy: "dad", status: BountyStatus.COMPLETED, photoUrl: photo, bounty: {}, recurrenceSeries: null },
    ]);
    prismaMock.assignedPrize.findMany.mockResolvedValue([
      { id: "p1", title: "STORE: Headphones", status: PrizeStatus.PENDING_APPROVAL },
      { id: "p2", title: "Pick dinner", status: PrizeStatus.PENDING_APPROVAL },
    ]);
    prismaMock.ticketTransaction.findMany.mockResolvedValue([{ refId: "p1", amount: -100 }]);
    const res = mockRes();
    await getInbox({ userId: "dad", params: { familyId: "fam" } } as any, res);
    const inbox = body(res);
    expect(inbox.count).toBe(3);
    expect(inbox.tasks[0].photoThumbUrl).toBe(`${photo}?size=thumb`);
    expect(inbox.rewards[0]).toMatchObject({ isStorePurchase: true, ticketCost: 100 });
    expect(inbox.rewards[1]).toMatchObject({ isStorePurchase: false, ticketCost: null });
    expect(inbox.tasks[0].previousAttempt).toBeNull();
    expect(inbox.handledToday).toEqual([]);
  });

  it("adds a redo's last send-back with its photo, and what was handled today", async () => {
    assertFamilyMemberMock.mockResolvedValue(parent);
    prismaMock.family.findUnique.mockResolvedValue({ timezone: "UTC" });
    prismaMock.bountyAssignment.findMany.mockResolvedValue([
      { id: "a1", userId: "kid", assignedBy: "dad", assignedAt: new Date("2026-12-01T00:00:00Z"), status: BountyStatus.COMPLETED,
        photoUrl: "/media/new", previousPhotoUrl: "/media/old", bounty: {}, recurrenceSeries: null },
    ]);
    prismaMock.assignedPrize.findMany.mockResolvedValue([]);
    prismaMock.ticketTransaction.findMany.mockResolvedValue([]);
    const meta = (o: object) => JSON.stringify({ version: 1, lifecycleType: "TASK", ...o });
    prismaMock.historyEvent.findMany
      .mockResolvedValueOnce([
        { createdAt: new Date("2026-12-03T10:00:00Z"), assignerName: "Mom", metadata: meta({ bountyAssignmentId: "a1", denialReason: "LOW_EFFORT", denialNotes: "corners" }) },
        { createdAt: new Date("2026-12-02T10:00:00Z"), assignerName: "Dad", metadata: meta({ bountyAssignmentId: "a1", denialReason: "NOT_COMPLETED" }) },
      ])
      .mockResolvedValueOnce([
        { id: "h1", userId: "kid", userName: "Kiddo", title: "Dishes", emoji: "🍽", action: "VERIFIED_TASK", assignerName: "Dad",
          metadata: meta({ bountyAssignmentId: "a2", rewardType: "TICKETS", rewardValue: "5" }), createdAt: new Date() },
        { id: "h2", userId: "kid", userName: "Kiddo", title: "Dishes", emoji: "🍽", action: "VERIFIED_TASK", assignerName: "Dad",
          metadata: meta({ bountyAssignmentId: "a2", rewardType: "TICKETS", rewardValue: "5" }), createdAt: new Date() },
        { id: "h3", userId: "kid", userName: "store_system", title: "STORE: Headphones", emoji: "🎧", action: "REWARD_REJECTED", assignerName: "Mom",
          metadata: JSON.stringify({ rewardAssignmentId: "p9" }), createdAt: new Date() },
      ]);
    prismaMock.user.findMany.mockResolvedValue([{ id: "kid", displayName: "Kiddo" }]);
    const res = mockRes();
    await getInbox({ userId: "dad", params: { familyId: "fam" } } as any, res);
    const inbox = body(res);
    expect(inbox.handledToday.map((h: any) => h.kidName)).toEqual(["Kiddo", "Kiddo"]);
    expect(inbox.tasks[0].previousAttempt).toMatchObject({ reason: "LOW_EFFORT", notes: "corners", deniedBy: "Mom", photoUrl: "/media/old" });
    expect(inbox.handledToday.map((h: any) => [h.outcome, h.title, h.parentName, h.tickets])).toEqual([
      ["APPROVED", "Dishes", "Dad", 5],
      ["DECLINED", "Headphones", "Mom", null],
    ]);
  });
});

describe("inbox helpers", () => {
  const at = new Date();
  it("reads a send-back's reason and note from 1.x messages", () => {
    expect(previousAttempt({ denialMessage: "Task not completed" }, at, "Dad")).toMatchObject({ reason: "NOT_COMPLETED", notes: null });
    expect(previousAttempt({ denialMessage: "Task not completed to adequate standard: streaks on the glass" }, at, "Dad"))
      .toMatchObject({ reason: "NOT_COMPLETED_ADEQUATELY", notes: "streaks on the glass" });
    expect(previousAttempt({ denialMessage: "something else" }, at, "Dad")).toMatchObject({ reason: null, notes: null });
  });

  it("labels a task send-back", () => {
    const view = handledView({ id: "h", userId: "k", userName: "Kiddo", title: "Room", emoji: "🛏", action: "DENIED_TASK",
      assignerName: "Dad", metadata: null, createdAt: at });
    expect(view).toMatchObject({ kind: "TASK", outcome: "SENT_BACK", tickets: null });
  });
});

describe("GET /me/home", () => {
  const meRow = (role: Role) => ({
    id: role === Role.PARENT ? "dad" : "kid", familyId: "fam", username: "u", displayName: "Kiddo", role,
    avatarColor: null, avatarUrl: null, ticketBalance: 60, createdAt: new Date(), theme: null, celebrations: true,
    goalStoreItemId: "item",
    family: { id: "fam", name: "Fam", timezone: "UTC" },
    goalStoreItem: role === Role.PARENT ? null : { id: "item", title: "Headphones", cost: 100, imageUrl: null },
  });

  it("gives a kid their balance, today's delta, goal, tasks (redos first) and streaks", async () => {
    prismaMock.user.findUnique.mockResolvedValue(meRow(Role.CHILD));
    prismaMock.notification.count.mockResolvedValue(2);
    prismaMock.ticketTransaction.findMany.mockResolvedValue([
      { userId: "kid", amount: 10, reason: "TASK_REWARD", createdAt: new Date() },
      { userId: "kid", amount: -3, reason: "WHEEL_SPIN", createdAt: new Date() },
    ]);
    const t = (id: string, status: BountyStatus, deadline: string | null) => ({
      id, status, assignedBy: "dad", assignedAt: new Date("2026-12-01T00:00:00Z"),
      deadlineExpiresAt: deadline ? new Date(deadline) : null, bounty: {}, recurrenceSeries: null,
    });
    prismaMock.bountyAssignment.findMany.mockResolvedValue([
      t("later", BountyStatus.IN_PROGRESS, "2026-12-09T00:00:00Z"),
      t("none", BountyStatus.OFFERED, null),
      t("redo", BountyStatus.DENIED, null),
      t("soon", BountyStatus.IN_PROGRESS, "2026-12-04T00:00:00Z"),
    ]);
    prismaMock.assignedPrize.findMany.mockResolvedValue([]);
    prismaMock.bountyRecurrenceSeries.findMany.mockResolvedValue([
      { id: "s1", currentStreak: 2, pausedAt: null, bounty: { id: "b1", title: "Read", emoji: "📚", recurrenceCadence: "DAILY" } },
      { id: "s2", currentStreak: 9, pausedAt: null, bounty: { id: "b2", title: "Walk", emoji: "🐕", recurrenceCadence: "DAILY" } },
    ]);

    const res = mockRes();
    await getHome({ userId: "kid" } as any, res);
    const home = body(res);
    expect(home.user).not.toHaveProperty("family");
    expect(home.today).toMatchObject({ earned: 10, spent: 3 });
    expect(home.goal).toMatchObject({ remaining: 40, reached: false });
    expect(home.tasks.map((x: any) => x.id)).toEqual(["redo", "soon", "later", "none"]);
    expect(home.streaks.map((s: any) => s.currentStreak)).toEqual([9, 2]);
    expect(home.unreadCount).toBe(2);
  });

  it("gives a parent each kid's day and the inbox count", async () => {
    prismaMock.user.findUnique.mockResolvedValue(meRow(Role.PARENT));
    prismaMock.notification.count.mockResolvedValue(0);
    prismaMock.user.findMany.mockResolvedValue([
      { id: "k1", displayName: "Kiddo", avatarUrl: null, ticketBalance: 20, createdAt: new Date() },
      { id: "k2", displayName: "Leo", avatarUrl: null, ticketBalance: 5, createdAt: new Date() },
    ]);
    prismaMock.ticketTransaction.findMany.mockResolvedValue([{ userId: "k2", amount: 4, reason: "GIFT", createdAt: new Date() }]);
    prismaMock.bountyAssignment.groupBy
      .mockResolvedValueOnce([{ userId: "k1", _count: { _all: 3 } }])
      .mockResolvedValueOnce([{ userId: "k1", _count: { _all: 1 } }]);
    prismaMock.assignedPrize.groupBy.mockResolvedValue([{ userId: "k2", _count: { _all: 2 } }]);

    const res = mockRes();
    await getHome({ userId: "dad" } as any, res);
    const home = body(res);
    expect(home.inboxCount).toBe(3);
    expect(home.kids[0]).toMatchObject({ id: "k1", openTasks: 3, waitingCount: 1, today: { earned: 0 } });
    expect(home.kids[1]).toMatchObject({ id: "k2", waitingCount: 2, today: { earned: 4 } });
    expect(home.tasks).toEqual([]);
  });
});

describe("thumbUrl", () => {
  it("adds the thumb size to media paths only", () => {
    expect(thumbUrl("/media/0123456789abcdef0123456789abcdef")).toBe("/media/0123456789abcdef0123456789abcdef?size=thumb");
    expect(thumbUrl("https://example.com/x.jpg")).toBe("https://example.com/x.jpg");
    expect(thumbUrl(null)).toBeNull();
  });
});

describe("all-time stats", () => {
  it("reads amounts out of 1.x history titles", () => {
    expect(ticketsInTitle("50 Tickets")).toBe(50);
    expect(ticketsInTitle("Refunded 25 tickets")).toBe(25);
    expect(ticketsInTitle("1 Ticket")).toBe(1);
    expect(ticketsInTitle("Clean your room")).toBeNull();
  });

  it("adds ledger earnings to history earnings from before the ledger, without refunds", async () => {
    prismaMock.bountyAssignment.count.mockResolvedValue(12);
    prismaMock.ticketTransaction.findFirst.mockResolvedValue({ createdAt: new Date("2026-12-01T00:00:00Z") });
    prismaMock.ticketTransaction.aggregate.mockResolvedValue({ _sum: { amount: 40 } });
    prismaMock.historyEvent.findMany.mockResolvedValue([
      { title: "10 Tickets" }, { title: "5 Tickets" }, { title: "Refunded 25 tickets" },
    ]);
    expect(await allTimeStats("kid")).toEqual({ tasksDone: 12, allTimeEarned: 55 });
    expect(prismaMock.historyEvent.findMany.mock.calls[0][0].where.createdAt).toEqual({ lt: new Date("2026-12-01T00:00:00Z") });
  });
});
