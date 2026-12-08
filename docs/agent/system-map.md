# BribeBank System Map

## Goal
This document maps how requests and side effects move through the system so new features can be added with minimal ambiguity.

## End-to-end flow
1. A Compose screen (`bribebank-android/app/src/main/java/com/homeflixlab/bribebank/feature/*`) calls its ViewModel.
2. The ViewModel calls a remote data source (`core/data/remote/RemoteDataSources.kt`) or a repository (`core/data/*`).
3. Data sources call Retrofit interfaces (`core/network/api/BribeBankApis.kt`). DTOs live in `core/network/model/*`, and mappers to the domain models (`core/model/*`) live in `core/network/mapper/Mappers.kt`.
4. The server address is chosen by the user at setup (`core/network/ServerConfig.kt`, `BaseUrlInterceptor.kt`). The session token is added by `AuthInterceptor.kt`.
5. Express route handlers in `bribebank-api/src/routes/*` map HTTP endpoints to controllers.
6. Controllers in `bribebank-api/src/controllers/*` enforce auth and role rules and orchestrate actions.
7. Persistence goes through Prisma (`bribebank-api/src/lib/prisma.ts`, models in `prisma/schema.prisma`).
8. Side effects may be emitted:
   - SSE family broadcasts via `bribebank-api/src/realtime/eventBus.ts`
   - FCM push via `bribebank-api/src/services/pushService.ts` → `fcmService.ts`
   - History and notifications via `bribebank-api/src/services/historyService.ts` and `notificationService.ts`
9. The app reacts:
   - In the foreground, `core/realtime/RealtimeClient.kt` holds the `/events` SSE stream and maps each event to `SyncTarget`s that `FamilyDataRepository` refreshes.
   - In the background, `core/push/PushService.kt` receives FCM data messages. `PushNotifier` shows them, and `PushActions` runs notification buttons through WorkManager.

## Runtime composition
- API bootstrap: `bribebank-api/src/server.ts` (no CORS: the app is the only client)
- Mounted route modules: app (`/me/*`, `/media`, home/inbox), `/auth`, rewards, bounties, users, `/events`, history, notifications, `/push` (FCM tokens), tickets, store items, wheel, `/templates`
- App entry: `MainActivity` → `navigation/AppNavKeys.kt` (Navigation 3) → `feature/home/HomeShell.kt` (parent or kid shell)
- Dependency injection: Hilt modules in `di/*`

## Core domain objects (schema source)
Defined in `bribebank-api/prisma/schema.prisma`:
- `Family`, `User`, `Reward`, `AssignedPrize`
- `Bounty`, `BountyAssignment`, `BountyRecurrenceSeries`
- `StoreItem`, `WheelSegment`, `MediaFile`
- `Notification`, `HistoryEvent`, `FcmToken`, `AuthDeviceToken`

## Eventing model
- SSE connection: `GET /events?token=<jwt>`
- Broadcast scope: family-level fanout
- Canonical event union: `bribebank-api/src/types/sseEvents.ts`
- App mirror: `core/realtime/RealtimeEvent.kt` and `SyncTarget.kt` (event → what to refresh)

## Operational notes
- The deadline and recurrence monitors start on API boot.
- Sessions are stored encrypted on the phone (`core/data/auth/SessionStore.kt`). Fingerprint sign-in keeps a server device token wrapped by a Keystore key (`QuickLoginVault.kt`).
- Images are uploaded raw to `POST /media` and served to family members by `GET /media/:id`.

## Feature addition touchpoints
For most feature additions, inspect and update in this order:
1. `prisma/schema.prisma` + a migration
2. route file(s) in `bribebank-api/src/routes`
3. controller/service implementation (+ tests in `bribebank-api/tests`)
4. app API interface, DTOs, mappers and data source (`core/network/*`, `core/data/remote/*`)
5. ViewModel and Compose UI (`feature/*`)
6. SSE/push side effects, the event union and `SyncTarget` mapping
7. docs in `docs/agent/*` and `README.md`
