import { randomBytes } from "crypto";
import { mkdir, rm, writeFile } from "fs/promises";
import path from "path";
import sharp from "sharp";
import type { MediaKind } from "@prisma/client";
import { prisma } from "../lib/prisma.js";
import { config } from "../config.js";

/**
 * Photos, avatars and store images live on disk as JPEGs, one folder per family:
 * `<MEDIA_DIR>/<familyId>/<id>.jpg` plus `<id>_thumb.jpg`. The database keeps a
 * `MediaFile` row, and records point at them with a `/media/<id>` path that
 * `GET /media/:id` serves to members of the same family.
 */

export const MEDIA_PATH_PREFIX = "/media/";
export const MAX_UPLOAD_BYTES = 15 * 1024 * 1024;

const SIZES: Record<MediaKind, { full: number; thumb: number }> = {
  AVATAR: { full: 512, thumb: 160 },
  TASK_PHOTO: { full: 1600, thumb: 400 },
  STORE_ITEM: { full: 1024, thumb: 400 },
};

const MEDIA_ID = /^[a-f0-9]{32}$/;

export function isMediaKind(value: unknown): value is MediaKind {
  return value === "AVATAR" || value === "TASK_PHOTO" || value === "STORE_ITEM";
}

export function mediaUrl(id: string): string {
  return `${MEDIA_PATH_PREFIX}${id}`;
}

/** The media id in a `/media/<id>` path (query string allowed), or null. */
export function mediaIdFromUrl(value: string | null | undefined): string | null {
  if (!value || !value.startsWith(MEDIA_PATH_PREFIX)) return null;
  const id = value.slice(MEDIA_PATH_PREFIX.length).split("?")[0];
  return MEDIA_ID.test(id) ? id : null;
}

export function isValidMediaId(id: string): boolean {
  return MEDIA_ID.test(id);
}

export function mediaFilePath(familyId: string, id: string, thumb = false): string {
  return path.resolve(config.mediaDir, familyId, thumb ? `${id}_thumb.jpg` : `${id}.jpg`);
}

const invalidImage = () => ({ status: 400, error: "INVALID_IMAGE" as const });

/**
 * Re-encodes an uploaded image as JPEG (applying EXIF rotation, then dropping all metadata,
 * GPS included), writes it and its thumbnail, and records it.
 */
export async function storeImage(params: {
  familyId: string;
  uploaderId?: string | null;
  kind: MediaKind;
  data: Buffer;
}) {
  const { familyId, uploaderId, kind, data } = params;
  if (!data.length || data.length > MAX_UPLOAD_BYTES) throw invalidImage();

  const size = SIZES[kind];
  let full: { data: Buffer; info: sharp.OutputInfo };
  let thumb: Buffer;
  try {
    const source = sharp(data, { failOn: "error" }).rotate();
    full = await source
      .clone()
      .resize(size.full, size.full, { fit: "inside", withoutEnlargement: true })
      .jpeg({ quality: 85, progressive: true, mozjpeg: true })
      .toBuffer({ resolveWithObject: true });
    thumb = await source
      .clone()
      .resize(size.thumb, size.thumb, { fit: "inside", withoutEnlargement: true })
      .jpeg({ quality: 78, mozjpeg: true })
      .toBuffer();
  } catch {
    throw invalidImage();
  }

  const id = randomBytes(16).toString("hex");
  await mkdir(path.resolve(config.mediaDir, familyId), { recursive: true });
  await writeFile(mediaFilePath(familyId, id), full.data);
  await writeFile(mediaFilePath(familyId, id, true), thumb);

  return prisma.mediaFile.create({
    data: {
      id,
      familyId,
      uploaderId: uploaderId ?? null,
      kind,
      mimeType: "image/jpeg",
      bytes: full.info.size,
      width: full.info.width,
      height: full.info.height,
    },
  });
}

/** Decodes a `data:image/...;base64,` URL, or null when it isn't one. */
export function decodeDataUrl(value: string): Buffer | null {
  const match = value.match(/^data:image\/[a-zA-Z0-9.+-]+;base64,(.+)$/s);
  return match ? Buffer.from(match[1], "base64") : null;
}

/**
 * Normalizes an image field from a request body into what gets stored:
 * - `undefined` → `undefined` (field not sent, leave it alone)
 * - `null` or `""` → `null` (clear it)
 * - `/media/<id>` of this family → kept
 * - a `data:image/...` URL → stored as a media file (kept for older clients)
 * - an `http(s)://` URL → kept when [allowExternal] (store items can link product images)
 * Anything else is a 400 `INVALID_IMAGE`.
 */
export async function resolveImageInput(
  value: unknown,
  params: { familyId: string; uploaderId?: string | null; kind: MediaKind; allowExternal?: boolean },
): Promise<string | null | undefined> {
  if (value === undefined) return undefined;
  if (value === null || value === "") return null;
  if (typeof value !== "string") throw invalidImage();

  const id = mediaIdFromUrl(value);
  if (id) {
    const file = await prisma.mediaFile.findUnique({ where: { id }, select: { familyId: true } });
    if (!file || file.familyId !== params.familyId) throw invalidImage();
    return mediaUrl(id);
  }

  const inline = decodeDataUrl(value);
  if (inline) {
    const file = await storeImage({ ...params, data: inline });
    return mediaUrl(file.id);
  }

  if (params.allowExternal && /^https?:\/\//i.test(value) && value.length <= 2048) return value;
  throw invalidImage();
}

/** Deletes a media file (row and files) referenced by a `/media/<id>` path. Never throws. */
export async function deleteMediaByUrl(value: string | null | undefined): Promise<void> {
  const id = mediaIdFromUrl(value);
  if (!id) return;
  try {
    const file = await prisma.mediaFile.delete({ where: { id } });
    await rm(mediaFilePath(file.familyId, id), { force: true });
    await rm(mediaFilePath(file.familyId, id, true), { force: true });
  } catch {
    // already gone
  }
}

/** Removes every file of a family (its rows go with the family through the cascade). */
export async function deleteFamilyMediaFiles(familyId: string): Promise<void> {
  if (!familyId || familyId.includes("..") || familyId.includes("/") || familyId.includes("\\")) return;
  await rm(path.resolve(config.mediaDir, familyId), { recursive: true, force: true });
}

/**
 * One-time move of the 1.x inline base64 images (avatars, photo proof, store images) into
 * media files. Idempotent: rows already pointing at `/media/` or an external URL are skipped,
 * and a row that fails to convert is left as it was and logged.
 */
export async function migrateInlineMedia(): Promise<{ converted: number; failed: number }> {
  let converted = 0;
  let failed = 0;

  async function convert(
    value: string,
    familyId: string,
    kind: MediaKind,
    save: (url: string) => Promise<unknown>,
  ) {
    const data = decodeDataUrl(value);
    if (!data) return;
    try {
      const file = await storeImage({ familyId, kind, data });
      await save(mediaUrl(file.id));
      converted++;
    } catch (err) {
      failed++;
      console.warn(`[media] could not migrate inline ${kind}:`, err);
    }
  }

  const users = await prisma.user.findMany({
    where: { avatarUrl: { startsWith: "data:" } },
    select: { id: true, familyId: true, avatarUrl: true },
  });
  for (const u of users) {
    await convert(u.avatarUrl!, u.familyId, "AVATAR", (url) =>
      prisma.user.update({ where: { id: u.id }, data: { avatarUrl: url } }));
  }

  // Photos are large: page through them instead of loading every row at once.
  for (;;) {
    const batch = await prisma.bountyAssignment.findMany({
      where: { photoUrl: { startsWith: "data:" } },
      select: { id: true, familyId: true, photoUrl: true },
      take: 20,
    });
    if (!batch.length) break;
    const before = failed;
    for (const a of batch) {
      await convert(a.photoUrl!, a.familyId, "TASK_PHOTO", (url) =>
        prisma.bountyAssignment.update({ where: { id: a.id }, data: { photoUrl: url } }));
    }
    if (failed - before === batch.length) break; // nothing in this batch converts; stop looping
  }

  const items = await prisma.storeItem.findMany({
    where: { imageUrl: { startsWith: "data:" } },
    select: { id: true, familyId: true, imageUrl: true },
  });
  for (const item of items) {
    await convert(item.imageUrl!, item.familyId, "STORE_ITEM", (url) =>
      prisma.storeItem.update({ where: { id: item.id }, data: { imageUrl: url } }));
  }

  if (converted || failed) console.log(`[media] migrated ${converted} inline images, ${failed} failed`);
  return { converted, failed };
}
