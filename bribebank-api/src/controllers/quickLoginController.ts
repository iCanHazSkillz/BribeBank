import crypto from "crypto";
import type { Request, Response } from "express";
import jwt from "jsonwebtoken";
import { prisma } from "../lib/prisma.js";
import { config } from "../config.js";

function signToken(userId: string, sessionVersion: number) {
  return jwt.sign({ userId, sessionVersion }, config.jwtSecret, { expiresIn: "7d" });
}

function nowPlus(ms: number) {
  return new Date(Date.now() + ms);
}

function getDeviceKeyId(req: Request): string | null {
  const raw = req.headers["x-device-key-id"];
  if (typeof raw === "string" && raw.trim()) {
    return raw.trim();
  }
  return null;
}

function hashDeviceToken(token: string): string {
  return crypto.createHash("sha256").update(token).digest("hex");
}

async function getAuthedUser(req: Request) {
  if (!req.userId) return null;
  return prisma.user.findUnique({
    where: { id: req.userId },
    select: {
      id: true,
      sessionVersion: true,
      username: true,
      displayName: true,
      quickLoginPromptSeenAt: true,
    },
  });
}

// GET /auth/quick-login/status
export const getQuickLoginStatus = async (req: Request, res: Response) => {
  try {
    const user = await getAuthedUser(req);
    if (!user) {
      return res.status(401).json({ error: "UNAUTHENTICATED" });
    }

    const deviceTokenCount = await prisma.authDeviceToken.count({
      where: { userId: user.id, revokedAt: null },
    });

    const hasDeviceTokenMethod = deviceTokenCount > 0;
    const setupPromptSeen = !!user.quickLoginPromptSeenAt;

    return res.json({
      hasDeviceTokenMethod,
      setupPromptSeen,
      needsInitialSetupPrompt: !hasDeviceTokenMethod && !setupPromptSeen,
    });
  } catch (err) {
    console.error("getQuickLoginStatus error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

// POST /auth/quick-login/prompt-seen
export const markQuickLoginPromptSeen = async (req: Request, res: Response) => {
  try {
    const user = await getAuthedUser(req);
    if (!user) {
      return res.status(401).json({ error: "UNAUTHENTICATED" });
    }

    await prisma.user.update({
      where: { id: user.id },
      data: {
        quickLoginPromptSeenAt: new Date(),
      },
    });

    return res.status(204).send();
  } catch (err) {
    console.error("markQuickLoginPromptSeen error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

// POST /auth/device-token/create
export const createDeviceToken = async (req: Request, res: Response) => {
  try {
    const user = await getAuthedUser(req);
    if (!user) {
      return res.status(401).json({ error: "UNAUTHENTICATED" });
    }

    const { deviceKeyId } = req.body as { deviceKeyId?: string };
    if (!deviceKeyId || typeof deviceKeyId !== "string" || !deviceKeyId.trim()) {
      return res.status(400).json({ error: "MISSING_DEVICE_KEY_ID" });
    }

    const normalizedDeviceKeyId = deviceKeyId.trim();
    const rawToken = crypto.randomBytes(32).toString("base64url");
    const tokenHash = hashDeviceToken(rawToken);

    await prisma.$transaction(async (tx) => {
      await tx.authDeviceToken.updateMany({
        where: {
          userId: user.id,
          deviceKeyId: normalizedDeviceKeyId,
          revokedAt: null,
        },
        data: {
          revokedAt: new Date(),
        },
      });

      await tx.authDeviceToken.create({
        data: {
          userId: user.id,
          tokenHash,
          deviceKeyId: normalizedDeviceKeyId,
        },
      });
    });

    return res.status(201).json({
      token: rawToken,
      deviceKeyId: normalizedDeviceKeyId,
    });
  } catch (err) {
    console.error("createDeviceToken error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

// POST /auth/device-token/login
export const loginWithDeviceToken = async (req: Request, res: Response) => {
  try {
    const { token } = req.body as { token?: string };
    if (!token || typeof token !== "string") {
      return res.status(400).json({ error: "MISSING_TOKEN" });
    }

    const tokenHash = hashDeviceToken(token);
    const authToken = await prisma.authDeviceToken.findFirst({
      where: {
        tokenHash,
        revokedAt: null,
      },
      include: {
        user: {
          select: {
            id: true,
            sessionVersion: true,
          },
        },
      },
    });

    if (!authToken) {
      return res.status(401).json({ error: "INVALID_DEVICE_TOKEN" });
    }

    await prisma.authDeviceToken.update({
      where: { id: authToken.id },
      data: { lastUsedAt: new Date() },
    });

    return res.json({
      token: signToken(authToken.user.id, authToken.user.sessionVersion),
    });
  } catch (err) {
    console.error("loginWithDeviceToken error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

// GET /auth/device-token/current/status
export const getCurrentDeviceTokenStatus = async (req: Request, res: Response) => {
  try {
    const user = await getAuthedUser(req);
    if (!user) {
      return res.status(401).json({ error: "UNAUTHENTICATED" });
    }

    const deviceKeyId = getDeviceKeyId(req);
    if (!deviceKeyId) {
      return res.status(400).json({ error: "MISSING_DEVICE_KEY_ID" });
    }

    const active = await prisma.authDeviceToken.findFirst({
      where: {
        userId: user.id,
        deviceKeyId,
        revokedAt: null,
      },
      select: { id: true },
    });

    return res.json({
      hasActiveToken: !!active,
    });
  } catch (err) {
    console.error("getCurrentDeviceTokenStatus error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

// DELETE /auth/device-token/current
export const revokeCurrentDeviceToken = async (req: Request, res: Response) => {
  try {
    const user = await getAuthedUser(req);
    if (!user) {
      return res.status(401).json({ error: "UNAUTHENTICATED" });
    }

    const deviceKeyId = getDeviceKeyId(req);
    if (!deviceKeyId) {
      return res.status(400).json({ error: "MISSING_DEVICE_KEY_ID" });
    }

    await prisma.authDeviceToken.updateMany({
      where: {
        userId: user.id,
        deviceKeyId,
        revokedAt: null,
      },
      data: {
        revokedAt: new Date(),
      },
    });

    return res.status(204).send();
  } catch (err) {
    console.error("revokeCurrentDeviceToken error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};
