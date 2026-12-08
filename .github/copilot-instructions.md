# BribeBank - AI Agent Instructions (Source-of-Truth Index)

## Purpose
Use this file as the entrypoint for reliable project context. Prefer referencing canonical files over inferring behavior from stale docs.

## Architecture Snapshot
BribeBank is a family rewards platform with:
- Backend: `bribebank-api` (Express + Prisma + PostgreSQL), self-hosted with Docker
- Client: `bribebank-android` (Kotlin + Jetpack Compose, Hilt, Retrofit/OkHttp, Navigation 3)
- Real-time updates: Server-Sent Events (SSE) while the app is open
- Push notifications: Firebase Cloud Messaging (FCM) data messages

The 1.x web app (React/Vite), its TWA wrapper, web push (VAPID) and passkeys were removed at 2.0.

## Authoritative Sources (Read in this order)
1. Data model and enums: `bribebank-api/prisma/schema.prisma`
2. Runtime route wiring: `bribebank-api/src/server.ts`
3. Route contracts: `bribebank-api/src/routes/*`
4. Business behavior: `bribebank-api/src/controllers/*`, `bribebank-api/src/services/*`
5. Backend event types: `bribebank-api/src/types/sseEvents.ts`
6. App API client: `bribebank-android/app/src/main/java/com/homeflixlab/bribebank/core/network/api/BribeBankApis.kt`, DTOs in `core/network/model/*`, mappers in `core/network/mapper/Mappers.kt`
7. App data layer: `core/data/remote/RemoteDataSources.kt`, `core/data/family/FamilyDataRepository.kt`, `core/realtime/*`
8. Deployment/env wiring: `docker-compose.yml`, `.env.example`, `bribebank-api/src/config.ts`
9. App build and release: `bribebank-android/app/build.gradle.kts`, `bribebank-android/ROADMAP.md`

## Current Feature Surface (Stable)
- Auth and family lifecycle: parent registration/login, join-family (invite codes), profile, recovery key, fingerprint sign-in (device tokens)
- User management: create/update/delete users, password updates, avatars
- Rewards: template CRUD and archive, assignment, claim, approve/reject
- Bounties: template CRUD and archive, assignment, accept/complete/verify/deny, recurring series, streaks
- Deadlines and denial: task deadlines, warning notifications, denial reasons, resubmit flow
- Photo proof: optional task photo proof (uploaded to `/media`)
- Tickets and economy: ticket grants, balances, savings goal, conversion rate
- Store and wheel
- Templates: export/import reward and bounty templates
- Notifications, history/activity feed
- Push: FCM tokens (`/push/fcm/*`) with notification actions
- SSE: family-scoped real-time updates via `/events`

## API Client Ownership (App)
- Screens never call Retrofit directly: ViewModel → data source or repository → API interface.
- Every endpoint change updates the API interface, DTO, mapper and a fixture-backed test (`app/src/test/resources/fixtures`).

## SSE Contract Guidance
- Backend event definition in `bribebank-api/src/types/sseEvents.ts` is canonical.
- When adding or changing an SSE event:
  1. Update the backend type union and its emitters.
  2. Update `core/realtime/RealtimeEvent.kt` and the `SyncTarget` mapping.
  3. Update `docs/agent/contracts-events.md`.

## Env and Runtime Notes
- Backend env: `DATABASE_URL`, `JWT_SECRET`, `MEDIA_DIR`, `FCM_SERVICE_ACCOUNT_FILE` (optional; push is off without it).
- The API has no CORS allowlist: the app sends no Origin.
- Release builds of the app require HTTPS; debug builds allow plain HTTP for local testing.
- Never commit `google-services.json`, Firebase service accounts, keystores or signing passwords.

## Change Workflow (Documentation-Aware)
For any feature or behavior change:
1. Schema and migration updates (`schema.prisma` + migrations)
2. Backend route/controller/service updates, with tests
3. App API, data and UI updates, with unit tests
4. SSE/push event updates if side effects exist
5. Documentation updates:
   - `README.md` (user/developer facing)
   - `docs/agent/contracts-rest.md`
   - `docs/agent/contracts-events.md`
   - `docs/agent/feature-capability-matrix.md`
   - this file if ownership or architecture conventions changed

## Known Reality Checks
- If runtime behavior and docs conflict, trust code paths above and fix docs in the same change set.
- For auth/recovery changes, also update `README.md` operational recovery guidance and `docs/agent/contracts-rest.md`.
