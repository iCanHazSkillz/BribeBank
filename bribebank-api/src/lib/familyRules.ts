import { randomInt } from "node:crypto";
import { Prisma, Role } from "@prisma/client";

/** Most kids and most parents one family can have (each). */
export const MAX_KIDS = 10;
export const MAX_PARENTS = 10;

/** New passwords, for every way an account is made or changed. */
export const MIN_PASSWORD_LENGTH = 8;

/** How long a join code works. */
export const JOIN_CODE_TTL_MS = 24 * 60 * 60 * 1000;

// No 0/O, 1/I/L: codes are read out loud and typed off another phone.
const JOIN_CODE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

/** Random letters and digits, from a CSPRNG (a code lets someone into the family). */
export function generateJoinCode(length = 6): string {
  let code = "";
  for (let i = 0; i < length; i++) code += JOIN_CODE_ALPHABET[randomInt(JOIN_CODE_ALPHABET.length)];
  return code;
}

type Tx = Prisma.TransactionClient;

/**
 * Throws 409 FAMILY_FULL_KIDS / FAMILY_FULL_PARENTS when the family has no room for one more
 * [role]. Locks the family row first, so two people joining at once can't both take the last place.
 * Call inside the transaction that creates (or promotes) the user.
 */
export async function assertRoomFor(tx: Tx, familyId: string, role: Role): Promise<void> {
  await tx.$queryRaw`SELECT id FROM "Family" WHERE id = ${familyId} FOR UPDATE`;
  const count = await tx.user.count({ where: { familyId, role } });
  const max = role === Role.PARENT ? MAX_PARENTS : MAX_KIDS;
  if (count >= max) {
    throw { status: 409, error: role === Role.PARENT ? "FAMILY_FULL_PARENTS" : "FAMILY_FULL_KIDS" };
  }
}

type Member = { id: string; role: Role; familyId: string };

/** True when [user] is the family's owner (its creator, or whoever they handed it to). */
export function isOwner(user: Member, ownerId: string | null | undefined): boolean {
  return user.role === Role.PARENT && !!ownerId && ownerId === user.id;
}

export function assertOwner(user: Member, ownerId: string | null | undefined): void {
  if (!isOwner(user, ownerId)) throw { status: 403, error: "OWNER_ONLY" };
}

/**
 * Who may change or remove whom: everyone themselves, any parent a kid, and only the owner
 * another parent. Every parent can run the family day to day; only the owner manages parents.
 */
export function canManage(requester: Member, target: Member, ownerId: string | null | undefined): boolean {
  if (requester.familyId !== target.familyId) return false;
  if (requester.id === target.id) return true;
  if (requester.role !== Role.PARENT) return false;
  if (target.role === Role.CHILD) return true;
  return isOwner(requester, ownerId);
}

export function assertCanManage(requester: Member, target: Member, ownerId: string | null | undefined): void {
  if (requester.familyId !== target.familyId) throw { status: 403, error: "FORBIDDEN" };
  if (!canManage(requester, target, ownerId)) {
    throw { status: 403, error: requester.role === Role.PARENT ? "OWNER_ONLY" : "PARENT_ONLY" };
  }
}

/** Preset ids the app sends for a kid's card style, e.g. "stars_lilac". */
export const CARD_STYLE_PATTERN = /^[a-z][a-z0-9_]{0,31}$/;

/**
 * A card style from a request: undefined = leave it, null (or "") = back to the default look.
 * Only a parent sets it, and only for a kid (parents have no card).
 */
export function parseCardStyle(value: unknown, requester: Member, target: Member): string | null | undefined {
  if (value === undefined) return undefined;
  if (requester.role !== Role.PARENT) throw { status: 403, error: "PARENT_ONLY" };
  if (target.role !== Role.CHILD) throw { status: 400, error: "CARD_STYLE_KIDS_ONLY" };
  if (value === null || value === "") return null;
  if (typeof value !== "string" || !CARD_STYLE_PATTERN.test(value)) throw { status: 400, error: "INVALID_CARD_STYLE" };
  return value;
}

export function assertPasswordLength(password: unknown): void {
  if (typeof password !== "string" || password.length < MIN_PASSWORD_LENGTH) {
    throw { status: 400, error: "PASSWORD_TOO_SHORT" };
  }
}

/** The family's owner id, or null. */
export async function ownerIdOf(client: Pick<Tx, "family">, familyId: string): Promise<string | null> {
  const family = await client.family.findUnique({ where: { id: familyId }, select: { ownerId: true } });
  return family?.ownerId ?? null;
}
