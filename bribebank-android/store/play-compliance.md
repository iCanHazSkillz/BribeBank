# Google Play compliance check — 2.0.0

_Checked 2026-12-13 against the `android/adaptive-layout` build (targetSdk 37, minSdk 31)._

What was checked in the code, what passed, and what still needs doing in Play Console before the production release. Items marked **Action** block or risk the review.

## Blocking or high risk

### 1. App access: reviewers and the pre-launch robot can't get past "Connect to your server" — **Action**
BribeBank opens on an invite screen ("I have a server address" leads to the address field), and nothing works without a BribeBank server. Google's reviewers, and the pre-launch report's Robo crawler, will stop there. A review that can't reach the app's features is a common rejection ("we couldn't access your app").
- Run a **demo server** reachable over HTTPS (it can be a small instance of `bribebank-api` with a demo family seeded; `dev/` has the pieces).
- In **Play Console → App content → App access**, choose "All or some functionality is restricted" and add instructions: the server address, a parent login and a kid login, and one line on what each sees.
- In **Testing → Pre-launch report → Settings**, add the same credentials, and a **Robo script** that taps "I have a server address", types the address and taps Connect (the credential fields alone don't cover the server screen). Without it, the pre-launch report only tests the first screen.

### 2. Families policy (children use the app) — **Action in Console; code passes**
Kids have their own accounts, so the honest **Target audience** answer includes children under 13. That puts the app under the Families policy. What the policy requires, and where the app stands:

| Requirement | Status |
|---|---|
| No advertising ID / `AD_ID` permission | ✅ Not in the merged release manifest; no ads, analytics or measurement SDKs |
| SDKs must not collect device identifiers (Android ID, IMEI, MAC…) from children | ✅ Only Firebase Messaging and Crashlytics; Crashlytics uses its own random install ID |
| No ads, or only Families-certified ad SDKs | ✅ No ads |
| No links out of the app or purchases a child can reach | ✅ Store item links appear only in the parent's editor, never on kid screens; no in-app purchases |
| Children don't give personal information to sign up | ✅ A parent creates the kid's account (display name + username) |
| Privacy policy covers children | ✅ `PRIVACY.md` has a Children section |
| Content appropriate for children | ✅ (see the content rating answers below) |

In Console: **Target audience and content** → pick the age groups (e.g. 6–8, 9–12, 13–15, 16–17, 18+), and say the app is **not** primarily child-directed if you treat parents as the main users (mixed audience). Expect the Families review to take longer than a normal review.

### 3. Account deletion web link — **Action**
Play requires, besides in-app deletion (✅ present: Me → Delete my account; Remove a kid; Delete the family), a **web link** where someone can ask for deletion without the app. The privacy policy points to GitHub issues, which needs a GitHub account.
- Publish a short page (GitHub Pages is enough) titled with the app name that lists the in-app steps, explains that the family's server holds the data, and gives a contact (an email address is safest) for requests about crash reports. Use its URL in **Data safety → Data deletion**.

## Console forms: answers that match the code

### Data safety
The family's data goes to a server the family chooses (often their own), not to us. Google counts data the app sends off the device as "collected" even when the developer never sees it, so declare it:

| Data type | Collected | Shared | Why | Optional? |
|---|---|---|---|---|
| Name (display name) | Yes | No | App functionality, account management | Required |
| User IDs (username) | Yes | No | App functionality, account management | Required |
| Photos (profile picture, task proof) | Yes | No | App functionality | Optional |
| Other user-generated content (tasks, rewards, notes) | Yes | No | App functionality | Required |
| Crash logs, diagnostics (Crashlytics) | Yes | No | Analytics (crash reporting) | Required |
| Device or other IDs (FCM token, Crashlytics install ID) | Yes | No | App functionality (notifications), analytics | Required |

- Encrypted in transit: **Yes** (release builds allow HTTPS only; `network_security_config.xml`).
- Users can request deletion: **Yes** (in-app, plus the web link from item 3).
- No location, contacts, financial info, health, messages, audio, web history or installed apps.
- Biometrics: **not collected** (Android handles the fingerprint; the app gets only a yes/no).

### Content rating (IARC questionnaire)
- Users can interact or exchange content: **Yes, within a private family group** (photos and text between family members). No public sharing, no chat with strangers.
- No violence, gambling with real money, or mature content. The prize wheel spends **tickets**, which have no cash value inside the app (a parent's own conversion rate is a label, not a payment). Answer "no" to real-money gambling and to simulated gambling *if* the questionnaire treats a chore-reward wheel as a game of chance; if unsure, answer "yes" to simulated gambling, which usually still rates for everyone 10+ and is the safer answer.

### Other declarations
- **Financial features**: none. **Health**: none. **Government**: no. **News**: no.
- **Ads**: no ads.
- **Permissions**: none need a declaration form. Release permissions are `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_LOCAL_NETWORK` (self-hosted servers on the home network), `POST_NOTIFICATIONS`, `USE_BIOMETRIC`, plus `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED` and `FOREGROUND_SERVICE` added by WorkManager, and the FCM receive permission. No camera or photo-library permission: photos use the system camera intent and photo picker.

## Checked and passing
- **Target API**: targetSdk 37, above Play's current minimum.
- **16 KB page size**: the two native libraries (`androidx.graphics.path`, DataStore's counter) have 16 KB-aligned load segments.
- **Release lint**: no errors; no security, exported-component or accessibility findings.
- **Large screens** (Play's tablet quality checks): no orientation lock, the activity resizes, and the layout adapts on phones in landscape and on 7" and 10" tablets (navigation rail, grids, readable width). See ROADMAP, "Adaptive layout".
- **Store listing assets**: feature graphic 1024×500; phone, 7" and 10" screenshots at 9:16 (`store/listing/`).

## Pre-launch report
The pre-launch report lives in Play Console (Testing → Pre-launch report) and can't be read from here. To go through it:
1. Set up item 1 (demo server, credentials, Robo script) so the crawl reaches the app, then upload the next rc.
2. Export or screenshot the **Stability**, **Performance**, **Accessibility** and **Security & trust** tabs.
3. Share them; every crash, ANR and warning gets a fix or a written reason it's a false positive, in the next rc.

## Before the production release
- Put back the general 2.0 "What's new" text (`distribution/whatsnew/whatsnew-en-US`, the version from commit a78cf58).
