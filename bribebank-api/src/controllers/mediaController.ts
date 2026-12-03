import type { Request, Response } from "express";
import { Role } from "@prisma/client";
import { prisma } from "../lib/prisma.js";
import { assertFamilyMember, getRequestUser } from "../lib/authHelpers.js";
import { isMediaKind, isValidMediaId, mediaFilePath, mediaUrl, storeImage } from "../services/mediaService.js";

function sendError(res: Response, err: any, label: string) {
  if (err && typeof err === "object" && "status" in err) {
    return res.status(err.status).json({ error: err.error });
  }
  console.error(`${label} error:`, err);
  return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
}

/**
 * POST /media?kind=TASK_PHOTO|AVATAR|STORE_ITEM
 * Body: the image bytes (Content-Type image/jpeg, image/png, image/webp, image/heic, ...).
 * The result's `url` goes into `photoUrl`, `avatarUrl` or `imageUrl` of a later request.
 */
export const uploadMedia = async (req: Request, res: Response) => {
  const kind = req.query.kind;
  if (!isMediaKind(kind)) return res.status(400).json({ error: "INVALID_KIND" });
  if (!Buffer.isBuffer(req.body) || req.body.length === 0) {
    return res.status(400).json({ error: "EMPTY_BODY" });
  }

  try {
    const user = await getRequestUser(req);
    if (!user) return res.status(401).json({ error: "UNAUTHENTICATED" });
    if (kind === "STORE_ITEM" && user.role !== Role.PARENT) {
      return res.status(403).json({ error: "PARENT_ONLY" });
    }

    const file = await storeImage({ familyId: user.familyId, uploaderId: user.id, kind, data: req.body });
    const url = mediaUrl(file.id);
    return res.status(201).json({
      id: file.id,
      url,
      thumbUrl: `${url}?size=thumb`,
      width: file.width,
      height: file.height,
      bytes: file.bytes,
    });
  } catch (err) {
    return sendError(res, err, "uploadMedia");
  }
};

/** GET /media/:id[?size=thumb] — only to members of the family that owns it. */
export const getMedia = async (req: Request, res: Response) => {
  const { id } = req.params;
  if (!isValidMediaId(id)) return res.status(404).json({ error: "NOT_FOUND" });

  try {
    const file = await prisma.mediaFile.findUnique({ where: { id }, select: { familyId: true, mimeType: true } });
    if (!file) return res.status(404).json({ error: "NOT_FOUND" });
    await assertFamilyMember(req, file.familyId);

    const thumb = req.query.size === "thumb";
    res.setHeader("Content-Type", file.mimeType);
    // Content never changes for an id; private because it needs the bearer token.
    res.setHeader("Cache-Control", "private, max-age=31536000, immutable");
    return res.sendFile(mediaFilePath(file.familyId, id, thumb), (err) => {
      if (err && !res.headersSent) res.status(404).json({ error: "NOT_FOUND" });
    });
  } catch (err) {
    return sendError(res, err, "getMedia");
  }
};
