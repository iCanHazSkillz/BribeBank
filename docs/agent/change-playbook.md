# Change Playbook (Feature Additions)

Use this checklist to make feature work decision-complete and documentation-safe.

## 1. Define behavior and data
- Confirm user workflow and role constraints (parent vs child).
- Identify affected models/enums in `prisma/schema.prisma`.
- Define side effects: SSE, push, notifications, history, balances.

## 2. Backend changes
- Update schema first (`prisma/schema.prisma`).
- Create migration and regenerate Prisma client.
- Add/update controller logic in `bribebank-api/src/controllers/*`.
- Add/update route contract in `bribebank-api/src/routes/*`.
- Ensure route is mounted in `bribebank-api/src/server.ts`.
- Add role/family authorization checks.
- Add or adjust history/notification/push/SSE side effects.

## 3. App changes (`bribebank-android`)
- Update the Retrofit interface (`core/network/api/BribeBankApis.kt`), DTOs (`core/network/model/*`) and mappers (`core/network/mapper/Mappers.kt`).
- Expose it through a data source (`core/data/remote/RemoteDataSources.kt`) or repository; screens never call Retrofit directly.
- Add a JSON fixture under `app/src/test/resources/fixtures` and a mapping test.
- Update `core/realtime/RealtimeEvent.kt` / `SyncTarget.kt` when SSE events change, and `core/push/*` when push types change.

## 4. Contract synchronization
- REST contract updates in `docs/agent/contracts-rest.md`.
- SSE contract updates in `docs/agent/contracts-events.md`.
- Capability status updates in `docs/agent/feature-capability-matrix.md`.
- High-level context updates in `.github/copilot-instructions.md` and `README.md`.
- If auth or account recovery behavior changes, update:
  - `README.md` self-hoster recovery guidance
  - `docs/agent/contracts-rest.md` auth endpoint inventory

## 5. Release versioning and notes
- App version: `versionName`/`versionCode` in `bribebank-android/app/build.gradle.kts`.
- Play Store "What's new" text: `bribebank-android/distribution/whatsnew/whatsnew-en-US` (500 characters max, user-facing).
- Update it in the same change set when a change is user-visible or behavior-impacting.

## 6. Validation checklist
- Confirm env variable names used in docs match code and compose.
- Confirm route paths/methods in docs match route modules.
- Confirm the SSE union, `RealtimeEvent.kt` and `SyncTarget` mapping agree.
- Confirm screens don't call Retrofit directly.
- Confirm setup instructions still work from clean clone.
- Confirm "What's new" has been reviewed/updated when release-impacting changes were made.
- Confirm auth/recovery operational commands still match repo scripts and paths.

## 7. Suggested command set
Run from repo root:

```bash
rg "DATABASE_URL|JWT_SECRET|FCM_SERVICE_ACCOUNT_FILE" README.md .env.example docker-compose.yml
rg "router\.(get|post|put|patch|delete)" bribebank-api/src/routes
rg "type:" bribebank-api/src/types/sseEvents.ts
(cd bribebank-api && npm test)
(cd bribebank-android && ./gradlew testDebugUnitTest lintDebug)
```

## 8. Acceptance criteria template
- Behavior works for authorized roles only.
- API error states are explicit and surfaced.
- Required side effects occur (SSE/push/history/notification).
- Documentation updates are included in the same change.
- No unresolved contract drift remains.
