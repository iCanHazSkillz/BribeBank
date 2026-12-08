import { Router } from "express";
import { authMiddleware } from "../middleware/authMiddleware.js";
import {
  getFamilyRewards,
  createReward,
  updateReward,
  deleteReward,
  getFamilyAssignedPrizes,
  assignPrize,
  claimAssignedPrize,
  cancelClaimedPrize,
  approveAssignedPrize,
  rejectAssignedPrize,
  deleteAssignedPrize,
} from "../controllers/rewardController.js";
import { archiveReward, restoreReward } from "../controllers/templateArchiveController.js";

const router = Router();

// Reward templates
router.get("/families/:familyId/rewards", authMiddleware, getFamilyRewards);
router.post("/families/:familyId/rewards", authMiddleware, createReward);
router.put("/rewards/:id", authMiddleware, updateReward);
router.delete("/rewards/:id", authMiddleware, deleteReward);
router.post("/rewards/:id/archive", authMiddleware, archiveReward);
router.post("/rewards/:id/restore", authMiddleware, restoreReward);

// Assigned prizes
router.get(
  "/families/:familyId/assigned-prizes",
  authMiddleware,
  getFamilyAssignedPrizes
);
router.post(
  "/families/:familyId/assigned-prizes",
  authMiddleware,
  assignPrize
);
router.post(
  "/assigned-prizes/:id/claim",
  authMiddleware,
  claimAssignedPrize
);
router.post(
  "/assigned-prizes/:id/cancel",
  authMiddleware,
  cancelClaimedPrize
);
router.post(
  "/assigned-prizes/:id/approve",
  authMiddleware,
  approveAssignedPrize
);
router.post(
  "/assigned-prizes/:id/reject",
  authMiddleware,
  rejectAssignedPrize
);
router.delete(
  "/assigned-prizes/:id",
  authMiddleware,
  deleteAssignedPrize
);

export default router;
