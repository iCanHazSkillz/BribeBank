import { describe, expect, it, vi } from "vitest";

vi.mock("../src/lib/prisma.js", () => ({ prisma: {} }));
vi.mock("../src/services/fcmService.js", () => ({ sendFcmToUser: vi.fn() }));

import { fcmDataFor } from "../src/services/pushService.js";

describe("fcmDataFor", () => {
  it("carries type, target and the allowed notification actions", () => {
    expect(
      fcmDataFor({ title: "Task completed", body: "Kid completed: Dishes", type: "TASK_COMPLETED", assignmentId: "a1", familyId: "f" }),
    ).toMatchObject({ type: "TASK_COMPLETED", targetId: "a1", actions: "APPROVE,SEND_BACK", familyId: "f" });
    expect(fcmDataFor({ title: "t", body: "b", type: "STORE_PURCHASE", assignmentId: "p1" }).actions).toBe("APPROVE,REJECT");
  });

  it("has no actions for informational pushes and falls back to other ids", () => {
    const data = fcmDataFor({ title: "New item", body: "b", type: "STORE_ITEM_ADDED", itemId: "i1" });
    expect(data).toMatchObject({ targetId: "i1", actions: "" });
    expect(fcmDataFor({ title: "t", body: "b" }).type).toBe("GENERAL");
  });
});
