// src/controllers/pushController.ts
import { Request, Response } from "express";
import { prisma } from "../lib/prisma.js";

/**
 * POST /push/fcm/register { token, deviceName? }
 * Idempotent: a token moves to whoever registered it last (shared phone, new sign-in).
 */
export const registerFcmToken = async (req: Request, res: Response) => {
  const userId = req.userId;
  if (!userId) return res.status(401).json({ error: "UNAUTHENTICATED" });

  const { token, deviceName } = req.body ?? {};
  if (typeof token !== "string" || token.length < 20 || token.length > 4096) {
    return res.status(400).json({ error: "INVALID_TOKEN" });
  }
  const name = typeof deviceName === "string" ? deviceName.slice(0, 120) : null;

  const saved = await prisma.fcmToken.upsert({
    where: { token },
    create: { token, userId, deviceName: name },
    update: { userId, deviceName: name, lastSeenAt: new Date() },
  });
  return res.status(200).json({ id: saved.id });
};

/** POST /push/fcm/unregister { token } — on sign-out. Always 204. */
export const unregisterFcmToken = async (req: Request, res: Response) => {
  const userId = req.userId;
  if (!userId) return res.status(401).json({ error: "UNAUTHENTICATED" });

  const { token } = req.body ?? {};
  if (typeof token !== "string") return res.status(400).json({ error: "INVALID_TOKEN" });

  await prisma.fcmToken.deleteMany({ where: { userId, token } });
  return res.status(204).send();
};
