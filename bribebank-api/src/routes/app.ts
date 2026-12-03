import express, { Router } from "express";
import { authMiddleware } from "../middleware/authMiddleware.js";
import { getHome, getInbox, getWeek, setGoal, updatePreferences } from "../controllers/appController.js";
import { getMedia, uploadMedia } from "../controllers/mediaController.js";
import { MAX_UPLOAD_BYTES } from "../services/mediaService.js";

/** Mobile-shaped API 2.0 routes (see docs/agent/contracts-rest.md). */
const router = Router();

router.get("/me/home", authMiddleware, getHome);
router.patch("/me/preferences", authMiddleware, updatePreferences);
router.get("/families/:familyId/inbox", authMiddleware, getInbox);
router.get("/users/:userId/week", authMiddleware, getWeek);
router.put("/users/:userId/goal", authMiddleware, setGoal);

router.post(
  "/media",
  authMiddleware,
  express.raw({ type: ["image/*", "application/octet-stream"], limit: MAX_UPLOAD_BYTES }),
  uploadMedia,
);
router.get("/media/:id", authMiddleware, getMedia);

export default router;
