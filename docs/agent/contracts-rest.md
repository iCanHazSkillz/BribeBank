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

### Auth (`/auth`)
- `POST /auth/register-parent` (public)
- `POST /auth/login` (public)
- `POST /auth/join-family` (public)
- `POST /auth/regenerate-code` (auth)
- `GET /auth/me` (auth)
- `GET /auth/recovery-key/status` (auth; parent-only)
- `POST /auth/recovery-key/regenerate` (auth; parent-only)
- `POST /auth/forgot-password/reset` (public; parent-targeted recovery)
- `DELETE /auth/family` (auth; parent-only; deletes the caller's family)

### Quick login (`/auth`)
- `GET /auth/quick-login/status` (auth)
- `POST /auth/quick-login/prompt-seen` (auth)
- `POST /auth/passkeys/register/options` (auth)
- `POST /auth/passkeys/register/verify` (auth)
- `GET /auth/passkeys` (auth)
- `DELETE /auth/passkeys/:id` (auth)
- `POST /auth/passkeys/authenticate/options` (public)
- `POST /auth/passkeys/authenticate/verify` (public; returns `{ token }`)
- `POST /auth/device-token/create` (auth; body `{ deviceKeyId }`, returns `{ token, deviceKeyId }`)
- `POST /auth/device-token/login` (public; body `{ token }`, returns `{ token }`)
- `GET /auth/device-token/current/status` (auth; header `x-device-key-id`)
- `DELETE /auth/device-token/current` (auth; header `x-device-key-id`)

### Rewards and assigned prizes
- `GET /families/:familyId/rewards` (auth)
- `POST /families/:familyId/rewards` (auth)
- `PUT /rewards/:id` (auth)
- `DELETE /rewards/:id` (auth)
- `GET /families/:familyId/assigned-prizes` (auth)
- `POST /families/:familyId/assigned-prizes` (auth)
- `POST /assigned-prizes/:id/claim` (auth)
- `POST /assigned-prizes/:id/cancel` (auth; assignee-only, pending claims only)
- `POST /assigned-prizes/:id/approve` (auth)
- `POST /assigned-prizes/:id/reject` (auth)
- `DELETE /assigned-prizes/:id` (auth)

### Bounties and assignments
- `GET /families/:familyId/bounties` (auth)
- `POST /families/:familyId/bounties` (auth)
- `PUT /bounties/:id` (auth)
- `DELETE /bounties/:id` (auth)
- `GET /families/:familyId/bounty-assignments` (auth)
- `POST /families/:familyId/bounty-assignments` (auth)
- `POST /bounty-assignments/:id/accept` (auth)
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
- `GET /users/:id/avatar-info` (auth)
- `PATCH /users/:id` (auth)
- `PATCH /users/:id/password` (auth)
- `DELETE /users/:id` (auth; supports self-delete and may trigger family teardown when deletion leaves no parents/users)

### History
- `GET /families/:familyId/history` (auth)
  - Optional query: `?userId=<childId>`

### Notifications
- `GET /users/:userId/notifications` (auth; self only)
- `POST /notifications/:id/read` (auth; owner only)
- `POST /users/:userId/notifications/read-all` (auth; self only)

### Push
- `GET /push/public-key` (public)
- `POST /push/subscribe` (auth)
- `POST /push/unsubscribe` (auth)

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
- `GET /templates/export` (auth)
- `POST /templates/import` (auth)

### Events (SSE)
- `GET /events?token=<jwt>` (token query auth)

## Request/response conventions
- Errors are `{ "error": "<CODE or message>" }` with a 4xx/5xx status (e.g. `USERNAME_TAKEN`, `RECURRING_NOT_ALLOWED_WITH_DEADLINE`, `Invalid credentials`).
- Timestamps are ISO-8601 UTC strings (`2026-12-02T03:14:42.110Z`).
- On update endpoints a missing field means "keep", an explicit `null` means "clear" (e.g. `deadlineHours: null` removes a deadline).
- `AssignedPrize.assignedBy` holds the assigning parent's display name; `BountyAssignment.assignedBy` holds a user id.
- Recorded example responses for every endpoint family live in `bribebank-android/app/src/test/resources/fixtures/` (regenerate with `bribebank-android/dev/capture_fixtures.py`).

## Contract maintenance rules
- Add/remove route: update this file in the same change set.
- Change auth behavior: update auth notes and endpoint annotations.
- Change path params/query: document required/optional input changes.
