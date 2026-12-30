![BribeBank logo](docs/assets/BribeBankLogo.webp)

# BribeBank

BribeBank is a family rewards wallet for parents and kids: an Android app and a small self-hosted server.

Parents create a family, add children, and manage:
- Rewards (prize cards in a child wallet)
- Bounties (tasks/chores that grant rewards or tickets)
- Store and wheel systems driven by tickets

The app updates in real time over SSE while it's open, and through Firebase Cloud Messaging (FCM) push when it isn't.

## Features

### Parent/Admin features
- Family and user management (parent/child roles)
- In-app account self-delete with typed confirmation (`DELETE`)
- Parent password recovery via family recovery key
- Reward template CRUD and assignment
- Bounty template CRUD, assignment, verification, denial, and cancellation
- Recurring task series (daily/weekly/monthly/yearly) with schedule selectors
- Parent pause/resume controls for recurring series in Manage activity feed
- Recurring streak counters and milestone rewards (tickets or custom)
- Optional task deadlines and deadline warning notifications
- Optional photo proof for task completion
- Ticket grants and conversion-rate configuration
- Family timezone setting for recurrence scheduling (container timezone fallback until set)
- Store item CRUD and purchase tracking
- Wheel segment configuration, reset, and spins
- Template export/import (rewards and bounties)
- Per-family history and notification management

### Child features
- Wallet of assigned rewards
- Task workflow (accept/complete/resubmit denied work)
- Recurring task cards with streak display and paused-state lockout when parent pauses series
- History and unread notifications
- Store purchases with ticket balance
- Wheel spin experience (if enabled by family)
- In-app account self-delete from profile menu with typed confirmation (`DELETE`)

## Tech Stack

### Backend (`bribebank-api`)
- Node.js + TypeScript
- Express
- Prisma ORM
- PostgreSQL
- JWT auth
- Server-Sent Events (SSE)
- Push to the app through Firebase Cloud Messaging (FCM HTTP v1)

### Android app (`bribebank-android`)
- Native Kotlin + Jetpack Compose (Material 3), Navigation 3, Hilt
- Retrofit / OkHttp against `bribebank-api`
- Fingerprint sign-in, notification actions, home-screen widgets
- How it was built, milestone by milestone: [`bribebank-android/ROADMAP.md`](bribebank-android/ROADMAP.md)

### Deployment
- `docker-compose.yml` with the API and Postgres (plus a media volume)
- Designed for reverse proxy deployment (the app needs HTTPS in release builds)

## Upgrading from 1.x (web app)

BribeBank 2.0 replaces the web app (and its TWA wrapper) with a native Android app. Accounts, families, tasks, rewards, tickets and history all carry over:

1. Back up the database first (`docker exec bribebank-db pg_dump -U <user> -Fc bribebank > bribebank-1x.dump`): 2.0 drops the web push and passkey tables, so rolling back means restoring this dump.
2. Add `MEDIA_VOLUME_PATH` to `.env` (a folder for uploaded photos; 1.x kept them inside the database) and, for push, `BRIBEBANK_SECRETS_PATH` and `FCM_SERVICE_ACCOUNT_FILE` (see `.env.example`). The 1.x-only settings `CORS_ALLOWED_ORIGINS`, `WEBAUTHN_*` and `VITE_*` can go.
3. Update the server to 2.0 (`git pull`, `docker compose build`, then `docker compose up -d --remove-orphans`, which also stops the old web container). Database migrations run on start; inline images from 1.x are converted to media files automatically.
4. Install BribeBank from Google Play on each phone.
5. Enter your server's address and sign in with the same username and password as before.

The web address stops serving the app at 2.0. Web push subscriptions and web passkeys don't carry over: the app uses its own push and fingerprint sign-in.

## Inviting other families to your server

The server's owner can let other families use the same server without giving them its address to type in. In the app, go to Me → **Invite a family** and share the link. It works for 30 days, for any number of families, and making a new one ends the old one. Whoever gets it installs the app, opens the link (or pastes it on the app's first screen), and creates their own family. Families can't see each other.

- The server's owner is the owner of the oldest family. To pick someone else, set `SERVER_OWNER_USERNAME` in `.env`.
- Anyone who knows your server's address can create a family. To allow only invited families, set `INVITE_ONLY=true`.

## Android App

- **Open:** in Android Studio, open the `bribebank-android/` folder (not the repo root).
- **Build & test:** `cd bribebank-android && ./gradlew assembleDebug testDebugUnitTest`
- **Local API for testing:**
  ```bash
  docker compose -f bribebank-android/dev/docker-compose.yml up -d --build
  adb reverse tcp:3040 tcp:3040   # phone over USB → server address http://localhost:3040
  ```
  Emulator: use `http://10.0.2.2:3040`. Debug builds allow plain HTTP; release builds require HTTPS.

## Project Structure

```text
BribeBank/
├── bribebank-android/          (native Android app)
├── bribebank-api/
│   ├── prisma/schema.prisma
│   ├── src/controllers/
│   ├── src/routes/
│   ├── src/services/
│   ├── src/realtime/
│   ├── src/types/
│   └── package.json
├── docs/agent/
├── docker-compose.yml
├── .env.example
└── README.md
```

## Running Locally (Dev)

### Backend (`bribebank-api`)
1. `cd bribebank-api`
2. Create `.env` using values compatible with your Postgres instance.

Example:

```text
DATABASE_URL=postgresql://bribebank:password@localhost:5432/bribebank?schema=public
JWT_SECRET=change-me
PORT=3001
```

3. Run:

```bash
npm install
npx prisma migrate dev
npm run dev
```

API defaults to `http://localhost:3001`.

### Running with Docker
From repo root:

```bash
docker compose build
docker compose up -d
```

## Environment Notes
- The API has no CORS: its only client is the Android app, so browsers on other sites can't call it.
- Backend `JWT_SECRET` and `DATABASE_URL` are loaded through backend env.
- Uploaded photos, avatars and store images are files under `MEDIA_DIR` (Docker: `MEDIA_VOLUME_PATH` mounted at `/app/media`). Back it up together with the database.
- Push to the Android app needs a Firebase service account: set `FCM_SERVICE_ACCOUNT_FILE` (see `.env.example`). Without it the API runs with app push turned off.
- Password changes immediately invalidate old sessions by bumping a server-side `sessionVersion`.
- Recurring scheduling uses `family.timezone` when set; otherwise it falls back to container timezone (or UTC).

## Self-Hoster Emergency Recovery
If a parent loses both password and family recovery key, use one of the following methods.

### Preferred (production container)
Run inside the already-built API container so Prisma Client and schema stay in sync:

```bash
docker compose -f docker-compose.yml exec bribebank-api \
  node dist/scripts/recoverParentPassword.js --username <parentUsername> --new-password "<newPassword>"
```

Optional:

```bash
docker compose -f docker-compose.yml exec bribebank-api \
  node dist/scripts/recoverParentPassword.js --username <parentUsername> --new-password "<newPassword>" --force-rotate-key false
```

### Host fallback (outside container)
If you must run from host, install deps and regenerate Prisma client first:

```bash
cd bribebank-api
npm install
npx prisma generate
npm run recover:parent-password -- --username <parentUsername> --new-password "<newPassword>"
```

Notes:
- Command only recovers `PARENT` accounts.
- By default it rotates the family recovery key and prints the new key once.
- Recovery actions are audited as `MASTER_PASSWORD_RECOVERY` history events.
- If you see `Unknown argument sessionVersion` or `passwordRecoveryKeyHash`, your local Prisma client is stale. Run `npx prisma generate` and retry.

## Self-Hoster User/Family Management
BribeBank also includes host-level listing and deletion tooling.

### Docker assumptions (production)
- Run host tooling from the running API container (`bribebank-api`).
- Self-hoster management is CLI-only (no self-hoster HTTP API).

### CLI list/delete commands (inside running container)

Run directly from host against the running container:

```bash
docker compose exec bribebank-api node dist/scripts/selfHosterList.js --families
docker compose exec bribebank-api node dist/scripts/selfHosterList.js --users
docker compose exec bribebank-api node dist/scripts/selfHosterList.js --users --family-id <familyId>
docker compose exec bribebank-api node dist/scripts/selfHosterDelete.js --user-id <userId> --yes
docker compose exec bribebank-api node dist/scripts/selfHosterDelete.js --family-id <familyId> --yes
```

Or open a shell first:

```bash
docker compose exec bribebank-api sh
node dist/scripts/selfHosterList.js --families
node dist/scripts/selfHosterList.js --users --family-id <familyId>
node dist/scripts/selfHosterDelete.js --user-id <userId> --yes
node dist/scripts/selfHosterDelete.js --family-id <familyId> --yes
```

Notes:
- Deletion commands require `--yes`.
- User deletion follows app deletion rules:
  - deleting the final account deletes the family
  - deleting a parent that would leave zero parents also tears down the family

## Agent and Contract Docs
- System map: `docs/agent/system-map.md`
- REST contracts: `docs/agent/contracts-rest.md`
- Event contracts: `docs/agent/contracts-events.md`
- Feature matrix: `docs/agent/feature-capability-matrix.md`
- Change playbook: `docs/agent/change-playbook.md`
- Agent entrypoint: `.github/copilot-instructions.md`

## Doc Sync Checklist
When behavior changes, update docs in the same PR/change set:
- `README.md` for env/setup/feature summary changes
- `docs/agent/contracts-rest.md` for route changes
- `docs/agent/contracts-events.md` for SSE changes
- `docs/agent/feature-capability-matrix.md` for capability status
- `.github/copilot-instructions.md` for ownership/convention changes

### Lightweight validation commands
Use ripgrep from repo root:

```bash
rg "DATABASE_URL|JWT_SECRET|FCM_SERVICE_ACCOUNT_FILE" README.md .env.example docker-compose.yml
rg "app.use\(|router\.(get|post|put|patch|delete)" bribebank-api/src/server.ts bribebank-api/src/routes
rg "type:" bribebank-api/src/types/sseEvents.ts
```

## Roadmap Ideas
- Exportable history for parents
- Additional reporting/analytics for family activity

## License
TBD.
