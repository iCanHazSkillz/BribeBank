import { Request, Response } from "express";
import { prisma } from "../lib/prisma.js";
import { changeTickets } from "../services/ticketLedger.js";
import { assertFamilyMember, assertParent } from "../lib/authHelpers.js";
import { broadcastToFamily } from "../realtime/eventBus.js";
import { SseEvent } from "../types/sseEvents.js";
import { addHistoryEvent } from "../services/historyService.js";
import { addNotification } from "../services/notificationService.js";
import { PrizeStatus, PrizeType } from "@prisma/client";
import { getEffectiveTimezone, isValidIanaTimezone } from "../lib/timezone.js";
import { assertOwner, ownerIdOf } from "../lib/familyRules.js";

/**
 * GET /families/:familyId/wheel-segments
 * Get all wheel segments for a family
 */
export const getWheelSegments = async (req: Request, res: Response) => {
  const { familyId } = req.params;

  if (!familyId) {
    return res.status(400).json({ error: "MISSING_FAMILY_ID" });
  }

  try {
    await assertFamilyMember(req, familyId);

    const segments = await prisma.wheelSegment.findMany({
      where: { familyId },
      orderBy: { createdAt: "asc" },
    });

    return res.json(segments);
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("getWheelSegments error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

/**
 * GET /families/:familyId/wheel-config
 * Get wheel configuration (spin cost)
 */
export const getWheelConfig = async (req: Request, res: Response) => {
  const { familyId } = req.params;

  if (!familyId) {
    return res.status(400).json({ error: "MISSING_FAMILY_ID" });
  }

  try {
    await assertFamilyMember(req, familyId);

    const family = await prisma.family.findUnique({
      where: { id: familyId },
      select: { wheelSpinCost: true, ticketConversionRate: true, timezone: true },
    });

    if (!family) {
      return res.status(404).json({ error: "FAMILY_NOT_FOUND" });
    }

    const effectiveTimezone = getEffectiveTimezone(family.timezone);
    return res.json({
      spinCost: family.wheelSpinCost,
      ticketConversionRate: family.ticketConversionRate,
      timezone: effectiveTimezone,
      timezoneSource: family.timezone ? "FAMILY" : "CONTAINER_DEFAULT",
    });
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("getWheelConfig error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

/**
 * PUT /families/:familyId/wheel-segments
 * Update all wheel segments (parent only)
 */
export const updateWheelSegments = async (req: Request, res: Response) => {
  const { familyId } = req.params;
  const { segments, spinCost } = req.body;

  if (!familyId) {
    return res.status(400).json({ error: "MISSING_FAMILY_ID" });
  }

  if (!Array.isArray(segments)) {
    return res.status(400).json({ error: "INVALID_SEGMENTS" });
  }

  try {
    const user = await assertFamilyMember(req, familyId);
    assertParent(user);

    // Validate probabilities sum to ~1.0
    const totalProb = segments.reduce((sum, s) => sum + (s.prob || 0), 0);
    if (Math.abs(totalProb - 1.0) > 0.01) {
      return res
        .status(400)
        .json({ error: "PROBABILITIES_MUST_SUM_TO_ONE" });
    }

    // Replace the segments (and the spin cost) in one transaction, so a failure or a spin in
    // the middle never sees an empty or half-written wheel.
    const createdSegments = await prisma.$transaction(async (tx) => {
      await tx.wheelSegment.deleteMany({
        where: { familyId },
      });

      // Create segments sequentially to preserve order
      const created = [];
      for (let i = 0; i < segments.length; i++) {
        const seg = segments[i];
        created.push(
          await tx.wheelSegment.create({
            data: {
              familyId,
              label: seg.label,
              color: seg.color,
              prob: seg.prob || 0.1,
            },
          })
        );
      }

      // Update spin cost if provided
      if (typeof spinCost === "number" && spinCost >= 0) {
        await tx.family.update({
          where: { id: familyId },
          data: { wheelSpinCost: spinCost },
        });
      }
      return created;
    });

    // Broadcast update
    const event: SseEvent = {
      type: "WALLET_UPDATE",
      familyId,
      reason: "WHEEL_UPDATED",
      timestamp: Date.now(),
    };
    broadcastToFamily(familyId, event);

    return res.json({
      segments: createdSegments,
      spinCost: spinCost ?? (await prisma.family.findUnique({
        where: { id: familyId },
        select: { wheelSpinCost: true }
      }))?.wheelSpinCost
    });
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("updateWheelSegments error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

/**
 * POST /families/:familyId/wheel-segments/reset
 * Reset wheel to default segments (parent only)
 */
export const resetWheelSegments = async (req: Request, res: Response) => {
  const { familyId } = req.params;

  if (!familyId) {
    return res.status(400).json({ error: "MISSING_FAMILY_ID" });
  }

  try {
    const user = await assertFamilyMember(req, familyId);
    assertParent(user);

    const DEFAULT_SEGMENTS = [
      { label: "Not this time", color: "#9CA3AF", prob: 0.2 },
      { label: "30 Minute Screen Time", color: "#60A5FA", prob: 0.1 },
      { label: "Pick supper", color: "#F472B6", prob: 0.1 },
      { label: "Free Pop", color: "#818CF8", prob: 0.1 },
      { label: "Candy Run", color: "#FCD34D", prob: 0.1 },
      { label: "Date Night", color: "#9CA3AF", prob: 0.1 },
      { label: "1 Hour Screen Time", color: "#34D399", prob: 0.1 },
      { label: "Movie Night", color: "#A78BFA", prob: 0.1 },
      { label: "JACKPOT - $20", color: "#EF4444", prob: 0.1 },
    ];

    await prisma.wheelSegment.deleteMany({
      where: { familyId },
    });

    const segments = await Promise.all(
      DEFAULT_SEGMENTS.map((seg) =>
        prisma.wheelSegment.create({
          data: {
            familyId,
            ...seg,
          },
        })
      )
    );

    // Broadcast update
    const event: SseEvent = {
      type: "WALLET_UPDATE",
      familyId,
      reason: "WHEEL_RESET",
      timestamp: Date.now(),
    };
    broadcastToFamily(familyId, event);

    return res.json(segments);
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("resetWheelSegments error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

/**
 * POST /families/:familyId/wheel-segments/spin
 * Spin the wheel
 */
export const spinWheel = async (req: Request, res: Response) => {
  const { familyId } = req.params;
  const { userId } = req.body;

  if (!familyId || !userId) {
    return res.status(400).json({ error: "MISSING_PARAMETERS" });
  }

  try {
    const requester = await assertFamilyMember(req, familyId);
    // Kids spend their own tickets only; parents may spin on a kid's behalf.
    if (requester.role !== "PARENT" && requester.id !== userId) {
      return res.status(403).json({ error: "FORBIDDEN" });
    }

    // Get family config
    const family = await prisma.family.findUnique({
      where: { id: familyId },
      select: { wheelSpinCost: true },
    });

    if (!family) {
      return res.status(404).json({ error: "FAMILY_NOT_FOUND" });
    }

    const spinCost = family.wheelSpinCost;

    // Get user
    const user = await prisma.user.findUnique({
      where: { id: userId },
    });

    if (!user || user.familyId !== familyId) {
      return res.status(404).json({ error: "USER_NOT_FOUND" });
    }

    // Check ticket balance
    if (user.ticketBalance < spinCost) {
      return res.status(400).json({ error: "INSUFFICIENT_TICKETS" });
    }

    // Get segments
    const segments = await prisma.wheelSegment.findMany({
      where: { familyId },
      orderBy: { createdAt: "asc" },
    });

    if (segments.length === 0) {
      return res.status(400).json({ error: "NO_WHEEL_SEGMENTS" });
    }

    // Deduct tickets (re-checks the balance atomically)
    if (spinCost > 0) {
      await changeTickets(prisma, {
        userId,
        familyId,
        amount: -spinCost,
        reason: "WHEEL_SPIN",
        requireFunds: true,
      });
    }

    // Pick winner based on probability
    const rand = Math.random();
    let cumulative = 0;
    let winner = segments[0];
    let winnerIndex = 0;

    for (let i = 0; i < segments.length; i++) {
      const seg = segments[i];
      cumulative += seg.prob;
      if (rand <= cumulative) {
        winner = seg;
        winnerIndex = i;
        break;
      }
    }

    // Check if this is a losing spin
    const isLosingSpin = winner.label.toLowerCase().includes("try again") || 
                        winner.label.toLowerCase().includes("not this time");

    // Determine emoji for prize (map common prize names to emojis)
    const getEmojiForPrize = (label: string): string => {
      const lower = label.toLowerCase();
      if (lower.includes("screen") || lower.includes("tv")) return "📺";
      if (lower.includes("candy")) return "🍬";
      if (lower.includes("pop") || lower.includes("soda")) return "🥤";
      if (lower.includes("movie")) return "🎬";
      if (lower.includes("money") || lower.includes("$")) return "💵";
      if (lower.includes("supper") || lower.includes("dinner")) return "🍽️";
      if (lower.includes("date")) return "❤️";
      if (lower.includes("not")) return "❌";
      return "🎁";
    };

    const emoji = getEmojiForPrize(winner.label);

    if (!isLosingSpin) {
      await addNotification({
        userId,
        message: `You spun the wheel and won: ${winner.label}!`,
      });
    }

    // Every spin goes in history with what it cost, so the activity feed can show the spend.
    await addHistoryEvent({
      familyId,
      userId,
      userName: user.displayName,
      emoji: isLosingSpin ? "🎡" : emoji,
      title: winner.label,
      action: isLosingSpin ? "WHEEL_SPIN_LOST" : "WHEEL_SPIN_WON",
      assignerName: "Prize Wheel",
      metadata: JSON.stringify({ version: 1, lifecycleType: "WHEEL", ticketCost: spinCost }),
    });

    // If not "Try Again", create prize assignment
    if (!isLosingSpin) {
      await prisma.assignedPrize.create({
        data: {
          familyId,
          userId,
          assignedBy: "Prize Wheel",
          status: PrizeStatus.AVAILABLE,
          title: winner.label,
          emoji,
          description: `Won from Prize Wheel!`,
          type: PrizeType.PRIVILEGE,
          themeColor: "prize-wheel-gradient",
        },
      });
    }

    // Broadcast update
    const event: SseEvent = {
      type: "WALLET_UPDATE",
      familyId,
      reason: "WHEEL_SPIN",
      timestamp: Date.now(),
    };
    broadcastToFamily(familyId, event);

    const updatedUser = await prisma.user.findUnique({
      where: { id: userId },
      select: { ticketBalance: true },
    });

    return res.json({
      won: !isLosingSpin,
      prize: winner.label,
      emoji,
      newBalance: updatedUser?.ticketBalance || 0,
      segmentIndex: winnerIndex,
    });
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("spinWheel error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

/**
 * PUT /families/:familyId/ticket-conversion-rate
 * Update the ticket to dollar conversion rate (parent only)
 */
export const updateTicketConversionRate = async (req: Request, res: Response) => {
  const { familyId } = req.params;
  const { conversionRate } = req.body;

  if (!familyId) {
    return res.status(400).json({ error: "MISSING_FAMILY_ID" });
  }

  if (typeof conversionRate !== "number" || conversionRate < 1) {
    return res.status(400).json({ error: "Invalid conversion rate. Must be a number >= 1" });
  }

  try {
    const user = await assertFamilyMember(req, familyId);
    assertParent(user);
    // A family-level setting: the owner's to change.
    assertOwner(user, await ownerIdOf(prisma, familyId));

    const updated = await prisma.family.update({
      where: { id: familyId },
      data: { ticketConversionRate: conversionRate },
      select: { ticketConversionRate: true },
    });

    // Broadcast update
    const event: SseEvent = {
      type: "WALLET_UPDATE",
      familyId,
      reason: "CONVERSION_RATE_UPDATED",
      timestamp: Date.now(),
    };
    broadcastToFamily(familyId, event);

    return res.json({ conversionRate: updated.ticketConversionRate });
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("updateTicketConversionRate error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

/**
 * PUT /families/:familyId/timezone
 * Update family timezone (parent only)
 */
export const updateFamilyTimezone = async (req: Request, res: Response) => {
  const { familyId } = req.params;
  const { timezone } = req.body as { timezone?: string };

  if (!familyId) {
    return res.status(400).json({ error: "MISSING_FAMILY_ID" });
  }

  if (!timezone || typeof timezone !== "string") {
    return res.status(400).json({ error: "MISSING_TIMEZONE" });
  }

  if (!isValidIanaTimezone(timezone)) {
    return res.status(400).json({ error: "INVALID_TIMEZONE" });
  }

  try {
    const user = await assertFamilyMember(req, familyId);
    assertParent(user);
    // A family-level setting: the owner's to change.
    assertOwner(user, await ownerIdOf(prisma, familyId));

    const updated = await prisma.family.update({
      where: { id: familyId },
      data: { timezone },
      select: { timezone: true },
    });

    const event: SseEvent = {
      type: "WALLET_UPDATE",
      familyId,
      reason: "FAMILY_SETTINGS_UPDATED",
      timestamp: Date.now(),
    };
    broadcastToFamily(familyId, event);

    return res.json({
      timezone: updated.timezone,
      timezoneSource: "FAMILY",
    });
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("updateFamilyTimezone error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};
