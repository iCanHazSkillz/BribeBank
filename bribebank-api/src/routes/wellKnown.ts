import express from "express";
import { assetLinks } from "../lib/androidApp.js";

/**
 * GET /.well-known/assetlinks.json — tells Android which app may use this server's passkeys.
 * It must be reachable at https://<WEBAUTHN_RP_ID>/.well-known/assetlinks.json, so a reverse
 * proxy in front of the API forwards that path here. Empty until ANDROID_APP_CERT_SHA256 is set.
 */
const router = express.Router();

router.get("/.well-known/assetlinks.json", (_req, res) => {
  res.set("Cache-Control", "public, max-age=300");
  res.json(assetLinks());
});

export default router;
