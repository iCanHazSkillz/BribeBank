import type { Prisma, PrismaClient } from "@prisma/client";
import { config } from "../config.js";
import { generateJoinCode } from "../lib/familyRules.js";
import { prisma } from "../lib/prisma.js";

/**
 * Server invites: one link the server's owner shares, so other families can start on this server
 * without knowing its address. Not to be confused with a family's join codes, which add people
 * to an existing family. There is one invite at a time; making a new one ends the old one.
 */

/** Long enough to send around, short enough that a forgotten link stops working. */
export const SERVER_INVITE_TTL_MS = 30 * 24 * 60 * 60 * 1000;
const SERVER_INVITE_CODE_LENGTH = 8;

type Client = PrismaClient | Prisma.TransactionClient;

/**
 * Who runs this server: the parent named in SERVER_OWNER_USERNAME, or else the owner of the
 * oldest family (whoever set the server up made the first one).
 */
export async function serverOwnerId(): Promise<string | null> {
  if (config.serverOwnerUsername) {
    const user = await prisma.user.findUnique({
      where: { username: config.serverOwnerUsername },
      select: { id: true, role: true },
    });
    return user?.role === "PARENT" ? user.id : null;
  }
  const family = await prisma.family.findFirst({
    where: { ownerId: { not: null } },
    orderBy: { createdAt: "asc" },
    select: { ownerId: true },
  });
  return family?.ownerId ?? null;
}

export async function assertServerOwner(userId: string | undefined): Promise<void> {
  if (!userId) throw { status: 401, error: "UNAUTHENTICATED" };
  if ((await serverOwnerId()) !== userId) throw { status: 403, error: "SERVER_OWNER_ONLY" };
}

const VIEW = { code: true, expiresAt: true, uses: true } as const;

/** The invite that works now, or null. */
export function currentInvite() {
  return prisma.serverInvite.findFirst({
    where: { expiresAt: { gt: new Date() } },
    orderBy: { createdAt: "desc" },
    select: VIEW,
  });
}

/** Makes a new invite; the one before it stops working. */
export function renewInvite() {
  return prisma.$transaction(async (tx) => {
    await tx.serverInvite.deleteMany({});
    return tx.serverInvite.create({
      data: {
        code: generateJoinCode(SERVER_INVITE_CODE_LENGTH),
        expiresAt: new Date(Date.now() + SERVER_INVITE_TTL_MS),
      },
      select: VIEW,
    });
  });
}

/**
 * Checks the invite a new family signs up with, and counts it. Without one, sign-up is open
 * unless the server is invite-only. Call inside the transaction that creates the family.
 */
export async function useInvite(client: Client, code: unknown): Promise<void> {
  if (code === undefined || code === null || code === "") {
    if (config.inviteOnly) throw { status: 403, error: "INVITE_REQUIRED" };
    return;
  }
  if (typeof code !== "string") throw { status: 400, error: "INVALID_INVITE" };
  const { count } = await client.serverInvite.updateMany({
    where: { code: code.trim().toUpperCase(), expiresAt: { gt: new Date() } },
    data: { uses: { increment: 1 } },
  });
  if (count === 0) throw { status: 400, error: "INVALID_INVITE" };
}
