import { Router } from "express";
import {
    registerParent,
    login,
    joinFamily,
    regenerateCode,
    getMe,
    getRecoveryKeyStatus,
    regenerateRecoveryKey,
    resetForgottenPassword,
    deleteCurrentFamily,
    transferOwnership
} from "../controllers/authController.js";
import {
  createDeviceToken,
  getCurrentDeviceTokenStatus,
  getQuickLoginStatus,
  loginWithDeviceToken,
  markQuickLoginPromptSeen,
  revokeCurrentDeviceToken,
} from "../controllers/quickLoginController.js";
import { authMiddleware } from "../middleware/authMiddleware.js";

const router = Router();

router.post("/register-parent", registerParent);
router.post("/login", login);
router.post("/join-family", joinFamily);
router.post("/regenerate-code", authMiddleware, regenerateCode);
router.get("/me", authMiddleware, getMe);
router.get("/recovery-key/status", authMiddleware, getRecoveryKeyStatus);
router.post("/recovery-key/regenerate", authMiddleware, regenerateRecoveryKey);
router.delete("/family", authMiddleware, deleteCurrentFamily);
router.post("/family/owner", authMiddleware, transferOwnership);
router.post("/forgot-password/reset", resetForgottenPassword);

router.get("/quick-login/status", authMiddleware, getQuickLoginStatus);
router.post("/quick-login/prompt-seen", authMiddleware, markQuickLoginPromptSeen);

router.post("/device-token/create", authMiddleware, createDeviceToken);
router.post("/device-token/login", loginWithDeviceToken);
router.get("/device-token/current/status", authMiddleware, getCurrentDeviceTokenStatus);
router.delete("/device-token/current", authMiddleware, revokeCurrentDeviceToken);

export default router;
