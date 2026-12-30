import express from "express";
import { randomBytes } from "crypto";

/**
 * GET /join/:code and GET /invite/:code — the pages shared links open: joining an existing
 * family, or starting a new one on this server (see services/serverInvites.ts).
 *
 * They offer "Open BribeBank" (an Android intent link carrying the code and this server's
 * address), the app on Google Play, and "Copy invite link", which the app's first screen takes. They never look the code up, so they can't be used to test
 * whether a code exists; they only accept the join-code alphabet. App Links can't be verified
 * (every family runs its own server), which is why this page is always the first step.
 */
const router = express.Router();

/** Join codes are 6 characters and server invites 8; a little room either way, letters and digits only. */
export const JOIN_LINK_CODE = /^[A-Za-z0-9]{4,12}$/;

export const ANDROID_PACKAGE = "com.homeflixlab.bribebank";

const PLAY_STORE = `https://play.google.com/store/apps/details?id=${ANDROID_PACKAGE}`;

/** What a link is for: `join` an existing family, or `invite` a new family to this server. */
export type InviteKind = "join" | "invite";

const COPY: Record<InviteKind, { title: string; text: string; lasts: string }> = {
  join: {
    title: "Join a family on BribeBank",
    text: "Someone in your family wants you on BribeBank, the app for chores and rewards.",
    lasts: "This invite works for 24 hours.",
  },
  invite: {
    title: "You're invited to BribeBank",
    text: "Set up your family on BribeBank, the app for chores and rewards. Your invite takes care of the technical part.",
    lasts: "This invite works for up to 30 days.",
  },
};

export function renderJoinPage(code: string, nonce: string, kind: InviteKind = "join"): string {
  const copy = COPY[kind];
  // A family code can be typed on a phone that's already connected; a server invite only works as a link.
  const codeBox = kind === "join" ? `  <div class="code" aria-label="Join code">${code.toUpperCase()}</div>
` : "";
  // `code` is validated against JOIN_LINK_CODE before it gets here: no escaping needed, but the
  // JSON encoding keeps the script safe regardless.
  const shown = code.toUpperCase();
  const fallbackIntent = `intent://${kind}?code=${shown}#Intent;scheme=bribebank;package=${ANDROID_PACKAGE};end`;
  return `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="robots" content="noindex">
<title>${copy.title}</title>
<style nonce="${nonce}">
  :root { color-scheme: light dark; }
  body { margin: 0; font-family: system-ui, sans-serif; background: #FFF6EC; color: #1E1626; }
  main { max-width: 420px; margin: 0 auto; padding: 48px 24px; }
  h1 { font-size: 28px; margin: 0 0 8px; }
  p { font-size: 16px; line-height: 1.5; margin: 0 0 24px; }
  .code { font: 700 40px/1 ui-monospace, monospace; letter-spacing: 6px; background: #D8F35A; border-radius: 20px; padding: 24px; text-align: center; margin-bottom: 24px; }
  a.button, button { display: block; width: 100%; box-sizing: border-box; border: 0; border-radius: 999px; padding: 16px; font: 600 17px system-ui, sans-serif; text-align: center; text-decoration: none; margin-bottom: 12px; cursor: pointer; }
  a.button { background: #1E1626; color: #FFF6EC; }
  a.button.plain, button { background: transparent; color: inherit; box-shadow: inset 0 0 0 2px currentColor; }
  ol { font-size: 16px; line-height: 1.6; margin: 0 0 24px; padding-left: 24px; }
  small { display: block; opacity: .7; line-height: 1.5; }
  @media (prefers-color-scheme: dark) {
    body { background: #131018; color: #F7F2FB; }
    a.button:not(.plain) { background: #F7F2FB; color: #131018; }
    .code { color: #1E1626; }
  }
</style>
</head>
<body>
<main>
  <h1>You're invited</h1>
  <p>${copy.text}</p>
  <ol>
    <li>Install BribeBank from Google Play.</li>
    <li>Come back to this page and tap <b>Open BribeBank</b>.</li>
  </ol>
${codeBox}  <a class="button" id="open" href="${fallbackIntent}">Open BribeBank</a>
  <a class="button plain" href="${PLAY_STORE}">Get the app</a>
  <button type="button" id="copy">Copy invite link</button>
  <small>If "Open BribeBank" does nothing, copy the invite link and paste it on the app's first screen. ${copy.lasts}</small>
</main>
<script nonce="${nonce}">
  (function () {
    var code = ${JSON.stringify(shown)};
    // This server's address, as the phone reached it (keeps any path prefix a proxy adds).
    var server = location.origin + location.pathname.replace(/\\/${kind}\\/[^/]*\\/?$/, "");
    document.getElementById("open").href =
      "intent://${kind}?code=" + encodeURIComponent(code) + "&server=" + encodeURIComponent(server) +
      "#Intent;scheme=bribebank;package=${ANDROID_PACKAGE};end";
    var copy = document.getElementById("copy");
    copy.addEventListener("click", function () {
      var link = location.origin + location.pathname;
      if (!navigator.clipboard) { copy.textContent = link; return; }
      navigator.clipboard.writeText(link).then(function () { copy.textContent = "Copied"; });
    });
  })();
</script>
</body>
</html>`;
}

router.get("/:kind(join|invite)/:code", (req, res) => {
  const kind: InviteKind = req.params.kind === "invite" ? "invite" : "join";
  const code = req.params.code ?? "";
  if (!JOIN_LINK_CODE.test(code)) {
    return res.status(404).type("text/plain").send("This invite link isn't valid.");
  }
  const nonce = randomBytes(16).toString("base64");
  res.setHeader(
    "Content-Security-Policy",
    `default-src 'none'; script-src 'nonce-${nonce}'; style-src 'nonce-${nonce}'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'`,
  );
  res.setHeader("Cache-Control", "no-store");
  res.setHeader("Referrer-Policy", "no-referrer");
  return res.type("html").send(renderJoinPage(code, nonce, kind));
});

export default router;
