import { Request, Response } from "express";
import { sendPushToUser } from "../services/pushService.js";
import { PrizeStatus, PrizeType, Role } from "@prisma/client";
import { prisma } from "../lib/prisma.js";
import { assertFamilyMember, assertParent, getRequestUser } from "../lib/authHelpers.js";
import { broadcastToFamily } from "../realtime/eventBus.js";
import { archiveFilter } from "./templateArchiveController.js";
import { SseEvent } from "../types/sseEvents";
import { addHistoryEvent } from "../services/historyService.js";
import { addNotification } from "../services/notificationService.js";
import {
  buildRewardLifecycleMetadata,
  rewardOriginFromTitle,
} from "../lib/rewardLifecycleMetadata.js";
import { changeTickets, storePurchaseRefundAmount } from "../services/ticketLedger.js";

// --- reward templates ----------------------------------------

export const getFamilyRewards = async (req: Request, res: Response) => {
  const { familyId } = req.params;

  if (!familyId) {
    return res.status(400).json({ error: "MISSING_FAMILY_ID" });
  }

  try {
    const user = await assertFamilyMember(req, familyId);
    if (!user) {
      return res.status(401).json({ error: "UNAUTHENTICATED" });
    }

    const rewards = await prisma.reward.findMany({
      where: { familyId, ...archiveFilter(req) },
      orderBy: { createdAt: "desc" },
    });

    return res.json(rewards);
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("getFamilyRewards error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

export const createReward = async (req: Request, res: Response) => {
  const { familyId } = req.params;
  const { title, emoji, description, type, themeColor } = req.body;

  if (!familyId) {
    return res.status(400).json({ error: "MISSING_FAMILY_ID" });
  }
  if (!title || !emoji || !type) {
    return res.status(400).json({ error: "MISSING_FIELDS" });
  }

  try {
    const user = await assertFamilyMember(req, familyId);
    assertParent(user);

    const reward = await prisma.reward.create({
      data: {
        familyId,
        title,
        emoji,
        description: description ?? null,
        type,
        themeColor: themeColor ?? null,
      },
    });

  const event: SseEvent = {
    type: "TEMPLATE_UPDATE",
    familyId,
    target: "REWARD_TEMPLATE",
    action: "CREATED",
    timestamp: Date.now(),
  };

  broadcastToFamily(familyId, event);

    return res.status(201).json(reward);
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("createReward error:", err);
    return res.status(500).json({
      error: "INTERNAL_SERVER_ERROR",
      details: err instanceof Error ? err.message : String(err),
    });
  }
};

export const updateReward = async (req: Request, res: Response) => {
  const { id } = req.params;
  const { title, emoji, description, type, themeColor } = req.body;

  if (!id) {
    return res.status(400).json({ error: "MISSING_REWARD_ID" });
  }

  try {
    const existing = await prisma.reward.findUnique({ where: { id } });
    if (!existing) {
      return res.status(404).json({ error: "NOT_FOUND" });
    }

    const user = await assertFamilyMember(req, existing.familyId);
    assertParent(user);
    const familyId = existing.familyId;
    const updated = await prisma.reward.update({
      where: { id },
      data: {
        title: title ?? existing.title,
        emoji: emoji ?? existing.emoji,
        description: description ?? existing.description,
        type: type ?? existing.type,
        themeColor: themeColor ?? existing.themeColor,
      },
    });

  const event: SseEvent = {
    type: "TEMPLATE_UPDATE",
    familyId,
    target: "REWARD_TEMPLATE",
    action: "UPDATED",
    timestamp: Date.now(),
  };

  broadcastToFamily(familyId, event);

    return res.json(updated);
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("updateReward error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

export const deleteReward = async (req: Request, res: Response) => {
  const { id } = req.params;

  if (!id) {
    return res.status(400).json({ error: "MISSING_REWARD_ID" });
  }

  try {
    const existing = await prisma.reward.findUnique({ where: { id } });
    if (!existing) {
      return res.status(404).json({ error: "NOT_FOUND" });
    }

    const user = await assertFamilyMember(req, existing.familyId);
    assertParent(user);
    const familyId = existing.familyId;
    await prisma.reward.delete({ where: { id } });

    const event: SseEvent = {
      type: "TEMPLATE_UPDATE",
      familyId,
      target: "REWARD_TEMPLATE",
      action: "DELETED",
      timestamp: Date.now(),
    };

    broadcastToFamily(familyId, event);

    return res.status(204).send();
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("deleteReward error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

// --- assigned prizes -----------------------------------------

export const getFamilyAssignedPrizes = async (req: Request, res: Response) => {
  const { familyId } = req.params;

  if (!familyId) {
    return res.status(400).json({ error: "MISSING_FAMILY_ID" });
  }

  try {
    const user = await assertFamilyMember(req, familyId);
    if (!user) {
      return res.status(401).json({ error: "UNAUTHENTICATED" });
    }

    const assignments = await prisma.assignedPrize.findMany({
      where: { familyId },
      orderBy: { assignedAt: "desc" },
    });

    return res.json(assignments);
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("getFamilyAssignedPrizes error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

// POST /families/:familyId/assigned-prizes
export const assignPrize = async (req: Request, res: Response) => {
  const { familyId } = req.params;
  const { templateId, userId } = req.body;

  if (!familyId) {
    return res.status(400).json({ error: "MISSING_FAMILY_ID" });
  }
  if (!templateId || !userId) {
    console.error("assignPrize missing fields", { templateId, userId });
    return res.status(400).json({ error: "MISSING_FIELDS" });
  }

  try {
    // Ensure caller is a parent in the same family
    const parent = await assertFamilyMember(req, familyId);
    assertParent(parent);

    // Fetch reward template
    const template = await prisma.reward.findUnique({
      where: { id: templateId },
    });

    if (!template || template.familyId !== familyId) {
      return res.status(404).json({ error: "TEMPLATE_NOT_FOUND" });
    }

    // Fetch child
    const child = await prisma.user.findUnique({
      where: { id: userId },
    });

    if (!child || child.familyId !== familyId) {
      return res.status(404).json({ error: "USER_NOT_FOUND" });
    }

    if (child.id === parent.id) {
      return res
        .status(400)
        .json({ error: "CANNOT_ASSIGN_REWARD_TO_SELF" });
    }

    const parentName = parent.displayName || parent.username || "Parent";
    const childName = child.displayName || child.username || "Child";
    const emoji = template.emoji || "🎁";

    // One atomic unit: assignment + history + notification
    const assignment = await prisma.$transaction(async (tx) => {
      const created = await tx.assignedPrize.create({
        data: {
          familyId,
          templateId,
          userId,
          assignedBy: parentName,
          status: PrizeStatus.AVAILABLE,
          assignedAt: new Date(),
          title: template.title,
          emoji,
          description: template.description ?? null,
          type: template.type as PrizeType,
          themeColor: template.themeColor ?? null,
        },
      });

      await addHistoryEvent(
        {
          familyId,
          userId: child.id,
          userName: childName,
          title: template.title,
          emoji,
          action: "ASSIGNED_REWARD",
          assignerName: parentName,
          metadata: buildRewardLifecycleMetadata({
            rewardAssignmentId: created.id,
            rewardOrigin: "STANDARD",
            linkedAction: "ASSIGNED_REWARD",
          }),
        },
        tx
      );

      await addNotification(
        {
          userId: child.id,
          message: `${parentName} gave you a new reward: ${template.title}`,
        },
        tx
      );

      return created;
    });

    try {
      await sendPushToUser(child.id, {
        title: "New reward 🎁",
        body: `${parentName} gave you: ${template.title}`,
        tag: "reward-assigned",
        type: "REWARD_ASSIGNED",
        familyId,
        assignmentId: assignment.id,
        templateId: template.id,

        // Deep link for your App.tsx parser
        url: "/?view=wallet",
      });
    } catch (pushErr) {
      // Don't fail the request just because push failed
      console.warn("assignPrize push failed:", pushErr);
    }

    const event: SseEvent = {
      type: "WALLET_UPDATE",
      familyId,
      reason: "REWARD_ASSIGNED",
      timestamp: Date.now(),
    };

    broadcastToFamily(familyId, event);

    return res.status(201).json(assignment);
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("assignPrize error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

export const claimAssignedPrize = async (req: Request, res: Response) => {
  const { id } = req.params;

  if (!id) {
    return res.status(400).json({ error: "MISSING_ASSIGNMENT_ID" });
  }

  try {
    const assignment = await prisma.assignedPrize.findUnique({
      where: { id },
    });

    if (!assignment) {
      return res.status(404).json({ error: "NOT_FOUND" });
    }

    const user = await assertFamilyMember(req, assignment.familyId);

    // Only the assigned child can claim
    if (user.id !== assignment.userId) {
      return res
        .status(403)
        .json({ error: "ONLY_ASSIGNEE_CAN_CLAIM" });
    }

    if (assignment.status !== PrizeStatus.AVAILABLE) {
      return res.status(400).json({ error: "INVALID_STATUS" });
    }

    const claimTransition = await prisma.assignedPrize.updateMany({
      where: {
        id,
        status: PrizeStatus.AVAILABLE,
      },
      data: {
        status: PrizeStatus.PENDING_APPROVAL,
        claimedAt: new Date(),
      },
    });

    // Guard against concurrent duplicate claim requests.
    if (claimTransition.count === 0) {
      return res.status(400).json({ error: "INVALID_STATUS" });
    }

    const updated = await prisma.assignedPrize.findUnique({
      where: { id },
    });

    if (!updated) {
      return res.status(404).json({ error: "NOT_FOUND" });
    }

    const childName =
      user.displayName || user.username || "Child";
    const title = assignment.title || "Reward";
    const emoji = assignment.emoji || "🎁";

    // History: child claimed reward (pending approval)
    await addHistoryEvent({
      familyId: assignment.familyId,
      userId: assignment.userId,
      userName: childName,
      emoji,
      title,
      action: "REWARD_CLAIMED",
      // actor = child
      assignerName: childName,
      metadata: buildRewardLifecycleMetadata({
        rewardAssignmentId: assignment.id,
        rewardOrigin: rewardOriginFromTitle(assignment.title),
        linkedAction: "REWARD_CLAIMED",
      }),
    });

    // Notify all parents in the family
    const parents = await prisma.user.findMany({
      where: { familyId: assignment.familyId, role: "PARENT" },
    });

    await Promise.all(
      parents.map((p) =>
        addNotification({
          userId: p.id,
          message: `${childName} wants to claim their reward: ${title}`,
        })
      )
    );

    // Web Push: notify all parents
    await Promise.all(
      parents.map((parent) =>
        sendPushToUser(parent.id, {
          title: "Reward claimed",
          body: `${childName} wants to claim: ${title}`,
          type: "REWARD_CLAIMED",
          familyId: assignment.familyId,
          assignmentId: assignment.id,
          url: "/?view=admin&adminTab=manage",
        })
      )
    );

    // SSE: broadcast child action to admin dashboard(s)
    const event: SseEvent = {
      type: "CHILD_ACTION",
      familyId: assignment.familyId,
      subtype: "REWARD_CLAIMED",
      id: assignment.id,
      userId: assignment.id,
      timestamp: Date.now(),
    };

    broadcastToFamily(assignment.familyId, event);

    return res.json(updated);
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("claimAssignedPrize error:", err);
    return res
      .status(500)
      .json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

export const cancelClaimedPrize = async (req: Request, res: Response) => {
  const { id } = req.params;

  if (!id) {
    return res.status(400).json({ error: "MISSING_ASSIGNMENT_ID" });
  }

  try {
    const assignment = await prisma.assignedPrize.findUnique({
      where: { id },
    });

    if (!assignment) {
      return res.status(404).json({ error: "NOT_FOUND" });
    }

    const user = await assertFamilyMember(req, assignment.familyId);

    // Only assigned child can cancel their own claim request.
    if (user.id !== assignment.userId) {
      return res.status(403).json({ error: "ONLY_ASSIGNEE_CAN_CANCEL" });
    }

    if (assignment.status !== PrizeStatus.PENDING_APPROVAL) {
      return res.status(400).json({ error: "INVALID_STATUS" });
    }

    const childName = user.displayName || user.username || "Child";
    const title = assignment.title || "Reward";
    const emoji = assignment.emoji || "🎁";
    const isStorePurchase = title.startsWith("STORE:");
    const displayTitle = isStorePurchase ? title.substring(7).trim() : title;

    await prisma.$transaction(async (tx) => {
      let refundAmount = 0;

      if (isStorePurchase) {
        // Store purchases are one-time purchase requests.
        // On child cancel we refund and remove the pending assignment so it cannot be reused for free.
        const removed = await tx.assignedPrize.deleteMany({
          where: {
            id,
            status: PrizeStatus.PENDING_APPROVAL,
          },
        });

        if (removed.count === 0) {
          throw { status: 400, error: "INVALID_STATUS" };
        }
      } else {
        const cancellation = await tx.assignedPrize.updateMany({
          where: {
            id,
            status: PrizeStatus.PENDING_APPROVAL,
          },
          data: {
            status: PrizeStatus.AVAILABLE,
            claimedAt: null,
          },
        });

        if (cancellation.count === 0) {
          throw { status: 400, error: "INVALID_STATUS" };
        }
      }

      if (isStorePurchase) {
        refundAmount = await storePurchaseRefundAmount(tx, assignment, displayTitle);
      }

      if (isStorePurchase && refundAmount > 0) {
        await changeTickets(tx, {
          userId: assignment.userId,
          familyId: assignment.familyId,
          amount: refundAmount,
          reason: "STORE_REFUND",
          refId: assignment.id,
        });

        await addHistoryEvent(
          {
            familyId: assignment.familyId,
            userId: assignment.userId,
            userName: childName,
            emoji: "🎟️",
            title: `Refunded ${refundAmount} tickets`,
            action: "RECEIVED_TICKETS",
            assignerName: childName,
            metadata: buildRewardLifecycleMetadata({
              rewardAssignmentId: assignment.id,
              rewardOrigin: "STORE_PURCHASE",
              linkedAction: "RECEIVED_TICKETS",
              refundedTickets: refundAmount,
            }),
          },
          tx
        );
      }

      await addHistoryEvent(
        {
          familyId: assignment.familyId,
          userId: assignment.userId,
          userName: childName,
          emoji,
          title,
          action: "REWARD_CLAIM_CANCELLED",
          assignerName: childName,
          metadata: buildRewardLifecycleMetadata({
            rewardAssignmentId: assignment.id,
            rewardOrigin: rewardOriginFromTitle(assignment.title),
            linkedAction: "REWARD_CLAIM_CANCELLED",
            refundedTickets:
              isStorePurchase && refundAmount > 0 ? refundAmount : undefined,
          }),
        },
        tx
      );

    });

    const event: SseEvent = {
      type: "WALLET_UPDATE",
      familyId: assignment.familyId,
      reason: "REWARD_ASSIGNED",
      timestamp: Date.now(),
    };

    broadcastToFamily(assignment.familyId, event);

    return res.status(204).send();
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("cancelClaimedPrize error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

export const approveAssignedPrize = async (req: Request, res: Response) => {
  const { id } = req.params;

  if (!id) {
    return res.status(400).json({ error: "MISSING_ASSIGNMENT_ID" });
  }

  try {
    const assignment = await prisma.assignedPrize.findUnique({
      where: { id },
    });

    if (!assignment) {
      return res.status(404).json({ error: "NOT_FOUND" });
    }

    const parent = await assertFamilyMember(req, assignment.familyId);
    assertParent(parent);

    if (parent.id === assignment.userId) {
      return res
        .status(403)
        .json({ error: "CANNOT_APPROVE_OWN_REWARD" });
    }

    // Idempotent: approving twice (in the app and from a notification) is a no-op.
    if (assignment.status === PrizeStatus.REDEEMED) {
      return res.json({ ...assignment, alreadyApproved: true });
    }
    if (assignment.status !== PrizeStatus.PENDING_APPROVAL) {
      return res.status(400).json({ error: "INVALID_STATUS" });
    }

    const approval = await prisma.assignedPrize.updateMany({
      where: {
        id,
        status: PrizeStatus.PENDING_APPROVAL,
      },
      data: {
        status: PrizeStatus.REDEEMED,
        redeemedAt: new Date(),
      },
    });

    if (approval.count === 0) {
      const current = await prisma.assignedPrize.findUnique({ where: { id } });
      return current?.status === PrizeStatus.REDEEMED
        ? res.json({ ...current, alreadyApproved: true })
        : res.status(400).json({ error: "INVALID_STATUS" });
    }

    const updated = await prisma.assignedPrize.findUnique({
      where: { id },
    });

    if (!updated) {
      return res.status(404).json({ error: "NOT_FOUND" });
    }

    const childName = updated.assignedBy || "Child";
    const title = assignment.title || "Reward";
    const emoji = assignment.emoji || "🎁";
    const parentName = parent.displayName || parent.username || "Parent";
    
    // Check if this is a store purchase (title starts with "STORE:")
    const isStorePurchase = title.startsWith("STORE:");
    const displayTitle = isStorePurchase ? title.substring(7) : title; // Remove "STORE: " prefix

    await addHistoryEvent({
      familyId: assignment.familyId,
      userId: assignment.userId,
      userName: childName,
      emoji,
      title,
      action: "REWARD_APPROVED",
      assignerName: parentName,
      metadata: buildRewardLifecycleMetadata({
        rewardAssignmentId: assignment.id,
        rewardOrigin: rewardOriginFromTitle(assignment.title),
        linkedAction: "REWARD_APPROVED",
      }),
    });

    await addNotification({
      userId: assignment.userId,
      message: isStorePurchase 
        ? `${parentName} fulfilled your store purchase: ${displayTitle}` 
        : `${parentName} approved your reward: ${title}`,
    });

    try {
      await sendPushToUser(assignment.userId, {
        title: isStorePurchase ? "Store purchase fulfilled! 🎉" : "Your reward was approved ✅",
        body: isStorePurchase 
          ? `${parentName} fulfilled: ${displayTitle}` 
          : `${parentName} approved: ${title}`,
        tag: isStorePurchase ? "store-fulfilled" : "reward-approved",
        type: isStorePurchase ? "STORE_FULFILLED" : "REWARD_APPROVED",
        familyId: assignment.familyId,
        assignmentId: assignment.id,
        templateId: assignment.templateId ?? undefined,

        // Deep link for your App.tsx parser
        url: "/?view=wallet&walletTab=history",
      });
    } catch (pushErr) {
      // Don't fail the request just because push failed
      console.warn("approveAssignedPrize push failed:", pushErr);
    }

    const event: SseEvent = {
      type: "WALLET_UPDATE",
      familyId: assignment.familyId,
      reason: "REWARD_APPROVED",
      timestamp: Date.now(),
    };

    broadcastToFamily(assignment.familyId, event);

    return res.json(updated);
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("approveAssignedPrize error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

export const rejectAssignedPrize = async (req: Request, res: Response) => {
  const { id } = req.params;

  if (!id) {
    return res.status(400).json({ error: "MISSING_ASSIGNMENT_ID" });
  }

  try {
    const assignment = await prisma.assignedPrize.findUnique({
      where: { id },
    });

    if (!assignment) {
      return res.status(404).json({ error: "NOT_FOUND" });
    }

    const parent = await assertFamilyMember(req, assignment.familyId);
    assertParent(parent);

    if (parent.id === assignment.userId) {
      return res
        .status(403)
        .json({ error: "CANNOT_REJECT_OWN_REWARD" });
    }
    
    if (assignment.status !== PrizeStatus.PENDING_APPROVAL) {
      return res.status(400).json({ error: "INVALID_STATUS" });
    }
    
    // Check if this is a store purchase (title starts with "STORE:")
    const title = assignment.title || "Reward";
    const emoji = assignment.emoji || "❌";
    const isStorePurchase = title.startsWith("STORE:");
    const displayTitle = isStorePurchase ? title.substring(7).trim() : title; // Remove "STORE: " prefix
    
    // If it's a store purchase, we need to refund the tickets
    const refundAmount = isStorePurchase
      ? await storePurchaseRefundAmount(prisma, assignment, displayTitle)
      : 0;

    const rejection = await prisma.assignedPrize.updateMany({
      where: {
        id,
        status: PrizeStatus.PENDING_APPROVAL,
      },
      data: {
        status: PrizeStatus.AVAILABLE,
        claimedAt: null,
      },
    });

    if (rejection.count === 0) {
      return res.status(400).json({ error: "INVALID_STATUS" });
    }

    const updated = await prisma.assignedPrize.findUnique({
      where: { id },
    });

    if (!updated) {
      return res.status(404).json({ error: "NOT_FOUND" });
    }
    
    // Refund tickets if it's a store purchase
    if (isStorePurchase && refundAmount > 0) {
      await changeTickets(prisma, {
        userId: assignment.userId,
        familyId: assignment.familyId,
        amount: refundAmount,
        reason: "STORE_REFUND",
        refId: assignment.id,
      });
      
      // Add history event for refund
      await addHistoryEvent({
        familyId: assignment.familyId,
        userId: assignment.userId,
        userName: assignment.assignedBy || "Child",
        emoji: "🎟️",
        title: `Refunded ${refundAmount} tickets`,
        action: "RECEIVED_TICKETS",
        assignerName: parent.displayName || parent.username || "Parent",
        metadata: buildRewardLifecycleMetadata({
          rewardAssignmentId: assignment.id,
          rewardOrigin: "STORE_PURCHASE",
          linkedAction: "RECEIVED_TICKETS",
          refundedTickets: refundAmount,
        }),
      });
    }

    const childName = updated.assignedBy || "Child";
    const parentName = parent.displayName || parent.username || "Parent";

    await addHistoryEvent({
      familyId: assignment.familyId,
      userId: assignment.userId,
      userName: childName,
      emoji: emoji,
      title: title,
      action: "REWARD_REJECTED",
      assignerName: parentName,
      metadata: buildRewardLifecycleMetadata({
        rewardAssignmentId: assignment.id,
        rewardOrigin: rewardOriginFromTitle(assignment.title),
        linkedAction: "REWARD_REJECTED",
        refundedTickets: isStorePurchase ? refundAmount : undefined,
      }),
    });

    await addNotification({
      userId: assignment.userId,
      message: isStorePurchase
        ? `${parent.displayName ?? "Parent"} denied your store purchase: ${displayTitle}. Tickets refunded.`
        : `${parent.displayName ?? "Parent"} rejected your reward: ${assignment.title ?? "Reward"}`,
    });
    
    try {
      await sendPushToUser(assignment.userId, {
        title: isStorePurchase ? "Store purchase denied 💔" : "Your reward was denied ❌",
        body: isStorePurchase 
          ? `${parentName} denied: ${displayTitle}. Tickets refunded.` 
          : `${parentName} rejected: ${title}`,
        tag: isStorePurchase ? "store-denied" : "reward-rejected",
        type: isStorePurchase ? "STORE_DENIED" : "REWARD_REJECTED",
        familyId: assignment.familyId,
        assignmentId: assignment.id,
        templateId: assignment.templateId ?? undefined,

        // Deep link for your App.tsx parser
        url: "/?view=wallet&walletTab=history",
      });
    } catch (pushErr) {
      console.warn("rejectAssignedPrize push failed:", pushErr);
    }


    const event: SseEvent = {
      type: "WALLET_UPDATE",
      familyId: assignment.familyId,
      reason: "REWARD_REJECTED",
      timestamp: Date.now(),
    };

    broadcastToFamily(assignment.familyId, event);

    return res.json(updated);
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("rejectAssignedPrize error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

export const deleteAssignedPrize = async (req: Request, res: Response) => {
  const { id } = req.params;

  if (!id) {
    return res.status(400).json({ error: "MISSING_ASSIGNMENT_ID" });
  }

  try {
    const assignment = await prisma.assignedPrize.findUnique({
      where: { id },
    });

    if (!assignment) {
      return res.status(404).json({ error: "NOT_FOUND" });
    }

    const user = await assertFamilyMember(req, assignment.familyId);
    assertParent(user);

    await prisma.assignedPrize.delete({
      where: { id },
    });

    return res.status(204).send();
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("deleteAssignedPrize error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};
