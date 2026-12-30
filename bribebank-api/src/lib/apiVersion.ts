/**
 * The API's feature level, sent in `GET /` so the app can tell an out-of-date server apart.
 * Raise it by one whenever the app starts relying on something new from the server, and raise
 * the app's `ServerCompatibility.MIN_API_VERSION` to match. Servers older than this field
 * don't send it, and the app reads that as 0.
 *
 * 1 — M14: kid card styles (`User.cardStyle`) and the Deep Sea / Lemonade themes.
 * 2 — Server invites (`/server/invite`, `inviteCode` at sign-up) and `serverOwner` on `/auth/me`.
 */
export const API_VERSION = 2;

/** The body of `GET /`: the app's probe checks the message, then the version. */
export function rootStatus() {
  return { message: "BribeBank API Online", apiVersion: API_VERSION };
}
