import { Router, type Response } from "express";
import { authMiddleware } from "../middleware/authMiddleware.js";
import { assertServerOwner, currentInvite, renewInvite } from "../services/serverInvites.js";

const router = Router();

function sendError(res: Response, err: any) {
  if (err && typeof err === "object" && "status" in err) {
    return res.status(err.status).json({ error: err.error });
  }
  console.error("server invite error:", err);
  return res.status(500).json({ error: "INTERNAL_SERVER_ERROR" });
}

/** The invite that works now: `{ invite: { code, expiresAt, uses } | null }`. Server owner only. */
router.get("/server/invite", authMiddleware, async (req, res) => {
  try {
    await assertServerOwner(req.userId);
    return res.json({ invite: await currentInvite() });
  } catch (err) {
    return sendError(res, err);
  }
});

/** Makes a new invite, ending the old one. Server owner only. */
router.post("/server/invite", authMiddleware, async (req, res) => {
  try {
    await assertServerOwner(req.userId);
    return res.json({ invite: await renewInvite() });
  } catch (err) {
    return sendError(res, err);
  }
});

export default router;
