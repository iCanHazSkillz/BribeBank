# REST Contracts (Current Stable)

Source of truth: route modules in `bribebank-api/src/routes/*` and wiring in `bribebank-api/src/server.ts`.

## Auth model
- Most endpoints require Bearer JWT via `Authorization: Bearer <token>`.
- Exceptions:
  - Public auth endpoints (register/login/join)
  - `GET /push/public-key`
  - `GET /events?token=<jwt>` (JWT passed as query token)
- JWT auth is enforced with server-side `sessionVersion` validation.
  - Password changes increment `User.sessionVersion`.
  - Tokens with stale/missing `sessionVersion` are rejected with `401` (`SESSION_STALE`).

## Endpoint inventory

### Status
- `GET /` (no auth) — `{ message: "BribeBank API Online", apiVersion }`. `apiVersion` is the server's feature level (`src/lib/apiVersion.ts`); the family owner sees it under Me → Server & app next to the latest version the app knows, with a red dot when it's below what the app needs (green when it matches). Servers from before it was added don't send it (read as 0).

### App 2.0 (mobile-shaped)
One request per screen for the Android app. All need auth.
- `GET /me/home` — the signed-in user's home in one call:
  - `user` (with `theme`, `celebrations`, `goalStoreItemId`), `family { id, name, timezone }`, `unreadCount`
  - `today { date, earned, spent }` from the ticket ledger, in the family's timezone
  - kid: `stats { tasksDone, allTimeEarned }` (all-time; earnings before the 2.0 ledger come from history titles), `goal { storeItem { id, title, cost, imageUrl, thumbUrl }, cost, remaining, reached } | null`, `tasks[]` (open assignments, same shape as the family list; redos first, then by deadline), `rewards[]` (not redeemed), `streaks[] { seriesId, bountyId, title, emoji, cadence, currentStreak, paused }`
  - parent: `inboxCount`, `kids[] { id, displayName, avatarUrl, ticketBalance, createdAt, today, openTasks, waitingCount }`
- `PATCH /me/preferences` — body `{ theme?: "MIDNIGHT"|"SORBET"|"MATCHA"|"CLOUD"|null, celebrations?: boolean }`; `null` theme = role default. Returns `{ theme, celebrations }`.
- `GET /families/:familyId/inbox` (parent-only) — `{ count, tasks[], rewards[], handledToday[] }`:
  - `tasks`: waiting for a check (oldest first, with `photoUrl` and `photoThumbUrl`). A resubmitted task has `previousAttempt { reason, notes, deniedAt, deniedBy, photoUrl }` from its last send-back (`reason` is a `DenialReason` or null; `photoUrl` is the photo that was sent back, kept as `previousPhotoUrl` until the task is approved), else `null`.
  - `rewards`: reward claims (with `user`, `isStorePurchase`, `ticketCost` when the ledger knows it).
  - `handledToday`: approvals, send-backs and declined rewards since midnight in the family timezone, newest first: `{ id, kind: "TASK"|"REWARD", outcome: "APPROVED"|"SENT_BACK"|"DECLINED", title, emoji, userId, kidName, parentName, tickets, at }`.
- `GET /users/:userId/week?start=YYYY-MM-DD` (self or parent) — Monday–Sunday week containing `start` (default: this week): `{ start, end, timezone, earned, spent, tasksDone, days[7] { date, earned, spent, tasksDone } }`. Refunds net against spending.
- `PUT /users/:userId/goal` (the kid or a parent) — body `{ storeItemId: string | null }`; returns `{ goalStoreItemId, goal }`. Buying the goal item clears it; reaching its cost sends `GOAL_REACHED`.
- `POST /media?kind=TASK_PHOTO|AVATAR|STORE_ITEM` — body is the raw image (`Content-Type: image/*`, max 15 MB; `STORE_ITEM` parent-only). Re-encoded as JPEG with EXIF rotation applied and all metadata (GPS included) removed. Returns `201 { id, url: "/media/<id>", thumbUrl, width, height, bytes }`; put `url` in `photoUrl`, `avatarUrl` or `imageUrl`.
- `GET /media/:id[?size=thumb]` — family members only; `Cache-Control: private, max-age=31536000, immutable`.
- `POST /push/fcm/register` — body `{ token, deviceName? }`; a token moves to whoever registered it last. `POST /push/fcm/unregister` — body `{ token }`, `204`.

### Auth (`/auth`)
- `POST /auth/register-parent` (public) — optional `inviteCode` from a server invite: a wrong or expired one is `400` `INVALID_INVITE`; missing on an invite-only server (`INVITE_ONLY=true`) is `403` `INVITE_REQUIRED`.
- `POST /auth/login` (public) — wrong passwords are limited per 10 minutes: 8 for one username from one address, 30 from one address in all. Then `429` `TOO_MANY_ATTEMPTS` with `Retry-After` (seconds).
- `POST /auth/join-family` (public)
- `POST /auth/regenerate-code` (auth)
- `GET /auth/me` (auth) — `serverOwner: true` for the parent who runs the server (`SERVER_OWNER_USERNAME`, else the oldest family's owner)
- `GET /auth/recovery-key/status` (auth; parent-only)
- `POST /auth/recovery-key/regenerate` (auth; parent-only)
- `POST /auth/forgot-password/reset` (public; parent-targeted recovery) — 8 failed tries for one username from one address per 10 minutes, then the same `429`.
- `DELETE /auth/family` (auth; parent-only; deletes the caller's family)

### Server invites
- `GET /server/invite` (auth; server owner only, else `403` `SERVER_OWNER_ONLY`) — `{ invite: { code, expiresAt, uses } | null }`
- `POST /server/invite` (same) — makes a new invite (8 characters, 30 days, any number of families); the old one stops working
- `GET /join/:code` and `GET /invite/:code` (public HTML) — the pages shared links open: join a family, or start one on this server

### Quick login (`/auth`)
- `GET /auth/quick-login/status` (auth)
- `POST /auth/quick-login/prompt-seen` (auth)
- `POST /auth/device-token/create` (auth; body `{ deviceKeyId }`, returns `{ token, deviceKeyId }`)
- `POST /auth/device-token/login` (public; body `{ token }`, returns `{ token }`)
- `GET /auth/device-token/current/status` (auth; header `x-device-key-id`)
- `DELETE /auth/device-token/current` (auth; header `x-device-key-id`)

### Rewards and assigned prizes
- `GET /families/:familyId/rewards` (auth) — leaves archived templates out; `?archived=true` lists only those
- `POST /families/:familyId/rewards` (auth)
- `PUT /rewards/:id` (auth)
- `DELETE /rewards/:id` (auth)
- `POST /rewards/:id/archive`, `POST /rewards/:id/restore` (auth, parent) — sets/clears `archivedAt`; already-given prizes are untouched
- `GET /families/:familyId/assigned-prizes` (auth)
- `POST /families/:familyId/assigned-prizes` (auth)
- `POST /assigned-prizes/:id/claim` (auth)
- `POST /assigned-prizes/:id/cancel` (auth; assignee-only, pending claims only)
- `POST /assigned-prizes/:id/approve` (auth)
- `POST /assigned-prizes/:id/reject` (auth)
- `DELETE /assigned-prizes/:id` (auth)

### Bounties and assignments
- `GET /families/:familyId/bounties` (auth) — leaves archived templates out; `?archived=true` lists only those
- `POST /families/:familyId/bounties` (auth)
- `PUT /bounties/:id` (auth)
- `DELETE /bounties/:id` (auth) — also deletes every assignment of it; the app archives instead
- `POST /bounties/:id/archive`, `POST /bounties/:id/restore` (auth, parent) — sets/clears `archivedAt`; assignments and recurring series keep going
- `GET /families/:familyId/bounty-assignments` (auth)
- `POST /families/:familyId/bounty-assignments` (auth)
- `POST /bounty-assignments/:id/accept` (auth; first-come tasks: simultaneous grabs are serialized, the slower kid gets `409 TASK_TAKEN`)
- `POST /bounty-assignments/:id/complete` (auth)
- `POST /bounty-assignments/:id/verify` (auth)
- `POST /bounty-assignments/:id/deny` (auth)
- `POST /bounty-assignments/:id/cancel` (auth; parent any unverified assignment, child own unverified assignment)
- `PUT /bounty-series/:seriesId/pause` (auth; parent-only)
- `PUT /bounty-series/:seriesId/resume` (auth; parent-only)
- `PUT /bounty-series/:seriesId/stop` (auth; parent-only)
- `DELETE /bounty-assignments/:id` (auth)
- Recurrence/streak fields are supported on bounty template create/update payloads:
  - `recurrenceEnabled`, `recurrenceCadence`, `recurrencePattern`
  - `recurrenceDayOfWeek`, `recurrenceDayOfMonth`, `recurrenceWeekOfMonth`, `recurrenceMonthOfYear`
  - `streakEnabled`, `streakMilestones[]`
- Bounty assignment responses include recurring snapshot fields:
  - `recurrenceSeriesId`, `seriesPaused`, `seriesPausedAt`
  - `currentStreak`, `streakEnabled`, `isRecurring`
  - `nextOccurrenceAt`, `isCurrentOccurrence`

### Users
- `GET /families/:familyId/users` (auth)
- `POST /families/:familyId/users` (auth)
- `PATCH /users/:id` (auth)
  - optional `cardStyle` (kids only, parents only): a preset id (`^[a-z][a-z0-9_]{0,31}$`) or `null` for the default look; errors `PARENT_ONLY`, `CARD_STYLE_KIDS_ONLY`, `INVALID_CARD_STYLE`. Users from `GET /families/:familyId/users` and `/auth/me` include `cardStyle`.
- `PATCH /users/:id/password` (auth)
- `DELETE /users/:id` (auth; supports self-delete and may trigger family teardown when deletion leaves no parents/users)

### History
- `GET /families/:familyId/history` (auth)
  - Optional query: `?userId=<childId>`

### Notifications
- `GET /users/:userId/notifications` (auth; self only; unread only, or the whole 7-day window with `?include=read`)
- `POST /notifications/:id/read` (auth; owner only)
- `POST /users/:userId/notifications/read-all` (auth; self only)

### Push
- `POST /push/fcm/register`, `POST /push/fcm/unregister` (auth; the app's FCM token)
- Every push goes to the user's FCM tokens as a data-only message `{ type, title, body, tag, familyId, targetId, actions }`; `actions` is a comma list of `APPROVE`, `SEND_BACK`, `REJECT` for `TASK_COMPLETED`, `REWARD_CLAIMED` and `STORE_PURCHASE`, and for a kid's `TASK_ASSIGNED` / `DEADLINE_WARNING` the ones that can work: `GET_IT` (take an offered task) and `DONE` (only when no photo is needed). `targetId` is the assignment id for all of these.

### Tickets
- `POST /users/:userId/tickets` (auth)
- `GET /users/:userId/tickets` (auth)

### Store
- `GET /families/:familyId/store-items` (auth)
- `POST /families/:familyId/store-items` (auth)
- `PUT /store-items/:id` (auth)
- `DELETE /store-items/:id` (auth)
- `POST /store-items/:id/purchase` (auth)

### Wheel and conversion settings
- `GET /families/:familyId/wheel-segments` (auth)
- `GET /families/:familyId/wheel-config` (auth)
- `PUT /families/:familyId/wheel-segments` (auth)
- `POST /families/:familyId/wheel-segments/reset` (auth)
- `POST /families/:familyId/wheel-segments/spin` (auth)
- `PUT /families/:familyId/ticket-conversion-rate` (auth)
- `PUT /families/:familyId/timezone` (auth; parent-only)
- Wheel config response now includes:
  - `timezone`
  - `timezoneSource` (`FAMILY` or `CONTAINER_DEFAULT`)

### Templates
- `GET /templates/export` (auth) — archived templates are left out (import's duplicate check ignores them too)
- `POST /templates/import` (auth)

### Events (SSE)
- `GET /events?token=<jwt>` (token query auth)

## Request/response conventions
- Images: `avatarUrl`, `photoUrl` and `imageUrl` hold a `/media/<id>` path (resolve it against the API base URL and send the bearer token). Store items may also use an external `https://` URL. Writes still accept a `data:image/...;base64` URL from 1.x clients and store it as media; 1.x inline images are converted on startup.
- Ticket balances change only through the ledger (`TicketTransaction`), so `today` and `/week` totals cover changes from 2.0 on.
- Idempotent actions: approving a verified task returns `200 { assignment, alreadyVerified: true }`, sending back a denied task `200 { assignment, alreadyDenied: true }`, approving a redeemed reward `200 { ...reward, alreadyApproved: true }`. A concurrent second request never pays twice.
- Kids can only spend their own tickets (`/store-items/:id/purchase` and `/wheel-segments/spin` with another kid's `userId` return `403`).
- Errors are `{ "error": "<CODE or message>" }` with a 4xx/5xx status (e.g. `USERNAME_TAKEN`, `RECURRING_NOT_ALLOWED_WITH_DEADLINE`, `Invalid credentials`).
- Timestamps are ISO-8601 UTC strings (`2026-12-02T03:14:42.110Z`).
- On update endpoints a missing field means "keep", an explicit `null` means "clear" (e.g. `deadlineHours: null` removes a deadline).
- `AssignedPrize.assignedBy` holds the assigning parent's display name; `BountyAssignment.assignedBy` holds a user id.
- Recorded example responses for every endpoint family live in `bribebank-android/app/src/test/resources/fixtures/` (regenerate with `bribebank-android/dev/capture_fixtures.py`).

## Contract maintenance rules
- Add/remove route: update this file in the same change set.
- Change auth behavior: update auth notes and endpoint annotations.
- Change path params/query: document required/optional input changes.

## Quick sign-in (fingerprint)
- Changing or resetting a password revokes all of that user's device tokens (`/auth/device-token/login` then returns 401 `INVALID_DEVICE_TOKEN`).
