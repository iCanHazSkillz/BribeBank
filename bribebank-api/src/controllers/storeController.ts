import { Request, Response } from "express";
import { PrizeStatus, PrizeType } from "@prisma/client";
import { prisma } from "../lib/prisma.js";
import { assertFamilyMember, assertParent, getRequestUser } from "../lib/authHelpers.js";
import { broadcastToFamily } from "../realtime/eventBus.js";
import { SseEvent } from "../types/sseEvents.js";
import { addNotification } from "../services/notificationService.js";
import { sendPushToUser } from "../services/pushService.js";
import { deleteMediaByUrl, resolveImageInput } from "../services/mediaService.js";
import { addHistoryEvent } from "../services/historyService.js";
import { buildRewardLifecycleMetadata } from "../lib/rewardLifecycleMetadata.js";
import { changeTickets } from "../services/ticketLedger.js";

/**
 * GET /families/:familyId/store-items
 * List all store items for a family
 */
export const getFamilyStoreItems = async (req: Request, res: Response) => {
  const { familyId } = req.params;

  if (!familyId) {
    return res.status(400).json({ error: "MISSING_FAMILY_ID" });
  }

  try {
    await assertFamilyMember(req, familyId);

    const items = await prisma.storeItem.findMany({
      where: { familyId },
      orderBy: { createdAt: "desc" },
    });

    return res.json(items);
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("getFamilyStoreItems error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

/**
 * POST /families/:familyId/store-items
 * Create a new store item
 */
export const createStoreItem = async (req: Request, res: Response) => {
  const { familyId } = req.params;
  let { title, cost, imageUrl, productUrl, description, notifyUserIds } = req.body;

  if (!familyId) {
    return res.status(400).json({ error: "MISSING_FAMILY_ID" });
  }
  if (!title || typeof cost !== "number" || cost < 0) {
    return res.status(400).json({ error: "MISSING_FIELDS" });
  }

  try {
    const user = await assertFamilyMember(req, familyId);
    assertParent(user);

    imageUrl = await resolveImageInput(imageUrl, {
      familyId,
      uploaderId: user.id,
      kind: "STORE_ITEM",
      allowExternal: true,
    });

    const item = await prisma.storeItem.create({
      data: {
        familyId,
        title,
        cost,
        imageUrl: imageUrl ?? null,
        productUrl: productUrl ?? null,
        description: description ?? null,
      },
    });

    const selectedNotifyUserIds = Array.isArray(notifyUserIds)
      ? [...new Set(notifyUserIds.filter((id: unknown): id is string => typeof id === "string"))]
      : [];

    if (selectedNotifyUserIds.length > 0) {
      const recipients = await prisma.user.findMany({
        where: {
          id: { in: selectedNotifyUserIds },
          familyId,
        },
        select: {
          id: true,
          displayName: true,
        },
      });

      // Keep push body concise while still including item details.
      const rawDetails = item.description?.trim()
        ? `${item.title} is now in the store for ${item.cost} tickets. ${item.description.trim()}`
        : `${item.title} is now in the store for ${item.cost} tickets.`;
      const pushBody = rawDetails.length > 160 ? `${rawDetails.slice(0, 157)}...` : rawDetails;

      for (const recipient of recipients) {
        await addNotification({
          userId: recipient.id,
          message: `New store item: "${item.title}" (${item.cost} tickets)`,
        });

        try {
          await sendPushToUser(recipient.id, {
            title: "New Store Item Added",
            body: pushBody,
            tag: `store-item-${item.id}`,
            type: "STORE_ITEM_ADDED",
            familyId,
            itemId: item.id,
            url: "/?view=wallet&walletTab=store",
          });
        } catch (pushErr) {
          console.warn(
            "createStoreItem push failed for user:",
            recipient.id,
            pushErr
          );
        }
      }
    }

    const event: SseEvent = {
      type: "STORE_ITEM_ADDED",
      familyId,
      itemId: item.id,
      timestamp: Date.now(),
    };
    broadcastToFamily(familyId, event);

    return res.status(201).json(item);
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("createStoreItem error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

/**
 * PUT /store-items/:id
 * Update a store item
 */
export const updateStoreItem = async (req: Request, res: Response) => {
  const { id } = req.params;
  let { title, cost, imageUrl, productUrl, description } = req.body;

  if (!id) {
    return res.status(400).json({ error: "MISSING_ITEM_ID" });
  }

  try {
    const existingItem = await prisma.storeItem.findUnique({
      where: { id },
      select: { familyId: true, imageUrl: true },
    });

    if (!existingItem) {
      return res.status(404).json({ error: "ITEM_NOT_FOUND" });
    }

    const user = await assertFamilyMember(req, existingItem.familyId);
    assertParent(user);

    imageUrl = await resolveImageInput(imageUrl, {
      familyId: existingItem.familyId,
      uploaderId: user.id,
      kind: "STORE_ITEM",
      allowExternal: true,
    });

    const updatedItem = await prisma.storeItem.update({
      where: { id },
      data: {
        ...(title && { title }),
        ...(typeof cost === "number" && { cost }),
        ...(imageUrl !== undefined && { imageUrl }),
        ...(productUrl !== undefined && { productUrl }),
        ...(description !== undefined && { description }),
      },
    });
    if (imageUrl !== undefined && existingItem.imageUrl !== updatedItem.imageUrl) {
      await deleteMediaByUrl(existingItem.imageUrl);
    }

    const event: SseEvent = {
      type: "STORE_ITEM_UPDATED",
      familyId: existingItem.familyId,
      itemId: id,
      timestamp: Date.now(),
    };
    broadcastToFamily(existingItem.familyId, event);

    return res.json(updatedItem);
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("updateStoreItem error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

/**
 * DELETE /store-items/:id
 * Delete a store item
 */
export const deleteStoreItem = async (req: Request, res: Response) => {
  const { id } = req.params;

  if (!id) {
    return res.status(400).json({ error: "MISSING_ITEM_ID" });
  }

  try {
    const existingItem = await prisma.storeItem.findUnique({
      where: { id },
      select: { familyId: true, imageUrl: true },
    });

    if (!existingItem) {
      return res.status(404).json({ error: "ITEM_NOT_FOUND" });
    }

    const user = await assertFamilyMember(req, existingItem.familyId);
    assertParent(user);

    await prisma.storeItem.delete({
      where: { id },
    });
    await deleteMediaByUrl(existingItem.imageUrl);

    const event: SseEvent = {
      type: "STORE_ITEM_DELETED",
      familyId: existingItem.familyId,
      itemId: id,
      timestamp: Date.now(),
    };
    broadcastToFamily(existingItem.familyId, event);

    return res.json({ success: true });
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("deleteStoreItem error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

/**
 * POST /store-items/:id/purchase
 * Purchase a store item (child action)
 */
export const purchaseStoreItem = async (req: Request, res: Response) => {
  const { id } = req.params;
  const { userId } = req.body;

  if (!id) {
    return res.status(400).json({ error: "MISSING_ITEM_ID" });
  }
  if (!userId) {
    return res.status(400).json({ error: "MISSING_USER_ID" });
  }

  try {
    // Find the store item
    const item = await prisma.storeItem.findUnique({
      where: { id },
    });

    if (!item) {
      return res.status(404).json({ error: "ITEM_NOT_FOUND" });
    }

    // Find the user
    const user = await prisma.user.findUnique({
      where: { id: userId },
      select: {
        id: true,
        familyId: true,
        displayName: true,
        ticketBalance: true,
      },
    });

    if (!user) {
      return res.status(404).json({ error: "USER_NOT_FOUND" });
    }

    // Ensure item and user are in same family
    if (item.familyId !== user.familyId) {
      return res.status(403).json({ error: "FORBIDDEN" });
    }

    const requester = await assertFamilyMember(req, user.familyId);
    // Kids spend their own tickets only; parents may buy on a kid's behalf.
    if (requester.role !== "PARENT" && requester.id !== user.id) {
      return res.status(403).json({ error: "FORBIDDEN" });
    }

    // Check if user has enough tickets
    if (user.ticketBalance < item.cost) {
      return res.status(400).json({ error: "INSUFFICIENT_TICKETS" });
    }

    // Record the purchase and take the tickets together; the spend re-checks the balance
    // atomically, so two quick purchases can't overdraw.
    const { assignment, change } = await prisma.$transaction(async (tx) => {
    const assignment = await tx.assignedPrize.create({
      data: {
        familyId: user.familyId,
        userId: userId,
        assignedBy: "store_system",
        status: PrizeStatus.PENDING_APPROVAL,
        title: `STORE: ${item.title}`,
        emoji: "🛍️",
        description: `Bought from store. Link: ${item.productUrl || "N/A"}`,
        type: PrizeType.PRIVILEGE,
        themeColor: "bg-teal-100 text-teal-800 border-teal-200",
        claimedAt: new Date(),
      },
    });
    const change = item.cost > 0
      ? await changeTickets(tx, {
          userId,
          familyId: user.familyId,
          amount: -item.cost,
          reason: "STORE_PURCHASE",
          refId: assignment.id,
          requireFunds: true,
        })
      : { balanceAfter: user.ticketBalance };
    // Buying the thing you were saving for completes the goal.
    await tx.user.updateMany({
      where: { id: userId, goalStoreItemId: item.id },
      data: { goalStoreItemId: null },
    });
    return { assignment, change };
    });
    const updatedUser = { ticketBalance: change.balanceAfter };

    await addHistoryEvent({
      familyId: user.familyId,
      userId: user.id,
      userName: user.displayName,
      emoji: "🛍️",
      title: assignment.title,
      action: "STORE_PURCHASE_REQUESTED",
      assignerName: user.displayName,
      metadata: buildRewardLifecycleMetadata({
        rewardAssignmentId: assignment.id,
        rewardOrigin: "STORE_PURCHASE",
        linkedAction: "STORE_PURCHASE_REQUESTED",
        ticketCost: item.cost,
      }),
    });

    // Notify all parents
    const parents = await prisma.user.findMany({
      where: {
        familyId: user.familyId,
        role: "PARENT",
      },
      select: { id: true },
    });

    for (const parent of parents) {
      await addNotification({
        userId: parent.id,
        message: `${user.displayName} bought "${item.title}" from the store! Please fulfill.`,
      });

      // Send push notification to parent
      try {
        await sendPushToUser(parent.id, {
          title: "Store Purchase Request 🛍️",
          body: `${user.displayName} bought "${item.title}" - Please fulfill!`,
          tag: "store-purchase",
          type: "STORE_PURCHASE",
          familyId: user.familyId,
          assignmentId: assignment.id,
          url: "/?view=admin&adminTab=manage",
        });
      } catch (pushErr) {
        console.warn("purchaseStoreItem push failed for parent:", parent.id, pushErr);
      }
    }

    // Broadcast SSE event
    const event: SseEvent = {
      type: "STORE_PURCHASE",
      familyId: user.familyId,
      userId: userId,
      itemId: id,
      assignmentId: assignment.id,
      newBalance: updatedUser.ticketBalance,
      timestamp: Date.now(),
    };
    broadcastToFamily(user.familyId, event);

    return res.json({
      success: true,
      ticketBalance: updatedUser.ticketBalance,
      assignmentId: assignment.id,
    });
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("purchaseStoreItem error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};
