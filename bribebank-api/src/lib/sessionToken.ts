import jwt from "jsonwebtoken";
import { config } from "../config.js";

/** The app's session JWT; a bumped `sessionVersion` makes older ones stale. */
export function signSessionToken(userId: string, sessionVersion: number) {
  return jwt.sign({ userId, sessionVersion }, config.jwtSecret, { expiresIn: "7d" });
}
