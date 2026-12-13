import { revokeDeviceTokens } from "../lib/quickLogin.js";
import { Request, Response } from "express";
import { Role } from "@prisma/client";
import { prisma } from "../lib/prisma.js";
import { assertFamilyMember, assertParent, getRequestUser } from "../lib/authHelpers.js";
import bcrypt from "bcryptjs";
import { signSessionToken } from "../lib/sessionToken.js";
import { deleteMediaByUrl, resolveImageInput } from "../services/mediaService.js";
import { deleteUserWithRules } from "../services/accountDeletionService.js";
import { broadcastToFamily } from "../realtime/eventBus.js";
import { SseEvent } from "../types/sseEvents.js";
import {
  assertCanManage,
  parseCardStyle,
  assertOwner,
  assertPasswordLength,
  assertRoomFor,
  ownerIdOf,
} from "../lib/familyRules.js";

function membersChanged(familyId: string) {
  const event: SseEvent = {
    type: "WALLET_UPDATE",
    familyId,
    reason: "FAMILY_MEMBERS_UPDATED",
    timestamp: Date.now(),
  };
  broadcastToFamily(familyId, event);
}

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

// ---- GET /families/:familyId/users --------------------------

export const getFamilyUsers = async (req: Request, res: Response) => {
  const { familyId } = req.params;
  if (!familyId) {
    return res.status(400).json({ error: "MISSING_FAMILY_ID" });
  }

  try {
    await assertFamilyMember(req, familyId);

    const users = await prisma.user.findMany({
      where: { familyId },
      orderBy: { createdAt: "asc" },
      select: {
        id: true,
        familyId: true,
        username: true,
        displayName: true,
        role: true,
        createdAt: true,
        avatarColor: true,
        avatarUrl: true,
        cardStyle: true,
        ticketBalance: true,
        goalStoreItemId: true,
      },
    });

    return res.json(users);
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }
    console.error("getFamilyUsers error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

// ---- POST /families/:familyId/users -------------------------

export const createUser = async (req: Request, res: Response) => {
  const { familyId } = req.params;
  let { username, password, displayName, role, avatarUrl } = req.body;

  if (!familyId) {
    return res.status(400).json({ error: "MISSING_FAMILY_ID" });
  }
  if (!username || !password || !displayName) {
    return res.status(400).json({ error: "MISSING_FIELDS" });
  }

  try {
    const requester = await assertFamilyMember(req, familyId);
    assertParent(requester);
    assertPasswordLength(password);

    const dbRole =
      role === "PARENT" || role === Role.PARENT
        ? Role.PARENT
        : Role.CHILD;
    // Any parent can add a kid; only the owner adds parents.
    if (dbRole === Role.PARENT) {
      assertOwner(requester, await ownerIdOf(prisma, familyId));
    }
    // Sign-in lowercases usernames, so they are stored that way.
    username = String(username).trim().toLowerCase();

    const existing = await prisma.user.findUnique({
      where: { username },
    });
    if (existing) {
      return res.status(400).json({ error: "USERNAME_TAKEN" });
    }

    avatarUrl = await resolveImageInput(avatarUrl, { familyId, uploaderId: requester.id, kind: "AVATAR" });
    const hashed = await bcrypt.hash(password, 10);

    const user = await prisma.$transaction(async (tx) => {
      await assertRoomFor(tx, familyId, dbRole);
      return tx.user.create({
        data: {
          familyId,
          username,
          password: hashed,
          displayName,
          role: dbRole,
          avatarColor: pickAvatarColor(),
          avatarUrl: avatarUrl || null,
        },
      });
    });
    membersChanged(familyId);

    return res.status(201).json({
      id: user.id,
      familyId: user.familyId,
      username: user.username,
      displayName: user.displayName,
      role: user.role,
    });
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }
    console.error("createUser error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

// ---- PATCH /users/:id ---------------------------------------

export const updateUser = async (req: Request, res: Response) => {
  const { id } = req.params;
  let { username, displayName, role, avatarColor, avatarUrl, cardStyle } = req.body;

  if (!id) {
    return res.status(400).json({ error: "MISSING_USER_ID" });
  }

  try {
    const target = await prisma.user.findUnique({ where: { id } });
    if (!target) {
      return res.status(404).json({ error: "NOT_FOUND" });
    }

    const requester = await getRequestUser(req);
    if (!requester) {
      return res.status(401).json({ error: "UNAUTHENTICATED" });
    }
    const ownerId = await ownerIdOf(prisma, target.familyId);
    assertCanManage(requester, target, ownerId);
    const newCardStyle = parseCardStyle(cardStyle, requester, target);

    avatarUrl = await resolveImageInput(avatarUrl, {
      familyId: target.familyId,
      uploaderId: requester.id,
      kind: "AVATAR",
    });

    if (typeof username === "string") username = username.trim().toLowerCase();
    // Username uniqueness check
    if (username && username !== target.username) {
      const existing = await prisma.user.findUnique({
        where: { username },
      });
      if (existing && existing.id !== target.id) {
        return res.status(400).json({ error: "USERNAME_TAKEN" });
      }
    }

    let dbRole: Role | undefined;
    if (role) {
      dbRole =
        role === "PARENT" || role === Role.PARENT
          ? Role.PARENT
          : Role.CHILD;

      // Changing anyone's role (in either direction) is the owner's call, and the owner stays a
      // parent: they hand the family over first.
      if (dbRole !== target.role) {
        assertOwner(requester, ownerId);
        if (target.id === ownerId) {
          return res.status(400).json({ error: "OWNER_MUST_BE_PARENT" });
        }
      }

      // Safeguard: prevent converting the only parent to child
      if (dbRole === Role.CHILD && target.role === Role.PARENT) {
        const parentCount = await prisma.user.count({
          where: {
            familyId: target.familyId,
            role: Role.PARENT,
          },
        });

        if (parentCount === 1) {
          return res.status(400).json({
            error: "CANNOT_DEMOTE_ONLY_PARENT",
            message: "Cannot convert the only parent/admin to a child. Families must have at least one parent account.",
          });
        }
      }
    }

    // (Optional but recommended) validate avatarColor against your palette
    const ALLOWED_AVATAR_COLORS = new Set<string>([
      'bg-pink-400',
      'bg-teal-400',
      'bg-blue-500',
      'bg-purple-500',
      'bg-orange-400',
      'bg-green-500',
      'bg-red-400',
      'bg-indigo-500'
    ]);

    let newAvatarColor: string | undefined;
    if (typeof avatarColor === "string") {
      if (!ALLOWED_AVATAR_COLORS.has(avatarColor)) {
        return res
          .status(400)
          .json({ error: "INVALID_AVATAR_COLOR" });
      }
      newAvatarColor = avatarColor;
    }

    const changesRole = dbRole !== undefined && dbRole !== target.role;
    const updated = await prisma.$transaction(async (tx) => {
      if (changesRole) await assertRoomFor(tx, target.familyId, dbRole!);
      return tx.user.update({
      where: { id },
      data: {
        username: username ?? target.username,
        displayName: displayName ?? target.displayName,
        role: dbRole ?? target.role,
        // Only send avatarColor if we got one in the request;
        // otherwise Prisma keeps the existing value.
        ...(newAvatarColor !== undefined && {
          avatarColor: newAvatarColor,
        }),
        // Handle avatarUrl: if explicitly set to null, clear it; if provided, update it
        ...(avatarUrl !== undefined && {
          avatarUrl: avatarUrl || null,
        }),
        ...(newCardStyle !== undefined && { cardStyle: newCardStyle }),
      },
      });
    });
    // Other phones redraw the kid's card (a role change also moves them between lists).
    if (changesRole || (newCardStyle !== undefined && newCardStyle !== target.cardStyle)) membersChanged(target.familyId);

    if (avatarUrl !== undefined && target.avatarUrl !== updated.avatarUrl) {
      await deleteMediaByUrl(target.avatarUrl);
    }

    return res.json({
      id: updated.id,
      familyId: updated.familyId,
      username: updated.username,
      displayName: updated.displayName,
      role: updated.role,
      avatarColor: updated.avatarColor,
      avatarUrl: updated.avatarUrl,
      cardStyle: updated.cardStyle,
    });
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }
    console.error("updateUser error:", err);
    return res
      .status(500)
      .json({ error: "INTERNAL_SERVER_ERROR" });
  }
};


// ---- PATCH /users/:id/password ------------------------------

export const updateUserPassword = async (req: Request, res: Response) => {
  const { id } = req.params;
  const { newPassword, currentPassword } = req.body;

  if (!id || !newPassword) {
    return res.status(400).json({ error: "MISSING_FIELDS" });
  }

  try {
    const target = await prisma.user.findUnique({ where: { id } });
    if (!target) {
      return res.status(404).json({ error: "NOT_FOUND" });
    }

    const requester = await getRequestUser(req);
    if (!requester) {
      return res.status(401).json({ error: "UNAUTHENTICATED" });
    }
    assertCanManage(requester, target, await ownerIdOf(prisma, target.familyId));
    assertPasswordLength(newPassword);

    // Changing your own password proves you know the current one (a borrowed phone that is
    // signed in can't lock you out). A parent resetting a kid's doesn't need it.
    const isSelf = requester.id === target.id;
    if (isSelf) {
      const ok = typeof currentPassword === "string" && (await bcrypt.compare(currentPassword, target.password));
      if (!ok) return res.status(400).json({ error: "WRONG_PASSWORD" });
    }

    const hashed = await bcrypt.hash(newPassword, 10);

    // Every device signed in as them is signed out...
    const updated = await prisma.user.update({
      where: { id },
      data: {
        password: hashed,
        sessionVersion: { increment: 1 },
      },
    });
    await revokeDeviceTokens(prisma, id);

    // ...except this one, when it's their own change: it gets a fresh token.
    return res.json({ token: isSelf ? signSessionToken(updated.id, updated.sessionVersion) : null });
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err && "error" in err) {
      return res.status(err.status).json({ error: err.error });
    }
    console.error("updateUserPassword error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};

// ---- DELETE /users/:id --------------------------------------

export const deleteUser = async (req: Request, res: Response) => {
  const { id } = req.params;

  if (!id) {
    return res.status(400).json({ error: "MISSING_USER_ID" });
  }

  try {
    const target = await prisma.user.findUnique({
      where: { id },
      select: {
        id: true,
        familyId: true,
        role: true,
      },
    });

    if (!target) {
      return res.status(404).json({ error: "NOT_FOUND" });
    }

    const requester = await getRequestUser(req);
    if (!requester) {
      return res.status(401).json({ error: "UNAUTHENTICATED" });
    }

    assertCanManage(requester, target, await ownerIdOf(prisma, target.familyId));

    const result = await deleteUserWithRules(target.id, {
      source: "APP_USER",
      actorUserId: requester.id,
      actorLabel: requester.username,
    });

    if (result.mode === "single_user_delete") {
      membersChanged(target.familyId);
    }

    return res.status(204).send();
  } catch (err: any) {
    if (err && typeof err === "object" && "status" in err && "code" in err) {
      return res.status(err.status).json({ error: err.code });
    }

    if (err && typeof err === "object" && "status" in err) {
      return res.status(err.status).json({ error: err.error });
    }

    console.error("deleteUser error:", err);
    return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
  }
};
