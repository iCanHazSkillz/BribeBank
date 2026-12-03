import { afterAll, beforeEach, describe, expect, it, vi } from "vitest";
import { existsSync, mkdtempSync, rmSync } from "fs";
import { tmpdir } from "os";
import path from "path";
import sharp from "sharp";

const { prismaMock, configMock } = vi.hoisted(() => ({
  prismaMock: {
    mediaFile: { create: vi.fn(), findUnique: vi.fn(), delete: vi.fn() },
    user: { findMany: vi.fn(), update: vi.fn() },
    bountyAssignment: { findMany: vi.fn(), update: vi.fn() },
    storeItem: { findMany: vi.fn(), update: vi.fn() },
  },
  configMock: { mediaDir: "" },
}));

vi.mock("../src/lib/prisma.js", () => ({ prisma: prismaMock }));
vi.mock("../src/config.js", () => ({ config: configMock }));

import {
  deleteFamilyMediaFiles,
  mediaFilePath,
  mediaIdFromUrl,
  migrateInlineMedia,
  resolveImageInput,
  storeImage,
} from "../src/services/mediaService.js";

const dir = mkdtempSync(path.join(tmpdir(), "media-test-"));
configMock.mediaDir = dir;
afterAll(() => rmSync(dir, { recursive: true, force: true }));

/** A 400×200 PNG tagged as rotated 90° (EXIF orientation 6), with GPS-like metadata. */
async function rotatedPng() {
  return sharp({ create: { width: 400, height: 200, channels: 3, background: { r: 200, g: 40, b: 90 } } })
    .png()
    .withMetadata({ orientation: 6 })
    .toBuffer();
}

beforeEach(() => {
  vi.clearAllMocks();
  prismaMock.mediaFile.create.mockImplementation(async ({ data }: any) => data);
});

describe("storeImage", () => {
  it("writes an upright, metadata-free JPEG and a thumbnail", async () => {
    const file = await storeImage({ familyId: "fam1", uploaderId: "kid", kind: "TASK_PHOTO", data: await rotatedPng() });

    expect(file.id).toMatch(/^[a-f0-9]{32}$/);
    expect(file).toMatchObject({ familyId: "fam1", kind: "TASK_PHOTO", mimeType: "image/jpeg", width: 200, height: 400 });
    const full = await sharp(mediaFilePath("fam1", file.id)).metadata();
    expect(full.format).toBe("jpeg");
    expect(full.orientation).toBeUndefined();
    expect(full.exif).toBeUndefined();
    const thumb = await sharp(mediaFilePath("fam1", file.id, true)).metadata();
    expect(Math.max(thumb.width!, thumb.height!)).toBeLessThanOrEqual(400);
  });

  it("shrinks avatars", async () => {
    const big = await sharp({ create: { width: 2000, height: 1000, channels: 3, background: "#fff" } }).png().toBuffer();
    const file = await storeImage({ familyId: "fam1", kind: "AVATAR", data: big });
    expect(file.width).toBe(512);
  });

  it("rejects bytes that aren't an image", async () => {
    await expect(storeImage({ familyId: "fam1", kind: "AVATAR", data: Buffer.from("not an image") }))
      .rejects.toEqual({ status: 400, error: "INVALID_IMAGE" });
    expect(prismaMock.mediaFile.create).not.toHaveBeenCalled();
  });
});

describe("resolveImageInput", () => {
  const params = { familyId: "fam1", uploaderId: "kid", kind: "AVATAR" as const };
  const id = "0123456789abcdef0123456789abcdef";

  it("leaves absent fields alone and clears empty ones", async () => {
    expect(await resolveImageInput(undefined, params)).toBeUndefined();
    expect(await resolveImageInput(null, params)).toBeNull();
    expect(await resolveImageInput("", params)).toBeNull();
  });

  it("accepts media of the same family only", async () => {
    prismaMock.mediaFile.findUnique.mockResolvedValue({ familyId: "fam1" });
    expect(await resolveImageInput(`/media/${id}?size=thumb`, params)).toBe(`/media/${id}`);
    prismaMock.mediaFile.findUnique.mockResolvedValue({ familyId: "other" });
    await expect(resolveImageInput(`/media/${id}`, params)).rejects.toEqual({ status: 400, error: "INVALID_IMAGE" });
  });

  it("stores inline data URLs from older clients", async () => {
    const png = await rotatedPng();
    const url = await resolveImageInput(`data:image/png;base64,${png.toString("base64")}`, params);
    expect(mediaIdFromUrl(url)).toMatch(/^[a-f0-9]{32}$/);
  });

  it("allows external URLs only where asked", async () => {
    await expect(resolveImageInput("https://example.com/a.jpg", params)).rejects.toBeTruthy();
    expect(await resolveImageInput("https://example.com/a.jpg", { ...params, kind: "STORE_ITEM", allowExternal: true }))
      .toBe("https://example.com/a.jpg");
    await expect(resolveImageInput("javascript:alert(1)", { ...params, allowExternal: true })).rejects.toBeTruthy();
  });
});

describe("media paths", () => {
  it("parses only well-formed media ids", () => {
    expect(mediaIdFromUrl("/media/0123456789abcdef0123456789abcdef")).toBe("0123456789abcdef0123456789abcdef");
    expect(mediaIdFromUrl("/media/../../etc/passwd")).toBeNull();
    expect(mediaIdFromUrl("https://example.com/media/x")).toBeNull();
  });

  it("won't delete outside the media folder", async () => {
    const outside = mkdtempSync(path.join(dir, "keep-"));
    await deleteFamilyMediaFiles("../" + path.basename(outside));
    expect(existsSync(outside)).toBe(true);
  });
});

describe("migrateInlineMedia", () => {
  it("moves 1.x base64 images to files and points the rows at them", async () => {
    const dataUrl = `data:image/png;base64,${(await rotatedPng()).toString("base64")}`;
    prismaMock.user.findMany.mockResolvedValue([{ id: "u1", familyId: "fam2", avatarUrl: dataUrl }]);
    prismaMock.bountyAssignment.findMany
      .mockResolvedValueOnce([{ id: "a1", familyId: "fam2", photoUrl: dataUrl }])
      .mockResolvedValueOnce([]);
    prismaMock.storeItem.findMany.mockResolvedValue([{ id: "s1", familyId: "fam2", imageUrl: "data:image/png;base64,broken" }]);

    const result = await migrateInlineMedia();

    expect(result).toEqual({ converted: 2, failed: 1 });
    expect(prismaMock.user.update.mock.calls[0][0].data.avatarUrl).toMatch(/^\/media\/[a-f0-9]{32}$/);
    expect(prismaMock.bountyAssignment.update.mock.calls[0][0].data.photoUrl).toMatch(/^\/media\//);
    expect(prismaMock.storeItem.update).not.toHaveBeenCalled(); // broken row left as it was
  });
});
