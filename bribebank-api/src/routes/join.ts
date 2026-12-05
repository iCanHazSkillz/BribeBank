import express from "express";
import { randomBytes } from "crypto";

/**
 * GET /join/:code — the page a shared join link opens.
 *
 * It offers "Open BribeBank" (an Android intent link carrying the code and this server's
 * address) and "Copy code". The page never looks the code up, so it can't be used to test
 * whether a code exists; it only accepts the join-code alphabet. App Links can't be verified
 * (every family runs its own server), which is why this page is always the first step.
 */
const router = express.Router();

/** Join codes: 6 characters today; a little room either way, letters and digits only. */
export const JOIN_LINK_CODE = /^[A-Za-z0-9]{4,12}$/;

export const ANDROID_PACKAGE = "com.homeflixlab.bribebank";

export function renderJoinPage(code: string, nonce: string): string {
  // `code` is validated against JOIN_LINK_CODE before it gets here: no escaping needed, but the
  // JSON encoding keeps the script safe regardless.
  const shown = code.toUpperCase();
  const fallbackIntent = `intent://join?code=${shown}#Intent;scheme=bribebank;package=${ANDROID_PACKAGE};end`;
  return `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="robots" content="noindex">
<title>Join a family on BribeBank</title>
<style nonce="${nonce}">
  :root { color-scheme: light dark; }
  body { margin: 0; font-family: system-ui, sans-serif; background: #FFF6EC; color: #1E1626; }
  main { max-width: 420px; margin: 0 auto; padding: 48px 24px; }
  h1 { font-size: 28px; margin: 0 0 8px; }
  p { font-size: 16px; line-height: 1.5; margin: 0 0 24px; }
  .code { font: 700 40px/1 ui-monospace, monospace; letter-spacing: 6px; background: #D8F35A; border-radius: 20px; padding: 24px; text-align: center; margin-bottom: 24px; }
  a.button, button { display: block; width: 100%; box-sizing: border-box; border: 0; border-radius: 999px; padding: 16px; font: 600 17px system-ui, sans-serif; text-align: center; text-decoration: none; margin-bottom: 12px; cursor: pointer; }
  a.button { background: #1E1626; color: #FFF6EC; }
  button { background: transparent; color: inherit; box-shadow: inset 0 0 0 2px currentColor; }
  small { display: block; opacity: .7; line-height: 1.5; }
  @media (prefers-color-scheme: dark) {
    body { background: #131018; color: #F7F2FB; }
    a.button { background: #F7F2FB; color: #131018; }
    .code { color: #1E1626; }
  }
</style>
</head>
<body>
<main>
  <h1>You're invited</h1>
  <p>Someone in your family wants you on BribeBank. Open the app to join, or copy the code and type it in.</p>
  <div class="code" aria-label="Join code">${shown}</div>
  <a class="button" id="open" href="${fallbackIntent}">Open BribeBank</a>
  <button type="button" id="copy">Copy code</button>
  <small>The code works for 24 hours. Don't have the app yet? Ask whoever sent this link.</small>
</main>
<script nonce="${nonce}">
  (function () {
    var code = ${JSON.stringify(shown)};
    // This server's address, as the phone reached it (keeps any path prefix a proxy adds).
    var server = location.origin + location.pathname.replace(/\\/join\\/[^/]*\\/?$/, "");
    document.getElementById("open").href =
      "intent://join?code=" + encodeURIComponent(code) + "&server=" + encodeURIComponent(server) +
      "#Intent;scheme=bribebank;package=${ANDROID_PACKAGE};end";
    var copy = document.getElementById("copy");
    copy.addEventListener("click", function () {
      if (!navigator.clipboard) { copy.textContent = code; return; }
      navigator.clipboard.writeText(code).then(function () { copy.textContent = "Copied"; });
    });
  })();
</script>
</body>
</html>`;
}

router.get("/join/:code", (req, res) => {
  const code = req.params.code ?? "";
  if (!JOIN_LINK_CODE.test(code)) {
    return res.status(404).type("text/plain").send("This join link isn't valid.");
  }
  const nonce = randomBytes(16).toString("base64");
  res.setHeader(
    "Content-Security-Policy",
    `default-src 'none'; script-src 'nonce-${nonce}'; style-src 'nonce-${nonce}'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'`,
  );
  res.setHeader("Cache-Control", "no-store");
  res.setHeader("Referrer-Policy", "no-referrer");
  return res.type("html").send(renderJoinPage(code, nonce));
});

export default router;
