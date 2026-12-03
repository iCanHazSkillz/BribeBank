# BribeBank → Native Android (Kotlin) — Milestone Roadmap

## Context
BribeBank today is a self-hosted family rewards app:
- **`bribebank-api`**: Node/Express/TypeScript + Prisma/Postgres, JWT auth with `sessionVersion`, SSE (`GET /events?token=`), Web Push (VAPID), WebAuthn passkeys, and server-side monitors for deadlines and recurrence.
- **`bribebank-frontend`**: a React 19 PWA of about 15k lines. Most of it is in 3 files: `AdminView.tsx` (6.1k lines), `WalletView.tsx` (3.0k) and `storageService.ts` (2.8k, the API client and model mapping). It ships to Android today as a TWA (`com.homeflixlab.bribebank.twa`).

Goal: build a native Kotlin/Compose Android client, step by step, in `bribebank-android/` of this repo (AGP 9.5.3, Kotlin 2.4.21, Compose BOM 2026.02, compileSdk/targetSdk 37, minSdk 35). It ships as **BribeBank 2.0**.

**Repo & release workflow**
- Development happens on the `dev` branch. Each milestone gets its own branch (`android/m1-api-client`, …), merged into `dev` through a PR so CI runs.
- `master` stays the deployable 1.x line. Hotfixes land on `master`, then `master` is merged into `dev`.
- v2.0.0 release (after M12): PR `dev` → `master`, tag `v2.0.0`, and a GitHub Release with the signed APK/AAB.

**Decisions made**
- Keep the existing Node API (option 1). It only gets small, additive changes.
- The web frontend (`bribebank-frontend`) is **kept permanently**: 2.0 ships two clients on one API. Every API change must stay backward compatible with the web app (e.g. FCM is added *alongside* web-push).
- Push uses FCM, added to the API.
- Keep **minSdk 35**. The S21 FE launched on Android 12 but is eligible for Android 15/16 (One UI 7+). Check Settings → About on the family's device first. If it is stuck below 15, drop minSdk to 34.
- Application ID / namespace: **`com.homeflixlab.bribebank`**. It installs alongside the TWA during the transition.

## Answer: native-feature limitations of keeping the Node API
There are no hard blockers. Mobile clients aren't subject to CORS, and recurrence and deadline logic already runs on the server, so the app needs no on-device scheduling. These items need work:

| Native feature | Constraint | Fix |
|---|---|---|
| Push when app closed | The API only does Web Push | Add an FCM token table, endpoints, and a firebase-admin send path in `pushService.ts` (M9) |
| Passkeys (Credential Manager) | The API verifies only the web origin | Accept the `android:apk-key-hash:<sha256>` origin in `quickLoginController.ts`, and add the `get_login_creds` relation to `assetlinks.json`. Needs a public HTTPS domain (M10) |
| Realtime in background | Android won't keep SSE open while the app is in the background | SSE runs in the foreground only (lifecycle-aware); FCM covers the background |
| Offline use | The API has no delta-sync endpoints | Room as a read cache: last-known state is viewable offline, and writes need the network |
| Photos and avatars | Stored as base64 `TEXT`, with size and processing rules in `lib/imageProcessor.ts` | Compress on device to match. A multipart upload endpoint is optional later |
| Biometric quick login | The web app keeps a PIN-encrypted device token (PBKDF2 + AES-GCM in `storageService.ts`) | Wrap the same server device token with a Keystore key gated by BiometricPrompt. The API needs no change |
| LAN self-hosting over HTTP | Android blocks cleartext traffic | Make the server URL configurable in-app, and add a debug-only network security config |

## Target architecture
- **UI**: Jetpack Compose + Material 3 (light/dark plus brand palette; optional dynamic color), Navigation 3, adaptive layouts.
- **State**: MVVM with ViewModels exposing `StateFlow`; Kotlin coroutines and Flow.
- **DI**: Hilt.
- **Network**: Retrofit + OkHttp + kotlinx.serialization. `okhttp-sse` for `/events`. An auth interceptor attaches the bearer token. On 401 `SESSION_STALE`, the app forces a logout.
- **Persistence**: DataStore (prefs, server URL, theme). Keystore/Tink-encrypted token storage. Room as a read cache.
- **Platform**: Firebase Messaging, Credential Manager (passkeys), BiometricPrompt, Photo Picker + camera `TakePicture`, androidx `emojipicker`, Storage Access Framework for template import/export, Glance widget.
- **Modules**: start with a single `:app` module, organized by feature (`core/{model,network,data,designsystem}`, `feature/{auth,wallet,store,wheel,admin/*,settings}`). Split into Gradle modules only if build times grow.
- **Testing**: JUnit, Turbine, MockWebServer (fixtures captured from the real API), Compose UI tests.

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

**M4 — Child wallet** (from `WalletView.tsx`, `PrizeCard.tsx`, `DeadlineDisplay.tsx`)
- Reward wallet: claim and cancel.
- Task workflow: accept, complete, resubmit after denial (showing denial reason and notes).
- Photo-proof capture and compression.
- Deadline countdowns.
- Recurring cards with streaks and the paused-series lockout.
- Ticket balance, history, notifications (read / read-all), self-delete with typed `DELETE`.

**M5 — Child economy**
- Store browsing and purchases.
- Wheel spin: Compose Canvas animation driven by the server spin result, with the spin cost shown.

**M6 — Parent: Assign & Manage**
- Assign tab: rewards, bounties and tickets to one or more children.
- Manage feed: lifecycle cards parsed from `HistoryEvent.metadata`. Port the logic from `lib/rewardLifecycleMetadata.ts` and `historyService.ts`.
- Card actions: approve/reject claims, verify/deny tasks (reason enum + notes), view photo proof, pause/resume a series, cancel.
- Deep-link targets for tabs, including `adminTab=manage|approvals`.

**M7 — Parent: Create & Configure**
- Reward template CRUD.
- Bounty template CRUD, including:
  - recurrence editor (cadence, pattern, day/week/month selectors)
  - streak milestones
  - deadline hours, photo requirement, FCFS, theme color
  - emoji picker
- Template export/import through SAF and the share sheet. Port `lib/templateValidator.ts` to Kotlin.
- Store item CRUD, wheel segments (edit/reset), ticket conversion rate, family timezone.

**M8 — Parent: Users, Family, Account**
- User CRUD: avatar color or photo, password change.
- Join-code regeneration and sharing.
- Recovery key status and regeneration (shown once).
- Self-delete and family teardown, following the existing rules.

**M9 — Push (FCM)**
- *API*:
  - Prisma migration adding an `FcmToken` model.
  - `POST /push/fcm/register|unregister` endpoints.
  - `pushService.sendPushToUser` fans out to both web-push and FCM; add a firebase-admin dependency and env vars.
- *App*:
  - `FirebaseMessagingService` and token sync through WorkManager.
  - Notification channels and the `POST_NOTIFICATIONS` permission.
  - Notification taps deep-link into the M6 targets.

**M10 — Quick login**
- Biometric unlock: a server device token wrapped by a Keystore key, using the existing `/auth/device-token/*` routes.
- Passkeys through Credential Manager. *API*: add the Android origin to the WebAuthn expected origins, then update `assetlinks.json` for the new package and signing cert.

**M11 — Native extras**
- Glance home-screen widget: child ticket balance and open tasks; parent pending approvals.
- App shortcuts, predictive back, tablet two-pane layouts for Manage, optional dynamic color.

**M12 — Hardening & release**
- R8 rules, baseline profile, accessibility pass, crash reporting.
- Release signing; Play internal testing track; In-App Updates.
- Parity checklist sign-off, then retire the TWA wrapper (`com.homeflixlab.bribebank.twa`). The web app itself stays.

## Files to port from (reference, not modify, unless noted)
- API contract: `docs/agent/contracts-rest.md`, `docs/agent/contracts-events.md`, `bribebank-api/src/routes/*`, `bribebank-api/src/controllers/*`, `bribebank-api/prisma/schema.prisma`
- Client mapping and logic: `bribebank-frontend/services/storageService.ts`, `types.ts`, `types/sseEvents.ts`, `lib/templateValidator.ts`
- UI behavior: `components/AdminView.tsx`, `WalletView.tsx`, `LoginView.tsx`, `App.tsx`
- **API files modified** (M9/M10 only): `prisma/schema.prisma` plus a new migration, `src/services/pushService.ts`, `src/routes/push.ts`, `src/controllers/pushController.ts`, `src/controllers/quickLoginController.ts`, `bribebank-frontend/public/.well-known/assetlinks.json`, `.env.example`, and docs under `docs/agent/`.

## Verification (per milestone)
1. From `bribebank-android/`: `./gradlew assembleDebug testDebugUnitTest`; repository and mapper tests against MockWebServer fixtures.
2. Run the API locally (`docker compose -f bribebank-android/dev/docker-compose.yml up -d --build`) and point the app at `http://localhost:3040` (USB + `adb reverse`) or `http://10.0.2.2:3040` (emulator).
3. Parity check: do the same flow in the web app and the native app; check the resulting DB state and history entries.
4. Realtime check (M3+): parent on one device or emulator, child on another. Actions should appear on both sides through SSE, or through FCM when the app is backgrounded (M9+).
5. API changes: run the existing `vitest` suite (`npm test` in `bribebank-api`) and add tests for the new FCM and passkey-origin paths.
