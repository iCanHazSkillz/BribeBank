# BribeBank → Native Android (Kotlin) — Milestone Roadmap

## Context
BribeBank today is a self-hosted family rewards app:
- **`bribebank-api`**: Node/Express/TypeScript + Prisma/Postgres, JWT auth with `sessionVersion`, SSE (`GET /events?token=`), Web Push (VAPID), WebAuthn passkeys, and server-side monitors for deadlines and recurrence.
- **`bribebank-frontend`**: a React 19 PWA of about 15k lines. Most of it is in 3 files: `AdminView.tsx` (6.1k lines), `WalletView.tsx` (3.0k) and `storageService.ts` (2.8k, the API client and model mapping). It ships to Android today as a TWA (`com.homeflixlab.bribebank.twa`).

Goal: build a native Kotlin/Compose Android client, step by step, in `bribebank-android/` of this repo (AGP 9.5.3, Kotlin 2.4.21, Compose BOM 2026.02, compileSdk/targetSdk 37, minSdk 31). It ships as **BribeBank 2.0**. It is a **mobile-first product**, not a port of the web UI. Most kid users are teenage girls on their own phones, so the kid side has to be engaging without being childish.

**Repo & release workflow**
- Development happens on the `dev` branch. Each milestone gets its own branch (`android/m4-design-system`, …), merged into `dev` through a squash-merged PR so CI runs.
- `master` stays the deployable 1.x line. Hotfixes land on `master`, then `master` is merged into `dev`.
- v2.0.0 release (after M12): PR `dev` → `master`, tag `v2.0.0`, and a GitHub Release with the signed APK/AAB. The API 2.0 server and the app ship together.

**Decisions made**
- Keep the existing Node/Express/Prisma API and extend it.
- **The web app is dropped** (decided 2026-12-02, after M3). Android becomes the only client:
  - The API can change in breaking ways when that serves the app (M5).
  - `bribebank-frontend`, web-push/VAPID and the TWA are removed at 2.0 (M12).
  - *(This replaces the earlier "keep the web app permanently" decision.)*
- **Mobile-first redesign** (decided 2026-12-03). The approved v2 "Bold" direction is on the design canvas: https://claude.ai/artifact/J1EbGCGAeqD3bBbzC6eJeZ (page "v2 · Bold"). Screens in M4–M10 follow it. The v1 "clean/neutral" mockups were rejected as sterile.
- Each kid has their own phone, so there is no shared-device profile switching. Personal wallet, push and widgets come first.
- Push uses FCM, with notifications you can act on directly (M10).
- **minSdk 31** (Android 12), lowered from 35 for a tester on Android 12. Code above API 31 is behind version checks or AndroidX compat calls; lint's NewApi check keeps it that way.
- Application ID / namespace: **`com.homeflixlab.bribebank`**.

## Design direction (v2 "Bold")
- **Kid side** ("teen"): dark **Midnight** theme by default.
  - Color blocks of lime `#D7FA5A`, lilac `#C4B0FF`, coral `#FF7B6E` and pink `#FFA3D7` on ink `#131018`.
  - Big numbers in **Bricolage Grotesque**; body text in **Inter**. Both fonts are bundled, not downloaded.
  - Floating pill bottom bar: Today · Shop · Activity · Me.
  - Casual, slightly playful copy ("Don't fumble it"), a few tilted badges, and no emoji or cartoon art.
- **Parent side**: the same brand in the calmer, light **Sorbet** theme (cream `#FBF1EA`, ink `#1C1820`, coral actions). Bottom bar: Inbox · Kids · Library, with family settings behind the profile picture. Each kid has their own color across the parent screens.
- **Themes**: Midnight, Sorbet, Matcha and Cloud, chosen per user under Me → "pick your vibe". Material dynamic color is dropped: the brand identity matters more than the wallpaper.
- **What makes it engaging**:
  - a savings goal (heart a store item; progress bar on Today)
  - the "win moment": a full-screen "+10", with an "unlock" when a goal becomes affordable; can be turned off
  - streaks shown as progress toward a bonus
  - a weekly recap ("your week +42")
  - widgets and notifications in the same style
- **Motion & haptics** on wins, approvals and swipes, following the system "remove animations" setting. Every color pair passes WCAG AA (4.5:1 for text).

## Native features and the API
There are no hard blockers. Mobile clients aren't subject to CORS, and recurrence and deadline logic already runs on the server, so the app needs no on-device scheduling. These items need work:

| Native feature | Constraint | Fix |
|---|---|---|
| Push when app closed | The API only does Web Push | FCM token table, endpoints and FCM HTTP v1 sends, with action buttons in the payload (done in M5 API; M10 app) |
| Actionable notifications | Approve/Done from the notification shade | Notification actions call the API through a `BroadcastReceiver` + WorkManager, with no UI (M10) |
| Passkeys | The API verifies only the web origin | Dropped (2026-12-06): password plus fingerprint sign-in instead (M11) |
| Realtime in background | Android won't keep SSE open while the app is in the background | SSE in the foreground only (done in M3); FCM covers the background |
| Offline use | No delta-sync endpoints | Encrypted family snapshot (done in M3); writes need the network |
| Photos and avatars | Stored as base64 `TEXT` in Postgres | Upload to server disk, served by URL to the family; existing rows migrated (done in M5) |
| Biometric quick login | The web keeps a PIN-encrypted device token | Wrap the server device token with a Keystore key gated by BiometricPrompt (M11) |
| LAN self-hosting over HTTP | Android blocks cleartext traffic and, on 17+, LAN access | Configurable server URL, debug cleartext, `ACCESS_LOCAL_NETWORK` flow (done in M0/M2) |

## Target architecture
- **UI**: Jetpack Compose + Material 3 components re-themed with the BribeBank design system (`core/designsystem`): four themes, brand type scale, shapes and components. Navigation 3, edge-to-edge, predictive back.
- **State**: MVVM with ViewModels exposing `StateFlow`; Kotlin coroutines and Flow.
- **DI**: Hilt.
- **Network**: Retrofit + OkHttp + kotlinx.serialization. `okhttp-sse` for `/events`. An auth interceptor attaches the bearer token. On 401 `SESSION_STALE`, the app forces a logout.
- **Persistence**: DataStore (prefs, server URL, theme). Keystore-encrypted session and family snapshot (M2/M3); no Room.
- **Platform**:
  - Firebase Messaging with notification actions
  - Glance widgets
  - CameraX or `TakePicture` + Photo Picker for photo proof
  - BiometricPrompt (fingerprint sign-in)
  - Storage Access Framework / share sheet for template import/export
  - haptics (`HapticFeedback` / `VibrationEffect` primitives)
- **Modules**: a single `:app` module, organized by feature (`core/{model,network,data,realtime,designsystem}`, `feature/{auth,teen/*,parent/*,settings}`). Split into Gradle modules only if build times grow.
- **Testing**:
  - JUnit, Turbine, MockWebServer (fixtures captured from the real API), Compose UI tests
  - screenshot tests of the design-system components in all four themes
  - API: vitest

Dropped from the web app:
- PWA install prompt, `PwaDebug`, service worker, and the `/version.json` update flow. Play In-App Updates replaces them.
- `geminiService.ts`. It is dead code, and nothing imports it.

## Milestones
Each milestone ends with an app that builds and runs, has tests, and can be demoed against the local API (`bribebank-android/dev/docker-compose.yml`, port 3040: phone over USB with `adb reverse tcp:3040 tcp:3040` → `http://localhost:3040`; emulator → `http://10.0.2.2:3040`).

**M0 — Project foundation** ✅ *(done 2026-12-01)*
- *Done:* package/appId `com.homeflixlab.bribebank` (debug builds use the `.debug` suffix, so both can be installed side by side).
- *Done:* Kotlin 2.4.21 (overrides AGP's bundled 2.2.10), KSP 2.3.14, Hilt 2.60.1, Nav3 1.2.2, Retrofit 3 / OkHttp 5, DataStore.
- *Done:* Inter font bundled; adaptive icon and splash built from the web icons; brand theme with a dark default; `TailwindPalette` resolves the stored `bg-*` / `text-*` colour classes.
- *Done:* server setup with a `GET /` probe; `BaseUrlInterceptor` rewrites Retrofit's placeholder host to the configured server; settings screen (theme, dynamic colour, server).
- *Done:* 29 unit tests; `.github/workflows/android.yml`; local test API in `bribebank-android/dev/docker-compose.yml`.

Original M0 scope:
- Rename the namespace/applicationId to `com.homeflixlab.bribebank`.
- Add the version-catalog entries for the stack, plus Hilt and the serialization plugin.
- Navigation 3 shell, theme port (colors from `tailwind.config.js`, `index.css`, `ThemeContext.tsx`; dark by default), logo and icon assets from `bribebank-frontend/public/icons` and `src/assets`.
- Server-URL settings screen.
- GitHub Actions workflow running `assembleDebug` and unit tests.

**M1 — Models + API client** ✅ *(done 2026-12-02)*
- *Done:* DTOs for every route (`core/network/model`), Retrofit interfaces (`core/network/api/BribeBankApis.kt`), domain models (`core/model`) and mappers that copy the web client's defaults.
- *Done:* `ApiResult` / `ApiError` error model (`{error}` codes, Unauthorized vs stale session, network, no server); `AuthInterceptor` adds the bearer token and emits `SessionEvent.Expired` on 401 (M2 consumes it).
- *Done:* typed remote data sources per area (`core/data/remote`); client-side copy of the server's task-template rules (`BountyTemplateDraft.validate()`).
- *Done:* 46 recorded JSON fixtures (`dev/capture_fixtures.py`); 65 unit tests, plus an opt-in live contract test (`BRIBEBANK_LIVE_API=http://localhost:3040`).
- *Found:* the web client's `getUser` calls `GET /users/:id`, which the API doesn't have (unused, but it would 404). Request nullability rule: a missing field = keep, `null` = clear.

Original M1 scope:
- Port `types.ts` and the API DTOs. Take the server response shapes from the controllers, not only from `types.ts`. `storageService.ts` maps them (e.g. `displayName→name`, `PARENT→ADMIN`, ISO dates→epoch millis); copy that mapping into a Kotlin mapper layer.
- Write a Retrofit interface for every route in `docs/agent/contracts-rest.md`, plus the quick-login routes the doc omits (`/auth/quick-login/*`, `/auth/passkeys/*`, `/auth/device-token/*`, `DELETE /auth/family`).
- Unified error model.
- Record JSON fixtures from the live API and test the mapping with MockWebServer.

**M2 — Auth & onboarding** ✅ *(done 2026-12-02)*
- *Done:* sign in, create family (parent sign-up), join with a code (child sign-up), and parent password recovery with the family recovery key. The rotated key is shown once, with screenshots blocked and a sensitive-flagged copy.
- *Done:* `SessionRepository` (single source of truth); `SessionStore` encrypts the session with an AES-GCM Android Keystore key in its own DataStore file, which is excluded from backups.
- *Done:* restoring a session never waits on the network. If the server is unreachable, the saved profile is shown with an "Offline" banner. Only a 401 signs out, with a reason (password changed / expired / server changed).
- *Done:* role routing into parent (Assign/Manage/Create/Store/Family) and child (Rewards/Tasks/Store/History) shells, matching the web tabs; sign-out; Settings account section; changing servers signs out.
- *Done:* last username prefilled; autofill hints for password managers; keyboard Next/Go flow through every form.
- *Fixed during device testing:* Android 17 local network protection blocked LAN servers (e.g. `192.168.x.x`). The app now declares `ACCESS_LOCAL_NETWORK` and requests it when the server resolves to a private address; loopback is exempt. IME "Next" was swallowed and the password eye toggle stole focus; sign-in completion could be cancelled by the screen change (username not saved). All covered by regression tests.
- *Differences from web:* new parent passwords need 8+ characters (the API only enforces this on reset); an offline start no longer signs the user out.

Original M2 scope:
- Screens: login, register parent, join family by code, forgot password via recovery key (port from `LoginView.tsx`).
- Secure token storage, `/auth/me` bootstrap, and routing by role (parent → Admin shell, child → Wallet shell).
- Logout and stale-session handling.

**M3 — Data layer + realtime** ✅ *(done 2026-12-02)*
- *Done:* `RealtimeClient` (okhttp-sse on `GET /events`): exponential backoff with jitter (1s→30s); stops and signs out on 401 / `SESSION_STALE`; 60s read timeout against the server's 25s keep-alive; token redacted from debug HTTP logs.
- *Done:* tolerant `RealtimeEvent` parser (the server emits more types than `sseEvents.ts` declares; unknown → full refresh) and `SyncTarget.forEvent()`, which refreshes only what each event invalidates (the web reloads everything).
- *Done:* `FamilyDataRepository`: one StateFlow `Slice` per data set (members, reward/task templates and assignments, store, wheel+settings, history, notifications), keeping cached data on errors; history scoped by role; 7-day notification window as on web; `mutate()` for M4+.
- *Done:* `FamilySync`: connected only while signed in **and** in the foreground; full refresh on becoming visible and on every reconnect; event bursts batched (300 ms).
- *Done:* encrypted offline snapshot (no-backup storage, photo proofs excluded) instead of Room: same offline-start benefit with far less code. Deleted on sign-out.
- *Done:* live-status dot in the top bar, pull-to-refresh, and interim data previews in the tabs (replaced by the real screens in M4–M8).
- *Done:* 102 unit tests, plus opt-in live tests (contract + realtime) against the Docker API.

Original M3 scope:
- Repositories with in-memory and Room-backed `StateFlow`s.
- Lifecycle-aware SSE client with backoff and reconnect.
- Map events to targeted refreshes, mirroring `bribebank-api/src/types/sseEvents.ts`: `WALLET_UPDATE` reasons, `TEMPLATE_UPDATE`, `TICKETS_GIVEN`, store events, `CHILD_ACTION`.

> **Re-planned 2026-12-03 (after M3).** M0–M3 (foundation, API client, auth, data and realtime) carry over unchanged. M4 onward is rebuilt around the v2 mobile-first design and the web-app removal. The old plan (child wallet / child economy / parent Assign-Manage-Create-Family tabs mirroring the web) is in git history.

**M4 — Design system & app shells** ✅ *(done 2026-12-03)*
- *Done — theme* (`core/designsystem/theme`):
  - `BrandColors` tokens for Midnight, Sorbet, Matcha and Cloud: background, surfaces, ink/muted, and accent pairs (action, highlight, hero, streak, attention, win, recap).
  - Mapped onto Material roles, so stock fields, switches and dialogs match.
  - `BrandColorsTest` checks every text and outline pair against WCAG AA.
  - Bundled Bricolage Grotesque (opsz pinned at 96 for numbers and 24 for titles) + Inter; OFL licenses in `assets/licenses/`.
  - Type scale (104/72/44 sp numbers, 168 sp celebration) and 10–32 dp shapes.
  - `MemberColors`: kids take the kid palette by join order; the API's Tailwind template colors map onto accents. `TailwindPalette` and dynamic color were removed.
- *Done — components* (`core/designsystem/component`):
  - `FloatingNavBar`, `HeroBalance` (number rolls on change, goal bar), `BlockCard`, `Sticker`, `TicketChip`
  - `BrandProgressBar`, `StreakStrip`/`StreakCard`, `SectionHeader`
  - `BrandButton`, `CheckButton`, `PillTabs`, `BrandFab`, `TaskRow`, `StatusTag`, `BrandTopBar`, `TileIconButton`, `AvatarButton`
  - `WinMoment` (spring-in number, decorative shapes, haptic) and `BrandHaptics` (View haptics, no VIBRATE permission)
  - Motion follows the system "remove animations" setting.
  - Compose preview screenshot tests in all 4 themes (`app/src/screenshotTest`; `./gradlew validateDebugScreenshotTest`, references in `app/src/screenshotTestDebug`).
- *Done — shells* (`feature/home`, `feature/teen`, `feature/parent`):
  - Kids: Today · Shop · Activity · Me. Parents: Inbox · Kids · Library, with a profile screen behind the avatar and a one-kid screen.
  - Each tab keeps its own back stack (`TabNavigation`, Nav3 multiple-back-stacks recipe): back returns to the first tab, and re-tapping a tab pops it to its root.
  - The screens use real data from the M3 repositories. Actions that belong to M6–M9 show a "coming in the next update" message.
- *Done — restyle*: sign-in, sign-up, recovery and server setup use the new background, logo and cards. Settings became "server & app". The theme picker ("pick your vibe") and the win-animation toggle live under Me (synced to the account since M5).
- *Deferred* (done in M5): today's ticket delta, goals and the weekly ticket totals.

**M5 — API 2.0 (mobile-shaped, breaking allowed)** ✅ *(done 2026-12-03)*
- *Done — ticket ledger*: every balance change goes through `changeTickets` and is recorded in `TicketTransaction` (amount, balance after, reason, source). That backs "+N today", the weekly recap, goal detection and exact store refunds. Spends re-check the balance atomically, so two quick purchases can't overdraw.
- *Done — aggregates* (`src/controllers/appController.ts`):
  - `GET /me/home`: user with preferences, today's earned/spent in the family timezone, goal, open tasks (redos first), rewards, streaks, unread count; parents get per-kid summaries and the inbox count.
  - `GET /families/:id/inbox` (parents): tasks to check with photo thumbnails, and claims with store cost.
  - `GET /users/:id/week`: Monday–Sunday earned, spent and tasks done per day.
- *Done — goals and preferences*: `User.goalStoreItemId` + `PUT /users/:id/goal`, a `GOAL_REACHED` SSE event and push when the balance crosses the cost, and buying the goal item clears it. `User.theme`/`celebrations` + `PATCH /me/preferences`.
- *Done — media*: `POST /media?kind=` takes the raw image body (simpler than multipart for OkHttp). Images are re-encoded as JPEG with EXIF rotation applied and all metadata (GPS included) stripped, stored under `MEDIA_DIR/<familyId>/` with a thumbnail, and served by `GET /media/:id` to family members only. The image columns stay, now holding `/media/<id>` paths instead of base64. The 1.x inline images are converted on startup, and writes still accept data URLs until the web app goes (M12). Replaced avatars, store images and redo photos are deleted, and family teardown removes its folder.
- *Done — push*: `FcmToken` + `POST /push/fcm/register|unregister`. FCM HTTP v1 is called directly with a service-account JWT (no firebase-admin dependency); configure `FCM_SERVICE_ACCOUNT_FILE`. Every existing push also goes to the app as a data message `{ type, targetId, actions, ... }`. Approve/send back of tasks and approve of rewards are idempotent (`alreadyVerified`/`alreadyDenied`/`alreadyApproved`), and verification is atomic, so a double approval never pays twice.
- *Done — fixes found on the way*: kids could spend a sibling's tickets through store purchase or wheel spin (now 403). Verify/deny returned 500 instead of 403 for non-parents. The family assignment list ran one query per assignment for assigner names. The unauthenticated `GET /users/:id/avatar-info` debug endpoint was removed.
- *Done — cleanup*: notifications take `?include=read` (the server's 7-day window replaces the client filter). API runs on Node 24. `docs/agent/contracts-*.md` updated.
- *Done — app side*:
  - `AppApi`/`AppRemoteDataSource` for all of the above.
  - `FamilyDataRepository` gains `home`, `week` (kids) and `inbox` (parents) slices, refreshed with their inputs and saved in the offline snapshot.
  - Coil loads `/media/` images through a client that adds the token only for the BribeBank server, never for external store-image hosts. The image cache is cleared on sign-out.
  - Today shows "+N today" and the goal bar, the Activity recap counts tickets, the inbox shows the real photo proof, and avatars load from the server.
  - Theme and win animations follow the account (`PreferencesSync`), applied locally first. Signing out returns the phone to the role defaults.
  - Fixtures re-recorded, including the API 2.0 responses.
- *Tests*: API 31 → 94 vitest tests (ledger, summaries/DST, media with real sharp, FCM with a generated key, aggregates, permissions, idempotency). App 128 unit tests. Live contract and realtime tests pass against the dev stack.
- *Left for later milestones*: screens still render tasks and rewards from the list slices; M6–M8 move them onto `home`/`inbox` as they become interactive. Registering the FCM token on the phone is M10.

**M6 — Teen: Today & tasks** ✅ *(done 2026-12-03)*
- *Done — Today* reads the M5 `home` slice: "+N today", goal bar and streak strip, plus "on your list" in server order (redos first, then by deadline).
- *Done — one-tap actions*, chosen from the task's state by `taskAction`:
  - plain chores: one tap accepts and sends them
  - first-come tasks: "grab it"
  - deadline tasks: "start" (the timer begins)
  - photo tasks: the camera button opens the system camera directly (no CAMERA permission)
  - waiting and paused tasks show a tag
  - buttons show a spinner while their request runs, and errors read in the app's voice
- *Done — task sheet* (tap a row): details, a live deadline countdown, the parent's redo reason, streak bonuses, and the same action. Photo tasks offer "Take a photo" first and "Choose from gallery" second.
- *Done — photo proof*: shrunk on the phone to at most 1600 px (`PhotoCompressor`), uploaded with `POST /media`, then the task is sent. Camera captures are deleted after upload.
- *Done — rewards*: "use it" asks a parent, and a waiting request can be taken back. Cancelling a store purchase says the tickets come back. The "STORE:" marker is hidden everywhere.
- *Done — win moment* (`TeenHost`, `WinDetector`): the app remembers the last balance the kid saw. Tickets coming in show the full-screen "+N" live or on the next open, explained by the newest event ("Dishes approved", "Dad sent you tickets"). Crossing the goal adds a "goal unlocked" card: Get it buys the item, Keep saving closes. Spending is never celebrated, and turning win animations off just moves the baseline. The win closes itself after 3.5 s (longer when Android accessibility timeouts ask for it); a goal-unlocked win waits for Get it / Keep saving.
- *Verified on the S25*: done, grab, one-tap accept+send, gallery photo redo, use and take back a reward. A live win appeared after a parent approval, and a goal-unlocked win led to Get it (balance 0, goal cleared, purchase waiting). The camera opens and cancels cleanly.

**M7 — Teen: Shop, Activity & Me** ✅ *(done 2026-12-03)*
- *Done — Shop*:
  - balance chip
  - wheel card: "Spin" opens the full-screen prize wheel, which turns at once and eases onto the slice the server picked (`wheelTarget`; no animation with reduced motion), then shows "you won …" or "no luck this time" with Spin again / Done
  - store grid with pictures, cost, Buy or "N to go"
  - heart to set or clear the savings goal
  - purchases confirmed in a bottom sheet (cost, what's left)
- *Done — Activity*: the ticket-based "your week" recap and a day-grouped feed (`ActivityFeed`):
  - a task approval and its payout are one row ("Dishes · approved +5")
  - ± amounts from history titles and `ticketCost` metadata
  - rows since the oldest unread notification are marked new, with "mark all read"
- *Done — Me*:
  - change or remove the photo (camera or gallery, compressed and uploaded as AVATAR)
  - handle, and all-time "earned" and "tasks done" (from `/me/home` `stats`)
  - theme picker and win-animation toggle, server info, sign out
  - delete my account, only after typing the username
- *Done — API*: every wheel spin is recorded in history with its cost (`WHEEL_SPIN_WON`/`WHEEL_SPIN_LOST`), so spends show in the feed. `/me/home` gains `stats { tasksDone, allTimeEarned }`, where earnings before the 2.0 ledger come from 1.x history titles.
- *Moved to M10*: notification settings (they need push). The row says "coming soon" until then.
- *Verified on the S25*:
  - spin → lose, spin again → win ("Dessert Upgrade", landed under the pointer)
  - buy through the sheet, heart a goal
  - feed amounts and "mark all read"
  - stats, photo removal
  - delete a throwaway kid account: blocked until the username matched, then signed out and removed

**M8 — Parent: Inbox & Review** ✅ *(done 2026-12-04)*
- *Done — Inbox* (`InboxScreen`, from the `inbox` slice):
  - finished tasks and reward claims in one list, oldest first, with photo thumbnails, "2nd try" and what a store purchase cost
  - filter chips: All, Tasks, Rewards, and each kid
  - swipe right to approve; swipe left to send back (opens the reasons) or say "not now" to a claim. The card buttons and TalkBack custom actions do the same
  - a handled card disappears at once and comes back with a message if the request fails (e.g. another parent got there first)
  - "Earlier today": what was approved, sent back or declined, by which parent, with tickets paid
- *Done — Review* (`ReviewScreen`, tap a task):
  - the photo full size; tap for a full-screen viewer with pinch-zoom, pan and double-tap zoom
  - "last try": who sent it back and when, the reason, the note, and the earlier photo
  - send-back reasons as chips plus an optional note; "Not needed anymore" removes the task instead of asking for a redo
  - "Approve · +N"; the screen closes itself once the task is handled, here or elsewhere
- *Done — Give* (`ParentHost`): the Give button on Inbox and Kids opens a sheet for tickets (stepper and 1/5/10/25), a reward or a task, then one or more kids. A kid's page opens it with the kid chosen, and Library "Assign" with the template chosen. The kid cards' "Give N" gives tickets straight away.
- *Done — API*:
  - inbox tasks carry `previousAttempt` (reason, note, who, when, photo) from their last send-back
  - a redo keeps the sent-back photo as `previousPhotoUrl` until approval, then deletes it
  - the inbox adds `handledToday`
  - new send-backs record the reason and note in history; older ones are parsed from the message
- Realtime: the badge and list update live through the M3 sync (verified: a kid finishing a task raised the count with no refresh).
- *Done — fixes from review on the phone:*
  - the account's theme comes back after signing out and in again as the same person (`PreferencesSync` forgot nothing on sign-out)
  - Profile closes when you switch tabs, so one tap on Inbox shows the inbox
  - the nav bar is docked to the bottom (`BottomNavBar`); content ends above it, and it steps aside while the keyboard is open
  - "Add a kid" shows the join code large with Copy (just the code), Share and how long it works; an expired or missing code is renewed automatically (codes last 24 hours)
  - joining with a code asks for the password twice and checks its length, like creating a family
  - sign-in mentions the server only when it can't be reached; the live-updates dot shows only after a few seconds without them
  - rewards are coupons (`RewardCard`): emoji stub, perforation, the reward's own color and pattern, a big faint emoji; used for a teen's rewards, a kid's rewards and the Library
- *Verified on the S25* with a throwaway family:
  - swipe-approve paid the kid
  - "not now" on a store purchase refunded it
  - a send-back with a reason and note reached the server
  - the review showed both photos and the earlier note, and the zoom viewer worked
  - Give sent tickets to two kids, a task from Library and a reward from a kid's page
  - quick-give worked from the Kids tab

**M9 — Parent: Kids & Library** ✅
- *Kids*: a color block per kid with balance, open tasks, streak and goal, plus inline quick-give (stepper + Give). "Add a kid" card shares the join code (share sheet).
- *One kid*: color header with the balance and Tickets / Reward / Task actions, then tabs:
  - Tasks: status labels; pause/resume/cancel a series
  - Rewards
  - History
  - Overflow menu: edit, avatar, password, remove.
- *Library*: search, then tabs Tasks / Rewards / Store / Wheel:
  - template CRUD with points tiles and "Assign" → kid picker
  - task editor: recurrence (cadence, days), streak milestones, deadline hours, photo requirement, first-come-first-served, kid color; the validation rules from M1's `BountyTemplateDraft`
  - store items and wheel segments CRUD; ticket conversion rate
  - template import/export via SAF and the share sheet (port `lib/templateValidator.ts`)
- *Family* (behind the profile picture): family name, timezone, join-code regeneration, recovery key status/regeneration (shown once), other parents, family teardown.
- *Added from the 2026-12-04 review* (in priority order):
  1. ✅ **Parents and kids, made by a parent.** *Done:*
     - *API*: `Family.ownerId` (the creator; existing families got their oldest parent) and a separate parent join code (`parentJoinCode`, owner only, `POST /auth/regenerate-code {role: "PARENT"}`). One "Join a family" field takes either code, and the code decides the role.
     - At most 10 kids and 10 parents, checked when signing up with a code, creating an account and changing a role. The family row is locked, so two people joining at once can't both take the last place.
     - Only the owner adds, edits or removes other parents, changes roles, rotates the recovery key or deletes the family. `POST /auth/family/owner` hands ownership over, and an owner who deletes their account passes it to the longest-standing parent.
     - Every way of setting a password needs 8+ characters. Created usernames are lowercased, as sign-in expects.
     - Join codes come from a CSPRNG and skip look-alike characters (no 0/O, 1/I/L).
     - Kids no longer see join codes in `/auth/me`.
     - *App*: the Kids tab lists the parents (owner tagged), then "Add a kid or parent" with counts.
     - "Add someone" (`AddMemberScreen`): Kid / Parent tabs (Parent for the owner only), a code to share (auto-renewed), or "set up their account here" with name, username and the password twice. A full family says so instead.
  2. ✅ **Kids take back a sent task** while no parent has checked it. *Done:*
     - *API*: `POST /bounty-assignments/:id/unsubmit` returns the task to exactly where it was: to do, or a redo with the parent's reason, note and sent-back photo. The photo just sent is deleted and the "sent" history entry removed.
     - The flip is conditional (`WHERE status = COMPLETED`), and approve and send-back flip the same way, so whichever lands first wins. The loser gets `409 ALREADY_CHECKED` ("too late. a parent already checked it") or the existing "already handled", and no tickets are paid for a taken-back task. Checked live: 20 simultaneous approve/take-back rounds, exactly one winner each.
     - *App*: the task sheet of a sent task has "Take it back" (photo tasks warn that a new photo is needed).
  3. ✅ **Check the photo before sending.** *Done:* after the camera or gallery, `PhotoConfirm` shows the photo full screen with "Send it" and "Retake" (or "Pick another"). Closing drops it; nothing uploads until "Send it".
  - *Verified on the S25* (second round):
    - two tasks stacked from the Library to one kid; a swipe dropped a card
    - the Give sheet's "Add another reward"
    - a kid's account screen; removing a throwaway kid with the typed confirmation
    - handing the family to Mom from the app (her screen closed, since Dad no longer manages her) and back
    - Me → Family showing the owner
    - a wrong current password gives "That isn't your current password."
    - fields stay above the keyboard
  - *Verified on the S25*:
    - a kid took back a sent photo task and it returned to the list
    - a gallery photo showed in the check screen; "Don't send" left the task unsent, and "Send it" sent it
    - the parent Kids tab showed the owner and the counts
    - the parent code auto-renewed
    - a parent account made on the phone appeared, could use the inbox, and could not rotate the recovery key
  4. ✅ **Give several at once.** *Done:*
     - Rewards and tasks to give sit in a stack of their cards (`GiftStack`). "Add another" opens the list; swipe a card away (or tap its "remove", or use the TalkBack action) to drop it. Used by the Give sheet and the Library.
     - Library "Assign" opens its own sheet (`AssignSheet`): only that kind, starting with the card tapped, no tickets tab.
     - Each gift goes to each chosen kid, one request at a time. The message counts any that didn't go through; there's no server batch, so it isn't all-or-none.
  5. ✅ **Task cards** (`TaskCard`): a page from a to-do pad with ruled lines, a margin rule and binding holes. The emoji sits in a tick box, the payout is a rubber stamp, and chips show deadline, photo and streak. Used in the Library, on a kid's Tasks tab and on the kid's own Today list (a redo or a close deadline gets a ring), and the Library rewards are coupons.
  - ✅ **Accounts, from the 2026-12-04 review** (`MemberScreen`, `AccountViewModel`):
    - Everyone has "Edit my account" on Me: name, username and password. Your own password needs the current one, and the server returns a fresh token, so this phone stays signed in while the others are signed out.
    - Parents open a kid's account from the pencil on the kid's page; the owner opens a parent's from the Kids tab. Sections: name and username, set a new password, kid or parent (owner), "Make X the owner" (owner), and remove (type the username to confirm). Parents can delete their own account; the last parent is warned that this deletes the family.
    - Me → Family: who the owner is. The owner also gets a new recovery key (shown once, screenshots blocked) and "Delete the family" (type its name).
    - Member limits only show when two places or fewer are left.
    - The add-someone and account forms sit above the keyboard (`imePadding`).
  6. ✅ **Nav bar labels always shown.** Every tab shows its icon and label in an equal share of the width; the selected one sits on a highlight pill and nothing grows or shrinks. Counts (inbox, unread activity) are a number badge on the icon.
  7. ✅ **Join link**: Share sends the code and `https://<server>/join/<CODE>`. *Done:*
     - *API*: `GET /join/:code` serves a small page with the code, "Open BribeBank" (an intent link to `bribebank://join?code=…&server=…`) and "Copy code". It never looks the code up (no way to test codes), only accepts the code alphabet, and sends a nonce CSP, `no-store` and `no-referrer`. The page works out the server from its own address, so a proxy path prefix survives.
     - *App*: the link opens a "Join a family?" question. Signed out, "Join" checks the link's server is BribeBank (asking for local network access when it's on the home network), switches to it if it's different, and opens "Join your family" with the code filled in. Signed in, it only says to sign out first. Only http(s) servers and well-formed codes are accepted.
     - App Links can't be verified because every family's server differs, so the page is always the first step.

- ✅ **The rest of M9** (2026-12-05):
  - *Library*: search, then tap any card to edit it; the FAB makes a new one. Each editor shows a live preview card and keeps its Save button above the keyboard; half-typed forms survive rotation.
    - Tasks: name, emoji, color (7 swatches, one per pastel; stored as the web's Tailwind classes), tickets (with what they're worth in dollars) or a custom prize, repeat (daily; weekly on a day; monthly on a date or the nth weekday; yearly), photo, deadline and first-come (one-off only), streak bonuses (tickets or a prize). Options that don't go with repeating are hidden and never sent.
    - Rewards: name, details, kind, emoji, color. Shop items: name, price (with its dollar value), details, link (http(s) only), a picture (shrunk and uploaded), and "let the kids know" for new items. Deleting asks first.
    - Wheel: spin price and slices with whole-percent chances that must add up to 100 (largest-remainder rounding when loading), add, remove, "even out", a pie preview, and "start over". *API*: saving the wheel is now one transaction, so a failed save can't leave it empty.
    - Library files (⋮): save tasks or rewards to a JSON file through the system picker, and add from one. The file is checked first (type, 1–1000 named items, ≤2 MB). *API*: import is now parents only and tells other phones to refresh. Export and import carry the photo requirement and deadline. A template with no color stays without one, so importing an exported file adds nothing twice. A new `created` count lets the app say "Added 3 tasks. 2 were already there".
  - *A kid's tasks*: tap one for pause / resume / stop repeating (a repeating task) or take it off the list (a one-off). Stopping and removing ask first.
  - *Accounts*: a picture for anyone you manage (add, change, remove).
  - *Family* (Me → Family, owner): tickets per $1 and the family timezone, with errors shown in the dialog. *API*: both are now owner-only, like the other family settings.
  - Renaming the family is still missing: there's no API for it yet.
  - *Verified*:
    - Live API checks (10 of 10):
      - the join page and its CSP; a bad code gets a 404
      - a kid's import is refused and a parent's goes through
      - export carries the photo requirement and deadline
      - a non-owner can't change the rate or timezone
      - a wheel that doesn't add up is rejected, and a failed save leaves the wheel as it was
    - On the S25:
      - Today task cards, and the nav bar on both shells
      - the join link signed in and signed out, including switching servers and an unreachable one
      - a weekly task with a streak bonus: created, edited and deleted (it leaves the Library once)
      - pausing and stopping it from a kid's page
      - a shop item with a picture
      - the wheel: a bad total is blocked, then saved
      - a reward edited
      - an invalid then a valid timezone
      - saving tasks to a file and adding it back: nothing new is created
      - adding and removing an account picture

**M10 — Push, notifications & widgets** ✅ *(done 2026-12-06)*
- *Done — push* (`core/push`):
  - `PushService` (FirebaseMessagingService) builds every notification itself from the server's data message. It shows nothing while the app is on screen, since realtime already shows it there, and it refreshes the data and widgets.
  - Channels:
    - Waiting for you (high)
    - Deadlines (high)
    - Wins
    - Tickets
    - Tasks and family news
  - The lock screen shows only the title (`VISIBILITY_PRIVATE`).
  - The token is synced by `PushTokenWorker` on sign-in and on token rotation. Signing out on purpose unregisters it first (`BeforeLogout`). Any sign-out deletes the local token and clears notifications.
  - **Firebase is optional.** The build reads `app/google-services.json` (git-ignored, no google-services plugin) into BuildConfig per variant. Without it, push is off and Me → Notifications says so.
  - To turn it on, add a Firebase Android app for both `com.homeflixlab.bribebank` and `com.homeflixlab.bribebank.debug` and put the json in `app/`. On the server, set `FCM_SERVICE_ACCOUNT_FILE`; for dev: `bribebank-android/dev/secrets/` plus `BRIBEBANK_DEV_FCM_FILE`.
- *Done — notification buttons*:
  - Parents: **Approve** runs in the background, and **Review** opens the task. Send-back stays in the app, because it needs a reason.
  - Kids: **Get it**, **Done** (takes the task and sends it for a check; only offered when no photo is needed) and **Remind me** (shown again in an hour).
  - `PushActionReceiver` hands each one to `PushActionWorker`: expedited, needs the network, exponential retry. The server calls are idempotent.
  - The notification shows "Approving…", then "Approved ✓" (gone after 4 s) or a plain reason ("Already taken care of", "This one needs a photo. Tap to add it").
- *Done — taps and shortcuts*:
  - A tap opens `bribebank://open?to=…` and the shell goes to the right tab or screen. A finished task opens its review screen; a goal or new shop item opens the Shop.
  - Dynamic app shortcuts by role: kids get Mark done and Shop; parents get Inbox and Give tickets (opens the Give sheet). There are none when signed out.
- *Done — asking for permission*:
  - A card offers notifications at a moment that makes sense: on Today once the kid has sent a task for a check, and on Inbox when something is waiting.
  - "Not now" hides it for good. Me → Notifications turns them on, or opens the system's per-channel settings.
- *Done — Glance widgets* (`widget/`), drawn from a small saved snapshot (`noBackupFilesDir/widgets.json`) that follows the session and `/me/home`:
  - kid tickets with today's gain and the goal bar (lime)
  - kid streak (coral)
  - kid to-do list, redos first
  - parent "N waiting" with names (lilac)
  - The right account type sees each one; others get a nudge. All open the matching screen.
- *Done — unbox a new reward* (`GiftUnboxing`):
  - A reward a parent gives arrives as a wrapped present, live or on the next open, after any win moment.
  - Tap: it shakes (haptic ticks), the lid flies off and the coupon springs out. Several stack and open one by one ("Next present · 1 more").
  - With "remove animations" it opens without motion. With win animations off, no present: the coupon just appears.
  - The opened set is kept per account (`SeenRewardsStore`). The first sighting is a baseline, so nothing old floods in. Opening a present clears its "New reward" notification.
- *Done — API*:
  - `TASK_ASSIGNED` and `DEADLINE_WARNING` pushes now carry `familyId`, the assignment id and the buttons that can work (`kidTaskActions`: GET_IT/DONE, no DONE when a photo is needed).
  - A payload can override the default actions.
  - Old clients ignore the extra fields.
- *Debug only*: `DebugPushReceiver` (src/debug, adb-only through the DUMP permission) fakes a push or asks the launcher to pin a widget, so notifications can be tested without Firebase.
- *Also fixed*: two Compose lint errors (non-observable locale on Inbox; Activity cast in `SecureWindow`).
- *Tests*:
  - 197 app unit tests: push parsing, buttons, channels, links, outcomes, widget snapshot, gift tracking.
  - 122 API tests.
  - Release build (R8) and lint have no errors.
- *Verified on the S25* (debug build without Firebase, pushes faked through adb):
  - **Presents:** two given live, unwrapped one by one; no repeat after signing out and back in.
  - **Kid notification:** Get it / Done / Remind me. Done from the shade took the task and sent it ("Sent for a check ✓", server COMPLETED).
  - **Parent notification:** Approve from the shade ("Approved ✓", server VERIFIED). Tapping a notification opens Review.
  - **Shortcuts and links:** the Give link opens the Give sheet. Shortcuts change with the role and are cleared on sign-out, and so are notifications.
  - **Widgets:** the Tickets widget is on the home screen with the live balance and goal. The phone's launcher didn't place the other three, so only their code paths and the snapshot tests cover them.
- *Verified with real FCM* (Firebase project `bribebank`, dev API with the service account):
  - **Kiddo:** "New task assigned" arrived with the app closed, and **Done** from the shade sent the task (COMPLETED). Approving it as Dad pushed "Your task was verified ✅ +3".
  - **Taps:** tapping "New reward" opened the app on the win moment, then the present. Opening the present cleared its notification.
  - **Token moves with the account:** signing out removes the phone's token on the server, and signing in as someone else registers it for them.
  - **Dad:** "Task completed" came through on the Waiting for you channel, and **Approve** from the shade approved it (VERIFIED).
  - Dev run: `MSYS_NO_PATHCONV=1 BRIBEBANK_DEV_FCM_FILE=/run/bribebank/fcm.json docker compose -f bribebank-android/dev/docker-compose.yml up -d api`. The key lives in `dev/secrets/` (git-ignored). In Git Bash, path conversion must be off, or the container gets a Windows path.

**M11 — Quick login** ✅ *(done 2026-12-06)*
- *Decided 2026-12-06*: **no passkeys.** Password plus fingerprint is enough. The app has no passkey code. The API's passkey routes stay only for the web app and go with it in M12.
- *Done — fingerprint sign-in* (`QuickLoginVault`, `QuickLoginRepository`):
  - The server's device token (`/auth/device-token/*`) is wrapped by an RSA key in the Keystore.
  - The private key works only right after a strong biometric check, and is destroyed when a fingerprint is added.
  - Wrapping uses the public key, so after you change your own password the token is renewed without asking.
  - One account per phone and per server.
  - **The sign-in screen asks for the fingerprint as soon as it opens.** It doesn't when you just tapped Sign out (you may be switching accounts), or when the password changed (the server already ended it). The "Continue as Kiddo" card stays, to try again.
  - A revoked token (password changed or reset, turned off) or a lost key is forgotten, with a plain message to use the password.
  - The offer comes once after a password sign-in (the server's `quick-login/prompt-seen`), and Me → Fingerprint sign-in switches it on or off. Off revokes the token on the server.
  - The platform BiometricPrompt is used, and `USE_BIOMETRIC` is declared.
- *Done — API fixes*:
  - A password change, reset or recovery now revokes the user's device tokens. Before, a device token on a lost phone outlived the password.
  - Passkey challenges are claimed atomically, so the web app can't sign in twice with one response.
- *Tests*: 203 app unit tests (`QuickLoginRepositoryTest`: on, sign-in, revoked, key lost, off, renew) and 123 API tests (challenge replay).
- *Verified*:
  - **Live API:** a device token is refused (401) after a parent resets the password.
  - **On the S25:**
    - The offer after a password sign-in, then the system fingerprint sheet.
    - "Continue as Kiddo" with a real fingerprint signed straight in.
    - After a deliberate sign-out, there's no automatic sheet.
    - After reopening the app, the sheet came up by itself and a touch signed Dad in.

**M12 — Retire the web & release 2.0**
- *Decided 2026-12-07*: Google Play App Signing, with the upload key in the owner's password manager and in GitHub Actions secrets (CI signs on a `v2.0.0` tag). Distribution through Google Play (internal testing, then production), so In-App Updates apply. Firebase Crashlytics for release crashes.
- *Done — remove*: `bribebank-frontend/` (logo kept in `docs/assets/`), the frontend compose services, web push (VAPID, `PushSubscription`, `/push/public-key|subscribe|unsubscribe`, `web-push`), passkeys (`/auth/passkeys/*`, `PasskeyCredential`, `AuthChallenge`, `@simplewebauthn/server`, `hasPasskey` in the quick-login status), CORS (no browser client) and the web deep-link `url`s in push payloads. Migration `20261208120000_remove_web_push_and_passkeys` drops the tables. Image fields no longer accept inline data URLs (upload to `/media`), but the startup conversion of 1.x inline images stays so old databases upgrade. JSON body limit 25 MB → 2 MB. README, `docs/agent/*` and `.github/copilot-instructions.md` describe the app instead of the web app. The TWA app isn't in this repo; its listing/install is retired outside it.
- *Done — harden*: R8 release build checked on the S25 (minified build connects, signs in, loads every kid tab). Baseline profile from a `:baselineprofile` module (kid journey; credentials passed at run time). StrictMode in debug builds, with startup's TLS and file work moved off the main thread (what remains is Samsung platform code). Accessibility: contrast test extended (reward palette, faded card text, success/warning, snackbar; all themes pass AA), two unlabelled switches fixed, and four large-text (200%) layout fixes. Crashlytics in release builds.
- *Done — ship (code)*: version from `-Pbribebank.version` (2.0.0-rc1 → code 2000001, 2.0.0 → 2000099, so release candidates can go to Play first); upload-key signing from env/Gradle properties; `android-release.yml` builds the signed AAB on a `v*` tag and attaches it (plus the R8 mapping) to a GitHub Release; Play "What's new" in `distribution/whatsnew/`; In-App Updates (flexible, immediate for priority ≥ 4); 1.x upgrade note in the README.
- *Left (owner)*: create the upload key and the five repository secrets; create the Play Console app (Play App Signing, store listing, privacy policy, data safety incl. Crashlytics, content rating, target audience); upload the first AAB to internal testing by hand; then PR `dev` → `master` and tag `v2.0.0`.
- *Remove*:
  - `bribebank-frontend/`, its build/deploy files and CI
  - web-push/VAPID code and env vars
  - the WebAuthn passkey routes, `PasskeyCredential`/`AuthChallenge` and `@simplewebauthn/server` (the app doesn't use passkeys)
  - the TWA wrapper (`com.homeflixlab.bribebank.twa`)
  - Update `docker-compose*.yml` (API + Postgres + media volume only), `README.md` and the docs.
- *Harden*: R8 rules, baseline profile, accessibility pass (TalkBack, contrast in all themes, font scaling), crash reporting, strict mode clean.
- *Ship*:
  - release signing; Play internal testing track; In-App Updates
  - a migration note for families on 1.x (same accounts and data; install the app, sign in)
  - PR `dev` → `master`, tag `v2.0.0`, GitHub Release

## After 2.0: tester feedback (planned 2026-12-10)
Feedback from the rc5 internal test group. It falls into polish that fixes a first impression (M13–M14) and two new features (M15–M17).

*Decided 2026-12-10*:
- M13–M14 go into **2.0.0** (rc6+), and 2.0.0 ships to production after them. M15–M17 are **2.1**.
- Kid ↔ kid trades go through once both kids agree; parent approval is a family setting, **off** by default.
- The ticket value uses the **phone's locale** currency symbol (no family currency setting). Each milestone keeps the usual rule: it builds, has tests, is demoed against the local API, and ships as an rc through internal testing.

| Feedback | Milestone |
|---|---|
| Parents land on an empty inbox | M13 |
| No sense of what tickets are worth while giving them | M13 |
| Kid cards feel impersonal; let parents theme them | M14 |
| Nobody likes Matcha or Cloud; want two replacements | M14 |
| Nudge kids to use rewards and tickets (rarely) | M15 |
| Trading between kids, and with parents | M16–M17 |

**M13 — Parent landing & ticket value** ✅ *(done 2026-12-10; app only, no API change)*
- *Done — landing*: a parent opens on **Kids** unless something is waiting, then on **Inbox**. Back returns to the tab the app opened on, then leaves. A tapped notification about a task or claim still opens the Inbox; the Give shortcut now opens over Kids.
  - *Found on the emulator*: the saved snapshot can be stale (a task finished while the app was closed), so deciding from it opened Kids with work waiting. The choice now waits up to 1.5 s for the server's inbox (slices restored from the snapshot are marked `restored` until the network answers), then falls back to what's saved.
- *Done — ticket value*: `TicketValue` (phone's currency, rounded to its minor unit, whole amounts without cents, hidden when the rate is 0) on kid cards (balance and the Give stepper), the kid screen, the Give sheet, store purchases in the Inbox, shop items in the Library, both editors and the family-settings rate ("Tickets per £1" on a UK phone). Replaces the editors' truncating `StoreMoney`.
- *Tests*: 223 unit tests (landing rule, Back to the opening tab, `TicketValue` incl. euro/yen/no-country locales, `restored` flag). *Verified on the Android 12 emulator*: nothing waiting → Kids; one task waiting → Inbox; stale snapshot with 1 waiting but server 0 → Kids; values on cards, Give sheet and Library.

Plan:
- *Landing tab*: a parent shell opens on **Inbox** when it has anything to act on, otherwise on **Kids**.
  - Decided once per cold start, from the cached snapshot (no flicker, works offline). A refresh that lands after the decision doesn't move the user.
  - A push notification or its action still opens the Inbox (or the item) whatever the count.
  - An empty Inbox keeps its badge-free tab; it's just not the first screen.
- *Ticket value cue*: wherever a parent picks or reads a ticket amount, show what it's worth at the family rate (`ticketConversionRate`, already in family settings), e.g. `25 tickets · $2.50`.
  - Where: the Give stepper on kid cards and the gift sheet, task and store editors (the Library already shows it in two places: reuse that helper), a kid's balance on the Kids tab and kid screen, store purchases in the Inbox.
  - One formatter (`TicketValue.format(tickets, rate)`): rounds to cents, hides when the rate is 0, uses the device locale's currency symbol.
  - Parents only. Kids keep seeing tickets, not money.
- *Tests*: landing decision (empty, tasks waiting, store purchase waiting, cold start from push); formatter (rounding, rate 0, large amounts, locale).

**M14 — Personal kid cards & two new themes** ✅ *(done 2026-12-11; small API change)*
- *Picked by the test group* (canvas page "M14 · Kid cards & themes"): card **B, the player card**; **Deep Sea** (dark) and **Lemonade** (light).
- *Done — kid cards*: a patterned band in the kid's colour, their photo (or initial) overlapping it, name and savings goal ("Saving for Movie night · 5 to go" / "Has enough for …"), tiles for tickets (with value), streak and to-dos, and the Give stepper ("Give 5 · $0.50"). A "waiting" chip sits in the band.
- *Done — card styles*: 8 presets (`CardStyle`: Stars, Waves, Confetti, Zigzag, Dots, Rings, Checks, Plain), each a brand pastel plus a pattern drawn by `Modifier.cardPattern`, the same in every theme. A parent picks one from the palette button on the kid's page (or goes back to the kid's own colour). The style is the kid's colour everywhere and patterns the kid page header, which now shows the photo too.
  - API: `User.cardStyle` (migration `20261211120000_user_card_style`), set through `PATCH /users/:id` by a parent for a kid only, format-checked (presets live in the app); a change refreshes the family's other phones.
- *Done — themes*: Matcha and Cloud replaced by **Deep Sea** (navy, sky blue) and **Lemonade** (pale yellow, sunny yellow). Migration `20261211130000_replace_matcha_cloud_themes` recreates the enum and moves Matcha → Deep Sea, Cloud → Lemonade (checked on a scratch database). The API also saves the old names from older app builds as their replacements, and the app reads them the same way (`AppTheme.fromName`), so nobody lands on an unknown theme.
- *Also*: the kid page's Tickets / Reward / Task buttons lost their icons, which cut the labels off on narrower phones.
- *Tests*: 227 app unit tests (contrast for both themes and every card style with its pattern, retired theme names, card style request/response) and 128 API tests (card style rules, retired theme names). *Verified on the Android 12 emulator*: Kids tab, picker, saved `stars_lilac` on the server, kid header, Deep Sea and Lemonade.

Plan:
- *Design first*: kid card and theme candidates drawn on the v2 canvas, then picked with the test group before building.
- *Kid cards* (Kids tab):
  - The kid's profile photo (`avatarUrl`, falling back to the initial on their colour), larger name, balance with its value (M13), streak, savings-goal progress, and what's waiting on them.
  - **Card style per kid, set by a parent**: a preset (colour/gradient + pattern or emoji motif) picked from a sheet on the kid screen. Stored as `User.cardStyle` (nullable; null = today's look from `avatarColor`). Presets live in the app, so adding one is an app release, not a migration.
  - The same style tints the kid screen header, so a parent recognises the kid at a glance.
  - Contrast test covers every preset in every theme.
- *Themes*: **remove Matcha and Cloud, add two replacements** — one dark and one light, to keep the pair balance (Midnight dark, Sorbet light).
  - API: add the two new `AppTheme` enum values; existing `MATCHA`/`CLOUD` users are moved by the migration (Matcha → new dark, Cloud → new light). Postgres can't drop enum values in place, so the old values are removed by recreating the enum in the same migration.
  - The app maps an unknown stored theme to the role default, so an older app never crashes on a new value.
  - Theme picker previews, contrast tests and widgets updated.
- *Tests*: card style round trip (API + mapper), theme migration on a copy of the production dump, contrast for new themes and presets.

**rc6 feedback** ✅ *(done 2026-12-13; goes into 2.0.0 as rc7; small API change)*
- *Found in rc6*: the tester's server was still on the rc5 API. It answered "OK" to a card style but dropped it, so the card stayed in its default colour and the app showed a false confirmation.
- *Done — out-of-date server warning*: `GET /` now sends `apiVersion` (`bribebank-api/src/lib/apiVersion.ts`, 1 = M14). `ServerCompatibility` checks it when the app comes to the front (at most every 30 min, and again when the server address changes); the family's owner (who runs the server) sees it under Me → **Server & app** as "Server v0 · latest v1", with a green dot when it matches and a red dot when it's below `MIN_API_VERSION` (missing = 0, older servers). Other members see nothing. Nothing on the main screens. A card style the server doesn't send back says "Card styles need a server update." instead of confirming.
- *Done — "New reward" / "New task" first* in the Give and Library assign sheets. It opens the editor; after saving, the sheet opens again with the new one picked and the same kids chosen.
- *Done — Undo after giving*: tickets, rewards and tasks wait a few seconds behind an Undo snackbar before they're sent (`PendingGives`), so the kid hears nothing about an accidental give. They go when the snackbar goes, when the app leaves the screen, or after a 15 s safety timer. (Sending first and taking back isn't possible: the API can't take tickets away, and the kid would already have had the push.)
- *Tests*: 242 app unit tests (`PendingGives`: held, undo, sent once, safety timer, app closing; `ServerCompatibility`: version, unreachable, recheck window, signed out, address change; card style check; probe reads `apiVersion`) and 130 API tests. *Verified on a Galaxy S25 against the local API*: Undo keeps the balance, a give that isn't undone arrives, New reward → editor → back in the sheet with it picked, and the server versions under Me with the API reporting version 0.

**Adaptive layout & whole store pictures** *(2026-12-13; goes into 2.0.0 as rc8; app only)*
- *Found preparing the Play listing*: on a 10" tablet in landscape the app was a stretched phone, and store pictures were cut off more the wider the card. The server never crops (it fits images inside 1024px); the shop card drew the picture full width × 96dp with `ContentScale.Crop`.
- *Done — layout* (`WindowLayout`, measured beside the rail): a **navigation rail** replaces the bottom bar when the window is ≥ 840dp wide, ≥ 600dp and held sideways, or under 480dp tall (a phone on its side); upright tablets keep the bottom bar. Today, Shop, Kids, Inbox and Library lay their cards out in columns (`gridItems`, cards at least 320dp, shop items 168dp; up to 3 and 5 columns), capped at 1240dp; text, forms, editors, the kid page and the review page stay at 720dp, centred. On wide screens Today puts the streak (a tall variant) beside the balance. In short windows the floating Give/New button shrinks to its icon.
- *Done — sign-in screens*: the connect, sign-in and sign-up screens put the logo beside the form in a short, wide window (decided from the window size, so opening the keyboard doesn't flip the layout and drop the focused field).
- *Done — store pictures*: `WholePicture` shows the whole picture (fit) over a blurred copy of itself, in the shop (4:3), the buy sheet and the editor preview.
- *Done — Play check*: `store/play-compliance.md` (Families policy, data safety answers, account-deletion link, app access for reviewers, pre-launch report steps).
- *Tests*: 250 app unit tests (`WindowLayout`: columns, gutter, rail rule, short). *Verified on the 7" emulator resized with `wm size` to a phone, a 7" and a 10" tablet, upright and sideways*: every tab, a kid page, review, editor, Give sheet, sign-in.

**Invites & onboarding** *(done 2026-12-30, for 2.0.0; API + app, `apiVersion` 2)*
- *Why*: testers use the owner's server, and nobody should have to know what a server is to try the app.
- *Server invite*: Me → "Invite a family", only for whoever runs the server (`SERVER_OWNER_USERNAME`, else the oldest family's owner). One link at a time, 30 days, any number of families. `INVITE_ONLY=true` closes sign-up to everyone else. The link carries the server's address, because there's no central service that could look a short code up.
- *First screen*: paste an invite (a link or the whole message; family join links work too), or enter a server address.
- *First-time setup*: create the family → other parents → kids → tour. Each step can be skipped. People who join a family go straight to the tour.
- *Tour*: four stops on the real tabs, with a card docked above them. Me → "Show me around" replays it.

**M15 — Gentle nudges** *(API + app)*
- *What*: an occasional push to a kid who isn't using what they've earned.
  - **Unused rewards**: rewards sitting in the wallet and nothing claimed in 7 days → "Your Ice cream run is waiting — claim it?"
  - **Tickets to spend**: no spending in 7 days and the balance covers something in the store (or the goal is within reach) → "You have 120 tickets: enough for Movie night."
- *Cadence*: at most **one nudge per kid per week**, never on the day of another BribeBank push, only in the afternoon in the family's timezone, and none after the kid opened the app in the last 2 days. Message types alternate so the same one doesn't repeat.
- *API*: a `nudgeMonitor` service next to `deadlineMonitor` (hourly tick, picks families whose local time is in the window). `User.lastNudgeAt`; a `nudgesEnabled` family setting (default on); FCM payload type `NUDGE` with a deep link to the reward or the store item. No history event, no in-app notification row (a nudge isn't news).
- *App*: a **Reminders** notification channel (low importance), so a kid or parent can silence it in system settings; parent switch in family settings; tapping opens the reward or the store item.
- *Tests*: selection rules with a fixed clock (7-day windows, weekly cap, quiet window, timezone edges, kid opened app recently, nothing to suggest); payload and deep link.

**M16 — Trading: API** *(API only)*
- *Kinds of trade*:
  - **Kid ↔ kid**: any mix of rewards and tickets on each side ("my Ice cream run for your Stay up until midnight", "50 tickets for your No school day").
  - **Kid → parent (exchange)**: a kid offers a reward back for tickets, or tickets/rewards for a reward from the family's reward list. A parent accepts or declines.
- *Lifecycle*: `PROPOSED` → (kid ↔ kid: other kid `ACCEPTED`) → (if the family requires it: parent `APPROVED`) → `COMPLETED`. Also `DECLINED`, `CANCELLED` (by the proposer), `EXPIRED` (after 3 days).
- *Rules*:
  - Only `AVAILABLE` rewards can be offered; an offered reward is **held** (can't be claimed, offered elsewhere or removed) until the trade ends.
  - Tickets aren't held; the balance is checked again at completion.
  - Completion is one database transaction: rewards change owner (`AssignedPrize.userId`), tickets move through the ledger (new `TicketReason.TRADE`, one row per side, `refId` = trade), history events for both kids. Anything stale (reward gone, balance short) fails the whole trade with a clear reason.
  - Parent-to-kid exchanges create the reward from its template, as an assignment does.
  - A family setting **"Parents approve trades between kids"** (default **off**; parents still see every trade in the kid's activity), and a per-reward-template **"Can be traded"** flag (default on) for rewards that only make sense for one kid.
  - Limits: a kid has at most 5 open offers; one trade can't involve more than 3 rewards per side.
- *Models*: `Trade` (family, proposer, counterparty user or the parents, status, expiry, timestamps, decided by) and `TradeItem` (trade, side, reward assignment or template or ticket amount).
- *Routes*: `POST /trades`, `GET /trades` (mine / family for parents), `POST /trades/:id/accept|decline|cancel|approve`. SSE `TRADE_UPDATE`; FCM to whoever must act next (with Accept/Decline actions, as tasks have today). A parent's pending approvals count toward the Inbox (and so toward the M13 landing decision).
- *Tests*: every transition and who may make it, holds, stale completion, concurrent accept/claim races, ledger and history rows, expiry job, deletion of a kid with open trades.

**M17 — Trading: app**
- *Kid*:
  - "Trade" from a reward in the wallet or from a sibling's profile: pick what you give, what you want, send. Tickets use the same stepper as the shop.
  - A Trades section in Activity: incoming offers to accept or decline, your open offers to cancel, finished trades.
  - Offered rewards show "On offer" and can't be claimed.
  - "Trade with Mom/Dad" flow from a reward ("Swap for tickets") or the reward list.
- *Parent*:
  - Trade approvals in the Inbox, next to tasks and purchases, with both sides shown and the ticket value (M13) of each.
  - Approve/Decline from the notification.
  - A trade history on each kid screen; family setting switches (approval, tradable flag in the reward editor).
- *Tests*: view model state for every status, offline/optimistic behaviour (as task review), notification actions; live test of a full kid ↔ kid ↔ parent trade on two emulators/devices.

**2.0.0 release** (after M14): the M12 *Left (owner)* steps — `dev` → `master` PR, `v2.0.0` tag, promote to production.

**M18 — Release 2.1**
- Update `docs/agent/*`, README features, privacy policy (no new data types expected) and Play data safety if anything changes.
- rc builds through internal testing, then `v2.1.0`.
- Server upgrade note in the release (migrations for theme enum, card style, nudges, trades).


## Files to port from (reference)
- Design: the v2 canvas (link above) is the source for layout, color, type and copy tone.
- API contract: `docs/agent/contracts-rest.md`, `docs/agent/contracts-events.md`, `bribebank-api/src/routes/*`, `bribebank-api/src/controllers/*`, `bribebank-api/prisma/schema.prisma`.
- Behavior and business rules (not layout): `bribebank-frontend/components/WalletView.tsx`, `AdminView.tsx`, `lib/rewardLifecycleMetadata.ts`, `historyService.ts`, `lib/templateValidator.ts`, `lib/imageProcessor.ts`.
- **API files modified** (M5, M10, M11): `prisma/schema.prisma` + migrations, new routes/controllers for home/inbox/week/goal/preferences/media/FCM, `src/services/pushService.ts`, `src/controllers/quickLoginController.ts`, `.env.example`, `docs/agent/`.

## Verification (per milestone)
1. From `bribebank-android/`: `./gradlew assembleDebug testDebugUnitTest`; repository and mapper tests against MockWebServer fixtures; screenshot tests for design-system changes.
2. Run the API locally (`docker compose -f bribebank-android/dev/docker-compose.yml up -d --build`) and point the app at `http://localhost:3040` (USB + `adb reverse`) or `http://10.0.2.2:3040` (emulator).
3. Design check: compare each new screen on the phone with its v2 artboard (layout, theme tokens, copy tone), in both the kid and parent themes.
4. Realtime check (M3+): parent on one device or emulator, kid on another. Actions should appear on both sides through SSE, or through FCM when the app is backgrounded (M10+).
5. API changes: `npm test` in `bribebank-api`, with new tests for every route and migration; the live contract test (`BRIBEBANK_LIVE_API`) is updated to API 2.0.
