# Feature Capability Matrix

Status reflects current stable implementation in this repository.

## Implemented now
- Family auth and onboarding
  - Parent register/login
  - Join family with code
  - Regenerate join code
  - Parent forgot-password recovery via family recovery key
  - Self-hoster emergency parent password recovery CLI fallback
- User management
  - Create/update/delete users
  - Password update
  - Avatar metadata support
  - Parent + child self-delete with typed confirmation
  - Family teardown when deletion would leave zero parents
- Rewards
  - Reward template CRUD
  - Assigned prize lifecycle: assign, claim, approve/reject, delete
- Bounties
  - Bounty template CRUD
  - Assignment lifecycle: assign, accept, complete, verify, deny, delete
  - Denial reasons and notes
  - Resubmit-friendly denial flow
  - Optional deadlines per task
  - Optional photo proof requirement
  - Recurring schedules (daily/weekly/monthly/yearly)
  - Recurring-series pause/resume controls from admin activity feed
  - Recurring task streak counters and milestone rewards
  - Series-aware rollover behavior (incomplete occurrence replaced without base reward payout)
- Notifications and history
  - Per-user unread notifications with read/read-all
  - Family and per-user history queries
  - Activity-feed lifecycle cards for tasks and rewards (including store-purchase reward flow)
  - Recurring lifecycle actions for pause/resume and recurring missed occurrences
- Push notifications
  - FCM token register/unregister (Android app), with notification action buttons
  - Deadline warning push flow
- Tickets/store/wheel economy
  - Ticket grant and balance retrieval
  - Store item CRUD and purchase flow
  - Wheel segment CRUD-ish update/reset/spin flow
  - Ticket conversion rate updates
  - Family timezone setting with container-timezone fallback (`timezoneSource`)
- Templates
  - Export/import for rewards and bounties
- Real-time
  - Family-scoped SSE event streaming
- Self-hoster operations
  - Emergency parent recovery CLI fallback
  - Host-level list/delete users/families via CLI

## Partially implemented / follow-up candidates
- SSE type synchronization automation (backend union vs. the app's `RealtimeEvent.kt`)

## Roadmap ideas (not fully implemented)
- Exportable parent reports/history artifacts
- Deeper analytics and operational observability

## Evidence sources
- Schema: `bribebank-api/prisma/schema.prisma`
- Routes: `bribebank-api/src/routes/*`
- Runtime wiring: `bribebank-api/src/server.ts`
- App client: `bribebank-android/app/src/main/java/com/homeflixlab/bribebank/core/network/api/BribeBankApis.kt`
