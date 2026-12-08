import { Request, Response } from "express";
import { prisma } from "../lib/prisma.js";
import { assertFamilyMember, assertParent } from "../lib/authHelpers.js";
import { broadcastToFamily } from "../realtime/eventBus.js";
import { SseEvent } from "../types/sseEvents";

/**
 * Library lists leave archived templates out; `?archived=true` lists only those (to restore).
 */
export const archiveFilter = (req: Request) =>
  req.query.archived === "true" ? { archivedAt: { not: null } } : { archivedAt: null };

type Kind = "reward" | "bounty";

const TARGET: Record<Kind, "REWARD_TEMPLATE" | "BOUNTY_TEMPLATE"> = {
  reward: "REWARD_TEMPLATE",
  bounty: "BOUNTY_TEMPLATE",
};

const find = (kind: Kind, id: string) =>
  kind === "reward"
    ? prisma.reward.findUnique({ where: { id }, select: { id: true, familyId: true } })
    : prisma.bounty.findUnique({ where: { id }, select: { id: true, familyId: true } });

const setArchived = (kind: Kind, id: string, archivedAt: Date | null) =>
  kind === "reward"
    ? prisma.reward.update({ where: { id }, data: { archivedAt } })
    : prisma.bounty.update({ where: { id }, data: { archivedAt } });

/**
 * POST /rewards/:id/archive, /rewards/:id/restore, /bounties/:id/archive, /bounties/:id/restore
 *
 * Archiving takes a template out of the library without touching anything already given from
 * it (kids keep their tasks and rewards, recurring series keep running). Restore undoes it.
 * Both are idempotent.
 */
const handler = (kind: Kind, archive: boolean) => async (req: Request, res: Response) => {
  const { id } = req.params;
  if (!id) return res.status(400).json({ error: "MISSING_ID" });

  try {
    const existing = await find(kind, id);
    if (!existing) return res.status(404).json({ error: "NOT_FOUND" });

    const user = await assertFamilyMember(req, existing.familyId);
    assertParent(user);

    const updated = await setArchived(kind, id, archive ? new Date() : null);

    const event: SseEvent = {
      type: "TEMPLATE_UPDATE",
      familyId: existing.familyId,
      target: TARGET[kind],
      action: "UPDATED",
      timestamp: Date.now(),
    };
    broadcastToFamily(existing.familyId, event);

    return res.json(updated);
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }
    console.error(`${archive ? "archive" : "restore"} ${kind} error:`, err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

export const archiveReward = handler("reward", true);
export const restoreReward = handler("reward", false);
export const archiveBounty = handler("bounty", true);
export const restoreBounty = handler("bounty", false);
