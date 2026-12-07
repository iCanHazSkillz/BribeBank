import type { Prisma, PrismaClient } from "@prisma/client";

/**
 * A password change or reset ends quick sign-in everywhere: a device token is a bearer secret,
 * so one on a lost phone must not outlive the password. (Passkeys stay: they're a separate,
 * phishing-proof key the person can remove themselves.)
 */
export async function revokeDeviceTokens(db: PrismaClient | Prisma.TransactionClient, userId: string) {
  await db.authDeviceToken.updateMany({ where: { userId, revokedAt: null }, data: { revokedAt: new Date() } });
}
