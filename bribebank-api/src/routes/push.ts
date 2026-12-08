// src/routes/push.ts
import { Router } from "express";
import { authMiddleware } from "../middleware/authMiddleware.js";
import { registerFcmToken, unregisterFcmToken } from "../controllers/pushController.js";

const router = Router();

// The Android app's Firebase Cloud Messaging tokens.
router.post("/fcm/register", authMiddleware, registerFcmToken);
router.post("/fcm/unregister", authMiddleware, unregisterFcmToken);

export default router;
