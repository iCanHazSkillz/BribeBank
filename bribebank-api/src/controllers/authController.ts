import { revokeDeviceTokens } from "../lib/quickLogin.js";
import { Request, Response } from "express";
import bcrypt from "bcryptjs";
import jwt from "jsonwebtoken";
import { config } from "../config.js";
import { prisma } from "../lib/prisma.js";
import { PUBLIC_USER_SELECT } from "../lib/userView.js";
import { Prisma, PrizeType, Role } from "@prisma/client";
import { assertParent, getRequestUser } from "../lib/authHelpers.js";
import { verifyRecoveryKey } from "../lib/recoveryKey.js";
import { rotateFamilyRecoveryKey } from "../services/recoveryService.js";
import {
  AccountDeletionError,
  deleteFamilyCascade,
} from "../services/accountDeletionService.js";
import { AttemptLimiter } from "../lib/attemptLimiter.js";
import { clientAddress } from "../lib/clientAddress.js";
import { isValidIanaTimezone } from "../lib/timezone.js";
import {
  JOIN_CODE_TTL_MS,
  assertOwner,
  assertPasswordLength,
  assertRoomFor,
  generateJoinCode,
  isOwner,
} from "../lib/familyRules.js";
import { serverOwnerId, useInvite } from "../services/serverInvites.js";
import { broadcastToFamily } from "../realtime/eventBus.js";

const AVATAR_COLORS = [
  "bg-indigo-500",
  "bg-emerald-500",
  "bg-amber-500",
  "bg-rose-500",
  "bg-sky-500",
  "bg-purple-500",
];

function pickAvatarColor(): string {
  const idx = Math.floor(Math.random() * AVATAR_COLORS.length);
  return AVATAR_COLORS[idx];
}

function signToken(userId: string, sessionVersion: number) {
    return jwt.sign({ userId, sessionVersion }, config.jwtSecret, { expiresIn: "7d" });
}

const ATTEMPT_WINDOW_MS = 10 * 60 * 1000;
/** Wrong passwords for one username from one address. */
const loginAttempts = new AttemptLimiter(8, ATTEMPT_WINDOW_MS);
/** Wrong logins from one address, whatever the username. Room for a family sharing one. */
const loginAttemptsByAddress = new AttemptLimiter(30, ATTEMPT_WINDOW_MS);
const forgotResetAttempts = new AttemptLimiter(8, ATTEMPT_WINDOW_MS);

function attemptKey(address: string, normalizedUsername: string) {
  return `${address} ${normalizedUsername.slice(0, 100)}`;
}

function tooManyAttempts(res: Response, waitSeconds: number) {
  res.set("Retry-After", String(waitSeconds));
  return res.status(429).json({ error: "TOO_MANY_ATTEMPTS" });
}

function isPasswordStrongEnough(password: string): boolean {
  return password.length >= 8;
}

const DEMO_REWARDS = [
  {
    title: "Choose Family Movie",
    emoji: "\uD83C\uDFAC",
    description: "You pick tonight's movie for everyone.",
    type: PrizeType.ACTIVITY,
    themeColor: "bg-blue-100 text-blue-800 border-blue-200",
  },
  {
    title: "Dessert Pass",
    emoji: "\uD83C\uDF68",
    description: "Pick a dessert for after dinner.",
    type: PrizeType.FOOD,
    themeColor: "bg-pink-100 text-pink-800 border-pink-200",
  },
  {
    title: "30 Minutes Extra Screen Time",
    emoji: "\uD83D\uDCF1",
    description: "Redeem for an extra 30 minutes of screen time.",
    type: PrizeType.PRIVILEGE,
    themeColor: "bg-purple-100 text-purple-800 border-purple-200",
  },
];

const DEMO_BOUNTIES = [
  {
    title: "After-Dinner Kitchen Reset",
    emoji: "\uD83C\uDF7D\uFE0F",
    rewardType: "TICKETS",
    rewardValue: "25",
    isFCFS: false,
    requiresPhoto: false,
    deadlineHours: 24,
    themeColor: "bg-amber-100 text-amber-800 border-amber-200",
  },
  {
    title: "Laundry Fold + Put Away",
    emoji: "\uD83E\uDDFA",
    rewardType: "CUSTOM",
    rewardValue: "Pick Friday Dessert",
    isFCFS: false,
    requiresPhoto: true,
    deadlineHours: null,
    themeColor: "bg-teal-100 text-teal-800 border-teal-200",
  },
  {
    title: "Take Out Recycling (Fast Grab)",
    emoji: "\u267B\uFE0F",
    rewardType: "CUSTOM",
    rewardValue: "15 extra minutes of gaming",
    isFCFS: true,
    requiresPhoto: false,
    deadlineHours: null,
    themeColor: "bg-green-100 text-green-800 border-green-200",
  },
];

const DEMO_WHEEL_SEGMENTS_BALANCED = [
  { label: "30 Min Screen Time", color: "#60A5FA", prob: 1 / 6 },
  { label: "Try Again", color: "#9CA3AF", prob: 1 / 6 },
  { label: "Dessert Upgrade", color: "#F472B6", prob: 1 / 6 },
  { label: "Try Again", color: "#9CA3AF", prob: 1 / 6 },
  { label: "$5 Bonus Allowance", color: "#34D399", prob: 1 / 6 },
  { label: "Try Again", color: "#9CA3AF", prob: 1 / 6 },
];

// -----------------------------------------------------
// PARENT REGISTRATION
// -----------------------------------------------------
export const registerParent = async (req: Request, res: Response) => {
  try {
    const { username, password, displayName, familyName, timezone, inviteCode } = req.body as {
      username?: string;
      password?: string;
      displayName?: string;
      familyName?: string;
      timezone?: string;
      /** From a server invite; needed only when the server is invite-only. */
      inviteCode?: string;
    };

    if (!username || !password || !displayName || !familyName) {
      return res.status(400).json({ error: "MISSING_FIELDS" });
    }

    assertPasswordLength(password);
    const normalizedUsername = username.trim().toLowerCase();

    const hashed = await bcrypt.hash(password, 10);

    const joinCode = generateJoinCode();

    const { family, user } = await prisma.$transaction(async (tx) => {
      await useInvite(tx, inviteCode);
      const family = await tx.family.create({
        data: {
          name: familyName,
          joinCode,
          joinCodeExpiry: new Date(Date.now() + JOIN_CODE_TTL_MS),
          timezone:
            typeof timezone === "string" && isValidIanaTimezone(timezone)
              ? timezone
              : null,
        },
      });

      const user = await tx.user.create({
        data: {
          familyId: family.id,
          username: normalizedUsername, // canonical lowercase
          password: hashed,
          displayName,
          role: "PARENT",
          avatarColor: pickAvatarColor(),
        },
      });
      await tx.family.update({ where: { id: family.id }, data: { ownerId: user.id } });

      // Seed starter content for first-run family experience.
      await tx.reward.createMany({
        data: DEMO_REWARDS.map((reward) => ({
          familyId: family.id,
          title: reward.title,
          emoji: reward.emoji,
          description: reward.description,
          type: reward.type,
          themeColor: reward.themeColor,
        })),
      });

      await tx.bounty.createMany({
        data: DEMO_BOUNTIES.map((bounty) => ({
          familyId: family.id,
          title: bounty.title,
          emoji: bounty.emoji,
          rewardType: bounty.rewardType,
          rewardValue: bounty.rewardValue,
          isFCFS: bounty.isFCFS,
          requiresPhoto: bounty.requiresPhoto,
          deadlineHours: bounty.deadlineHours,
          themeColor: bounty.themeColor,
        })),
      });

      for (const segment of DEMO_WHEEL_SEGMENTS_BALANCED) {
        await tx.wheelSegment.create({
          data: {
            familyId: family.id,
            label: segment.label,
            color: segment.color,
            prob: segment.prob,
          },
        });
      }

      return { family, user };
    });

    return res.json({
      message: "Parent account created",
      token: signToken(user.id, user.sessionVersion),
      joinCode,
    });
  } catch (err: unknown) {
    if (isHttpError(err)) {
      return res.status(err.status).json({ error: err.error });
    }
    if (err instanceof Prisma.PrismaClientKnownRequestError) {
      // Unique constraint violation on username
      if (err.code === "P2002") {
        return res.status(409).json({ error: "USERNAME_TAKEN" });
      }
    }

    console.error("Unhandled error in registerParent:", err);
    return res.status(500).json({ error: "Internal server error" });
  }
};



// -----------------------------------------------------
// LOGIN
// -----------------------------------------------------
export const login = async (req: Request, res: Response) => {
  let giveBackAttempt = () => {};
  try {
    const { username, password } = req.body as {
      username?: string;
      password?: string;
    };

    if (!username || !password) {
      return res.status(400).json({ error: "MISSING_CREDENTIALS" });
    }

    const normalizedUsername = username.trim().toLowerCase();

    const address = clientAddress(req);
    const key = attemptKey(address, normalizedUsername);
    const addressWait = loginAttemptsByAddress.take(address);
    if (addressWait > 0) return tooManyAttempts(res, addressWait);
    const wait = loginAttempts.take(key);
    if (wait > 0) {
      // Already refused for this username, so it doesn't use up the address's attempts too.
      loginAttemptsByAddress.giveBack(address);
      return tooManyAttempts(res, wait);
    }
    giveBackAttempt = () => {
      loginAttemptsByAddress.giveBack(address);
      loginAttempts.giveBack(key);
    };

    const user = await prisma.user.findUnique({
      where: { username: normalizedUsername }, // <-- field is `username`
    });

    if (!user) {
      return res.status(400).json({ error: "Invalid credentials" });
    }

    const valid = await bcrypt.compare(password, user.password);
    if (!valid) {
      return res.status(400).json({ error: "Invalid credentials" });
    }

    loginAttemptsByAddress.giveBack(address);
    loginAttempts.clear(key);

    return res.json({
      token: signToken(user.id, user.sessionVersion),
    });
  } catch (err) {
    giveBackAttempt();
    console.error("login error:", err);
    return res.status(400).json({ error: "Login failed" });
  }
};


// -----------------------------------------------------
// CHILD JOIN
// -----------------------------------------------------
export const joinFamily = async (req: Request, res: Response) => {
  try {
    const { joinCode, username, password, displayName } = req.body as {
      joinCode?: string;
      username?: string;
      password?: string;
      displayName?: string;
    };

    if (!joinCode || !username || !password || !displayName) {
      return res.status(400).json({ error: "MISSING_FIELDS" });
    }

    assertPasswordLength(password);
    const normalizedJoinCode = joinCode.trim().toUpperCase();
    const normalizedUsername = username.trim().toLowerCase();
    const now = new Date();

    // One field, two codes: the kid code, or the parent code only the owner hands out.
    const family = await prisma.family.findFirst({
      where: {
        OR: [
          { joinCode: normalizedJoinCode, joinCodeExpiry: { gt: now } },
          { parentJoinCode: normalizedJoinCode, parentJoinCodeExpiry: { gt: now } },
        ],
      },
    });

    if (!family) {
      return res
        .status(400)
        .json({ error: "Invalid or expired join code" });
    }
    const role = family.parentJoinCode === normalizedJoinCode ? Role.PARENT : Role.CHILD;

    const hashed = await bcrypt.hash(password, 10);

    const user = await prisma.$transaction(async (tx) => {
      await assertRoomFor(tx, family.id, role);
      return tx.user.create({
        data: {
          familyId: family.id,
          username: normalizedUsername, // <-- canonical lowercase
          password: hashed,
          displayName,
          role,
          avatarColor: pickAvatarColor(),
        },
      });
    });

    broadcastToFamily(family.id, {
      type: "WALLET_UPDATE",
      familyId: family.id,
      reason: "FAMILY_MEMBERS_UPDATED",
      timestamp: Date.now(),
    });

    return res.json({
      message: role === Role.PARENT ? "Parent account created" : "Child account created",
      token: signToken(user.id, user.sessionVersion),
      familyName: family.name,
      role,
    });
  } catch (err: unknown) {
    if (isHttpError(err)) {
      return res.status(err.status).json({ error: err.error });
    }
    if (err instanceof Prisma.PrismaClientKnownRequestError) {
      if (err.code === "P2002") {
        // unique constraint violation (likely username)
        return res.status(409).json({ error: "USERNAME_TAKEN" });
      }
    }

    console.error("joinFamily error:", err);
    return res.status(400).json({ error: "Child registration failed" });
  }
};

// -----------------------------------------------------
// REGENERATE CODE
// -----------------------------------------------------
export const regenerateCode = async (req: Request, res: Response) => {
    try {
        if (!req.userId) return res.status(401).json({ error: "Unauthorized" });

        const user = await prisma.user.findUnique({
            where: { id: req.userId },
            include: { family: { select: { ownerId: true } } },
        });

        if (!user || user.role !== "PARENT") {
            return res.status(403).json({ error: "Unauthorized" });
        }

        // `role: "PARENT"` renews the code that adds a parent; only the owner has that one.
        const forParent = req.body?.role === "PARENT";
        if (forParent && !isOwner(user, user.family.ownerId)) {
            return res.status(403).json({ error: "OWNER_ONLY" });
        }

        const expires = new Date(Date.now() + JOIN_CODE_TTL_MS);
        // Codes are unique across both columns; a clash is astronomically rare, but retry anyway.
        for (let attempt = 0; attempt < 5; attempt++) {
            const newCode = generateJoinCode();
            const taken = await prisma.family.findFirst({
                where: { OR: [{ joinCode: newCode }, { parentJoinCode: newCode }] },
                select: { id: true },
            });
            if (taken) continue;
            const family = await prisma.family.update({
                where: { id: user.familyId },
                data: forParent
                    ? { parentJoinCode: newCode, parentJoinCodeExpiry: expires }
                    : { joinCode: newCode, joinCodeExpiry: expires },
            });
            return res.json(
                forParent
                    ? { joinCode: family.parentJoinCode, expires: family.parentJoinCodeExpiry, role: "PARENT" }
                    : { joinCode: family.joinCode, expires: family.joinCodeExpiry, role: "CHILD" }
            );
        }
        return res.status(500).json({ error: "Failed to regenerate code" });
    } catch {
        return res.status(400).json({ error: "Failed to regenerate code" });
    }
};

// -----------------------------------------------------
// ME
// -----------------------------------------------------
export const getMe = async (req: Request, res: Response) => {
    try {
        if (!req.userId) return res.status(401).json({ error: "Unauthorized" });

        const user = await prisma.user.findUnique({
            where: { id: req.userId },
            select: {
                ...PUBLIC_USER_SELECT,
                family: {
                    select: {
                        id: true, name: true, joinCode: true, joinCodeExpiry: true, ownerId: true,
                        parentJoinCode: true, parentJoinCodeExpiry: true,
                    },
                },
            },
        });
        if (!user) return res.status(404).json({ error: "NOT_FOUND" });

        // Join codes are for parents; the parent code only for the owner (it makes parents).
        const { parentJoinCode, parentJoinCodeExpiry, joinCode, joinCodeExpiry, ...family } = user.family;
        const owner = isOwner(user, family.ownerId);
        const runsServer = user.role === Role.PARENT && (await serverOwnerId()) === user.id;
        return res.json({
            ...user,
            // Runs this server: may invite other families to it.
            serverOwner: runsServer,
            family: {
                ...family,
                ...(user.role === Role.PARENT ? { joinCode, joinCodeExpiry } : {}),
                ...(owner ? { parentJoinCode, parentJoinCodeExpiry } : {}),
            },
        });
    } catch {
        return res.status(400).json({ error: "Failed" });
    }
};

// -----------------------------------------------------
// RECOVERY KEY STATUS (PARENT ONLY)
// -----------------------------------------------------
export const getRecoveryKeyStatus = async (req: Request, res: Response) => {
  try {
    const requester = await getRequestUser(req);
    if (!requester) {
      return res.status(401).json({ error: "UNAUTHENTICATED" });
    }
    assertParent(requester);

    const family = await prisma.family.findUnique({
      where: { id: requester.familyId },
      select: {
        passwordRecoveryKeyHash: true,
        passwordRecoveryKeyUpdatedAt: true,
      },
    });

    if (!family) {
      return res.status(404).json({ error: "FAMILY_NOT_FOUND" });
    }

    return res.json({
      configured: !!family.passwordRecoveryKeyHash,
      updatedAt: family.passwordRecoveryKeyUpdatedAt,
    });
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }
    console.error("getRecoveryKeyStatus error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

// -----------------------------------------------------
// REGENERATE RECOVERY KEY (PARENT ONLY)
// -----------------------------------------------------
export const regenerateRecoveryKey = async (req: Request, res: Response) => {
  try {
    const requester = await getRequestUser(req);
    if (!requester) {
      return res.status(401).json({ error: "UNAUTHENTICATED" });
    }
    assertParent(requester);
    assertOwner(requester, (await prisma.family.findUnique({ where: { id: requester.familyId }, select: { ownerId: true } }))?.ownerId);

    const { recoveryKey, updatedAt } = await rotateFamilyRecoveryKey(
      requester.familyId
    );

    return res.json({
      recoveryKey,
      updatedAt,
    });
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }
    console.error("regenerateRecoveryKey error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

// -----------------------------------------------------
// DELETE CURRENT FAMILY (PARENT ONLY)
// -----------------------------------------------------
export const deleteCurrentFamily = async (req: Request, res: Response) => {
  try {
    const requester = await getRequestUser(req);
    if (!requester) {
      return res.status(401).json({ error: "UNAUTHENTICATED" });
    }
    assertParent(requester);
    assertOwner(requester, (await prisma.family.findUnique({ where: { id: requester.familyId }, select: { ownerId: true } }))?.ownerId);

    await deleteFamilyCascade(requester.familyId, {
      source: "APP_USER",
      actorUserId: requester.id,
    });

    return res.status(204).send();
  } catch (err: any) {
    if (err instanceof AccountDeletionError) {
      return res.status(err.status).json({ error: err.code });
    }
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }
    console.error("deleteCurrentFamily error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

// -----------------------------------------------------
// FORGOT PASSWORD RESET (PUBLIC)
// -----------------------------------------------------
export const resetForgottenPassword = async (req: Request, res: Response) => {
  let giveBackAttempt = () => {};
  try {
    const { username, recoveryKey, newPassword } = req.body as {
      username?: string;
      recoveryKey?: string;
      newPassword?: string;
    };

    if (!username || !recoveryKey || !newPassword) {
      return res.status(400).json({ error: "MISSING_FIELDS" });
    }
    if (!isPasswordStrongEnough(newPassword)) {
      return res.status(400).json({ error: "WEAK_PASSWORD" });
    }

    const normalizedUsername = username.trim().toLowerCase();
    const key = attemptKey(clientAddress(req), normalizedUsername);
    const wait = forgotResetAttempts.take(key);
    if (wait > 0) return tooManyAttempts(res, wait);
    giveBackAttempt = () => forgotResetAttempts.giveBack(key);

    const invalidResponse = () =>
      res.status(400).json({ error: "INVALID_RECOVERY_CREDENTIALS" });

    const user = await prisma.user.findUnique({
      where: { username: normalizedUsername },
      select: {
        id: true,
        familyId: true,
        role: true,
      },
    });

    if (!user || user.role !== Role.PARENT) {
      return invalidResponse();
    }

    const family = await prisma.family.findUnique({
      where: { id: user.familyId },
      select: {
        passwordRecoveryKeyHash: true,
      },
    });

    const validKey = await verifyRecoveryKey(
      recoveryKey.trim().toUpperCase(),
      family?.passwordRecoveryKeyHash
    );
    if (!validKey) {
      return invalidResponse();
    }

    const hashedPassword = await bcrypt.hash(newPassword, 10);
    const { recoveryKey: newRecoveryKey, updatedAt } =
      await rotateFamilyRecoveryKey(user.familyId);

    await prisma.user.update({
      where: { id: user.id },
      data: {
        password: hashedPassword,
        sessionVersion: { increment: 1 },
      },
    });
    await revokeDeviceTokens(prisma, user.id);

    forgotResetAttempts.clear(key);

    return res.json({
      message: "PASSWORD_RESET_SUCCESS",
      newRecoveryKey,
      rotatedAt: updatedAt,
    });
  } catch (err) {
    giveBackAttempt();
    console.error("resetForgottenPassword error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

// -----------------------------------------------------
// HAND THE FAMILY TO ANOTHER PARENT (OWNER ONLY)
// -----------------------------------------------------
export const transferOwnership = async (req: Request, res: Response) => {
  try {
    const requester = await getRequestUser(req);
    if (!requester) {
      return res.status(401).json({ error: "UNAUTHENTICATED" });
    }
    const { userId } = req.body as { userId?: string };
    if (!userId) {
      return res.status(400).json({ error: "MISSING_FIELDS" });
    }

    const family = await prisma.family.findUnique({
      where: { id: requester.familyId },
      select: { ownerId: true },
    });
    assertOwner(requester, family?.ownerId);

    const target = await prisma.user.findUnique({ where: { id: userId } });
    if (!target || target.familyId !== requester.familyId) {
      return res.status(404).json({ error: "NOT_FOUND" });
    }
    if (target.role !== Role.PARENT) {
      return res.status(400).json({ error: "OWNER_MUST_BE_PARENT" });
    }

    // Conditional, so two hand-overs at once can't both win.
    const moved = await prisma.family.updateMany({
      where: { id: requester.familyId, ownerId: requester.id },
      data: { ownerId: target.id },
    });
    if (moved.count === 0) {
      return res.status(409).json({ error: "OWNER_CHANGED" });
    }

    broadcastToFamily(requester.familyId, {
      type: "WALLET_UPDATE",
      familyId: requester.familyId,
      reason: "FAMILY_SETTINGS_UPDATED",
      timestamp: Date.now(),
    });
    return res.json({ ownerId: target.id });
  } catch (err: unknown) {
    if (isHttpError(err)) {
      return res.status(err.status).json({ error: err.error });
    }
    console.error("transferOwnership error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

function isHttpError(err: unknown): err is { status: number; error: string } {
  return !!err && typeof err === "object" && "status" in err && "error" in err;
}
